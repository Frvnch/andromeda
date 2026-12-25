package dev.couchplay.shared.data.simkl

import dev.couchplay.shared.model.EpisodeKey
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.ShowWatchedHistory
import dev.couchplay.shared.model.WatchProgress
import dev.couchplay.shared.model.WatchedIndex
import dev.couchplay.shared.model.WatchedTitleRecord
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SimklClientTest {
    private val client = SimklClient()

    @Test
    fun buildsEpisodeAndMovieHistoryPayloads() {
        val epCand = SimklCandidate(
            simklId = 4242L,
            isShow = true,
            title = "Severance",
            season = 2,
            episode = 3,
            rewatchId = 99L,
        )
        val epJson = Json.parseToJsonElement(
            client.buildHistoryPayloadJson(epCand, "2026-12-02T22:00:00Z"),
        ).jsonObject
        val show = epJson["shows"]!!.jsonArray[0].jsonObject
        assertEquals("4242", show["ids"]!!.jsonObject["simkl"]!!.jsonPrimitive.content)
        assertEquals("99", show["rewatch_id"]!!.jsonPrimitive.content)
        val ep = show["seasons"]!!.jsonArray[0].jsonObject["episodes"]!!.jsonArray[0].jsonObject
        assertEquals("3", ep["number"]!!.jsonPrimitive.content)

        val mvCand = SimklCandidate(simklId = 777L, isShow = false, title = "Dune")
        val mvJson = Json.parseToJsonElement(
            client.buildHistoryPayloadJson(mvCand, "2026-12-02T22:00:00Z"),
        ).jsonObject
        assertEquals("777", mvJson["movies"]!!.jsonArray[0].jsonObject["ids"]!!.jsonObject["simkl"]!!.jsonPrimitive.content)
    }

    @Test
    fun parsesWatchingShowsWithRewatchDeduplication() {
        val json = """
            {
              "shows": [
                {
                  "status": "watching",
                  "last_watched": "S02E05",
                  "next_to_watch": "S02E06",
                  "last_watched_at": "2026-11-01T10:00:00Z",
                  "show": {"title": "The Bear", "year": 2022, "runtime": 32, "ids": {"simkl": 555}}
                },
                {
                  "status": "watching",
                  "rewatch_id": 88,
                  "is_rewatch": true,
                  "last_watched": "S01E02",
                  "next_to_watch": "S01E03",
                  "last_watched_at": "2026-11-28T10:00:00Z",
                  "show": {"title": "The Bear", "year": 2022, "runtime": 32, "ids": {"simkl": 555}}
                }
              ]
            }
        """.trimIndent()
        val parsed = client.parseWatchingShowsJson(json)
        assertEquals(1, parsed.size)
        assertTrue(parsed[0].isActiveRewatch)
        assertEquals(88L, parsed[0].rewatchId)
        assertEquals(1, parsed[0].nextSeason)
        assertEquals(3, parsed[0].nextEpisode)
    }

    @Test
    fun evaluatesNearEndThresholdSafely() {
        assertFalse(SimklClient.shouldTriggerCompletionPrompt(100_000L, 120_000L, 100_000L, 85))
        assertTrue(SimklClient.shouldTriggerCompletionPrompt(26 * 60_000L, 30 * 60_000L, 15 * 60_000L, 85))
        assertFalse(SimklClient.shouldTriggerCompletionPrompt(18 * 60_000L, 30 * 60_000L, 10_000L, 85))
    }

    @Test
    fun parsesPlanToWatchMoviesAndShows() {
        val moviesJson = """
            {
              "movies": [
                {
                  "added_to_watchlist_at": "2026-10-01T12:00:00Z",
                  "status": "plantowatch",
                  "movie": {
                    "title": "Dune: Part Two",
                    "year": 2024,
                    "poster": "16/1605abc",
                    "ids": {"simkl": 111, "imdb": "tt15239678", "tmdb": "693134"}
                  }
                },
                {
                  "added_to_watchlist_at": "2026-11-20T12:00:00Z",
                  "status": "plantowatch",
                  "movie": {
                    "title": "Interstellar",
                    "year": 2014,
                    "ids": {"simkl": 222, "imdb": "tt0816692"}
                  }
                }
              ]
            }
        """.trimIndent()
        val movies = client.parsePlanToWatchMoviesJson(moviesJson)
        assertEquals(2, movies.size)
        // Sorted by most recently added first
        assertEquals("Interstellar", movies[0].title)
        assertEquals("tt0816692", movies[0].imdbId)
        assertEquals("https://images.metahub.space/poster/medium/tt0816692/img", movies[0].posterUrl)
        assertEquals("Dune: Part Two", movies[1].title)
        assertEquals("https://simkl.in/posters/16/1605abc_m.jpg", movies[1].posterUrl)

        val showsJson = """
            {
              "shows": [
                {
                  "added_to_watchlist_at": "2026-11-05T12:00:00Z",
                  "status": "plantowatch",
                  "show": {
                    "title": "Severance",
                    "year": 2022,
                    "poster": "12/1234xyz",
                    "ids": {"simkl": 333, "imdb": "tt11280740"}
                  }
                }
              ]
            }
        """.trimIndent()
        val shows = client.parsePlanToWatchShowsJson(showsJson)
        assertEquals(1, shows.size)
        assertEquals("Severance", shows[0].title)
        assertEquals("tt11280740", shows[0].imdbId)
        assertEquals("https://simkl.in/posters/12/1234xyz_m.jpg", shows[0].posterUrl)
    }

    @Test
    fun matchesReleaseNotificationsForTrackedShowsAndMovies() {
        val watching = listOf(
            SimklWatchingShow(
                simklId = 1001L,
                title = "Severance",
                normalizedTitle = "severance",
                imdbId = "tt11280740",
            ),
        )
        val ptw = SimklPlanToWatch(
            movies = listOf(
                dev.couchplay.shared.model.MediaItem(
                    id = "tt31378509",
                    sourceId = "src_cinemeta",
                    type = dev.couchplay.shared.model.MediaType.MOVIE,
                    title = "Dune: Part Three",
                    imdbId = "tt31378509",
                ),
            ),
        )
        val tvCal = """
            [
              {
                "title": "Severance",
                "poster": "12/sev",
                "date": "2026-12-02T00:00:00-05:00",
                "ids": {"simkl_id": 1001, "imdb": "tt11280740"},
                "episode": {"season": 3, "episode": 1}
              },
              {
                "title": "Unrelated Show",
                "poster": "99/nope",
                "date": "2026-12-02T00:00:00-05:00",
                "ids": {"simkl_id": 9999, "imdb": "tt9999999"},
                "episode": {"season": 1, "episode": 1}
              }
            ]
        """.trimIndent()
        val movieCal = """
            [
              {
                "title": "Dune: Part Three",
                "poster": "21/dune3",
                "release_date": "2026-12-18",
                "ids": {"simkl_id": 2002, "imdb": "tt31378509"}
              }
            ]
        """.trimIndent()

        val notifs = client.matchReleaseNotifications(
            watchingShows = watching,
            planToWatch = ptw,
            tvCalendarJson = tvCal,
            animeCalendarJson = "",
            movieCalendarJson = movieCal,
            todayIso = "2026-12-02",
        )
        assertEquals(2, notifs.size)
        // Released today surfaces first!
        assertEquals("Severance", notifs[0].title)
        assertEquals("S3 · E01", notifs[0].subtitle)
        assertEquals("Aired Today", notifs[0].airDateLabel)
        assertTrue(notifs[0].isReleased)

        // Upcoming movie release appears right after
        assertEquals("Dune: Part Three", notifs[1].title)
        assertEquals("Movie Release", notifs[1].subtitle)
        assertFalse(notifs[1].isReleased)
        assertTrue(notifs[1].mediaItem.isUnreleased)
    }

    @Test
    fun deduplicatesMultipleUpcomingEpisodesIntoSingleShowCardAndFiltersCaughtUpShows() {
        val watchingJson = """
            {
              "shows": [
                {
                  "status": "watching",
                  "watched_episodes_count": 20,
                  "total_episodes_count": 28,
                  "not_aired_episodes_count": 8,
                  "last_watched": "S02E10",
                  "next_to_watch": null,
                  "last_watched_at": "2026-11-29T10:00:00Z",
                  "show": {"title": "Caught Up Show", "year": 2024, "ids": {"simkl": 801, "imdb": "tt8000001"}}
                },
                {
                  "status": "watching",
                  "watched_episodes_count": 0,
                  "total_episodes_count": 10,
                  "not_aired_episodes_count": 10,
                  "next_to_watch": null,
                  "show": {"title": "Unaired 2027 Show", "year": 2027, "ids": {"simkl": 803, "imdb": "tt8000003"}}
                },
                {
                  "status": "watching",
                  "watched_episodes_count": 5,
                  "total_episodes_count": 10,
                  "not_aired_episodes_count": 0,
                  "last_watched": "S01E05",
                  "next_to_watch": "S01E06",
                  "last_watched_at": "2026-11-30T10:00:00Z",
                  "show": {"title": "Harry Potter", "year": 2026, "ids": {"simkl": 802, "imdb": "tt8000002"}}
                }
              ]
            }
        """.trimIndent()
        val parsed = client.parseWatchingShowsJson(watchingJson)
        assertEquals(3, parsed.size)
        val activeOnly = parsed.filter { it.hasUnwatchedEpisodes }
        assertEquals(1, activeOnly.size)
        assertEquals("Harry Potter", activeOnly[0].title)
        assertFalse(parsed.first { it.title == "Caught Up Show" }.hasUnwatchedEpisodes)
        assertFalse(parsed.first { it.title == "Unaired 2027 Show" }.hasUnwatchedEpisodes)

        // Three upcoming episodes for Harry Potter MUST collapse into ONE entry (soonest episode)
        val tvCal = """
            [
              {"title": "Harry Potter", "poster": "10/hp", "date": "2026-12-10T00:00:00-05:00", "ids": {"simkl_id": 802, "imdb": "tt8000002"}, "episode": {"season": 1, "episode": 1}},
              {"title": "Harry Potter", "poster": "10/hp", "date": "2026-12-17T00:00:00-05:00", "ids": {"simkl_id": 802, "imdb": "tt8000002"}, "episode": {"season": 1, "episode": 2}},
              {"title": "Harry Potter", "poster": "10/hp", "date": "2026-12-24T00:00:00-05:00", "ids": {"simkl_id": 802, "imdb": "tt8000002"}, "episode": {"season": 1, "episode": 3}}
            ]
        """.trimIndent()
        val notifs = client.matchReleaseNotifications(
            watchingShows = parsed,
            planToWatch = SimklPlanToWatch(),
            tvCalendarJson = tvCal,
            animeCalendarJson = "",
            movieCalendarJson = "",
            todayIso = "2026-12-02",
        )
        assertEquals(1, notifs.size)
        assertEquals("Harry Potter", notifs[0].title)
        assertEquals("S1 · E01", notifs[0].subtitle)
        assertEquals("2026-12-10", notifs[0].airDateIso)
    }

    @Test
    fun buildsRemoveFromWatchingHoldPayload() {
        val raw = client.buildMoveToListPayloadJson(
            simklId = 802L,
            imdbId = "tt8000002",
            targetList = "hold",
        )
        val parsed = Json.parseToJsonElement(raw).jsonObject
        val show = parsed["shows"]!!.jsonArray[0].jsonObject
        assertEquals("hold", show["to"]!!.jsonPrimitive.content)
        val ids = show["ids"]!!.jsonObject
        assertEquals("802", ids["simkl"]!!.jsonPrimitive.content)
        assertEquals("tt8000002", ids["imdb"]!!.jsonPrimitive.content)
    }

    @Test
    fun annotatesPlanToWatchUnreleasedMoviesAndShowsFromCalendars() {
        val ptw = SimklPlanToWatch(
            movies = listOf(
                dev.couchplay.shared.model.MediaItem(
                    id = "tt31378509",
                    sourceId = "src_tmdb",
                    type = dev.couchplay.shared.model.MediaType.MOVIE,
                    title = "Dune: Part Three",
                    year = 2026,
                    imdbId = "tt31378509",
                ),
            ),
            shows = listOf(
                dev.couchplay.shared.model.MediaItem(
                    id = "tt13918446",
                    sourceId = "src_tmdb",
                    type = dev.couchplay.shared.model.MediaType.SERIES,
                    title = "Harry Potter",
                    year = 2026,
                    imdbId = "tt13918446",
                ),
            ),
        )
        val movieCal = """
            [{"title":"Dune: Part Three","release_date":"2026-12-15","ids":{"simkl_id":20,"imdb":"tt31378509","tmdb":"1170608"}}]
        """.trimIndent()
        val tvCal = """
            [{"title":"Harry Potter","date":"2026-12-25T00:00:00-05:00","release_date":null,"ids":{"simkl_id":30,"imdb":"tt13918446","tmdb":"224377"},"episode":{"season":1,"episode":1}}]
        """.trimIndent()

        val enriched = client.annotatePlanToWatchUpcoming(
            planToWatch = ptw,
            tvCalendarJson = tvCal,
            animeCalendarJson = "",
            movieCalendarJson = movieCal,
            todayIso = "2026-12-02",
        )
        assertTrue(enriched.movies[0].isUnreleased)
        assertEquals("2026-12-15", enriched.movies[0].releaseDate)
        assertTrue(enriched.shows[0].isUnreleased)
        assertEquals("2026-12-25", enriched.shows[0].releaseDate)
    }

    @Test
    fun parsesCompletedMoviesAndShowsIntoTypeSafeWatchedIndex() {
        val completedMoviesJson = """
            {
              "movies": [
                {
                  "status": "completed",
                  "movie": {
                    "title": "Iron Man",
                    "year": 2008,
                    "ids": {"simkl": 5551, "imdb": "tt0371746", "tmdb": "1726"}
                  }
                },
                {
                  "status": "completed",
                  "movie": {
                    "title": "Dune",
                    "year": 2021,
                    "ids": {"simkl": 5552, "imdb": "tt1160419", "tmdb": "438631"}
                  }
                }
              ]
            }
        """.trimIndent()
        val completedShowsJson = """
            {
              "shows": [
                {
                  "status": "completed",
                  "show": {
                    "title": "The Wire",
                    "year": 2002,
                    "ids": {"simkl": 7771, "imdb": "tt0306414", "tmdb": "1438"}
                  }
                }
              ]
            }
        """.trimIndent()

        val movieRecs = client.parseCompletedItemsJson(
            completedMoviesJson,
            arrayKey = "movies",
            entryKey = "movie",
            mediaType = dev.couchplay.shared.model.MediaType.MOVIE,
        )
        val showRecs = client.parseCompletedItemsJson(
            completedShowsJson,
            arrayKey = "shows",
            entryKey = "show",
            mediaType = dev.couchplay.shared.model.MediaType.SERIES,
        )
        val idx = dev.couchplay.shared.model.WatchedIndex.fromRecords(movieRecs + showRecs)

        // Matches TMDB-only catalog item (no imdbId) by tmdbId!
        assertTrue(
            idx.isWatched(
                dev.couchplay.shared.model.MediaItem(
                    id = "tmdb:1726",
                    sourceId = "src_tmdb",
                    type = dev.couchplay.shared.model.MediaType.MOVIE,
                    title = "Iron Man",
                    year = 2008,
                    tmdbId = "1726",
                ),
            ),
        )
        // Matches completed TV series!
        assertTrue(
            idx.isWatched(
                dev.couchplay.shared.model.MediaItem(
                    id = "tmdb:1438",
                    sourceId = "src_tmdb",
                    type = dev.couchplay.shared.model.MediaType.SERIES,
                    title = "The Wire",
                    year = 2002,
                    tmdbId = "1438",
                ),
            ),
        )
        // Does NOT falsely match 1984 Dune remake or a TV show named Iron Man!
        assertFalse(
            idx.isWatched(
                dev.couchplay.shared.model.MediaItem(
                    id = "tmdb:841",
                    sourceId = "src_tmdb",
                    type = dev.couchplay.shared.model.MediaType.MOVIE,
                    title = "Dune",
                    year = 1984,
                    tmdbId = "841",
                ),
            ),
        )
        assertFalse(
            idx.isWatched(
                dev.couchplay.shared.model.MediaItem(
                    id = "tmdb:99999",
                    sourceId = "src_tmdb",
                    type = dev.couchplay.shared.model.MediaType.SERIES,
                    title = "Iron Man",
                    year = 2008,
                ),
            ),
        )
        // Never marks unreleased items as watched
        assertFalse(
            idx.isWatched(
                dev.couchplay.shared.model.MediaItem(
                    id = "tmdb:1726",
                    sourceId = "src_tmdb",
                    type = dev.couchplay.shared.model.MediaType.MOVIE,
                    title = "Iron Man",
                    year = 2008,
                    tmdbId = "1726",
                    isUnreleased = true,
                ),
            ),
        )
    }

    @Test
    fun parsesEarliestUpcomingRegularEpisodeAndClassifiesBadges() {
        val episodesJson = """
            [
              {"season": 0, "episode": 1, "type": "special", "date": "2026-12-08T00:00:00Z"},
              {"season": 1, "episode": 1, "type": "episode", "aired": true, "date": "2024-03-21T00:00:00Z"},
              {"season": 2, "episode": 2, "type": "episode", "aired": false, "date": "2027-06-18T00:00:00Z"},
              {"season": 2, "episode": 1, "type": "episode", "aired": false, "date": "2027-06-11T00:00:00Z"}
            ]
        """.trimIndent()
        val earliest = client.parseEarliestUpcomingEpisode(episodesJson, isAnime = false, todayIso = "2026-12-05")
        assertTrue(earliest != null)
        assertEquals("2027-06-11", earliest.airDateIso)
        assertEquals(2, earliest.season)
        assertEquals(1, earliest.episode)
        assertTrue(earliest.hasAnyAiredRegularEpisode)

        val (unreleasedS2, newSeasonS2) = client.classifyUpcomingEpisodeBadge(
            season = earliest.season,
            episode = earliest.episode,
            hasAiredRegularEpisode = earliest.hasAnyAiredRegularEpisode,
        )
        assertFalse(unreleasedS2)
        assertTrue(newSeasonS2)

        val s1EpisodesJson = """
            [
              {"season": 1, "episode": 2, "type": "episode", "aired": false, "date": "2027-04-22T00:00:00Z"},
              {"season": 1, "episode": 1, "type": "episode", "aired": false, "date": "2027-04-15T00:00:00Z"}
            ]
        """.trimIndent()
        val earliestS1 = client.parseEarliestUpcomingEpisode(s1EpisodesJson, isAnime = false, todayIso = "2026-12-05")
        assertTrue(earliestS1 != null)
        assertEquals("2027-04-15", earliestS1.airDateIso)
        assertEquals(1, earliestS1.season)
        assertEquals(1, earliestS1.episode)
        val (unreleasedS1, newSeasonS1) = client.classifyUpcomingEpisodeBadge(
            season = earliestS1.season,
            episode = earliestS1.episode,
            hasAiredRegularEpisode = earliestS1.hasAnyAiredRegularEpisode,
        )
        assertTrue(unreleasedS1)
        assertFalse(newSeasonS1)
    }

    @Test
    fun parsesTmdbTvFallbackAndRespectsEndedStatus() {
        val tmdbSeasonsFallback = """
            {
              "status": "Returning Series",
              "first_air_date": "2023-05-05",
              "next_episode_to_air": null,
              "seasons": [
                {"season_number": 0, "air_date": "2027-01-01"},
                {"season_number": 3, "air_date": "2026-01-10"},
                {"season_number": 4, "air_date": "2027-09-12"}
              ]
            }
        """.trimIndent()
        val parsed = client.parseTmdbTvUpcoming(tmdbSeasonsFallback, todayIso = "2026-12-05")
        assertFalse(parsed.isEnded)
        assertEquals("2027-09-12", parsed.airDateIso)
        assertEquals(4, parsed.season)

        val tmdbEnded = """
            {
              "status": "Ended",
              "first_air_date": "2018-01-01",
              "next_episode_to_air": null
            }
        """.trimIndent()
        val endedParsed = client.parseTmdbTvUpcoming(tmdbEnded, todayIso = "2026-12-05")
        assertTrue(endedParsed.isEnded)
        assertEquals(null, endedParsed.airDateIso)
    }

    @Test
    fun sortsUpcomingChronologicallyAndPushesTbaToEnd() {
        val items = listOf(
            dev.couchplay.shared.model.MediaItem(
                id = "a", sourceId = "simkl", type = dev.couchplay.shared.model.MediaType.MOVIE,
                title = "TBA Movie", year = 2028, releaseDate = null, isUnreleased = true,
            ),
            dev.couchplay.shared.model.MediaItem(
                id = "b", sourceId = "simkl", type = dev.couchplay.shared.model.MediaType.SERIES,
                title = "Far Show", year = 2027, releaseDate = "2027-08-15", isNewSeason = true,
            ),
            dev.couchplay.shared.model.MediaItem(
                id = "c", sourceId = "simkl", type = dev.couchplay.shared.model.MediaType.MOVIE,
                title = "Soon Movie", year = 2026, releaseDate = "2026-12-15", isUnreleased = true,
            ),
            dev.couchplay.shared.model.MediaItem(
                id = "d", sourceId = "simkl", type = dev.couchplay.shared.model.MediaType.SERIES,
                title = "Mid Show", year = 2027, releaseDate = "2027-01-10", isUnreleased = true,
            ),
        )
        val withTbaAtEnd = SimklClient.sortUpcomingChronologically(items, excludeMissingDates = false)
        assertEquals(listOf("Soon Movie", "Mid Show", "Far Show", "TBA Movie"), withTbaAtEnd.map { it.title })

        val withoutTba = SimklClient.sortUpcomingChronologically(items, excludeMissingDates = true)
        assertEquals(listOf("Soon Movie", "Mid Show", "Far Show"), withoutTba.map { it.title })
    }

    @Test
    fun sanitizesClientIdAndParsesV2AndV1PinSessions() {
        assertEquals(
            "abc123def456",
            SimklClient.sanitizeClientId("  abc123\ndef456\t\u200B\uFEFF "),
        )

        val v2Json = """
            {
              "device_code": "dev_opaque_123",
              "user_code": "EKZP-XDGX",
              "verification_uri": "https://simkl.com/pin",
              "verification_uri_complete": "https://simkl.com/pin?user_code=EKZP-XDGX",
              "expires_in": 900,
              "interval": 5
            }
        """.trimIndent()
        val v2 = client.parseV2DeviceAuthResponse(200, v2Json, nowMs = 1_000_000L)
        assertEquals("", v2.error)
        assertFalse(v2.isLegacyV1)
        assertEquals("EKZP-XDGX", v2.userCode)
        assertEquals(9, v2.userCode.length)
        assertEquals("https://simkl.com/pin", v2.verificationUri)
        assertEquals("https://simkl.com/pin?user_code=EKZP-XDGX", v2.verificationUriComplete)
        assertEquals("https://simkl.com/pin?user_code=EKZP-XDGX", v2.qrTargetUrl)
        assertEquals(1_900_000L, v2.expiresAtMs)

        // Legacy V1 fallback parsing
        val v1Json = """
            {
              "result": "OK",
              "device_code": "legacy_code",
              "user_code": "AB12C",
              "verification_url": "https://simkl.com/pin",
              "expires_in": 900,
              "interval": 5
            }
        """.trimIndent()
        val v1 = client.parseV1PinInitResponse(200, v1Json, nowMs = 2_000_000L)
        assertEquals("", v1.error)
        assertTrue(v1.isLegacyV1)
        assertEquals("AB12C", v1.userCode)
        assertEquals("https://simkl.com/pin", v1.verificationUri)
        assertEquals("https://simkl.com/pin/AB12C", v1.qrTargetUrl)

        val v1Pending = client.parseV1PinPollResponse(200, """{"result":"KO","message":"Authorization pending"}""")
        assertEquals(SimklPollStatus.PENDING, v1Pending.status)

        val v1Ok = client.parseV1PinPollResponse(200, """{"result":"OK","access_token":"simkl_v1_tok"}""")
        assertEquals(SimklPollStatus.SUCCESS, v1Ok.status)
        assertEquals("simkl_v1_tok", v1Ok.accessToken)
        assertEquals(0L, v1Ok.expiresInSec)

        // Actionable error when user created a V2 Web/Browser app instead of TV/Device
        val wrongTypeMsg = client.formatPinAuthError(
            v2Code = 400,
            v2Body = """{"error":"unauthorized_client","error_description":"Device flow not enabled"}""",
            v1Code = 400,
            v1Body = """{"error":"unauthorized_client","message":"This client_id is an OAuth 2.0 app: use POST /oauth2/device instead of /oauth/pin"}""",
        )
        assertTrue(wrongTypeMsg.contains("TV, devices & command line"))

        // Actionable error when Client ID is unknown
        val invalidIdMsg = client.formatPinAuthError(
            v2Code = 401,
            v2Body = """{"error":"invalid_client","error_description":"Unknown or missing client_id"}""",
            v1Code = 412,
            v1Body = """{"error":"client_id_failed","message":"Your client_id is wrong."}""",
        )
        assertTrue(invalidIdMsg.contains("Client ID"))
    }

    @Test
    fun filtersOutFutureWatchlistReleaseAlertsFromNotificationInbox() {
        val releasedItem = dev.couchplay.shared.model.MediaItem(
            id = "tt1111111",
            sourceId = "src_tmdb",
            type = dev.couchplay.shared.model.MediaType.SERIES,
            title = "Released Today Show",
            imdbId = "tt1111111",
        )
        val futureItem = dev.couchplay.shared.model.MediaItem(
            id = "tt2222222",
            sourceId = "src_tmdb",
            type = dev.couchplay.shared.model.MediaType.SERIES,
            title = "Future January Show",
            imdbId = "tt2222222",
            releaseDate = "2027-01-22",
            isUnreleased = true,
        )
        val alerts = listOf(
            SimklReleaseNotification(
                id = "rel_now",
                mediaItem = releasedItem,
                title = releasedItem.title,
                subtitle = "S2 · E01",
                airDateIso = "2026-12-21",
                airDateLabel = "Aired Today",
                isReleased = true,
            ),
            SimklReleaseNotification(
                id = "rel_future",
                mediaItem = futureItem,
                title = futureItem.title,
                subtitle = "S1 · E01",
                airDateIso = "2027-01-22",
                airDateLabel = "Airs Jan 22",
                isReleased = false,
            ),
        )
        val inboxAlerts = dev.couchplay.shared.ui.filterReleasedSimklAlerts(alerts, todayIso = "2026-12-21")
        assertEquals(1, inboxAlerts.size)
        assertEquals("Released Today Show", inboxAlerts[0].title)
    }

    @Test
    fun hiddenCatalogRegistryAndFutureUnreleasedFilterBlockHelldiversAndDynamicRules() {
        try {
            val helldivers = dev.couchplay.shared.model.MediaItem(
                id = "tmdb:999888",
                sourceId = "src_tmdb",
                type = dev.couchplay.shared.model.MediaType.MOVIE,
                title = "Helldivers",
                year = 2028,
            )
            val releasedMovie = dev.couchplay.shared.model.MediaItem(
                id = "tmdb:157336",
                sourceId = "src_tmdb",
                type = dev.couchplay.shared.model.MediaType.MOVIE,
                title = "Interstellar",
                year = 2014,
                tmdbId = "157336",
            )
            assertTrue(dev.couchplay.shared.model.HiddenCatalogRegistry.matches(helldivers))
            assertTrue(dev.couchplay.shared.model.isFutureUnreleasedTestBridge(helldivers, "2026-12-21"))
            assertFalse(dev.couchplay.shared.model.HiddenCatalogRegistry.matches(releasedMovie))

            dev.couchplay.shared.model.HiddenCatalogRegistry.updateDynamicRules(
                listOf(
                    dev.couchplay.shared.model.HiddenCatalogRule(
                        id = "hid_test",
                        tmdbId = "157336",
                        title = "",
                    ),
                ),
            )
            assertTrue(dev.couchplay.shared.model.HiddenCatalogRegistry.matches(releasedMovie))
        } finally {
            dev.couchplay.shared.model.HiddenCatalogRegistry.updateDynamicRules(emptyList())
        }
    }

    @Test
    fun parsesSimklListUrlsAndCustomListPayloads() {
        assertEquals(
            10647L to "https://simkl.com/list/10647",
            SimklClient.parseSimklListInput("10647"),
        )
        assertEquals(
            98765L to "https://simkl.com/555/list/98765/best-sci-fi",
            SimklClient.parseSimklListInput("https://simkl.com/555/list/98765/best-sci-fi?sort=rank"),
        )
        assertEquals(
            4321L to "https://simkl.com/lists/4321",
            SimklClient.parseSimklListInput("https://simkl.com/lists/4321/"),
        )
        assertEquals(
            777L to "https://simkl.com/list/777",
            SimklClient.parseSimklListInput("https://api.simkl.com/lists/777"),
        )
        assertEquals(null, SimklClient.parseSimklListInput("not-a-list"))

        val userListsJson = """
            {
              "lists": [
                {
                  "id": 100,
                  "name": "Favorite Movies",
                  "type": "favorite",
                  "media_type": "movies",
                  "items_count": 5
                },
                {
                  "id": 200,
                  "name": "Cyberpunk Classics",
                  "type": "custom",
                  "description": "Neon futures",
                  "media_type": "movies",
                  "items_count": 12,
                  "slug": "cyberpunk-classics",
                  "top_items": [
                    {"type": "movie", "poster": "11/blade", "ids": {"simkl": 1}}
                  ]
                }
              ]
            }
        """.trimIndent()
        val parsedDescriptors = client.parseUserCustomListDescriptors(userListsJson)
        assertEquals(1, parsedDescriptors.size)
        assertEquals(200L, parsedDescriptors[0].id)
        assertEquals("Cyberpunk Classics", parsedDescriptors[0].name)
        assertEquals(12, parsedDescriptors[0].itemsCount)
        assertEquals(listOf("https://simkl.in/posters/11/blade_m.jpg"), parsedDescriptors[0].previewPosters)

        val pageJson = """
            {
              "list": {
                "id": 200,
                "name": "Cyberpunk Classics",
                "items_count": 2,
                "user": {"name": "Didier"}
              },
              "items": [
                {"position": 2, "type": "movie", "title": "Akira", "year": 1988, "ids": {"simkl": 10, "imdb": "tt0094625"}},
                {"position": 1, "type": "movie", "title": "Blade Runner", "year": 1982, "ids": {"simkl": 11, "imdb": "tt0083658"}}
              ]
            }
        """.trimIndent()
        val parsedPage = client.parseCustomListPageJson(pageJson, listId = 200L)
        assertFalse(parsedPage.isPremiumBlocked)
        assertEquals("Didier", parsedPage.authorName)
        assertEquals(2, parsedPage.items.size)
        assertEquals("Blade Runner", parsedPage.items.sortedBy { it.first }[0].second.title)

        val blockedPage = client.parseCustomListPageJson("""{"error":"premium_only"}""", listId = 200L)
        assertTrue(blockedPage.isPremiumBlocked)
    }

    @Test
    fun parsesAndSortsWatchedItemsByLastWatchedAtDescending() {
        val unifiedJson = """
            {
              "movies": [
                {
                  "status": "completed",
                  "last_watched_at": "2026-10-05T20:00:00Z",
                  "movie": {"title": "Older Movie", "year": 2020, "ids": {"simkl": 1, "imdb": "tt0000001"}}
                },
                {
                  "status": "completed",
                  "last_watched_at": "2026-12-20T22:30:00Z",
                  "movie": {"title": "Newest Movie", "year": 2024, "ids": {"simkl": 2, "imdb": "tt0000002"}}
                },
                {
                  "status": "completed",
                  "movie": {"title": "Missing Timestamp", "year": 2025, "ids": {"simkl": 3, "imdb": "tt0000003"}}
                }
              ],
              "shows": [
                {
                  "status": "completed",
                  "seasons": [
                    {"number": 1, "episodes": [{"number": 1, "watched_at": "2026-12-18T18:00:00Z"}]}
                  ],
                  "show": {"title": "Middle Show", "year": 2022, "ids": {"simkl": 4, "imdb": "tt0000004"}}
                }
              ]
            }
        """.trimIndent()
        val result = client.parseUnifiedAllItemsJson(unifiedJson)
        assertTrue(result.success)
        assertEquals(
            listOf("Newest Movie", "Middle Show", "Older Movie", "Missing Timestamp"),
            result.library.watched.map { it.title },
        )
        assertEquals("2026-12-20T22:30:00Z", result.library.watched[0].lastWatchedAt)
        assertEquals("2026-12-18T18:00:00Z", result.library.watched[1].lastWatchedAt)
    }

    @Test
    fun parsesOfficialSimklV2CustomListObjectDescriptionAndCounts() {
        val officialUserListsJson = """
            {
              "pagination": { "page": 1, "limit": 50, "total_items": 4, "total_pages": 1 },
              "lists": [
                {
                  "id": 216322,
                  "name": "TV Show Private list",
                  "slug": "tv-show-private-list",
                  "description": { "short": null, "full": null },
                  "media_type": "tv",
                  "type": "regular",
                  "role": "owner",
                  "user": { "id": 8199460, "name": "testweek" },
                  "counts": { "items": 8, "likes": 0, "followers": 0, "comments": 0 },
                  "top_items": [
                    { "title": "Severance", "poster": "12/34abc", "ids": { "imdb": "tt11280740" } }
                  ]
                },
                {
                  "id": 216323,
                  "name": "Followed Sci-Fi",
                  "slug": "followed-sci-fi",
                  "description": { "short": "Best sci-fi picks", "full": "Longer text" },
                  "media_type": "movies",
                  "type": "regular",
                  "role": "follower",
                  "user": { "id": 999, "name": "Curator" },
                  "counts": { "items": 24 }
                },
                {
                  "id": 216324,
                  "name": "Shared Watchlist",
                  "description": "Legacy plain description",
                  "media_type": "movies",
                  "type": "regular",
                  "role": "collaborator",
                  "counts": { "items": 5 }
                },
                {
                  "id": 216325,
                  "name": "My Favorites",
                  "description": { "short": null, "full": null },
                  "type": "favorite",
                  "counts": { "items": 10 }
                }
              ]
            }
        """.trimIndent()
        val parsed = client.parseUserCustomListDescriptors(officialUserListsJson)
        assertEquals(3, parsed.size)
        assertEquals("TV Show Private list", parsed[0].name)
        assertEquals("", parsed[0].description)
        assertEquals(8, parsed[0].itemsCount)
        assertTrue(parsed[0].isOwnedByUser)
        assertEquals(listOf("https://simkl.in/posters/12/34abc_m.jpg"), parsed[0].previewPosters)

        assertEquals("Followed Sci-Fi", parsed[1].name)
        assertEquals("Best sci-fi picks", parsed[1].description)
        assertEquals(24, parsed[1].itemsCount)
        assertFalse(parsed[1].isOwnedByUser)
        assertEquals("Curator", parsed[1].authorName)

        assertEquals("Shared Watchlist", parsed[2].name)
        assertEquals("Legacy plain description", parsed[2].description)
        assertEquals(5, parsed[2].itemsCount)

        val officialListPage = """
            {
              "id": 216322,
              "name": "TV Show Private list",
              "description": { "short": "Short desc", "full": null },
              "media_type": "tv",
              "counts": { "items": 1 },
              "pagination": { "page": 1, "limit": 50, "total_items": 1, "total_pages": 1 },
              "items": [
                { "title": "Severance", "year": 2022, "type": "tv", "user_position": 1, "ids": { "simkl_id": 123, "imdb": "tt11280740" } }
              ]
            }
        """.trimIndent()
        val page = client.parseCustomListPageJson(officialListPage, listId = 216322L)
        assertFalse(page.isPremiumBlocked)
        assertEquals("Short desc", page.description)
        assertEquals(1, page.itemsCount)
        assertEquals(1, page.items.size)
        assertEquals("Severance", page.items[0].second.title)
    }

    @Test
    fun parsesCreateCustomListResponseAndBuildsCustomListItemPayload() {
        val wrapped = """
            {
              "list": {
                "id": 239040,
                "name": "Sci-Fi Classics",
                "description": { "short": "Best picks", "full": null },
                "counts": { "items": 0 },
                "updated_at": "2026-12-25T02:00:00Z"
              }
            }
        """.trimIndent()
        val parsedWrapped = client.parseCreateCustomListResponse(wrapped, fallbackName = "Fallback")
        assertNotNull(parsedWrapped)
        assertEquals(239040L, parsedWrapped.id)
        assertEquals("Sci-Fi Classics", parsedWrapped.name)
        assertEquals("Best picks", parsedWrapped.description)
        assertTrue(parsedWrapped.isOwnedByUser)

        val flat = """{"id": 99123, "name": "Weekend Watch"}"""
        val parsedFlat = client.parseCreateCustomListResponse(flat, fallbackName = "Fallback", fallbackDescription = "Desc")
        assertNotNull(parsedFlat)
        assertEquals(99123L, parsedFlat.id)
        assertEquals("Weekend Watch", parsedFlat.name)
        assertEquals("Desc", parsedFlat.description)

        val moviePayload = client.buildItemSyncPayloadJson(
            item = MediaItem(
                id = "tt0133093",
                sourceId = "tmdb",
                type = MediaType.MOVIE,
                title = "The Matrix",
                year = 1999,
                imdbId = "tt0133093",
                tmdbId = "603",
            ),
            resolvedSimklId = 472214L,
        )
        assertTrue(moviePayload.contains("\"movies\""))
        assertTrue(moviePayload.contains("\"simkl\":472214"))
        assertTrue(moviePayload.contains("\"imdb\":\"tt0133093\""))
        assertTrue(moviePayload.contains("\"tmdb\":603"))
    }

    @Test
    fun buildsWholeShowHistoryPayloadWithoutSeasons() {
        val wholeShow = SimklCandidate(
            simklId = 8888L,
            isShow = true,
            title = "Breaking Bad",
            season = 0,
            episode = 0,
        )
        val parsed = Json.parseToJsonElement(
            client.buildHistoryPayloadJson(wholeShow, "2026-12-25T10:00:00Z"),
        ).jsonObject
        assertFalse(parsed.containsKey("movies"))
        val show = parsed["shows"]!!.jsonArray[0].jsonObject
        assertEquals("8888", show["ids"]!!.jsonObject["simkl"]!!.jsonPrimitive.content)
        assertEquals("2026-12-25T10:00:00Z", show["watched_at"]!!.jsonPrimitive.content)
        assertFalse(show.containsKey("seasons"))
    }

    @Test
    fun buildsWholeShowHistoryPayloadUsingTmdbFallbackIdsWhenSimklIdMissing() {
        val invasion = SimklCandidate(
            simklId = 0L,
            isShow = true,
            title = "Invasion",
            year = 2021,
            season = 0,
            episode = 0,
            tmdbId = "96777",
        )
        val parsed = Json.parseToJsonElement(
            client.buildHistoryPayloadJson(invasion, "2026-12-25T12:00:00Z"),
        ).jsonObject
        val show = parsed["shows"]!!.jsonArray[0].jsonObject
        assertEquals("Invasion", show["title"]!!.jsonPrimitive.content)
        assertEquals(2021, show["year"]!!.jsonPrimitive.content.toInt())
        val ids = show["ids"]!!.jsonObject
        assertFalse(ids.containsKey("simkl"))
        assertEquals("96777", ids["tmdb"]!!.jsonPrimitive.content)
        assertEquals("2026-12-25T12:00:00Z", show["watched_at"]!!.jsonPrimitive.content)
        assertFalse(show.containsKey("seasons"))
        assertEquals("tv:tmdb:96777", invasion.dedupeKey())
    }

    @Test
    fun resolveCandidateUsesTmdbIdWithoutNetworkPreSearch() = kotlinx.coroutines.test.runTest {
        val item = dev.couchplay.shared.model.MediaItem(
            id = "tmdb:96777",
            sourceId = "src_tmdb",
            type = dev.couchplay.shared.model.MediaType.SERIES,
            title = "Invasion",
            year = 2021,
            tmdbId = "96777",
        )
        val cand = client.resolveCandidate(
            clientId = "",
            accessToken = "",
            item = item,
            season = 0,
            episode = 0,
            episodeTitle = "",
            watchingCache = emptyList(),
        )
        assertNotNull(cand)
        assertEquals(0L, cand.simklId)
        assertEquals("96777", cand.tmdbId)
        assertEquals("Invasion", cand.title)
        assertEquals(2021, cand.year)
        assertTrue(cand.isShow)
    }

    @Test
    fun simklSyncCooldownsProtectApiQuota() {
        assertEquals(15L * 60L * 1000L, SimklManager.AUTO_SYNC_COOLDOWN_MS)
        assertEquals(60L * 60L * 1000L, SimklManager.LISTS_SYNC_COOLDOWN_MS)
        assertEquals(12L * 60L * 60L * 1000L, SimklManager.RECS_REFRESH_TTL_MS)
    }

    @Test
    fun buildsBatchHistoryPayloadWithMoviesWholeShowsAndEpisodes() {
        val payload = client.buildBatchHistoryPayloadJson(
            movies = listOf(
                LocalWatchedMovieSync(
                    title = "Inception",
                    imdbId = "tt1375666",
                    tmdbId = 27205L,
                    watchedAtIso = "2026-12-20T20:00:00Z",
                ),
            ),
            shows = listOf(
                LocalWatchedShowSync(
                    title = "Dark",
                    imdbId = "tt5753856",
                    markWholeShow = true,
                    watchedAtIso = "2026-12-21T20:00:00Z",
                ),
                LocalWatchedShowSync(
                    title = "Severance",
                    simklId = 4242L,
                    tmdbId = 95396L,
                    markWholeShow = false,
                    watchedAtIso = "2026-12-22T20:00:00Z",
                    episodes = listOf(
                        LocalWatchedEpisodeSync(season = 2, episode = 2, watchedAtIso = "2026-12-22T19:00:00Z"),
                        LocalWatchedEpisodeSync(season = 1, episode = 3, watchedAtIso = "2026-12-22T18:00:00Z"),
                        LocalWatchedEpisodeSync(season = 1, episode = 1, watchedAtIso = "2026-12-22T17:00:00Z"),
                    ),
                ),
            ),
        )
        val root = Json.parseToJsonElement(payload).jsonObject
        val mv = root["movies"]!!.jsonArray[0].jsonObject
        assertEquals("tt1375666", mv["ids"]!!.jsonObject["imdb"]!!.jsonPrimitive.content)
        assertEquals("27205", mv["ids"]!!.jsonObject["tmdb"]!!.jsonPrimitive.content)
        assertEquals("2026-12-20T20:00:00Z", mv["watched_at"]!!.jsonPrimitive.content)

        val shows = root["shows"]!!.jsonArray
        val dark = shows[0].jsonObject
        assertEquals("tt5753856", dark["ids"]!!.jsonObject["imdb"]!!.jsonPrimitive.content)
        assertEquals("2026-12-21T20:00:00Z", dark["watched_at"]!!.jsonPrimitive.content)
        assertFalse(dark.containsKey("seasons"))

        val sev = shows[1].jsonObject
        assertEquals("4242", sev["ids"]!!.jsonObject["simkl"]!!.jsonPrimitive.content)
        assertEquals("95396", sev["ids"]!!.jsonObject["tmdb"]!!.jsonPrimitive.content)
        val seasons = sev["seasons"]!!.jsonArray
        assertEquals("1", seasons[0].jsonObject["number"]!!.jsonPrimitive.content)
        val s1Eps = seasons[0].jsonObject["episodes"]!!.jsonArray
        assertEquals("1", s1Eps[0].jsonObject["number"]!!.jsonPrimitive.content)
        assertEquals("3", s1Eps[1].jsonObject["number"]!!.jsonPrimitive.content)
        assertEquals("2", seasons[1].jsonObject["number"]!!.jsonPrimitive.content)
    }

    @Test
    fun collectUnpushedLocalWatchedFiltersSimklAndActiveRewatches() {
        val simklIndex = WatchedIndex.fromRecords(
            records = listOf(
                WatchedTitleRecord(type = MediaType.MOVIE, title = "Already Watched Movie", imdbId = "tt1111111"),
                WatchedTitleRecord(type = MediaType.SERIES, title = "Already Watched Show", imdbId = "tt2222222"),
            ),
            showHistories = listOf(
                ShowWatchedHistory(
                    imdbId = "tt3333333",
                    title = "Partial Show",
                    watchedEpisodes = setOf(EpisodeKey(1, 1)),
                ),
            ),
        )
        val progress = listOf(
            // Already watched on Simkl -> skip
            WatchProgress(canonicalId = "tt1111111", mediaType = MediaType.MOVIE, title = "Already Watched Movie", completed = true),
            WatchProgress(canonicalId = "tt2222222", mediaType = MediaType.SERIES, title = "Already Watched Show", season = 0, episode = 0, completed = true),
            // New movie -> include
            WatchProgress(canonicalId = "tt4444444", mediaType = MediaType.MOVIE, title = "Pre-Simkl Movie", completed = true, imdbId = "tt4444444", updatedAtMs = 1_700_000_000_000L),
            // Whole show + episode rows -> collapse to markWholeShow = true
            WatchProgress(canonicalId = "tt5555555", mediaType = MediaType.SERIES, title = "Whole Show", season = 0, episode = 0, completed = true, imdbId = "tt5555555", updatedAtMs = 1_700_000_001_000L),
            WatchProgress(canonicalId = "tt5555555", mediaType = MediaType.SERIES, title = "Whole Show", season = 1, episode = 1, completed = true, imdbId = "tt5555555", updatedAtMs = 1_700_000_000_500L),
            // Partial show: S1E1 already on Simkl, S1E2 unwatched -> include only S1E2
            WatchProgress(canonicalId = "tt3333333", mediaType = MediaType.SERIES, title = "Partial Show", season = 1, episode = 1, completed = true, imdbId = "tt3333333"),
            WatchProgress(canonicalId = "tt3333333", mediaType = MediaType.SERIES, title = "Partial Show", season = 1, episode = 2, completed = true, imdbId = "tt3333333", updatedAtMs = 1_700_000_002_000L),
            // Active uncompleted rewatch -> exclude
            WatchProgress(canonicalId = "tt6666666", mediaType = MediaType.MOVIE, title = "Rewatching", completed = false, previouslyWatched = true, isRewatch = true),
            // Live sports -> exclude
            WatchProgress(canonicalId = "live_sports_nhl_123", mediaType = MediaType.MOVIE, title = "NHL Game", completed = true),
        )

        val (movies, shows) = SimklManager.collectUnpushedLocalWatched(progress, simklIndex)
        assertEquals(listOf("Pre-Simkl Movie"), movies.map { it.title })
        assertEquals(2, shows.size)
        val whole = shows.first { it.title == "Whole Show" }
        assertTrue(whole.markWholeShow)
        val partial = shows.first { it.title == "Partial Show" }
        assertFalse(partial.markWholeShow)
        assertEquals(listOf(1 to 2), partial.episodes.map { it.season to it.episode })
    }

    @Test
    fun parseActivitiesJsonAndChangeDetection() {
        val activitiesJson = """
            {
              "all": "2026-12-25T10:00:00Z",
              "settings": { "all": "2026-12-01T00:00:00Z" },
              "tv_shows": { "all": "2026-12-25T09:00:00Z", "removed_from_list": "2026-12-20T00:00:00Z" },
              "anime": { "all": null, "removed_from_list": null },
              "movies": { "all": "2026-12-24T12:00:00Z", "removed_from_list": "2026-12-10T00:00:00Z" },
              "custom_lists": {
                "lists": {
                  "all": "2026-12-22T00:00:00Z",
                  "regular": "2026-12-22T00:00:00Z",
                  "favorites": "2026-12-21T00:00:00Z"
                }
              }
            }
        """.trimIndent()
        val snap = client.parseActivitiesJson(activitiesJson)
        assertFalse(snap.isEmpty)
        assertEquals("2026-12-25T10:00:00Z", snap.all)
        assertEquals("2026-12-01T00:00:00Z", snap.settingsAll)
        assertEquals("2026-12-25T09:00:00Z", snap.tvShowsAll)
        assertEquals("2026-12-20T00:00:00Z", snap.tvShowsRemoved)
        assertEquals("", snap.animeAll)
        assertEquals("2026-12-22T00:00:00Z", snap.customListsRegular)
        assertEquals("2026-12-21T00:00:00Z", snap.customListsFavorites)

        // Identical snapshot -> nothing moved
        assertFalse(snap.hasWatchlistChangesSince(snap))
        assertFalse(snap.hasRemovedItemsSince(snap))
        assertFalse(snap.hasFavoritesChangedSince(snap))
        assertFalse(snap.hasCustomListsChangedSince(snap))
        assertFalse(snap.hasSettingsChangedSince(snap))

        // Only tv_shows.all moved
        val tvMoved = snap.copy(all = "2026-12-25T11:00:00Z", tvShowsAll = "2026-12-25T11:00:00Z")
        assertTrue(tvMoved.hasWatchlistChangesSince(snap))
        assertFalse(tvMoved.hasRemovedItemsSince(snap))
        assertFalse(tvMoved.hasFavoritesChangedSince(snap))
        assertFalse(tvMoved.hasCustomListsChangedSince(snap))
        assertFalse(tvMoved.hasSettingsChangedSince(snap))

        // Only movies.removed_from_list moved
        val movieRemoved = snap.copy(moviesRemoved = "2026-12-25T12:00:00Z")
        assertTrue(movieRemoved.hasWatchlistChangesSince(snap))
        assertTrue(movieRemoved.hasRemovedItemsSince(snap))
        assertFalse(movieRemoved.hasFavoritesChangedSince(snap))
        assertFalse(movieRemoved.hasCustomListsChangedSince(snap))

        // Only favorites moved
        val favMoved = snap.copy(customListsFavorites = "2026-12-25T13:00:00Z")
        assertFalse(favMoved.hasWatchlistChangesSince(snap))
        assertTrue(favMoved.hasFavoritesChangedSince(snap))
        assertFalse(favMoved.hasCustomListsChangedSince(snap))

        // Only regular custom lists moved
        val listMoved = snap.copy(customListsRegular = "2026-12-25T14:00:00Z")
        assertFalse(listMoved.hasWatchlistChangesSince(snap))
        assertFalse(listMoved.hasFavoritesChangedSince(snap))
        assertTrue(listMoved.hasCustomListsChangedSince(snap))

        // Only settings moved
        val settingsMoved = snap.copy(settingsAll = "2026-12-25T15:00:00Z")
        assertFalse(settingsMoved.hasWatchlistChangesSince(snap))
        assertTrue(settingsMoved.hasSettingsChangedSince(snap))
    }

    @Test
    fun mergeUnifiedDeltaAndPruneDeletedSimklIds() {
        val prevMovieWatchlist = MediaItem(
            id = "tt1000001",
            sourceId = "simkl",
            type = MediaType.MOVIE,
            title = "Move Me To Watched",
            imdbId = "tt1000001",
            simklId = 101L,
        )
        val prevMovieDropped = MediaItem(
            id = "tt1000002",
            sourceId = "simkl",
            type = MediaType.MOVIE,
            title = "Drop Me",
            imdbId = "tt1000002",
            simklId = 102L,
        )
        val prevUntouched = MediaItem(
            id = "tt1000003",
            sourceId = "simkl",
            type = MediaType.MOVIE,
            title = "Stay Put",
            imdbId = "tt1000003",
            simklId = 103L,
        )
        val prevOptimisticNoSimklId = MediaItem(
            id = "tmdb:999",
            sourceId = "tmdb",
            type = MediaType.MOVIE,
            title = "Optimistic Local",
            tmdbId = "999",
            simklId = null,
        )

        val deltaJson = """
            {
              "movies": [
                {
                  "status": "completed",
                  "last_watched_at": "2026-12-25T12:00:00Z",
                  "movie": { "title": "Move Me To Watched", "year": 2024, "ids": { "simkl": 101, "imdb": "tt1000001" } }
                },
                {
                  "status": "dropped",
                  "movie": { "title": "Drop Me", "year": 2023, "ids": { "simkl": 102, "imdb": "tt1000002" } }
                }
              ]
            }
        """.trimIndent()
        val delta = client.parseUnifiedAllItemsJson(deltaJson)
        assertTrue(delta.success)

        val merged = client.mergeUnifiedDelta(
            prevWatchingShows = emptyList(),
            prevPlanToWatch = SimklPlanToWatch(movies = listOf(prevMovieWatchlist, prevMovieDropped, prevUntouched)),
            prevLibrary = SimklLibraryBundle(
                watchlist = listOf(prevMovieWatchlist, prevMovieDropped, prevUntouched, prevOptimisticNoSimklId),
            ),
            prevShowHistories = emptyList(),
            delta = delta,
        )

        assertEquals(listOf("Move Me To Watched"), merged.library.watched.map { it.title })
        assertEquals(listOf("Optimistic Local", "Stay Put"), merged.library.watchlist.map { it.title }.sorted())
        assertEquals(listOf("Stay Put"), merged.planToWatch.movies.map { it.title })

        val pruned = client.pruneDeletedSimklIds(merged, validSimklIds = setOf(101L))
        assertEquals(listOf("Move Me To Watched"), pruned.library.watched.map { it.title })
        // 103 is removed; optimistic item with null simklId is preserved
        assertEquals(listOf("Optimistic Local"), pruned.library.watchlist.map { it.title })
        assertTrue(pruned.planToWatch.movies.isEmpty())
    }

    @Test
    fun simklHeadersProtectCloudflareCacheAndNormalizeParams() {
        assertTrue(SimklClient.isPublicCloudflareCachedSimklUrl("https://api.simkl.com/movies/123?extended=full"))
        assertTrue(SimklClient.isPublicCloudflareCachedSimklUrl("https://api.simkl.com/tv/episodes/456"))
        assertTrue(SimklClient.isPublicCloudflareCachedSimklUrl("https://api.simkl.com/anime/789"))
        assertTrue(SimklClient.isPublicCloudflareCachedSimklUrl("https://data.simkl.in/calendar/tv.json"))
        assertFalse(SimklClient.isPublicCloudflareCachedSimklUrl("https://api.simkl.com/sync/activities"))
        assertFalse(SimklClient.isPublicCloudflareCachedSimklUrl("https://api.simkl.com/sync/all-items/?extended=full"))
        assertFalse(SimklClient.isPublicCloudflareCachedSimklUrl("https://api.simkl.com/lists/user/123"))

        val normalized = SimklClient.normalizeSimklRequestUrl("https://api.simkl.com/sync/activities", "abc123")
        assertTrue(normalized.contains("client_id=abc123"))
        assertTrue(normalized.contains("app-name=andromeda"))
        assertTrue(normalized.contains("app-version=1.5"))

        val normalizedTwice = SimklClient.normalizeSimklRequestUrl(normalized, "abc123")
        assertEquals(normalized, normalizedTwice)

        assertTrue(SimklClient.isDailyQuotaLimit(429, """{"error":"user_limit_exceeded","code":429}"""))
        assertTrue(SimklClient.isDailyQuotaLimit(429, """{"error":"app_limit_exceeded","code":429}"""))
        assertFalse(SimklClient.isDailyQuotaLimit(429, """{"error":"rate_limit","code":429}"""))
        assertTrue(SimklClient.isWriteLockRateLimit(400, """{"error":"RATE_LIMIT","code":400}"""))
        assertFalse(SimklClient.isWriteLockRateLimit(429, """{"error":"RATE_LIMIT","code":429}"""))
    }
}
