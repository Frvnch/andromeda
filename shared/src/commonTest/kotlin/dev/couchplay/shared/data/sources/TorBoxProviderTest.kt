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

    @Test
    fun tagsOnlyTorBoxStreamsAndDetectsDownloadingEntries() {
        val tbCloud = StreamSource(
            id = "tb1",
            providerId = "src_tb",
            providerName = "TorBox Cloud",
            title = "⚡ Cloud · Movie.mkv",
            url = "https://cdn.torbox.app/dl/abc",
            isDirectPlayable = true,
            torboxContainerId = 42L,
        )
        val tbAddon = StreamSource(
            id = "tb2",
            providerId = "ext_addon",
            providerName = "Torrentio",
            title = "[TB+] 4K HDR",
            url = "https://torrentio.strem.fun/resolve/torbox/key/0123456789abcdef0123456789abcdef01234567/0",
            isDirectPlayable = true,
        )
        val tbDownloading = StreamSource(
            id = "tb3",
            providerId = "ext_addon",
            providerName = "TorBox · Comet",
            title = "⏳ [TB download] 1080p",
            description = "Uncached — downloading torrent",
            url = "https://comet.elfhosted.com/playback/xyz",
            isDirectPlayable = true,
        )
        val jellyfin = StreamSource(
            id = "jf1",
            providerId = "src_jf",
            providerName = "Jellyfin",
            title = "Home Server 1080p",
            url = "https://nas.local/video/123",
            isDirectPlayable = true,
        )
        val liveSports = StreamSource(
            id = "live1",
            providerId = "src_sports",
            providerName = "Live Sports",
            title = "TorBox-named Sports Channel",
            url = "https://live.example.com/playlist.m3u8",
            isLive = true,
            isDirectPlayable = true,
        )

        assertTrue(TorBoxProvider.isTorBoxStream(tbCloud))
        assertTrue(TorBoxProvider.isTorBoxStream(tbAddon))
        assertTrue(TorBoxProvider.isTorBoxStream(tbDownloading))
        assertFalse(TorBoxProvider.isTorBoxStream(jellyfin))
        assertFalse(TorBoxProvider.isTorBoxStream(liveSports))

        assertFalse(TorBoxProvider.isUncachedOrDownloadingTorBoxStream(tbCloud))
        assertFalse(TorBoxProvider.isUncachedOrDownloadingTorBoxStream(tbAddon))
        assertTrue(TorBoxProvider.isUncachedOrDownloadingTorBoxStream(tbDownloading))
        assertFalse(TorBoxProvider.isUncachedOrDownloadingTorBoxStream(jellyfin))
        assertFalse(TorBoxProvider.isInstantCachedStream(tbDownloading))

        assertEquals(
            "0123456789abcdef0123456789abcdef01234567",
            TorBoxProvider.extractTorrentHash(tbAddon),
        )
        assertEquals(
            "abcdef0123456789abcdef0123456789abcdef01",
            TorBoxProvider.extractTorrentHash(
                StreamSource(
                    id = "m",
                    providerId = "tb",
                    providerName = "TorBox",
                    title = "Magnet",
                    url = "magnet:?xt=urn:btih:ABCDEF0123456789ABCDEF0123456789ABCDEF01",
                ),
            ),
        )
        assertEquals(null, TorBoxProvider.extractTorrentHash(jellyfin))
    }

    @Test
    fun parsesCheckCachedResponsesForObjectArrayEmptyAndFailure() {
        val objJson = """
            {
              "success": true,
              "data": {
                "0123456789abcdef0123456789abcdef01234567": {"name": "Movie", "size": 1000},
                "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa": false,
                "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb": null
              }
            }
        """.trimIndent()
        assertEquals(
            setOf("0123456789abcdef0123456789abcdef01234567"),
            TorBoxProvider.parseCheckCachedJson(objJson),
        )

        val arrJson = """
            {
              "success": true,
              "data": [{"hash": "CCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCC"}]
            }
        """.trimIndent()
        assertEquals(
            setOf("cccccccccccccccccccccccccccccccccccccccc"),
            TorBoxProvider.parseCheckCachedJson(arrJson),
        )

        val emptyJson = """{"success": true, "data": null}"""
        assertEquals(emptySet(), TorBoxProvider.parseCheckCachedJson(emptyJson))

        val failedJson = """{"success": false, "error": "BAD_TOKEN"}"""
        assertEquals(null, TorBoxProvider.parseCheckCachedJson(failedJson))
    }

    @Test
    fun validatesTorBoxDurationsStrictlyWithoutAffectingNonTorBoxOrLive() {
        // 30s placeholder clip rejected for movie, TV episode, and missing-runtime VOD
        assertFalse(
            TorBoxDurationValidator.validate(true, false, 30.0, 7200).valid,
        )
        assertFalse(
            TorBoxDurationValidator.validate(true, false, 30.0, 2700).valid,
        )
        assertFalse(
            TorBoxDurationValidator.validate(true, false, 30.0, null).valid,
        )
        // Too short (<0.55x) and too long (>2.2x) rejected
        assertFalse(
            TorBoxDurationValidator.validate(true, false, 3000.0, 7200).valid,
        )
        assertFalse(
            TorBoxDurationValidator.validate(true, false, 16500.0, 7200).valid,
        )
        // Generous tolerances allowed (director's cut 1.33x, double episode 2.0x, 5-min short)
        assertTrue(
            TorBoxDurationValidator.validate(true, false, 9600.0, 7200).valid,
        )
        assertTrue(
            TorBoxDurationValidator.validate(true, false, 5400.0, 2700).valid,
        )
        assertTrue(
            TorBoxDurationValidator.validate(true, false, 300.0, 300).valid,
        )
        // Non-TorBox, Live Sports, and invalid/unset durations ALWAYS pass
        assertTrue(
            TorBoxDurationValidator.validate(false, false, 30.0, 7200).valid,
        )
        assertTrue(
            TorBoxDurationValidator.validate(true, true, 30.0, 7200).valid,
        )
        assertTrue(
            TorBoxDurationValidator.validate(true, false, 0.0, 7200).valid,
        )
        assertTrue(
            TorBoxDurationValidator.validate(true, false, Double.NaN, 7200).valid,
        )
        assertTrue(
            TorBoxDurationValidator.validate(true, false, Double.POSITIVE_INFINITY, 7200).valid,
        )
    }

    @Test
    fun matchesPersonalCloudEntryRejectsShortAndUnrelatedTitles() {
        // Short/badly parsed cloud filenames must NEVER match unrelated movies (e.g. Watch Party bug)
        assertFalse(
            TorBoxProvider.matchesPersonalCloudEntry(
                targetTitle = "Spider-Man: Brand New Day",
                targetYear = 2026,
                mediaType = dev.couchplay.shared.model.MediaType.MOVIE,
                entryCleanTitle = "a",
                entryYear = null,
                entrySeason = 0,
                entryEpisode = 0,
                season = 0,
                episode = 0,
            ),
        )
        assertFalse(
            TorBoxProvider.matchesPersonalCloudEntry(
                targetTitle = "Scream 7",
                targetYear = 2026,
                mediaType = dev.couchplay.shared.model.MediaType.MOVIE,
                entryCleanTitle = "S",
                entryYear = null,
                entrySeason = 0,
                entryEpisode = 0,
                season = 0,
                episode = 0,
            ),
        )
        assertFalse(
            TorBoxProvider.matchesPersonalCloudEntry(
                targetTitle = "Spider-Man: Brand New Day",
                targetYear = 2026,
                mediaType = dev.couchplay.shared.model.MediaType.MOVIE,
                entryCleanTitle = "Day",
                entryYear = 2003,
                entrySeason = 0,
                entryEpisode = 0,
                season = 0,
                episode = 0,
            ),
        )
        assertFalse(
            TorBoxProvider.matchesPersonalCloudEntry(
                targetTitle = "Dune: Part Two",
                targetYear = 2024,
                mediaType = dev.couchplay.shared.model.MediaType.MOVIE,
                entryCleanTitle = "Dune",
                entryYear = 2021,
                entrySeason = 0,
                entryEpisode = 0,
                season = 0,
                episode = 0,
            ),
        )
        assertTrue(
            TorBoxProvider.matchesPersonalCloudEntry(
                targetTitle = "Pirates of the Caribbean: The Curse of the Black Pearl",
                targetYear = 2003,
                mediaType = dev.couchplay.shared.model.MediaType.MOVIE,
                entryCleanTitle = "Pirates of the Caribbean The Curse of the Black Pearl",
                entryYear = 2003,
                entrySeason = 0,
                entryEpisode = 0,
                season = 0,
                episode = 0,
            ),
        )
    }
}
