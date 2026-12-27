package dev.couchplay.shared.data.simkl

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MovieRewatchTest {
    private val client = SimklClient()
    private val movie = """{"title":"Test Movie","ids":{"simkl":123,"imdb":"tt1234567"}}"""

    @Test
    fun canonicalMovieAndDistinctCompletedSessionsProduceTotalCount() {
        val original = """{"status":"completed","is_rewatch":false,"movie":$movie}"""
        fun session(id: Int, status: String = "completed") =
            """{"status":"completed","is_rewatch":true,"rewatch_id":$id,"rewatch_status":"$status","movie":$movie}"""
        val baseline = client.parseUnifiedAllItemsJson("""{"movies":[$original,${session(8)},${session(8)},${session(9, "closed")}]}""")
        val watched = baseline.library.watched.single()
        assertEquals(setOf(8L), watched.movieRewatchIds)
        val delta = client.parseUnifiedAllItemsJson("""{"movies":[${session(11)}]}""")
        val merged = client.mergeUnifiedDelta(emptyList(), SimklPlanToWatch(), baseline.library, emptyList(), delta)
        assertEquals(setOf(8L, 11L), merged.library.watched.single().movieRewatchIds)
    }

    @Test
    fun responseMustConfirmCompletedSessionAndManualDateSurvivesPayload() {
        fun response(status: String) = """{"added":{"statuses":[{"response":{"rewatch_id":42,"rewatch_status":"$status"}}]}}"""
        assertEquals(42L, client.parseMovieRewatchResult(response("completed")).confirmedRewatchId)
        assertFalse(client.parseMovieRewatchResult(response("too_soon")).isRewatch)
        assertEquals(SimklMarkStatus.ERROR, client.parseMovieRewatchResult(response("pro_required")).status)
        val candidate = SimklCandidate(simklId = 123, isShow = false, movieRewatchAtMs = 1L)
        val payload = client.buildHistoryPayloadJson(candidate, "2025-11-05T12:00:00Z")
        assertTrue(payload.contains("2025-11-05T12:00:00Z"))
        assertTrue(payload.contains("\"is_rewatch\":true"))
        assertFalse(candidate.dedupeKey() == candidate.copy(movieRewatchAtMs = 2L).dedupeKey())
    }

    @Test
    fun episodeRewatchGroupsBySessionAndOnlyCountsCompletedSeries() {
        val title = """{"title":"Test Show","ids":{"simkl":123,"imdb":"tt1234567"}}"""
        val early = """{"shows":[{"show":$title,"is_rewatch":true,"rewatch_id":14,"rewatch_status":"active","seasons":[{"number":1,"episodes":[{"number":1}]}]}]}"""
        val late = """{"shows":[{"show":$title,"is_rewatch":true,"rewatch_id":14,"rewatch_status":"completed","seasons":[{"number":1,"episodes":[{"number":2}]}]}]}"""
        val partial = client.parseUnifiedAllItemsJson(early).library.seriesRewatches
        val complete = client.parseUnifiedAllItemsJson(late).library.seriesRewatches
        assertEquals(0, partial.count { it.completed })
        val merged = mergeSeriesRewatches(partial, complete)
        assertEquals(1, merged.count { it.completed })
        assertEquals(setOf(1, 2), merged.single().episodes.map { it.episode }.toSet())

        val episode = SimklCandidate(simklId = 123, season = 1, episode = 2, episodeRewatchAtMs = 5L)
        val payload = client.buildHistoryPayloadJson(episode, "2025-11-05T12:00:00Z")
        assertTrue(payload.contains("\"is_rewatch\":true"))
        assertTrue(payload.contains("\"episodes\":[{\"number\":2"))
    }

    @Test
    fun fullShowRewatchSendsOneDatedShowWithEpisodesGroupedBySeason() {
        val date = "2026-12-25T12:00:00Z"
        val episodes = setOf(
            dev.couchplay.shared.model.EpisodeKey(1, 2),
            dev.couchplay.shared.model.EpisodeKey(1, 1),
            dev.couchplay.shared.model.EpisodeKey(2, 1),
        )
        val candidate = SimklCandidate(simklId = 123, episodeRewatchAtMs = 1798200000000L,
            seriesRewatchEpisodes = episodes)
        val payload = client.buildHistoryPayloadJson(candidate, date)
        assertEquals(
            """{"shows":[{"ids":{"simkl":123},"is_rewatch":true,"watched_at":"$date","seasons":[{"number":1,"episodes":[{"number":1,"watched_at":"$date"},{"number":2,"watched_at":"$date"}]},{"number":2,"episodes":[{"number":1,"watched_at":"$date"}]}]}]}""",
            payload,
        )
        val response = """{"added":{"statuses":[{"response":{"rewatch_id":14,"rewatch_status":"active"}}]}}"""
        assertFalse(client.parseMovieRewatchResult(response, episode = true).rewatchComplete)
        assertTrue(client.parseMovieRewatchResult(response.replace("active", "completed"), episode = true).rewatchComplete)
    }

    @Test
    @OptIn(kotlin.time.ExperimentalTime::class)
    fun fullShowRewatchRequiresFortyEightHoursFromLatestOriginalEpisode() {
        val last = "2026-12-26T05:32:41Z"
        val start = kotlin.time.Instant.parse(last).toEpochMilliseconds()
        val wait = 48 * 60 * 60 * 1000L
        assertTrue(seriesRewatchIsTooSoon(start + wait - 1, last))
        assertFalse(seriesRewatchIsTooSoon(start + wait, last))
        assertFalse(seriesRewatchIsTooSoon(start, null))
    }

    @Test
    fun noOpAndNestedTooSoonResponsesNeverIncreaseTheCount() {
        val client = SimklClient()
        val empty = client.parseMovieRewatchResult("""{"added":{"movies":0,"shows":0,"episodes":0}}""", episode = true)
        assertEquals(SimklMarkStatus.ERROR, empty.status)
        assertTrue(empty.message.contains("48 hours"))
        val denied = client.parseMovieRewatchResult(
            """{"added":{"episodes":0},"errors":[{"response":{"rewatch_status":"too_soon","rewatch_id":12}}]}""",
            episode = true,
        )
        assertTrue(denied.rewatchTooSoon)
        assertEquals(null, denied.confirmedRewatchId)
    }

}
