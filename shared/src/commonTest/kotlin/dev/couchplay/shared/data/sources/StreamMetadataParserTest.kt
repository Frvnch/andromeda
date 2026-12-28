package dev.couchplay.shared.data.sources

import dev.couchplay.shared.model.ContentCategory
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.StreamSource
import dev.couchplay.shared.model.UserPreferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StreamMetadataParserTest {

    @Test
    fun parsesTorBoxMetadataStripsNoiseAndDetectsForcedSubtitles() {
        val raw = StreamSource(
            id = "s1",
            providerId = "tb",
            providerName = "TorBox · Torrentio",
            title = "[TB+] Torrentio 4K",
            description = "Dune.Part.Two.2024.2160p.WEB-DL.x265.HEVC.REMUX.DV.HDR10+.Atmos.7.1.MULTI.EN.FR.Forced.Subtitles-SPARKS.mkv\n👤 142 💾 18.4 GB",
            url = "https://store-01.torbox.app/dl/1",
        )
        val parsed = StreamMetadataParser.enrichStream(raw, 0)
        assertTrue(parsed.isCached)
        assertEquals("4K", parsed.qualityTag)
        assertEquals("18.4 GB", parsed.sizeTag)
        assertEquals("Multi", parsed.audioLanguage)
        assertEquals("Atmos", parsed.audioChannels)
        assertEquals("DV · HDR10+", parsed.hdrTag)
        assertEquals("Forced EN/FR", parsed.forcedSubtitlesLabel)
        assertTrue(parsed.hasSubtitles)
        // Seeders hidden for cached streams
        assertNull(parsed.seeders)
        // Raw torrent filename, release group & noisy codec stripped
        assertEquals("", parsed.codecTag)
        assertFalse(parsed.description.contains("SPARKS"))
        assertFalse(parsed.description.contains("x265"))
        assertFalse(parsed.description.contains("REMUX"))
    }

    @Test
    fun showsSeedersOnlyForUncachedStreamsAndDeduplicatesQualityVariants() {
        val cached4k = StreamMetadataParser.enrichStream(
            StreamSource(
                id = "c4k",
                providerId = "tb",
                providerName = "TorBox · Torrentio",
                title = "⚡ TB+ 4K",
                description = "Movie.2024.2160p.EN.5.1.12.0 GB",
                url = "https://cdn.torbox.app/4k",
            ),
            0,
        )
        val cached1080 = StreamMetadataParser.enrichStream(
            StreamSource(
                id = "c1080",
                providerId = "tb",
                providerName = "TorBox · Torrentio",
                title = "⚡ TB+ 1080p",
                description = "Movie.2024.1080p.EN.5.1.4.2 GB",
                url = "https://cdn.torbox.app/1080",
            ),
            1,
        )
        val uncached720 = StreamMetadataParser.enrichStream(
            StreamSource(
                id = "u720",
                providerId = "tb",
                providerName = "Torrentio",
                title = "720p",
                description = "Movie.2024.720p.YTS 👤 88 💾 1.4 GB",
                url = "https://cdn.torbox.app/720",
            ),
            2,
        )

        assertEquals(88, uncached720.seeders)

        val groups = StreamMetadataParser.groupStreamsByServer(listOf(cached4k, cached1080, uncached720))
        // 4K and 1080p cached variants collapse into 1 server group; uncached stays separate
        assertEquals(2, groups.size)
        assertEquals(listOf("4K", "1080p"), groups[0].availableQualities)
        assertEquals("c1080", groups[0].bestVariantFor("1080p").id)
        assertEquals("c4k", groups[0].bestVariantFor("4K").id)
        assertEquals("c1080", groups[0].bestVariantFor("720p").id) // falls back cleanly
    }

    @Test
    fun enforcesStrictAnimationAndCategoryFiltering() {
        val pixarMovie = MediaItem(
            id = "m1",
            sourceId = "tmdb",
            type = MediaType.MOVIE,
            title = "Inside Out 2",
            genres = listOf("Animation", "Family"),
        )
        val liveActionMovie = MediaItem(
            id = "m2",
            sourceId = "tmdb",
            type = MediaType.MOVIE,
            title = "Dune: Part Two",
            genres = listOf("Science Fiction", "Adventure"),
        )
        val docItem = MediaItem(
            id = "d1",
            sourceId = "tmdb",
            type = MediaType.MOVIE,
            title = "Planet Earth",
            genres = listOf("Documentary"),
            isDocumentary = true,
        )
        val prefsNoAnimNoDoc = UserPreferences(
            enabledCategories = setOf(ContentCategory.MOVIES, ContentCategory.TV_SERIES),
        )
        val filtered = TmdbCatalogProvider.filterByPreferences(
            listOf(pixarMovie, liveActionMovie, docItem),
            prefsNoAnimNoDoc,
        )
        assertEquals(listOf("m2"), filtered.map { it.id })
    }

    @Test
    fun detectsCamRipTagsWithoutFalsePositives() {
        assertTrue(StreamMetadataParser.isCamRipText("[TB+] Torrentio\nCAM\nMovie.2026.1080p.x264"))
        assertTrue(StreamMetadataParser.isCamRipText("Movie.2026.1080p.HDCAM.x264-GROUP.mkv"))
        assertTrue(StreamMetadataParser.isCamRipText("Movie.2026.720p.HDTS.AAC-GROUP.mp4"))
        assertTrue(StreamMetadataParser.isCamRipText("Movie.2026.TELESYNC.x264.mkv"))
        assertTrue(StreamMetadataParser.isCamRipText("Movie.2026.DVDSCR.XviD.avi"))
        assertTrue(StreamMetadataParser.isCamRipText("Movie.2026.1080p.CAM.x264.mkv"))

        // Clean releases must never be falsely flagged
        assertFalse(StreamMetadataParser.isCamRipText("Cam.2018.1080p.NF.WEB-DL.DDP5.1.x264.mkv"))
        assertFalse(StreamMetadataParser.isCamRipText("Movie.2026.1080p.BluRay.DTS-HD.MA.5.1.mkv"))
        assertFalse(StreamMetadataParser.isCamRipText("Movie.2026.1080p.WEB-DL.ts"))
        assertFalse(StreamMetadataParser.isCamRipText("Summer.Camp.2024.1080p.WEBRip.x265.mkv"))
    }

    @Test
    fun showsCamRipStreamsOnlyWhenNoCleanStreamExists() {
        val cam = StreamMetadataParser.enrichStream(
            StreamSource(
                id = "cam1",
                providerId = "tb_torrentio",
                providerName = "TorBox · Torrentio",
                title = "[TB+] Torrentio\n1080p",
                description = "Movie.2026.1080p.HDCAM.x264\n💾 1.9 GB",
                url = "https://cdn.torbox.app/cam1",
            ),
            0,
        )
        val clean = StreamMetadataParser.enrichStream(
            StreamSource(
                id = "clean1",
                providerId = "tb_torrentio",
                providerName = "TorBox · Torrentio",
                title = "[TB+] Torrentio\n1080p",
                description = "Movie.2026.1080p.WEB-DL.DDP5.1.x264\n💾 4.2 GB",
                url = "https://cdn.torbox.app/clean1",
            ),
            1,
        )

        assertTrue(cam.isCamRip)
        assertTrue(cam.description.contains("CAM"))
        assertFalse(clean.isCamRip)

        // Mixed list: CAM is filtered out
        val mixedFiltered = StreamMetadataParser.filterCamRipStreams(listOf(cam, clean))
        assertEquals(listOf("clean1"), mixedFiltered.map { it.id })
        assertFalse(StreamMetadataParser.isCamOnlyStreamList(mixedFiltered))

        // CAM-only list: CAM is preserved and flagged as cam-only
        val camOnlyFiltered = StreamMetadataParser.filterCamRipStreams(listOf(cam))
        assertEquals(listOf("cam1"), camOnlyFiltered.map { it.id })
        assertTrue(StreamMetadataParser.isCamOnlyStreamList(camOnlyFiltered))
    }

    @Test
    fun parsesCamRipFromBehaviorHintsFilename() {
        val provider = StremioAddonProvider("tb_t", "TorBox · Torrentio", "https://torrentio.strem.fun")
        val json = """
            {
              "streams": [
                {
                  "name": "[TB+] Torrentio\n1080p",
                  "title": "New Movie 2026\n💾 1.6 GB",
                  "url": "https://cdn.torbox.app/file1",
                  "behaviorHints": {
                    "filename": "New.Movie.2026.1080p.HDTS.x264-GROUP.mkv"
                  }
                }
              ]
            }
        """.trimIndent()
        val parsed = provider.parseStreamsJson(json)
        assertEquals(1, parsed.size)
        assertTrue(parsed.first().isCamRip)
    }

    @Test
    fun assignsUniqueSpaceServerNamesAcrossStreamsAndGroups() {
        // Pool has at least 60 completely unique names
        assertTrue(StreamMetadataParser.SPACE_SERVER_NAMES.size >= 60)
        assertEquals(
            StreamMetadataParser.SPACE_SERVER_NAMES.size,
            StreamMetadataParser.SPACE_SERVER_NAMES.map { it.lowercase() }.distinct().size,
        )
        assertEquals("Titan", StreamMetadataParser.spaceServerName(0))
        assertEquals("Titan II", StreamMetadataParser.spaceServerName(StreamMetadataParser.SPACE_SERVER_NAMES.size))

        val s1 = StreamMetadataParser.enrichStream(
            StreamSource(
                id = "s1",
                providerId = "tb",
                providerName = "TorBox · Torrentio",
                title = "⚡ TB+ 4K",
                description = "Movie.2026.2160p.EN.5.1.12.0 GB",
                url = "https://cdn.torbox.app/1",
            ),
            0,
        )
        val s2 = StreamMetadataParser.enrichStream(
            StreamSource(
                id = "s2",
                providerId = "tb",
                providerName = "TorBox · Comet",
                title = "⚡ TB+ 1080p",
                description = "Movie.2026.1080p.FR.5.1.4.2 GB",
                url = "https://cdn.torbox.app/2",
            ),
            1,
        )
        val named = StreamMetadataParser.assignSpaceServerNames(listOf(s1, s2))
        assertEquals("Titan", named[0].displayServerName)
        assertEquals("Hubble", named[1].displayServerName)

        // Idempotent when re-applied after re-ranking
        val renamed = StreamMetadataParser.assignSpaceServerNames(listOf(named[1], named[0]))
        assertEquals("Titan", renamed[0].displayServerName)
        assertEquals("Hubble", renamed[1].displayServerName)

        // Server groups also receive unique space names without "TorBox Cache"
        val groups = StreamMetadataParser.groupStreamsByServer(named)
        assertEquals(2, groups.size)
        assertEquals("Titan", groups[0].displayName)
        assertEquals("Hubble", groups[1].displayName)
    }

    @Test
    fun rejectsTrailersAndTiny4kClipsSoCamOnlyMoviesRevealCamBadge() {
        val dune3 = MediaItem(
            id = "tt11604190",
            sourceId = "tmdb",
            type = MediaType.MOVIE,
            title = "Dune: Part Three",
            runtimeMinutes = 230,
        )
        val tiny4kClip = StreamMetadataParser.enrichStream(
            StreamSource(
                id = "tiny4k",
                providerId = "tb",
                providerName = "TorBox · Cloud",
                title = "⚡ Cloud · Dune.Part.Three.2026.2160p.EN.mkv",
                description = "Cloud Cached · Torrent · 4K · 972.4 MB",
                url = "https://cdn.torbox.app/tiny4k",
                qualityTag = "4K",
                sizeTag = "972.4 MB",
                isCached = true,
            ),
            0,
            mediaTitle = dune3.title,
        )
        val trailer4k = StreamMetadataParser.enrichStream(
            StreamSource(
                id = "trailer4k",
                providerId = "tb",
                providerName = "TorBox · Torrentio",
                title = "[TB+] Torrentio\n4K",
                description = "Dune.Part.Three.2026.Official.Trailer.2160p.x265\n💾 3.1 GB",
                url = "https://cdn.torbox.app/trailer4k",
            ),
            1,
            mediaTitle = dune3.title,
        )
        val realCam = StreamMetadataParser.enrichStream(
            StreamSource(
                id = "realcam",
                providerId = "tb",
                providerName = "TorBox · Torrentio",
                title = "[TB+] Torrentio\n1080p",
                description = "Dune.Part.Three.2026.1080p.HDCAM.x264\n💾 1.8 GB",
                url = "https://cdn.torbox.app/realcam",
            ),
            2,
            mediaTitle = dune3.title,
        )

        val plausible = StreamMetadataParser.filterPlausibleStreams(listOf(tiny4kClip, trailer4k, realCam), dune3)
        val finalStreams = StreamMetadataParser.filterCamRipStreams(plausible)
        assertEquals(listOf("realcam"), finalStreams.map { it.id })
        assertTrue(StreamMetadataParser.isCamOnlyStreamList(finalStreams))

        // Real full-length movie titled "Trailer Park Boys" must NOT be flagged as a trailer
        assertFalse(
            StreamMetadataParser.isTrailerOrClipText(
                "Trailer.Park.Boys.2006.1080p.WEB-DL.x264.mkv",
                mediaTitle = "Trailer Park Boys: The Movie",
            ),
        )
        // TV episode of 250 MB must NOT be rejected by the feature-film floor
        val tvShow = MediaItem(id = "tv1", sourceId = "tmdb", type = MediaType.SERIES, title = "Sitcom", runtimeMinutes = 22)
        val epStream = StreamSource(id = "ep1", providerId = "tb", providerName = "TorBox", title = "1080p", url = "https://cdn.torbox.app/ep", qualityTag = "1080p", sizeTag = "250 MB")
        assertEquals(listOf("ep1"), StreamMetadataParser.filterPlausibleStreams(listOf(epStream), tvShow).map { it.id })
    }

    @Test
    fun reconcilesRealDunePartThreeStealthCamsRejectsReadmeSpamAndStripsTorBoxCloud() {
        val dune3 = MediaItem(
            id = "tt31378509",
            sourceId = "tmdb",
            type = MediaType.MOVIE,
            title = "Dune: Part Three",
            releaseDate = dev.couchplay.shared.platform.localDateIsoToday(),
            runtimeMinutes = 165,
        )
        val provider = StremioAddonProvider("tb_t", "TorBox · Torrentio", "https://torrentio.strem.fun")
        val json = """
            {
              "streams": [
                {
                  "name": "[TB+] Torrentio\n1080p",
                  "title": "Dune: Part Three (2026) (1080P)\n👤 806 💾 4.65 GB ⚙️ EXT",
                  "url": "https://cdn.torbox.app/stealth1",
                  "behaviorHints": { "filename": "Dune: Part Three (2026) (1080P).mkv" }
                },
                {
                  "name": "[TB+] Torrentio\n1080p",
                  "title": "DUNE: PART THREE (2026) 1080p HC DCPRip AAC5 1 [PT-BR Dub]\n👤 423 💾 8.26 GB ⚙️ EXT",
                  "url": "https://cdn.torbox.app/dcprip",
                  "behaviorHints": { "filename": "Dune Part Three 1080.mkv" }
                },
                {
                  "name": "[TB+] Torrentio\n1080p",
                  "title": "Dune.Part.Three.2026.1080p.WEB.h264-KOGi\nreadme/readme.mkv\n👤 342 💾 1.35 GB ⚙️ TorrentGalaxy",
                  "url": "https://cdn.torbox.app/spam",
                  "behaviorHints": { "filename": "readme.mkv" }
                },
                {
                  "name": "[TB+] Torrentio\nCAM",
                  "title": "Dune Part Three 2026 1080p CAM x264-DKS\n👤 189 💾 4.19 GB ⚙️ EXT",
                  "url": "https://cdn.torbox.app/cam1",
                  "behaviorHints": { "filename": "Dune.Part.Three.2026.1080p.CAM.x264-DKS.mkv" }
                }
              ]
            }
        """.trimIndent()

        val parsed = provider.parseStreamsJson(json, mediaTitle = dune3.title)
            .mapIndexed { idx, s -> StreamMetadataParser.enrichStream(s, idx, mediaTitle = dune3.title) }
        val plausible = StreamMetadataParser.filterPlausibleStreams(parsed, dune3)
        val reconciled = StreamMetadataParser.reconcileStealthCamStreams(plausible, dune3)
        val finalStreams = StreamMetadataParser.assignSpaceServerNames(StreamMetadataParser.filterCamRipStreams(reconciled))

        // readme.mkv spam rejected; remaining stealth (1080P), HC DCPRip, and explicit CAM all marked CAM
        assertEquals(3, finalStreams.size)
        assertTrue(finalStreams.none { it.url.endsWith("/spam") })
        assertTrue(finalStreams.all { it.isCamRip })
        assertTrue(StreamMetadataParser.isCamOnlyStreamList(finalStreams))

        val groups = StreamMetadataParser.groupStreamsByServer(finalStreams)
        assertTrue(groups.isNotEmpty() && groups.all { it.isCamRip })

        // TorBox Cloud label is stripped to clean space name
        val cloud = StreamMetadataParser.enrichStream(
            StreamSource(
                id = "cloud1",
                providerId = "tb",
                providerName = "TorBox · Cloud",
                title = "⚡ Cloud · Movie.2026.1080p.WEB-DL.mkv",
                description = "Cloud Cached · Torrent · 1080p · 4.2 GB",
                url = "https://cdn.torbox.app/cloud1",
                isCached = true,
            ),
            0,
        )
        val namedCloud = StreamMetadataParser.assignSpaceServerNames(listOf(cloud))
        assertEquals("Titan", namedCloud.first().displayServerName)
    }

    @Test
    fun detectsTheatricalOnlyFromTmdbReleaseDatesAndMarksStreamsAsCam() {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        // Dune: Part Three style — only type 1 (Premiere) & type 3 (Theatrical), no type 4 (Digital) or 5 (Blu-Ray)
        val theatricalOnlyJson = json.parseToJsonElement(
            """
            {
              "results": [
                {
                  "iso_3166_1": "US",
                  "release_dates": [
                    { "type": 1, "release_date": "2026-12-02T00:00:00.000Z" },
                    { "type": 3, "release_date": "2026-12-18T00:00:00.000Z" }
                  ]
                }
              ]
            }
            """.trimIndent(),
        ) as kotlinx.serialization.json.JsonObject
        assertTrue(isTheatricalOnlyReleaseDates(theatricalOnlyJson, "2026-12-15", "2026-12-28"))

        // Once Digital (type 4) or Blu-Ray (type 5) has released on or before today, no longer theatrical-only
        val digitalReleasedJson = json.parseToJsonElement(
            """
            {
              "results": [
                {
                  "iso_3166_1": "US",
                  "release_dates": [
                    { "type": 3, "release_date": "2026-10-10T00:00:00.000Z" },
                    { "type": 4, "release_date": "2026-12-01T00:00:00.000Z" }
                  ]
                }
              ]
            }
            """.trimIndent(),
        ) as kotlinx.serialization.json.JsonObject
        assertFalse(isTheatricalOnlyReleaseDates(digitalReleasedJson, "2026-10-10", "2026-12-28"))

        // Old 2020 catalog movie missing type 4/5 must NOT be falsely flagged (> 150 days ago)
        assertFalse(isTheatricalOnlyReleaseDates(null, "2020-05-01", "2026-12-28"))

        // Future Streaming (type 4) and DVD (type 5) dates parsed cleanly for Upcoming Movies
        val futureStreamingJson = json.parseToJsonElement(
            """
            {
              "results": [
                {
                  "iso_3166_1": "US",
                  "release_dates": [
                    { "type": 3, "release_date": "2026-12-18T00:00:00.000Z" },
                    { "type": 4, "release_date": "2027-02-10T00:00:00.000Z" },
                    { "type": 5, "release_date": "2027-03-04T00:00:00.000Z" }
                  ]
                }
              ]
            }
            """.trimIndent(),
        ) as kotlinx.serialization.json.JsonObject
        val streamingInfo = parseTheatricalHomeReleaseInfo(futureStreamingJson, "2026-12-18", "2026-12-28")
        assertTrue(streamingInfo.isTheatricalOnly)
        assertEquals("2027-02-10", streamingInfo.nextHomeReleaseDate)
        assertEquals(HomeReleaseKind.STREAMING, streamingInfo.nextHomeReleaseKind)

        val futureDvdOnlyJson = json.parseToJsonElement(
            """
            {
              "results": [
                {
                  "iso_3166_1": "US",
                  "release_dates": [
                    { "type": 3, "release_date": "2026-12-18T00:00:00.000Z" },
                    { "type": 5, "release_date": "2027-03-04T00:00:00.000Z" }
                  ]
                }
              ]
            }
            """.trimIndent(),
        ) as kotlinx.serialization.json.JsonObject
        val dvdInfo = parseTheatricalHomeReleaseInfo(futureDvdOnlyJson, "2026-12-18", "2026-12-28")
        assertTrue(dvdInfo.isTheatricalOnly)
        assertEquals("2027-03-04", dvdInfo.nextHomeReleaseDate)
        assertEquals(HomeReleaseKind.DVD, dvdInfo.nextHomeReleaseKind)

        val tbdInfo = parseTheatricalHomeReleaseInfo(theatricalOnlyJson, "2026-12-15", "2026-12-28")
        assertTrue(tbdInfo.isTheatricalOnly)
        assertNull(tbdInfo.nextHomeReleaseDate)
        assertNull(tbdInfo.nextHomeReleaseKind)

        // Theatrical-only fallback marks untagged / dubious streams as CAM unless trusted digital/disc source exists
        val stealth = StreamMetadataParser.enrichStream(
            StreamSource(
                id = "st1",
                providerId = "tb",
                providerName = "TorBox · Torrentio",
                title = "[TB+] Torrentio\n1080p",
                description = "Dune: Part Three (2026) (1080P)\n💾 4.65 GB",
                url = "https://cdn.torbox.app/st1",
            ),
            0,
        )
        assertFalse(stealth.isCamRip)
        val marked = StreamMetadataParser.applyTheatricalOnlyCamFallback(listOf(stealth), isTheatricalOnly = true)
        assertTrue(marked.first().isCamRip)
        assertTrue(marked.first().description.contains("CAM"))
        assertTrue(StreamMetadataParser.isCamOnlyStreamList(marked))
    }
}
