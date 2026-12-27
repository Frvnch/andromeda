package dev.couchplay.shared.data.cloud

import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.model.StreamSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.assertFailsWith
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IpRelayClientTest {

    @Test
    fun browseProbeNeverRetriesDirectlyAndRemembersPartialFailure() = runBlocking {
        val probe = RelayPrefetch()
        var notices = 0
        val config = IpRelayConfig(true, "https://worker.test", "session", probe) { notices++ }
        val calls = mutableListOf<String>()
        val api = "https://api.torbox.app/v1/api/torrents/mylist"
        suspend fun lookup(url: String, status: Int?) =
            IpRelayClient.requestInternal(url, config) { target, _ ->
                calls.add(target)
                (status ?: error("offline")) to "{}"
            }

        assertEquals(200, lookup(api, 200)?.statusCode)
        assertFalse(probe.isIncomplete)
        assertEquals(429, lookup(api, 429)?.statusCode)
        assertTrue(probe.isIncomplete)
        assertNull(lookup(api, null))
        assertEquals(502, lookup("https://torrentio.strem.fun/stream/movie/tt123.json", 502)?.statusCode)
        assertEquals(200, lookup(api, 200)?.statusCode)
        assertTrue(probe.isIncomplete)
        assertEquals(5, calls.size)
        assertTrue(calls.all { it.startsWith("https://worker.test/") })
        assertEquals(0, notices)
    }

    @Test
    fun cancelledAndTimedOutLookupsNeverStartDirectRequestsOrWarn() = runBlocking {
        var notices = 0
        var attempts = 0
        val config = IpRelayConfig(true, "https://worker.test", "session") { notices++ }
        val url = "https://api.torbox.app/v1/api/torrents/checkcached"
        assertFailsWith<CancellationException> {
            IpRelayClient.requestInternal(url, config) { _, _ ->
                attempts++
                throw CancellationException("left detail page")
            }
        }
        withTimeoutOrNull(100L) {
            IpRelayClient.requestInternal(url, config) { _, _ ->
                attempts++
                try {
                    awaitCancellation()
                } catch (_: CancellationException) {
                    error("wrapped transport failure")
                }
            }
        }
        assertEquals(2, attempts)
        assertEquals(0, notices)
    }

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
        val res = IpRelayClient.requestInternal(
            directUrl = "https://api.torbox.app/v1/api/user/me",
            relayConfig = IpRelayConfig(
                enabled = true,
                workerBaseUrl = "https://worker.test",
                sessionToken = "sess_abc",
                onBlocked = { fallbackCalls++ },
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
        assertEquals(0, fallbackCalls)
        assertEquals(listOf("https://worker.test/proxy/torbox/api/v1/api/user/me"), seenUrls)
    }

    @Test
    fun strictRequestsNeverRetryDirectly() = runBlocking {
        val urls = listOf("https://api.torbox.app/v1/api/user/me", "https://torrentio.strem.fun/stream/movie/test",
            "https://comet.elfhosted.com/stream/movie/test")
        for (url in urls) {
            for (status in listOf(302, 429, 502, 503, null)) {
                val attempts = mutableListOf<String>()
                val config = IpRelayConfig(true, "https://worker.test", "session")
                IpRelayClient.requestInternal(url, config) { target, _ ->
                    attempts += target
                    (status ?: error("offline")) to ""
                }
                assertEquals(listOf(IpRelayClient.rewriteForRelay(url, config.workerBaseUrl)!!), attempts)
            }
            assertNull(IpRelayClient.requestInternal(url, IpRelayConfig(enabled = true)) { _, _ ->
                throw AssertionError("missing session must not send anything")
            })
        }
    }

    @Test
    fun playbackRejectsUnsignedAlternativesAndRetriesSelectedOnce() = runBlocking {
        val config = IpRelayConfig(true, "https://worker.test", "session")
        val source = StreamSource("a", "torbox", "TorBox", "Test", url = "https://cdn.torbox.app/a")
        val second = source.copy(id = "b", url = "https://cdn.torbox.app/b")
        val signed = "https://worker.test/proxy/torbox/stream?url=test&token=signed"
        val spoof = signed.replace("worker.test", "other.test")
        val result = protectedPlayback(source, listOf(second), config, { listOf(null, spoof) }, { signed })
        assertNotNull(result)
        assertEquals(signed, result.selected.url)
        assertEquals(listOf(result.selected), result.servers)
        assertNull(protectedPlayback(source, listOf(second), config, { emptyList() }, { spoof }))
        assertNull(protectedPlayback(source, listOf(second), config.copy(sessionToken = ""),
            { error("no session") }, { error("no session") }))
        assertEquals(source, protectedPlayback(source, emptyList(), config.copy(enabled = false),
            { error("disabled") }, { error("disabled") })?.selected)
    }

    @Test
    fun sendsDirectlyWhenDisabled() = runBlocking {
        val seenUrls = mutableListOf<String>()
        var fallbackCalls = 0
        val res = IpRelayClient.requestInternal(
            directUrl = "https://api.torbox.app/v1/api/user/me",
            relayConfig = IpRelayConfig(
                enabled = false,
                workerBaseUrl = "https://worker.test",
                sessionToken = "sess_abc",
                onBlocked = { fallbackCalls++ },
            ),
            upstreamBearerToken = "tb_key",
        ) { url, headers ->
            seenUrls.add(url)
            assertEquals("Bearer tb_key", headers["Authorization"])
            assertNull(headers["X-Andromeda-Session"])
            200 to """{"success":true}"""
        }
        assertNotNull(res)
        assertEquals(0, fallbackCalls)
        assertEquals(listOf("https://api.torbox.app/v1/api/user/me"), seenUrls)
    }

}
