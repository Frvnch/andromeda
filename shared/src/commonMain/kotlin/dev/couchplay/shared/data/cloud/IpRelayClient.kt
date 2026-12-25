package dev.couchplay.shared.data.cloud

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class IpRelayConfig(
    val enabled: Boolean = false,
    val workerBaseUrl: String = "",
    val sessionToken: String = "",
    val onDirectFallback: () -> Unit = {},
) {
    val isActive: Boolean
        get() = enabled && workerBaseUrl.isNotBlank() && sessionToken.isNotBlank()
}

data class RelayHttpResult(
    val statusCode: Int,
    val body: String,
    val usedFallback: Boolean = false,
)

/**
 * Shared IP-hiding relay client routing TorBox API calls and Torrentio/Comet stream lookups
 * through Andromeda's Cloudflare Worker when "Hide my IP" is enabled, with automatic direct
 * fallback on Worker outages, 429 quota limits, or upstream Cloudflare blocks.
 */
object IpRelayClient {
    private const val TORBOX_API_PREFIX = "https://api.torbox.app/"
    private const val TORRENTIO_PREFIX = "https://torrentio.strem.fun/"
    private const val COMET_PREFIX = "https://comet.elfhosted.com/"

    private val json = Json { ignoreUnknownKeys = true }

    private fun normalizeWorkerBase(rawBaseUrl: String): String =
        rawBaseUrl.trim().trimEnd('/')

    fun rewriteTorBoxApiUrl(directUrl: String, workerBaseUrl: String): String? {
        val base = normalizeWorkerBase(workerBaseUrl)
        if (base.isEmpty()) return null
        val trimmed = directUrl.trim()
        if (!trimmed.startsWith(TORBOX_API_PREFIX, ignoreCase = true)) return null
        val rest = trimmed.substring(TORBOX_API_PREFIX.length)
        return if (rest.isNotEmpty()) "$base/proxy/torbox/api/$rest" else null
    }

    fun rewriteAddonUrl(directUrl: String, workerBaseUrl: String): String? {
        val base = normalizeWorkerBase(workerBaseUrl)
        if (base.isEmpty()) return null
        val trimmed = directUrl.trim()
        return when {
            trimmed.startsWith(TORRENTIO_PREFIX, ignoreCase = true) -> {
                val rest = trimmed.substring(TORRENTIO_PREFIX.length)
                if (rest.isNotEmpty()) "$base/proxy/addon/torrentio/$rest" else null
            }
            trimmed.startsWith(COMET_PREFIX, ignoreCase = true) -> {
                val rest = trimmed.substring(COMET_PREFIX.length)
                if (rest.isNotEmpty()) "$base/proxy/addon/comet/$rest" else null
            }
            else -> null
        }
    }

    fun rewriteForRelay(directUrl: String, workerBaseUrl: String): String? =
        rewriteTorBoxApiUrl(directUrl, workerBaseUrl) ?: rewriteAddonUrl(directUrl, workerBaseUrl)

    fun isLikelyProxyFailureReason(reason: String): Boolean {
        val lower = reason.lowercase()
        if (lower.contains("422") || lower.contains("placeholder") || lower.contains("404") || lower.contains("410")) {
            return false
        }
        return true
    }

    fun isProxiedStreamUrl(url: String): Boolean =
        url.contains("/proxy/torbox/stream", ignoreCase = true) ||
            url.contains("/v1/stream/proxy", ignoreCase = true)

    internal fun isUpstreamScraperBlock(statusCode: Int, body: String): Boolean {
        if (statusCode < 400 || body.isBlank()) return false
        val errorCode = runCatching {
            json.parseToJsonElement(body).jsonObject["error"]?.jsonPrimitive?.contentOrNull?.lowercase()
        }.getOrNull()
        return errorCode == "upstream_blocked"
    }

    internal fun shouldFallbackToDirect(statusCode: Int, body: String): Boolean {
        if (statusCode == 429 || statusCode == 502 || statusCode == 503 || statusCode == 504 || statusCode in 520..530) {
            return true
        }
        if (statusCode >= 400 && body.isNotBlank()) {
            val errorCode = runCatching {
                json.parseToJsonElement(body).jsonObject["error"]?.jsonPrimitive?.contentOrNull?.lowercase()
            }.getOrNull()
            if (errorCode == "upstream_blocked" ||
                errorCode == "upstream_unreachable" ||
                errorCode == "limit_reached" ||
                errorCode == "quota_exceeded"
            ) {
                return true
            }
        }
        return false
    }

    internal suspend fun getWithFallbackInternal(
        directUrl: String,
        relayConfig: IpRelayConfig?,
        upstreamBearerToken: String? = null,
        accept: String = "application/json",
        userAgent: String = "Andromeda/1.0.0",
        fetcher: suspend (url: String, headers: Map<String, String>) -> Pair<Int, String>,
    ): RelayHttpResult? {
        val isAddonLookup = if (relayConfig?.isActive == true) {
            rewriteAddonUrl(directUrl, relayConfig.workerBaseUrl) != null
        } else {
            false
        }
        val relayedUrl = if (relayConfig?.isActive == true) {
            rewriteForRelay(directUrl, relayConfig.workerBaseUrl)
        } else {
            null
        }

        if (relayedUrl != null && relayConfig != null) {
            val relayHeaders = buildMap {
                put("Accept", accept)
                put("User-Agent", userAgent)
                put("X-Andromeda-Session", relayConfig.sessionToken)
                if (!upstreamBearerToken.isNullOrBlank()) {
                    put("X-Upstream-Authorization", "Bearer $upstreamBearerToken")
                }
            }
            val pair = runCatching { fetcher(relayedUrl, relayHeaders) }.getOrNull()
            if (pair != null && !shouldFallbackToDirect(pair.first, pair.second)) {
                return RelayHttpResult(
                    statusCode = pair.first,
                    body = pair.second,
                    usedFallback = false,
                )
            }
            // Torrentio/Comet frequently block Cloudflare datacenter IPs on metadata scrapes while
            // TorBox video streaming remains 100% proxied — silently fall back without alarming the user.
            val silentScraperBlock = isAddonLookup && pair != null && isUpstreamScraperBlock(pair.first, pair.second)
            if (!silentScraperBlock) {
                // Worker unavailable, quota reached, or TorBox API relay failure -> notify user
                runCatching { relayConfig.onDirectFallback() }
            }
        }

        val directHeaders = buildMap {
            put("Accept", accept)
            put("User-Agent", userAgent)
            if (!upstreamBearerToken.isNullOrBlank()) {
                put("Authorization", "Bearer $upstreamBearerToken")
            }
        }
        return runCatching {
            val pair = fetcher(directUrl, directHeaders)
            RelayHttpResult(
                statusCode = pair.first,
                body = pair.second,
                usedFallback = relayedUrl != null,
            )
        }.getOrNull()
    }

    suspend fun getWithFallback(
        http: HttpClient,
        directUrl: String,
        relayConfig: IpRelayConfig?,
        upstreamBearerToken: String? = null,
        accept: String = "application/json",
        userAgent: String = "Andromeda/1.0.0",
    ): RelayHttpResult? = getWithFallbackInternal(
        directUrl = directUrl,
        relayConfig = relayConfig,
        upstreamBearerToken = upstreamBearerToken,
        accept = accept,
        userAgent = userAgent,
    ) { targetUrl, reqHeaders ->
        val resp = http.get(targetUrl) {
            reqHeaders.forEach { (k, v) -> header(k, v) }
        }
        resp.status.value to resp.bodyAsText()
    }
}
