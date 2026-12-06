package dev.couchplay.shared.data.sources

import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.platform.createPlatformHttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DiscoveryFeedProviderTest {
    private val provider = DiscoveryFeedProvider(createPlatformHttpClient())

    @Test
    fun splitsTmdbLatestIntoRecentlyReleasedAndComingSoonAndSanitizesNullBackdrops() {
        val body = """
            {
              "metas": [
                {
                  "id": "tmdb:1000001",
                  "imdb_id": "tt1000001",
                  "name": "Upcoming Blockbuster",
                  "poster": "https://image.tmdb.org/t/p/w342/abc.jpg",
                  "background": "https://image.tmdb.org/t/p/originalnull",
                  "released": "2026-12-23T00:00:00.000Z"
                },
                {
                  "id": "tmdb:1000002",
                  "imdb_id": "tt1000002",
                  "name": "Recent Hit",
                  "poster": "https://image.tmdb.org/t/p/w342/def.jpg",
                  "background": "https://image.tmdb.org/t/p/w1280/bg.jpg",
                  "released": "2026-11-20T00:00:00.000Z",
                  "imdbRating": "7.9"
                },
                {
                  "id": "tmdb:1000003",
                  "imdb_id": "tt1000003",
                  "name": "Unrated Newer Indie",
                  "poster": "https://image.tmdb.org/t/p/w500/ghi.jpg",
                  "released": "2026-11-28T00:00:00.000Z"
                }
              ]
            }
        """.trimIndent()

        val (recent, upcoming) = provider.parseTmdbCatalogSplit(body, MediaType.MOVIE, "2026-12-02")
        assertEquals(2, recent.size)
        // Rated recent title floats ahead of unrated entries
        assertEquals("Recent Hit", recent[0].title)
        assertEquals(7.9, recent[0].rating)
        assertEquals("1000002", recent[0].tmdbId)
        assertEquals("tt1000002", recent[0].imdbId)
        assertEquals("https://image.tmdb.org/t/p/w500/def.jpg", recent[0].posterUrl)
        assertEquals("Unrated Newer Indie", recent[1].title)

        assertEquals(1, upcoming.size)
        assertEquals("Upcoming Blockbuster", upcoming[0].title)
        assertEquals("Coming Dec 23, 2026", upcoming[0].overview)
        // Broken ".../originalnull" backdrop must be stripped and replaced cleanly
        assertTrue(upcoming[0].backdropUrl?.contains("originalnull") != true)
    }

    @Test
    fun parsesSimklUpcomingMoviesAndTvOrderedByAnticipationRank() {
        val moviesBody = """
            [
              {
                "title": "Already Out",
                "poster": "10/abc",
                "release_date": "2026-11-01",
                "rank": 100,
                "ids": {"simkl_id": 1, "imdb": "tt0000001"}
              },
              {
                "title": "Later Lesser Known",
                "poster": "10/def",
                "release_date": "2026-12-25",
                "rank": 50000,
                "ids": {"simkl_id": 2, "imdb": "tt0000002"}
              },
              {
                "title": "Most Anticipated Movie",
                "poster": "21/ghi",
                "release_date": "2026-12-18",
                "rank": 1200,
                "ids": {"simkl_id": 3, "imdb": "tt0000003"}
              }
            ]
        """.trimIndent()

        val upcomingMovies = provider.parseSimklCalendarMovies(moviesBody, "2026-12-02")
        // "Later Lesser Known" (rank 50000, 0 votes) is excluded by high-anticipation filtering
        assertEquals(1, upcomingMovies.size)
        assertEquals("Most Anticipated Movie", upcomingMovies[0].title)
        assertEquals("tt0000003", upcomingMovies[0].imdbId)
        assertEquals("https://simkl.in/posters/21/ghi_m.jpg", upcomingMovies[0].posterUrl)
        assertEquals("Releasing Dec 18, 2026", upcomingMovies[0].overview)

        val tvBody = """
            [
              {
                "title": "Upcoming Sci-Fi Show",
                "poster": "22/tv1",
                "release_date": "2026-12-12",
                "rank": 5400,
                "ids": {"simkl_id": 99, "imdb": "tt9999999"}
              }
            ]
        """.trimIndent()
        val upcomingTv = provider.parseSimklCalendarTv(tvBody, "2026-12-02")
        assertEquals(1, upcomingTv.size)
        assertEquals(MediaType.SERIES, upcomingTv[0].type)
        assertTrue(upcomingTv[0].overview.contains("Dec 12, 2026"))
    }

    @Test
    fun prioritizesAnticipationVotesOverZeroRankAndCapturesNullReleaseDateTvPremieres() {
        val moviesBody = """
            [
              {
                "title": "Obscure Ranked Indie",
                "poster": "10/indie",
                "release_date": "2026-12-11",
                "rank": 31379,
                "ids": {"simkl_id": 10, "imdb": "tt1111111"}
              },
              {
                "title": "Dune: Part Three",
                "poster": "20/dune3",
                "release_date": "2026-12-15",
                "rank": 0,
                "ratings": {"simkl": {"rating": 8.17, "votes": 24}},
                "ids": {"simkl_id": 20, "imdb": "tt31378509", "tmdb": "1170608"}
              },
              {
                "title": "Avengers: Doomsday",
                "poster": "19/avengers",
                "release_date": "2026-12-16",
                "rank": 0,
                "ratings": {"simkl": {"rating": 8.21, "votes": 33}},
                "ids": {"simkl_id": 30, "imdb": "tt21357150", "tmdb": "1003596"}
              }
            ]
        """.trimIndent()

        val upcomingMovies = provider.parseSimklCalendarMovies(moviesBody, "2026-12-02")
        // "Obscure Ranked Indie" (rank 31379, 0 votes) is excluded by high-anticipation filtering
        assertEquals(2, upcomingMovies.size)
        assertEquals("Avengers: Doomsday", upcomingMovies[0].title)
        assertEquals("Dune: Part Three", upcomingMovies[1].title)
        assertTrue(upcomingMovies[0].isUnreleased)
        assertEquals("2026-12-16", upcomingMovies[0].releaseDate)

        // Harry Potter has release_date=null in Simkl tv.json, with S1E1 date=2026-12-25 and rank=0, votes=19
        val tvBody = """
            [
              {
                "title": "Harry Potter",
                "poster": "19/hp",
                "date": "2026-12-25T00:00:00-05:00",
                "release_date": null,
                "rank": 0,
                "ratings": {"simkl": {"rating": 8.16, "votes": 19}},
                "ids": {"simkl_id": 2140963, "imdb": "tt13918446", "tmdb": "224377"},
                "episode": {"season": 1, "episode": 1}
              },
              {
                "title": "Harry Potter",
                "poster": "19/hp",
                "date": "2026-12-25T00:00:00-05:00",
                "release_date": null,
                "rank": 0,
                "ids": {"simkl_id": 2140963, "imdb": "tt13918446", "tmdb": "224377"},
                "episode": {"season": 1, "episode": 2}
              }
            ]
        """.trimIndent()

        val upcomingTv = provider.parseSimklCalendarTv(tvBody, "2026-12-02")
        assertEquals(1, upcomingTv.size)
        assertEquals("Harry Potter", upcomingTv[0].title)
        assertEquals("2026-12-25", upcomingTv[0].releaseDate)
        assertTrue(upcomingTv[0].isUnreleased)

        // Verify UpcomingReleaseIndex tags un-dated TMDB items without falsely tagging old movies
        val idx = provider.buildUpcomingIndex(moviesBody, tvBody, "2026-12-02")
        val rawTmdbDune3 = dev.couchplay.shared.model.MediaItem(
            id = "tmdb:1170608",
            sourceId = "src_tmdb",
            type = MediaType.MOVIE,
            title = "Dune: Part Three",
            year = 2026,
            tmdbId = "1170608",
        )
        val taggedDune3 = provider.annotateUpcoming(rawTmdbDune3, "2026-12-02", idx)
        assertTrue(taggedDune3.isUnreleased)
        assertEquals("2026-12-15", taggedDune3.releaseDate)
        assertEquals("tt31378509", taggedDune3.imdbId)

        val oldDune = dev.couchplay.shared.model.MediaItem(
            id = "tmdb:841",
            sourceId = "src_tmdb",
            type = MediaType.MOVIE,
            title = "Dune",
            year = 1984,
            tmdbId = "841",
        )
        val taggedOldDune = provider.annotateUpcoming(oldDune, "2026-12-02", idx)
        assertEquals(false, taggedOldDune.isUnreleased)
    }
}
