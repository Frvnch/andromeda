package dev.couchplay.shared.data.cloud

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import dev.couchplay.shared.platform.createPlatformHttpClient
import io.ktor.http.Url

// One per browse request, shared by concurrent providers. A failed probe cannot
// establish that a title is unavailable. Play performs a fresh interactive lookup.
class RelayPrefetch {
    private val limited = MutableStateFlow(false)
    val isRateLimited: Boolean get() = limited.value
    internal fun markRateLimited() {
        limited.value = true
        markIncomplete()
    }
    private val incomplete = MutableStateFlow(false)
    val isIncomplete: Boolean get() = incomplete.value
    internal fun markIncomplete() { incomplete.value = true }
}

data class IpRelayConfig(
    val enabled: Boolean = false,
    val workerBaseUrl: String = "",
    val sessionToken: String = "",
    val prefetch: RelayPrefetch? = null,
    val allowDirectAddonLookup: Boolean = false,
    val onDirectAddonLookup: (String) -> Unit = {},
    val onBlocked: () -> Unit = {},
) {
    val isActive: Boolean
        get() = enabled && workerBaseUrl.trim().startsWith("https://") && sessionToken.isNotBlank()
}

data class RelayHttpResult(
    val statusCode: Int,
    val body: String,
)

/** TorBox stays fail-closed. Only the two supported add-on metadata endpoints can retry directly. */
object IpRelayClient {
    private val workerLookups = mapOf("torrentio" to AddonLookup(), "comet" to AddonLookup())
    private val directLookups = mapOf("torrentio" to AddonLookup(), "comet" to AddonLookup())
    private val streamLookup = Regex(
        """^https://(?:torrentio\.strem\.fun|comet\.elfhosted\.com)/[^?#]+/stream/(?:movie|series)/tt[0-9]+(?:(?::|%3[Aa])[0-9]+){0,2}\.json$"""
    )
    private val relayHttp by lazy { createPlatformHttpClient(allowRedirects = false) }
    private const val TORBOX_API_PREFIX = "https://api.torbox.app/"
    private const val TORRENTIO_PREFIX = "https://torrentio.strem.fun/"
    private const val COMET_PREFIX = "https://comet.elfhosted.com/"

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

    fun isProxiedStreamUrl(url: String): Boolean =
        url.contains("/proxy/torbox/stream", ignoreCase = true) ||
            url.contains("/v1/stream/proxy", ignoreCase = true)

    fun isTrustedStream(url: String, workerBase: String): Boolean {
        val base = normalizeWorkerBase(workerBase)
        if (!base.startsWith("https://") || !url.startsWith("$base/proxy/torbox/stream?")) return false
        return runCatching {
            val parsed = Url(url)
            !parsed.parameters["token"].isNullOrBlank() && !parsed.parameters["url"].isNullOrBlank()
        }.getOrDefault(false)
    }

    fun isProtectedHost(url: String): Boolean {
        val host = runCatching { Url(url.trim()).host.lowercase().trimEnd('.') }.getOrNull() ?: return false
        return listOf("torbox.app", "torbox.cloud", "torbox.stream", "torbox.io", "torbox-cdn.com",
            "tb-cdn.io", "tb-cdn.com", "tbcdn.io", "torrentio.strem.fun", "comet.elfhosted.com")
            .any { host == it || host.endsWith(".$it") }
    }

    internal suspend fun requestInternal(
        directUrl: String,
        relayConfig: IpRelayConfig?,
        upstreamBearerToken: String? = null,
        accept: String = "application/json",
        userAgent: String = "Andromeda/1.0.0",
        fetcher: suspend (url: String, headers: Map<String, String>) -> Pair<Int, String>,
    ): RelayHttpResult? {
        currentCoroutineContext().ensureActive()
        val strict = relayConfig?.enabled == true
        val provider = when {
            directUrl.startsWith(TORRENTIO_PREFIX, true) -> "torrentio"
            directUrl.startsWith(COMET_PREFIX, true) -> "comet"
            else -> "torbox"
        }
        val route = if (strict) "worker" else "direct"
        fun blocked() {
            relayConfig?.prefetch?.markIncomplete()
            if (relayConfig?.prefetch == null) relayConfig?.onBlocked?.invoke()
        }
        val target = if (strict) {
            val config = requireNotNull(relayConfig)
            val url = if (config.isActive) rewriteForRelay(directUrl, config.workerBaseUrl) else null
            if (url == null) {
                println("[IP] provider=$provider route=blocked reason=missing_session_or_invalid_route")
                blocked()
                return null
            }
            url
        } else directUrl
        val headers = buildMap {
            put("Accept", accept)
            put("User-Agent", userAgent)
            if (strict) put("X-Andromeda-Session", requireNotNull(relayConfig).sessionToken)
            if (!upstreamBearerToken.isNullOrBlank()) {
                put(if (strict) "X-Upstream-Authorization" else "Authorization", "Bearer $upstreamBearerToken")
            }
        }
        val lookup = workerLookups[provider]?.takeIf { strict && streamLookup.matches(directUrl) }
        suspend fun load(url: String, requestHeaders: Map<String, String>, path: String): RelayHttpResult? {
            currentCoroutineContext().ensureActive()
            val response = try {
                val (status, body) = fetcher(url, requestHeaders)
                RelayHttpResult(status, body)
            } catch (cancelled: CancellationException) {
                relayConfig?.prefetch?.markIncomplete()
                throw cancelled
            } catch (_: Exception) {
                null
            }
            currentCoroutineContext().ensureActive()
            println("[IP] provider=$provider route=$path status=${response?.statusCode ?: "network_error"}")
            return response
        }
        var result = if (lookup != null && relayConfig != null) {
            lookup.get(directUrl, relayConfig.workerBaseUrl, relayConfig.sessionToken) {
                load(target, headers, route)
            }
        } else load(target, headers, route)
        val workerStatus = result?.statusCode
        if (lookup != null && relayConfig?.allowDirectAddonLookup == true && upstreamBearerToken == null &&
            (workerStatus == null || workerStatus == 429 || workerStatus in 500..599)
        ) {
            currentCoroutineContext().ensureActive()
            result = directLookups.getValue(provider).get(directUrl, "direct", relayConfig.sessionToken) {
                currentCoroutineContext().ensureActive()
                relayConfig.onDirectAddonLookup(provider)
                // Build fresh headers. Never forward the Worker session or Authorization to an add-on.
                load(directUrl, mapOf("Accept" to accept, "User-Agent" to userAgent), "direct_addon")
            }
        }
        val status = result?.statusCode
        if (strict && lookup != null && status == 429) {
            relayConfig?.prefetch?.markRateLimited()
        } else if (strict && (status == null || status !in 200..299)) {
            relayConfig?.prefetch?.markIncomplete()
            if (lookup == null && (status == null || status in 300..399 || status == 429 || status >= 500)) blocked()
        }
        return result
    }

    suspend fun request(
        http: HttpClient,
        directUrl: String,
        relayConfig: IpRelayConfig?,
        upstreamBearerToken: String? = null,
        accept: String = "application/json",
        userAgent: String = "Andromeda/1.0.0",
    ): RelayHttpResult? = requestInternal(
        directUrl = directUrl,
        relayConfig = relayConfig,
        upstreamBearerToken = upstreamBearerToken,
        accept = accept,
        userAgent = userAgent,
    ) { targetUrl, reqHeaders ->
        val client = if (relayConfig?.enabled == true) relayHttp else http
        val resp = client.get(targetUrl) {
            reqHeaders.forEach { (k, v) -> header(k, v) }
        }
        resp.status.value to resp.bodyAsText()
    }
}
