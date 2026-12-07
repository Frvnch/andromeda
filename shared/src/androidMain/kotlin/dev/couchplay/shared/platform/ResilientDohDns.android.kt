package dev.couchplay.shared.platform

import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Resilient OkHttp [Dns] resolver for Android TV / Chromecast:
 * 1. Uses fast native [Dns.SYSTEM] first when it returns valid public addresses.
 * 2. If [Dns.SYSTEM] throws [UnknownHostException] ("Unable to resolve host ... No address associated with hostname")
 *    or returns a DNS-filter sinkhole (`0.0.0.0` / `127.0.0.1`), automatically resolves via encrypted
 *    IP-literal DNS-over-HTTPS (`1.1.1.1` → `8.8.8.8` → `1.0.0.1`), requiring zero system DNS lookup.
 */
object ResilientDohDns : Dns {
    internal data class CachedEntry(
        val addresses: List<InetAddress>,
        val expiresAtMs: Long,
    )

    private val cache = ConcurrentHashMap<String, CachedEntry>()

    // Dedicated bootstrap client using IP-literal DoH endpoints only (never recurses into ResilientDohDns)
    private val dohHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(Dns.SYSTEM)
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .callTimeout(6, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val dohEndpoints = listOf(
        "https://1.1.1.1/dns-query?name=%s&type=A",
        "https://8.8.8.8/resolve?name=%s&type=A",
        "https://1.0.0.1/dns-query?name=%s&type=A",
    )

    override fun lookup(hostname: String): List<InetAddress> {
        val cleanHost = hostname.trim()
        if (!DohDnsParser.isPublicDomainForDoh(cleanHost)) {
            return Dns.SYSTEM.lookup(cleanHost)
        }

        var systemError: UnknownHostException? = null
        try {
            val systemResult = Dns.SYSTEM.lookup(cleanHost)
            val usable = systemResult.filter { addr ->
                !addr.isAnyLocalAddress && !addr.isLoopbackAddress
            }
            if (usable.isNotEmpty()) {
                return usable
            }
        } catch (e: UnknownHostException) {
            systemError = e
        }

        val key = cleanHost.lowercase()
        val now = System.currentTimeMillis()
        cache[key]?.takeIf { it.expiresAtMs > now && it.addresses.isNotEmpty() }?.let {
            return it.addresses
        }

        val resolved = resolveViaDoh(cleanHost)
        if (resolved != null && resolved.addresses.isNotEmpty()) {
            cache[key] = resolved
            return resolved.addresses
        }

        throw systemError ?: UnknownHostException("Unable to resolve host \"$cleanHost\": No address associated with hostname")
    }

    internal fun resolveViaDoh(hostname: String): CachedEntry? {
        val encoded = URLEncoder.encode(hostname, "UTF-8")
        for (template in dohEndpoints) {
            val url = template.format(encoded)
            val entry = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/dns-json")
                    .get()
                    .build()
                dohHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string().orEmpty()
                    val parsed = DohDnsParser.parseIpv4Answers(body)
                    if (parsed.ipv4Addresses.isEmpty()) return@use null
                    val addrs = parsed.ipv4Addresses.mapNotNull { ip ->
                        runCatching { InetAddress.getByName(ip) }.getOrNull()
                    }
                    if (addrs.isEmpty()) return@use null
                    CachedEntry(
                        addresses = addrs,
                        expiresAtMs = System.currentTimeMillis() + parsed.minTtlSeconds * 1000L,
                    )
                }
            }.getOrNull()
            if (entry != null) return entry
        }
        return null
    }
}
