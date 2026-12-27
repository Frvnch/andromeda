package dev.couchplay.shared.data.simkl

import dev.couchplay.shared.data.storage.LocalProfileStore
import dev.couchplay.shared.model.*
import dev.couchplay.shared.platform.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.*

class SeriesTrackingTest {
    private val show = SimklWatchingShow(2140963, "Harry Potter", "harrypotter", 2026,
        lastSeason = 1, lastEpisode = 2, imdbId = "tt13918446", tmdbId = "224377",
        hasUnwatchedEpisodes = false, watchedEpisodesCount = 2)

    @Test
    fun caughtUpShowUsesExistingCalendarCacheWithoutResync() {
        val client = SimklClient()
        val item = show.toMediaItem()
        val key = client.upcomingCacheKey(item)
        val old = SimklUpcomingCacheEntry(key, 1000, "2027-01-03", 1, 3, isNewSeason = true)
        val upcoming = client.applyCachedUpcomingResolutions(
            listOf(SimklTrackedItem("watching", watchedEpisodes = 2, item = item)),
            mapOf(key to old), "2026-12-26", 2000,
        ).single()
        assertTrue(upcoming.isNewEpisode)
        assertFalse(upcoming.isNewSeason)
        assertFalse(upcoming.isUnreleased)
        val card = assertNotNull(show.continueWatchingItem(listOf(upcoming), "2026-12-26"))
        assertEquals("2027-01-03", card.releaseDate)
        assertEquals(3, card.upcomingEpisode)
        assertNull(show.continueWatchingItem(emptyList(), "2026-12-26"))
        val undated = assertNotNull(show.undatedSeasonItem(emptyList(), "2026-12-26"))
        assertTrue(undated.isNewSeason)
        assertNull(undated.releaseDate)
        assertNull(show.undatedSeasonItem(listOf(upcoming), "2026-12-26"))
        val premiere = upcoming.copy(isNewSeason = true, upcomingSeason = 2, upcomingEpisode = 1)
        assertNull(show.copy(hasUnwatchedEpisodes = true).continueWatchingItem(listOf(premiere), "2026-12-26"))
        assertEquals(1, show.continueWatchingItem(listOf(premiere), "2027-01-03")?.upcomingEpisode)
        assertEquals(false to true, client.classifyUpcomingEpisodeBadge(2, 1, true))
        assertEquals(false to false, client.classifyUpcomingEpisodeBadge(1, 3, true))
        assertEquals(false to false, client.classifyUpcomingEpisodeBadge(2, 3, true))
    }

    @Test
    fun aColdStartRestoresTheDatedEpisodeFromAnOlderCacheWithoutSyncing() {
        val profileFile = InMemoryFileStore()
        profileFile.writeText(Json.encodeToString(AppStoreRoot(activeProfileId = "p", profiles = listOf(
            ProfileDataState(UserProfile("p", "Viewer"), simkl = SimklProfileConfig(enabled = true, connected = true)),
        ))))
        val profile = LocalProfileStore(profileFile, InMemorySecretStore())
        val cache = InMemoryFileStore()
        val client = SimklClient()
        val key = client.upcomingCacheKey(show.toMediaItem())
        val nextDate = "2099-01-03"
        cache.writeText("""
            {
                "profileId": "p",
                "shows": [${Json.encodeToString(show)}],
                "upcomingCache": {
                    "$key": {
                        "key": "$key", "checkedAtMs": 1000,
                        "releaseDate": "$nextDate", "season": 1, "episode": 3
                    }
                }
            }
        """.trimIndent())

        val manager = SimklManager(profile, InMemorySecretStore(), cache, client)
        val restored = manager.libraryBundle.value.upcoming
        val card = assertNotNull(show.continueWatchingItem(restored, "2099-01-01"))
        assertEquals(nextDate, card.releaseDate)
        assertEquals(3, card.upcomingEpisode)
        assertNull(show.undatedSeasonItem(restored, "2099-01-01"))
        assertNull(show.copy(lastEpisode = 3).continueWatchingItem(
            client.restoreWatchingSchedule(
                listOf(show.copy(lastEpisode = 3)), emptyList(), emptyList(),
                mapOf(key to SimklUpcomingCacheEntry(key, 1000, nextDate, 1, 3)), "2099-01-01",
            ),
            "2099-01-01",
        ))
    }

    @Test
    fun firstTwoCheckmarksDoNotCompleteFutureEpisodes() {
        val detail = MediaDetail(show.toMediaItem(), listOf(Season(1, "Season 1", (1..3).map {
            Episode("e$it", 1, it, "Episode $it", released = if (it == 3) "2027-01-03" else "2026-12-26")
        })))
        val watched = setOf(EpisodeKey(1, 1), EpisodeKey(1, 2))
        val index = WatchedIndex(showHistories = listOf(ShowWatchedHistory(title = show.title, imdbId = show.imdbId,
            lastSeason = 1, lastEpisode = 2, watchedEpisodes = watched, allAiredCompleted = true)))
        fun resolve(today: String) = ShowProgressResolver.resolve(detail, emptyList(), index, todayIso = today, simklConnected = true)
        val before = resolve("2026-12-26")
        assertTrue(before.showWatchingBadge(true, true))
        assertEquals(watched, before.watchedEpisodeKeys)
        assertEquals("2027-01-03", before.targetAirDateIso)
        val after = resolve("2027-01-03")
        assertEquals(3, after.targetEpisode)
        assertFalse(after.isTargetUnreleased)
        assertEquals(watched, after.watchedEpisodeKeys)
        assertFalse(ShowProgressResolution(isFullyWatched = true, watchedEpisodeKeys = watched).showWatchingBadge(false, false))
    }

    @Test
    fun rateLimitKeepsTrackingAcrossRestartWithoutARequest() = runBlocking {
        val file = InMemoryFileStore()
        val store = PendingHistoryStore(file)
        val until = currentTimeMillis() + 900_000L
        val episode = SimklCandidate(show.simklId, true, show.title, season = 1, episode = 1, imdbId = show.imdbId)
        val first = PendingHistory("p", "user", episode, "original", 1000, until)
        store.enqueue(first)
        store.enqueue(first)
        val secrets = InMemorySecretStore()
        val local = InMemoryFileStore()
        local.writeText(Json.encodeToString(AppStoreRoot(activeProfileId = "p", profiles = listOf(
            ProfileDataState(UserProfile("p", "Viewer"), simkl = SimklProfileConfig(enabled = true, connected = true, username = "user"))
        ))))
        val repo = LocalProfileStore(local, secrets)
        val manager = SimklManager(repo, secrets, InMemoryFileStore(), pendingFile = file)
        val candidate = assertNotNull(manager.resolveForPrompt(show.toMediaItem(), 1, 2, "Second"))
        assertEquals(SimklMarkStatus.QUEUED_OFFLINE, manager.markWatched(candidate).status)
        assertTrue(manager.completedWatchedIndex.value.isEpisodeWatched(show.toMediaItem(), 1, 2))
        val restored = PendingHistoryStore(file)
        assertEquals(listOf(1, 2), restored.forProfile("p", "user").map { it.progress().episode })
        assertTrue(restored.forProfile("other", "user").isEmpty())
        assertTrue(restored.forProfile("p", "other").isEmpty())
        restored.acknowledge(first)
        assertEquals(2, PendingHistoryStore(file).forProfile("p", "user").single().progress().episode)
        assertEquals(900_000L, SimklClient.historyBackoffMs(429, "user_limit_exceeded", 1))
        assertEquals(3600_000L, SimklClient.historyBackoffMs(429, "", 3600))
    }
}
