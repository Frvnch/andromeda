package dev.couchplay.shared.data.sources

import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class StremioAddonProviderTest {
    private val provider = StremioAddonProvider(
        id = "src_test_stremio",
        name = "Test Addon",
        rawBaseUrl = "stremio://v3-cinemeta.strem.io/manifest.json",
    )

    @Test
    fun normalizesAddonBaseUrl() {
        assertEquals("https://v3-cinemeta.strem.io", provider.baseUrl)
        assertEquals(
            "https://example.com/addon",
            StremioAddonProvider.normalizeAddonBaseUrl("https://example.com/addon/manifest.json/"),
        )
    }

    @Test
    fun parsesManifestCatalogsAndSearchSupport() {
        val json = """
            {
              "name": "Cinemeta",
              "resources": ["catalog", {"name": "meta", "types": ["movie", "series"]}],
              "types": ["movie", "series"],
              "catalogs": [
                {
                  "type": "movie",
                  "id": "top",
                  "name": "Popular",
                  "extra": [
                    {"name": "search", "isRequired": false},
                    {"name": "genre", "options": ["Action", "Drama"]}
                  ]
                }
              ]
            }
        """.trimIndent()
        val info = provider.parseManifestJson(json)
        assertNotNull(info)
        assertEquals("Cinemeta", info.addonName)
        assertTrue(info.resources.contains("catalog"))
        assertTrue(info.resources.contains("meta"))
        assertEquals(1, info.catalogs.size)
        assertTrue(info.catalogs[0].supportsSearch)
        assertEquals(listOf("Action", "Drama"), info.catalogs[0].genres)
    }

    @Test
    fun parsesMetasAndDetailSeasons() {
        val detailJson = """
            {
              "meta": {
                "id": "tt0944947",
                "type": "series",
                "name": "Test Series",
                "releaseInfo": "2011-2019",
                "imdbRating": "9.2",
                "poster": "https://images.metahub.space/poster/small/tt0944947/img",
                "logo": "https://images.metahub.space/logo/medium/tt0944947/img",
                "genres": ["Drama", "Fantasy"],
                "trailers": [
                  {"source": "KPLWWIOCOOQ", "type": "Trailer"}
                ],
                "trailerStreams": [
                  {"title": "Official Season 1 Trailer", "ytId": "gcTkNV5Vg1E"}
                ],
                "videos": [
                  {"id": "tt0944947:1:2", "season": 1, "episode": 2, "title": "Second Ep"},
                  {"id": "tt0944947:1:1", "season": 1, "episode": 1, "title": "Pilot"}
                ]
              }
            }
        """.trimIndent()
        val fallback = MediaItem("tt0944947", "src_test_stremio", MediaType.SERIES, "Test Series")
        val detail = provider.parseMetaDetail(detailJson, fallback)
        assertNotNull(detail)
        assertEquals(2011, detail.item.year)
        assertEquals("https://images.metahub.space/poster/medium/tt0944947/img", detail.item.posterUrl)
        assertEquals("https://images.metahub.space/logo/medium/tt0944947/img", detail.item.logoUrl)
        assertEquals("gcTkNV5Vg1E", detail.item.trailerYoutubeId)
        assertEquals(2, detail.trailers.size)
        assertEquals("Official Season 1 Trailer", detail.trailers[0].title)
        assertEquals("KPLWWIOCOOQ", detail.trailers[1].youtubeId)
        assertEquals(1, detail.seasons.size)
        assertEquals(2, detail.seasons[0].episodes.size)
        assertEquals("Pilot", detail.seasons[0].episodes[0].title)
        assertEquals("Second Ep", detail.seasons[0].episodes[1].title)
    }

    @Test
    fun parsesStreamsWithQualityCodecSizeAndTorrentDetection() {
        val streamsJson = """
            {
              "streams": [
                {
                  "name": "RD+ 4K",
                  "title": "Movie.2024.2160p.DV.HEVC.12.4 GB.mkv",
                  "url": "https://cdn.example.com/movie.mkv",
                  "behaviorHints": {"proxyHeaders": {"request": {"Authorization": "Bearer abc"}}},
                  "subtitles": [{"lang": "eng", "url": "https://subs.example.com/1.vtt"}]
                },
                {
                  "name": "Torrent 1080p",
                  "title": "Movie.1080p.x264.2.1 GB",
                  "infoHash": "0123456789abcdef0123456789abcdef01234567"
                }
              ]
            }
        """.trimIndent()
        val parsed = provider.parseStreamsJson(streamsJson)
        assertEquals(2, parsed.size)
        assertTrue(parsed[0].isDirectPlayable)
        assertEquals("4K", parsed[0].qualityTag)
        assertEquals("DV/HDR · HEVC", parsed[0].codecTag)
        assertEquals("12.4 GB", parsed[0].sizeTag)
        assertEquals("Bearer abc", parsed[0].headers["Authorization"])
        assertEquals(1, parsed[0].externalSubtitles.size)

        assertFalse(parsed[1].isDirectPlayable)
        assertEquals("1080p", parsed[1].qualityTag)
        assertEquals("2.1 GB", parsed[1].sizeTag)
    }

    @Test
    fun parsesTmdbMetaWithImdbIdAndCleansBrokenNullBackdrops() {
        val body = """
            {
              "metas": [
                {
                  "id": "tmdb:48866",
                  "imdb_id": "tt2661044",
                  "type": "series",
                  "name": "The 100",
                  "releaseInfo": "2014-2020",
                  "imdbRating": "7.5",
                  "poster": "https://image.tmdb.org/t/p/w342/poster.jpg",
                  "background": "https://image.tmdb.org/t/p/originalnull"
                },
                {
                  "id": "tmdb:no-content",
                  "type": "series",
                  "name": "Error Loading Content"
                }
              ]
            }
        """.trimIndent()
        val items = provider.parseMetasArray(body, MediaType.SERIES)
        assertEquals(1, items.size)
        assertEquals("The 100", items[0].title)
        assertEquals("48866", items[0].tmdbId)
        assertEquals("tt2661044", items[0].imdbId)
        assertEquals("https://image.tmdb.org/t/p/w342/poster.jpg", items[0].posterUrl)
        assertTrue(items[0].backdropUrl?.contains("originalnull") != true)
    }

    @Test
    fun parseRuntimeMinutesHandlesHoursMinutesAndPlainMinutes() {
        assertEquals(151, StremioAddonProvider.parseRuntimeMinutes("2h31min"))
        assertEquals(152, StremioAddonProvider.parseRuntimeMinutes("2h32min"))
        assertEquals(167, StremioAddonProvider.parseRuntimeMinutes("2h 47m"))
        assertEquals(125, StremioAddonProvider.parseRuntimeMinutes("2h5min"))
        assertEquals(120, StremioAddonProvider.parseRuntimeMinutes("2h"))
        assertEquals(120, StremioAddonProvider.parseRuntimeMinutes("2h 0 min"))
        assertEquals(151, StremioAddonProvider.parseRuntimeMinutes("151 min"))
        assertEquals(45, StremioAddonProvider.parseRuntimeMinutes("45m"))
        assertEquals(98, StremioAddonProvider.parseRuntimeMinutes("98"))
        assertEquals(151, StremioAddonProvider.parseRuntimeMinutes("PT2H31M"))
        assertEquals(151, StremioAddonProvider.parseRuntimeMinutes("2:31"))
        assertEquals(null, StremioAddonProvider.parseRuntimeMinutes("0 min"))
        assertEquals(null, StremioAddonProvider.parseRuntimeMinutes("N/A"))
        assertEquals(null, StremioAddonProvider.parseRuntimeMinutes(""))
        assertEquals(null, StremioAddonProvider.parseRuntimeMinutes(null))
    }
}
