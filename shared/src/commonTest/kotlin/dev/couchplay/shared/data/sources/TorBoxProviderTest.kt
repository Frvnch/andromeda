package dev.couchplay.shared.data.sources

import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.StreamSource
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class TorBoxProviderTest {

    private val provider = TorBoxProvider(
        id = "src_tb_test",
        name = "TorBox Cloud",
        apiKey = "test_key",
    )

    @Test
    fun parsesMyListVideoFilesSkippingSamplesAndTinyFiles() {
        val json = """
            {
              "success": true,
              "error": null,
              "detail": "torrent list retrieved successfully.",
              "data": [
                {
                  "id": 12345,
                  "name": "Dune.Part.Two.2024.2160p.DV.HEVC",
                  "download_state": "cached",
                  "download_finished": true,
                  "files": [
                    {
                      "id": 1,
                      "name": "Dune/Dune.Part.Two.2024.2160p.DV.HEVC.mkv",
                      "short_name": "Dune.Part.Two.2024.2160p.DV.HEVC.mkv",
                      "size": 12884901888
                    },
                    {
                      "id": 2,
                      "name": "Dune/sample.mkv",
                      "short_name": "sample.mkv",
                      "size": 52428800
                    },
                    {
                      "id": 3,
                      "name": "Dune/readme.txt",
                      "short_name": "readme.txt",
                      "size": 1024
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val entries = provider.parseMyListJson(json, TorBoxProvider.CloudKind.TORRENT)
        assertEquals(1, entries.size)
        assertEquals(12345L, entries[0].containerId)
        assertEquals(1L, entries[0].fileId)
        assertEquals("Dune Part Two", entries[0].parsed.cleanTitle)
        assertEquals(2024, entries[0].parsed.year)
        assertEquals("4K", entries[0].parsed.qualityTag)
        assertEquals("DV/HDR · HEVC", entries[0].parsed.codecTag)
        assertEquals("12.0 GB", TorBoxProvider.formatSizeBytes(entries[0].sizeBytes))
    }

    @Test
    fun parsesRequestDlUrl() {
        val dlJson = """
            {
              "success": true,
              "error": null,
              "detail": "Download link generated successfully.",
              "data": "https://cdn12.torbox.app/download/abc123/movie.mkv"
            }
        """.trimIndent()
        val url = provider.parseRequestDlJson(dlJson)
        assertEquals("https://cdn12.torbox.app/download/abc123/movie.mkv", url)
    }

    @Test
    fun parsesSeriesAndMovieFilenamesCleanly() {
        val ep = TorBoxProvider.parseMediaFilename("Severance.S02E05.1080p.WEB-DL.x265.mkv")
        assertEquals("Severance", ep.cleanTitle)
        assertEquals(2, ep.season)
        assertEquals(5, ep.episode)
        assertEquals("1080p", ep.qualityTag)
        assertEquals("HEVC", ep.codecTag)

        assertTrue(TorBoxProvider.isPlayableVideoFilename("Severance.S02E05.mkv"))
        assertFalse(TorBoxProvider.isPlayableVideoFilename("Severance.S02E05.sample.mkv"))
        assertFalse(TorBoxProvider.isPlayableVideoFilename("poster.jpg"))
        assertNotNull(TorBoxProvider.parseMediaFilename("Inception.2010.1080p.BluRay.mp4").year)
    }

    @OptIn(ExperimentalEncodingApi::class)
    @Test
    fun buildsValidTorBoxStreamUrlsFiltersErrorsAndRanksCachedStreamsFirst() {
        val torrentioCached = TorBoxProvider.buildTorrentioTorBoxUrl("my-secret-key", cachedOnly = true)
        assertEquals(
            "https://torrentio.strem.fun/sort=qualitysize|debridoptions=nodownloadlinks|torbox=my-secret-key",
            torrentioCached,
        )
        val torrentioAll = TorBoxProvider.buildTorrentioTorBoxUrl("my-secret-key", cachedOnly = false)
        assertEquals(
            "https://torrentio.strem.fun/sort=qualitysize|torbox=my-secret-key",
            torrentioAll,
        )

        val cometUrl = TorBoxProvider.buildCometTorBoxUrl("my-secret-key", cachedOnly = true)
        assertTrue(cometUrl.startsWith("https://comet.elfhosted.com/"))
        val b64 = cometUrl.removePrefix("https://comet.elfhosted.com/")
        val decodedJson = Base64.decode(b64).decodeToString()
        val obj = Json.parseToJsonElement(decodedJson).jsonObject
        assertTrue(obj["cachedOnly"]!!.jsonPrimitive.boolean)
        assertFalse(obj["enableTorrent"]!!.jsonPrimitive.boolean)
        val svc = obj["debridServices"]!!.jsonArray[0].jsonObject
        assertEquals("torbox", svc["service"]!!.jsonPrimitive.content)
        assertEquals("my-secret-key", svc["apiKey"]!!.jsonPrimitive.content)

        val errTorrentio = StreamSource(
            id = "err1",
            providerId = "tb",
            providerName = "TorBox · Torrentio",
            title = "Torrentio\nTB error",
            description = "Expired/invalid TorBox subscription!",
            url = "https://torrentio.strem.fun/videos/failed_access_v3.mp4",
            isDirectPlayable = true,
        )
        val errComet = StreamSource(
            id = "err2",
            providerId = "tb",
            providerName = "TorBox · Comet",
            title = "[❌] torbox",
            description = "torbox: Invalid API key.",
            url = "https://comet.elfhosted.com/playback/err",
            isDirectPlayable = true,
        )
        assertTrue(TorBoxProvider.isErrorPlaceholderStream(errTorrentio))
        assertTrue(TorBoxProvider.isErrorPlaceholderStream(errComet))

        val uncached4k = StreamSource(
            id = "s1",
            providerId = "tb",
            providerName = "TorBox · Torrentio",
            title = "[TB download] Torrentio 4K",
            url = "https://cdn.example.com/uncached4k.mkv",
            qualityTag = "4K",
            isDirectPlayable = true,
        )
        val cached1080 = StreamSource(
            id = "s2",
            providerId = "tb",
            providerName = "TorBox · Torrentio",
            title = "[TB+] Torrentio 1080p",
            url = "https://cdn.example.com/cached1080.mkv",
            qualityTag = "1080p",
            isDirectPlayable = true,
        )
        val cached4k = StreamSource(
            id = "s3",
            providerId = "tb",
            providerName = "TorBox · Comet",
            title = "⚡ Comet 4K HDR",
            url = "https://cdn.example.com/cached4k.mkv",
            qualityTag = "4K",
            isDirectPlayable = true,
        )
        val ranked = TorBoxProvider.rankStreams(listOf(uncached4k, cached1080, cached4k))
        assertEquals(listOf("s3", "s2", "s1"), ranked.map { it.id })
    }

    @Test
    fun doesNotEmitCloudLibraryHomeCarousel() = runTest {
        assertTrue(provider.getCatalogRows().isEmpty())
        assertTrue(provider.getCatalogPage("default", MediaType.MOVIE, null, 0).isEmpty())
    }
}
