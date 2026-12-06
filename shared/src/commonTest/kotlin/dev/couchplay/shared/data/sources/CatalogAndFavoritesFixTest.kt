package dev.couchplay.shared.data.sources

import dev.couchplay.shared.data.simkl.SimklClient
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CatalogAndFavoritesFixTest {

    @Test
    fun aniListBatchedParserExtractsAllSevenRowsAndSkipsEmpty() {
        val provider = AniListProvider()
        assertEquals(7, provider.rowSpecs.size)
        val raw = """
            {
              "data": {
                "r0": { "media": [{ "id": 1, "format": "TV", "status": "RELEASING", "title": { "english": "One Piece" }, "trailer": null, "startDate": null, "coverImage": null, "genres": ["Action"] }] },
                "r1": { "media": [{ "id": 2, "format": "TV", "status": "FINISHED", "title": { "english": "Attack on Titan" }, "genres": ["Action"] }] },
                "r2": { "media": [{ "id": 3, "format": "TV", "status": "FINISHED", "title": { "english": "Frieren" }, "genres": ["Fantasy"] }] },
                "r3": { "media": [{ "id": 4, "format": "TV", "status": "FINISHED", "title": { "english": "Hunter x Hunter" }, "genres": ["Action"] }] },
                "r4": { "media": [{ "id": 5, "format": "TV", "status": "FINISHED", "title": { "english": "Mushoku Tensei" }, "genres": ["Fantasy"] }] },
                "r5": { "media": [] },
                "r6": { "media": [{ "id": 7, "format": "MOVIE", "status": "FINISHED", "title": { "english": "Your Name." }, "genres": ["Romance"] }] }
              }
            }
        """.trimIndent()

        val parsed = provider.parseBatchedMediaPages(raw)
        assertEquals(6, parsed.size)
        assertEquals("One Piece", parsed["anime_airing_season"]?.first()?.title)
        assertEquals("Mushoku Tensei", parsed["anime_fantasy_isekai"]?.first()?.title)
        assertNull(parsed["anime_slice_of_life_romance"])
        assertEquals(MediaType.MOVIE, parsed["anime_movies"]?.first()?.type)
    }

    @Test
    fun simklFavoritesParsesRealListsAndPreservesPlaylistRankOrder() {
        val client = SimklClient()
        val userListsJson = """
            {
              "lists": [
                { "id": 162346, "name": "Simkl Recommendations (Movies V2)", "type": "recommendations", "media_type": "movies" },
                { "id": 162356, "name": "Favorite Movies", "type": "favorite", "media_type": "movies" },
                { "id": 162352, "name": "Favorite TV Shows", "type": "favorite", "media_type": "tv" }
              ]
            }
        """.trimIndent()

        val descriptors = client.parseFavoriteListDescriptors(userListsJson)
        assertEquals(2, descriptors.size)
        assertEquals(162356L, descriptors[0].id)
        assertEquals(MediaType.MOVIE, descriptors[0].mediaType)
        assertEquals(162352L, descriptors[1].id)
        assertEquals(MediaType.SERIES, descriptors[1].mediaType)

        val favMoviesJson = """
            {
              "pagination": { "page": 1, "total_pages": 1 },
              "items": [
                { "title": "Dune: Part Two", "year": 2024, "type": "movie", "position": 2, "user_position": 2, "ids": { "simkl_id": 2, "imdb": "tt15239678" } },
                { "title": "Interstellar", "year": 2014, "type": "movie", "position": 1, "user_position": 1, "ids": { "simkl_id": 1, "imdb": "tt0816692" } }
              ]
            }
        """.trimIndent()
        val parsedMovies = client.parseFavoriteListPageJson(favMoviesJson, MediaType.MOVIE)
            .items.sortedBy { it.first }.map { it.second }
        assertEquals(listOf("Interstellar", "Dune: Part Two"), parsedMovies.map { it.title })
        assertEquals(listOf(1, 2), parsedMovies.map { it.playlistRank })
        assertEquals(listOf("#1", "#2"), parsedMovies.map { it.badgeLabel })

        val favShowsJson = """
            {
              "pagination": { "page": 1, "total_pages": 1 },
              "items": [
                { "title": "Silo", "year": 2023, "type": "tv", "position": 1, "user_position": 1, "ids": { "simkl_id": 10, "imdb": "tt14688458" } },
                { "title": "The Expanse", "year": 2015, "type": "tv", "position": 2, "user_position": 2, "ids": { "simkl_id": 11, "imdb": "tt3230854" } }
              ]
            }
        """.trimIndent()
        val parsedShows = client.parseFavoriteListPageJson(favShowsJson, MediaType.SERIES)
            .items.sortedBy { it.first }.map { it.second }
        assertEquals(listOf("Silo", "The Expanse"), parsedShows.map { it.title })
        assertTrue(parsedShows.all { it.type == MediaType.SERIES })
        assertEquals(listOf("#1", "#2"), parsedShows.map { it.badgeLabel })
    }

    @Test
    fun documentaryDefsEnforceStrictGenre99AndDynamicKeywordsAndDeduplication() {
        val provider = TmdbCatalogProvider()
        assertEquals(6, provider.documentaryRowDefs.size)
        for (def in provider.documentaryRowDefs) {
            val withGenres = def.tmdbQuery["with_genres"].orEmpty()
            assertTrue(withGenres.split(",").contains("99"), "${def.id} must require genre 99")
            assertFalse(withGenres.contains("|"), "${def.id} must not use OR in with_genres")
            assertFalse(def.tmdbQuery.containsKey("with_keywords"), "${def.id} must not hardcode guessed keyword IDs")
            assertNull(def.fallbackGenre, "${def.id} must not fall back to generic Documentary feed")
            if (def.id == "doc_science_tech") {
                assertFalse(withGenres.contains("878"), "Science & Tech must never map to Sci-Fi 878")
                assertTrue("878" in def.excludeTmdbGenres, "Science & Tech should exclude Sci-Fi 878")
            }
        }

        val kwJson = """
            {
              "results": [
                { "id": 99999, "name": "true crime podcast" },
                { "id": 10714, "name": "true crime" }
              ]
            }
        """.trimIndent()
        assertEquals(10714, provider.parseTmdbKeywordSearchId(kwJson, "true crime"))

        // Verify strict topic isolation and cross-row deduplication
        val pool = listOf(
            MediaItem(id = "tt1", sourceId = "c", type = MediaType.SERIES, title = "The Jinx", genres = listOf("Documentary", "Crime"), overview = "Murder investigation"),
            MediaItem(id = "tt2", sourceId = "c", type = MediaType.SERIES, title = "Planet Earth II", genres = listOf("Documentary", "Family"), overview = "Wildlife across oceans and jungles"),
            MediaItem(id = "tt3", sourceId = "c", type = MediaType.SERIES, title = "Cosmos: A Spacetime Odyssey", genres = listOf("Documentary", "Family"), overview = "Astronomy, astrophysics, and the universe"),
            MediaItem(id = "tt4", sourceId = "c", type = MediaType.SERIES, title = "Formula 1: Drive to Survive", genres = listOf("Documentary", "Sport"), overview = "Formula 1 racing championship"),
            MediaItem(id = "tt5", sourceId = "c", type = MediaType.SERIES, title = "The Vietnam War", genres = listOf("Documentary", "History", "War"), overview = "Historical account of the Vietnam War"),
            MediaItem(id = "tt6", sourceId = "c", type = MediaType.SERIES, title = "The Rehearsal", genres = listOf("Documentary", "Comedy"), overview = "Rehearsing real life moments"),
        )
        val rows = provider.classifyDocumentaryPoolByRow(pool)
        assertEquals(listOf("The Jinx"), rows["doc_true_crime"]?.map { it.title })
        assertEquals(listOf("Planet Earth II"), rows["doc_nature_wildlife"]?.map { it.title })
        assertEquals(listOf("Cosmos: A Spacetime Odyssey"), rows["doc_science_tech"]?.map { it.title })
        assertEquals(listOf("Formula 1: Drive to Survive"), rows["doc_sports"]?.map { it.title })
        assertEquals(listOf("The Vietnam War"), rows["doc_history_bio"]?.map { it.title })
        assertEquals(listOf("The Rehearsal"), rows["doc_trending"]?.map { it.title })

        val allIds = rows.values.flatten().map { it.id }
        assertEquals(allIds.size, allIds.toSet().size, "No title may repeat across Documentary rows")
    }
}
