package dev.couchplay.shared.data.cloud

import dev.couchplay.shared.model.UserPreferences
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IpRelayClientTest {

    @Test
    fun hideIpDefaultsToEnabled() {
        assertTrue(UserPreferences().hideIpEnabled)
    }

    @Test
    fun rewritesAllowlistedRelayUrlsOnly() {
        val worker = "https://andromeda-cloud.example.workers.dev/"
        assertEquals(
            "https://andromeda-cloud.example.workers.dev/proxy/torbox/api/v1/api/user/me?settings=false",
            IpRelayClient.rewriteTorBoxApiUrl("https://api.torbox.app/v1/api/user/me?settings=false", worker),
        )
        assertEquals(
            "https://andromeda-cloud.example.workers.dev/proxy/addon/torrentio/sort=qualitysize/stream/movie/tt123.json",
            IpRelayClient.rewriteAddonUrl("https://torrentio.strem.fun/sort=qualitysize/stream/movie/tt123.json", worker),
        )
        assertEquals(
            "https://andromeda-cloud.example.workers.dev/proxy/addon/comet/abc/stream/movie/tt123.json",
            IpRelayClient.rewriteAddonUrl("https://comet.elfhosted.com/abc/stream/movie/tt123.json", worker),
        )
        assertNull(IpRelayClient.rewriteForRelay("https://example.com/file.json", worker))
    }

    @Test
    fun usesWorkerRelayWhenEnabledAndDoesNotCallFallbackOnSuccess() = runBlocking {
        val seenUrls = mutableListOf<String>()
        var fallbackCalls = 0
        val res = IpRelayClient.getWithFallbackInternal(
            directUrl = "https://api.torbox.app/v1/api/user/me",
            relayConfig = IpRelayConfig(
                enabled = true,
                workerBaseUrl = "https://worker.test",
                sessionToken = "sess_abc",
                onDirectFallback = { fallbackCalls++ },
            ),
            upstreamBearerToken = "tb_key",
        ) { url, headers ->
            seenUrls.add(url)
            assertEquals("sess_abc", headers["X-Andromeda-Session"])
            assertEquals("Bearer tb_key", headers["X-Upstream-Authorization"])
            assertNull(headers["Authorization"])
            200 to """{"success":true}"""
        }
        assertNotNull(res)
        assertEquals(200, res.statusCode)
        assertFalse(res.usedFallback)
        assertEquals(0, fallbackCalls)
        assertEquals(listOf("https://worker.test/proxy/torbox/api/v1/api/user/me"), seenUrls)
    }

    @Test
    fun fallsBackDirectlyOnUpstreamBlockedAndNetworkError() = runBlocking {
        val seenUrls = mutableListOf<String>()
        var fallbackCalls = 0
        val blockedRes = IpRelayClient.getWithFallbackInternal(
            directUrl = "https://torrentio.strem.fun/stream/movie/tt123.json",
            relayConfig = IpRelayConfig(
                enabled = true,
                workerBaseUrl = "https://worker.test",
                sessionToken = "sess_abc",
                onDirectFallback = { fallbackCalls++ },
            ),
        ) { url, _ ->
            seenUrls.add(url)
            if (url.startsWith("https://worker.test/")) {
                502 to """{"ok":false,"error":"upstream_blocked","provider":"torrentio"}"""
            } else {
                200 to """{"streams":[]}"""
            }
        }
        assertNotNull(blockedRes)
        assertEquals(200, blockedRes.statusCode)
        assertTrue(blockedRes.usedFallback)
        // Addon scraper upstream_blocked falls back silently without triggering the false IP warning
        assertEquals(0, fallbackCalls)
        assertEquals(
            listOf(
                "https://worker.test/proxy/addon/torrentio/stream/movie/tt123.json",
                "https://torrentio.strem.fun/stream/movie/tt123.json",
            ),
            seenUrls,
        )

        val errUrls = mutableListOf<String>()
        val errRes = IpRelayClient.getWithFallbackInternal(
            directUrl = "https://comet.elfhosted.com/cfg/stream/movie/tt123.json",
            relayConfig = IpRelayConfig(
                enabled = true,
                workerBaseUrl = "https://worker.test",
                sessionToken = "sess_abc",
                onDirectFallback = { fallbackCalls++ },
            ),
        ) { url, _ ->
            errUrls.add(url)
            if (url.startsWith("https://worker.test/")) {
                error("Worker unreachable")
            }
            200 to """{"streams":[]}"""
        }
        assertNotNull(errRes)
        assertEquals(200, errRes.statusCode)
        assertTrue(errRes.usedFallback)
        // Public Torrentio/Comet addon metadata lookups fall back silently without false IP warnings
        assertEquals(0, fallbackCalls)
        assertEquals(
            listOf(
                "https://worker.test/proxy/addon/comet/cfg/stream/movie/tt123.json",
                "https://comet.elfhosted.com/cfg/stream/movie/tt123.json",
            ),
            errUrls,
        )

        // Real TorBox API Worker 503 outage MUST still notify fallback
        val outageRes = IpRelayClient.getWithFallbackInternal(
            directUrl = "https://api.torbox.app/v1/api/user/me",
            relayConfig = IpRelayConfig(
                enabled = true,
                workerBaseUrl = "https://worker.test",
                sessionToken = "sess_abc",
                onDirectFallback = { fallbackCalls++ },
            ),
            upstreamBearerToken = "tb_key",
        ) { url, _ ->
            if (url.startsWith("https://worker.test/")) 503 to "" else 200 to """{"success":true}"""
        }
        assertNotNull(outageRes)
        assertTrue(outageRes.usedFallback)
        assertEquals(1, fallbackCalls)
        assertFalse(IpRelayClient.isLikelyProxyFailureReason("HTTP 422 placeholder_stream"))
        assertFalse(IpRelayClient.isLikelyProxyFailureReason("Stream returned 404 Not Found"))
        assertTrue(IpRelayClient.isLikelyProxyFailureReason("HTTP 503 Service Unavailable"))
    }

    @Test
    fun fallsBackDirectlyOn429QuotaLimit() = runBlocking {
        val seenUrls = mutableListOf<String>()
        var fallbackCalls = 0
        val res = IpRelayClient.getWithFallbackInternal(
            directUrl = "https://api.torbox.app/v1/api/user/me",
            relayConfig = IpRelayConfig(
                enabled = true,
                workerBaseUrl = "https://worker.test",
                sessionToken = "sess_abc",
                onDirectFallback = { fallbackCalls++ },
            ),
            upstreamBearerToken = "tb_key",
        ) { url, headers ->
            seenUrls.add(url)
            if (url.startsWith("https://worker.test/")) {
                429 to """{"error":"limit_reached"}"""
            } else {
                assertEquals("Bearer tb_key", headers["Authorization"])
                200 to """{"success":true}"""
            }
        }
        assertNotNull(res)
        assertEquals(200, res.statusCode)
        assertTrue(res.usedFallback)
        assertEquals(1, fallbackCalls)
        assertEquals(2, seenUrls.size)
    }

    @Test
    fun sendsDirectlyWhenDisabled() = runBlocking {
        val seenUrls = mutableListOf<String>()
        var fallbackCalls = 0
        val res = IpRelayClient.getWithFallbackInternal(
            directUrl = "https://api.torbox.app/v1/api/user/me",
            relayConfig = IpRelayConfig(
                enabled = false,
                workerBaseUrl = "https://worker.test",
                sessionToken = "sess_abc",
                onDirectFallback = { fallbackCalls++ },
            ),
            upstreamBearerToken = "tb_key",
        ) { url, headers ->
            seenUrls.add(url)
            assertEquals("Bearer tb_key", headers["Authorization"])
            assertNull(headers["X-Andromeda-Session"])
            200 to """{"success":true}"""
        }
        assertNotNull(res)
        assertFalse(res.usedFallback)
        assertEquals(0, fallbackCalls)
        assertEquals(listOf("https://api.torbox.app/v1/api/user/me"), seenUrls)
    }

    @Test
    fun detects429QuotaAsFallbackTrigger() {
        assertTrue(IpRelayClient.shouldFallbackToDirect(429, ""))
        assertTrue(IpRelayClient.shouldFallbackToDirect(502, """{"error":"upstream_blocked"}"""))
        assertTrue(IpRelayClient.shouldFallbackToDirect(503, ""))
        assertFalse(IpRelayClient.shouldFallbackToDirect(404, """{"error":"not_found"}"""))
        assertFalse(IpRelayClient.shouldFallbackToDirect(200, """{"streams":[]}"""))
    }
}
