package dev.couchplay.shared.data.cloud

import dev.couchplay.shared.model.StreamSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AddonLookupTest {
    private val success = """{"streams":[{"url":"https://cdn.torbox.app/file"}]}"""

    @Test
    fun retriesOnlyRecognizedLookupsWithoutSessionHeadersAndCachesTheResult() = runBlocking {
        for ((provider, url, failure) in listOf(
            Triple("torrentio", "https://torrentio.strem.fun/settings/stream/movie/tt123.json",
                502 to """{"error":"upstream_blocked","upstreamStatus":429}"""),
            Triple("comet", "https://comet.elfhosted.com/config/stream/series/tt123%3A1%3A2.json",
                200 to """{"streams":[{"title":"Public rate limit exceeded","url":"https://elfhosted.com"}]}"""),
        )) {
            val notices = mutableListOf<String>()
            val calls = mutableListOf<String>()
            val config = IpRelayConfig(true, "https://worker.test", "test-session",
                allowDirectAddonLookup = true, onDirectAddonLookup = { notices += it })
            repeat(2) {
                val result = IpRelayClient.requestInternal(url, config) { target, headers ->
                    calls += target
                    if (target == url) {
                        assertEquals(setOf("Accept", "User-Agent"), headers.keys)
                        200 to success
                    } else {
                        assertEquals("test-session", headers["X-Andromeda-Session"])
                        failure
                    }
                }
                assertEquals(success, result?.body)
            }
            assertEquals(listOf(provider), notices)
            assertEquals(listOf(IpRelayClient.rewriteAddonUrl(url, config.workerBaseUrl), url), calls)
        }
    }

    @Test
    fun neverRetriesTorBoxOrMediaOrCancelledRequestsDirectly() = runBlocking {
        val config = IpRelayConfig(true, "https://worker.test", "no-fallback", allowDirectAddonLookup = true,
            onDirectAddonLookup = { throw AssertionError("Unexpected direct request") })
        for (url in listOf("https://api.torbox.app/v1/api/torrents/requestdl",
            "https://comet.elfhosted.com/config/playback/video", "https://torrentio.strem.fun/resolve/video")) {
            IpRelayClient.requestInternal(url, config) { target, _ ->
                assertTrue(target.startsWith("https://worker.test/"))
                503 to ""
            }
        }
        assertFailsWith<CancellationException> {
            IpRelayClient.requestInternal("https://torrentio.strem.fun/config/stream/movie/tt321.json", config) { _, _ ->
                throw CancellationException()
            }
        }
        Unit
    }

    @Test
    fun cooldownExpiresAndResultsAreIsolatedBySession() = runBlocking {
        var now = 0L
        val lookup = AddonLookup { now }
        assertEquals(429, lookup.get("a", "worker", "first") { RelayHttpResult(429, "") }?.statusCode)
        assertEquals(429, lookup.get("b", "worker", "first") { error("still cooling down") }?.statusCode)
        now += 61_000
        assertEquals(200, lookup.get("a", "worker", "first") { RelayHttpResult(200, success) }?.statusCode)
        assertEquals(403, lookup.get("a", "worker", "second") { RelayHttpResult(403, "") }?.statusCode)
    }

    @Test
    fun signsAllServerBatches() = runBlocking {
        val servers = (1..65).map { StreamSource("id$it", "torbox", "TorBox", "Test", url = "https://cdn.torbox.app/$it") }
        val batches = mutableListOf<Int>()
        val routes = protectedPlayback(servers.first(), servers, IpRelayConfig(true, "https://worker.test", "session"),
            signBatch = { urls ->
                batches += urls.size
                urls.map { "https://worker.test/proxy/torbox/stream?url=$it&token=test" }
            }, signOne = { error("unexpected retry") })
        assertNotNull(routes)
        assertEquals(listOf(30, 30, 5), batches)
        assertEquals(65, routes.servers.size)
    }
}
