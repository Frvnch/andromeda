package dev.couchplay.shared.data.sources

import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.platform.createPlatformHttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SearchRankingTest {
    private val enricher = ImdbEnricher(createPlatformHttpClient())

    @Test
    fun ranksPopularThe100SeriesAheadOfLesserKnownMovie() {
        val imdbJson = """
            {
              "d": [
                {
                  "id": "tt2661044",
                  "l": "The 100",
                  "qid": "tvSeries",
                  "y": 2014,
                  "rank": 827,
                  "i": {"imageUrl": "https://m.media-amazon.com/images/the100_tv.jpg"}
                },
                {
                  "id": "tt15509506",
                  "l": "The 100",
                  "qid": "movie",
                  "y": 2025,
                  "rank": 45906,
                  "i": {"imageUrl": "https://m.media-amazon.com/images/the100_movie.jpg"}
                },
                {
                  "id": "nm0000123",
                  "l": "Some Actor",
                  "qid": "name"
                },
                {
                  "id": "tt9999001",
                  "l": "The 100 Video Game",
                  "qid": "videoGame",
                  "rank": 50
                }
              ]
            }
        """.trimIndent()

        val imdbHits = enricher.parseSearchSuggestionsJson(imdbJson, mediaType = null)
        // Skips actors (nm...) and video games
        assertEquals(2, imdbHits.size)

        // Even when a provider returned the lesser-known movie first and random movies before the series:
        val providerResults = listOf(
            listOf(
                MediaItem(
                    id = "tt15509506",
                    sourceId = "src_cinemeta",
                    type = MediaType.MOVIE,
                    title = "The 100",
                    year = 2025,
                    posterUrl = "https://images.metahub.space/poster/medium/tt15509506/img",
                    imdbId = "tt15509506",
                ),
                MediaItem(
                    id = "tt12739994",
                    sourceId = "src_cinemeta",
                    type = MediaType.MOVIE,
                    title = "The 100 Candles Game",
                    year = 2020,
                    posterUrl = "https://images.metahub.space/poster/medium/tt12739994/img",
                    imdbId = "tt12739994",
                ),
                MediaItem(
                    id = "tt2661044",
                    sourceId = "src_cinemeta",
                    type = MediaType.SERIES,
                    title = "The 100",
                    year = 2014,
                    posterUrl = "https://images.metahub.space/poster/medium/tt2661044/img",
                    imdbId = "tt2661044",
                ),
            ),
        )

        val ranked = SourceManager.rankSearchResults(
            query = "The 100",
            imdbHits = imdbHits,
            providerLists = providerResults,
        )

        assertEquals(3, ranked.size)
        assertEquals("tt2661044", ranked[0].id)
        assertEquals(MediaType.SERIES, ranked[0].type)
        assertEquals("tt15509506", ranked[1].id)
        assertEquals("tt12739994", ranked[2].id)
    }

    @Test
    fun preservesUnreleasedFlagAndReleaseDateWhenMergingImdbAndTmdbHits() {
        val imdbHit = ImdbEnricher.ImdbSearchHit(
            item = MediaItem(
                id = "tt31378509",
                sourceId = "src_tmdb",
                type = MediaType.MOVIE,
                title = "Dune: Part Three",
                year = 2026,
                imdbId = "tt31378509",
                isUnreleased = false,
            ),
            rank = 120,
            position = 0,
        )
        val tmdbHit = MediaItem(
            id = "tmdb:1170608",
            sourceId = "src_tmdb",
            type = MediaType.MOVIE,
            title = "Dune: Part Three",
            year = 2026,
            imdbId = "tt31378509",
            tmdbId = "1170608",
            releaseDate = "2026-12-15",
            isUnreleased = true,
        )
        val ranked = SourceManager.rankSearchResults(
            query = "Dune: Part Three",
            imdbHits = listOf(imdbHit),
            providerLists = listOf(listOf(tmdbHit)),
        )
        assertEquals(1, ranked.size)
        assertTrue(ranked[0].isUnreleased)
        assertEquals("2026-12-15", ranked[0].releaseDate)
        assertEquals("1170608", ranked[0].tmdbId)
    }
}
