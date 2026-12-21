package dev.couchplay.shared.data.storage

import dev.couchplay.shared.data.cloud.CloudProfileSnapshot
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.Episode
import dev.couchplay.shared.model.EpisodeKey
import dev.couchplay.shared.model.MediaDetail
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.Season
import dev.couchplay.shared.model.ShowProgressResolver
import dev.couchplay.shared.model.PlayerSettings
import dev.couchplay.shared.model.SimklProfileConfig
import dev.couchplay.shared.model.WatchProgress
import dev.couchplay.shared.platform.InMemoryFileStore
import dev.couchplay.shared.platform.InMemorySecretStore
import dev.couchplay.shared.platform.formatEpochDateTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LocalProfileStoreTest {

    @Test
    fun localSeriesSeedsNextAiredEpisodeAndKeepsWatchHistoryAfterDismissal() = runTest {
        val store = LocalProfileStore(InMemoryFileStore(), InMemorySecretStore())
        store.completeOnboardingProfile("Viewer", "#30D158", replaceInitialProfile = true)
        val watched = WatchProgress(
            canonicalId = "tmdb:100",
            mediaType = MediaType.SERIES,
            title = "Example Show",
            season = 1,
            episode = 3,
            completed = true,
        )
        store.upsertProgress(watched)
        store.upsertProgress(watched.copy(canonicalId = "tmdb:200", mediaType = MediaType.MOVIE))
        assertTrue(store.getContinueWatching().isEmpty())
        val seed = store.getContinueWatching(includeCompletedSeries = true).single()
        assertEquals(3, seed.episode)

        val future = Episode("s2e1", 2, 1, "Return", released = "2027-01-01")
        val detail = MediaDetail(
            item = MediaItem(id = "tmdb:100", sourceId = "tmdb", title = "Example Show", type = MediaType.SERIES),
            seasons = listOf(
                Season(0, "Specials", listOf(Episode("special", 0, 1, "Special"))),
                Season(1, "Season 1", listOf(Episode("s1e3", 1, 3, "Finale"))),
                Season(2, "Season 2", listOf(future)),
            ),
        )
        assertNull(ShowProgressResolver.nextAiredRegularEpisode(detail, EpisodeKey(1, 3), "2026-12-21"))
        assertEquals(future, ShowProgressResolver.nextAiredRegularEpisode(detail, EpisodeKey(1, 3), "2027-01-01"))
        assertNull(ShowProgressResolver.nextAiredRegularEpisode(detail, EpisodeKey(2, 1), "2027-01-01"))

        val inProgress = watched.copy(episode = 4, completed = false, positionMs = 200_000L, durationMs = 600_000L)
        store.upsertProgress(inProgress)
        assertEquals(4, store.getContinueWatching(includeCompletedSeries = true).single().episode)
        assertEquals(4, store.getContinueWatching().single().episode)

        store.updateUserPreferences(store.activeProfileState.value.preferences.copy(
            dismissedContinueWatching = mapOf(watched.canonicalId to Long.MAX_VALUE),
        ))
        assertTrue(store.getContinueWatching(includeCompletedSeries = true).isEmpty())
        assertTrue(store.getProgressFor(watched.canonicalId, 1, 3)?.completed == true)
    }

    @Test
    fun isolatesProgressAndSimklSettingsPerProfile() = runTest {
        val fileStore = InMemoryFileStore()
        val secrets = InMemorySecretStore()
        val store = LocalProfileStore(fileStore, secrets)

        assertTrue(store.allProfiles.value.isEmpty())
        assertEquals(LocalProfileStore.SIGNED_OUT_GUEST_ID, store.activeProfileState.value.profile.id)
        assertFalse(store.onboardingCompleted.value)
        assertFalse(store.activeProfileState.value.simkl.enabled)
        assertFalse(store.activeProfileState.value.sources.any { it.id == "src_demo" })

        // First-launch onboarding creates the first authenticated profile cleanly (no pre-seeded "Profile 1")
        val alex = store.completeOnboardingProfile("Alex", "#30D158", replaceInitialProfile = true)
        assertEquals("Alex", store.activeProfileState.value.profile.name)
        assertTrue(store.onboardingCompleted.value)
        assertEquals(1, store.allProfiles.value.size)

        store.upsertProgress(
            WatchProgress(
                canonicalId = "tt1254207",
                mediaType = MediaType.MOVIE,
                title = "Big Buck Bunny",
                positionMs = 240_000L,
                durationMs = 600_000L,
            ),
        )
        assertEquals(1, store.getContinueWatching().size)

        val friend = store.createProfile("Brother", "#30D158")
        assertEquals("Brother", store.activeProfileState.value.profile.name)
        assertEquals(0, store.getContinueWatching().size)
        assertFalse(store.activeProfileState.value.simkl.enabled)

        store.upsertProgress(
            WatchProgress(
                canonicalId = "tt_series_1",
                mediaType = MediaType.SERIES,
                title = "Show A",
                season = 1,
                episode = 1,
                positionMs = 200_000L,
                durationMs = 1_800_000L,
                updatedAtMs = 1000L,
            ),
        )
        store.upsertProgress(
            WatchProgress(
                canonicalId = "tt_series_1",
                mediaType = MediaType.SERIES,
                title = "Show A",
                season = 1,
                episode = 2,
                positionMs = 300_000L,
                durationMs = 1_800_000L,
                updatedAtMs = 2000L,
            ),
        )
        val cw = store.getContinueWatching()
        assertEquals(1, cw.size)
        assertEquals(2, cw[0].episode)

        store.switchProfile(alex.id)
        assertEquals("Big Buck Bunny", store.getContinueWatching().first().title)

        val reloaded = LocalProfileStore(fileStore, secrets)
        assertEquals(2, reloaded.allProfiles.value.size)
        assertTrue(reloaded.allProfiles.value.any { it.id == friend.id })
    }

    @Test
    fun migratesLegacyCinemetaToBuiltInTmdbAndPersistsCustomAvatar() = runTest {
        val legacyJson = """
            {
              "version": 1,
              "activeProfileId": "prof_owner",
              "profiles": [
                {
                  "profile": {
                    "id": "prof_owner",
                    "name": "Didier",
                    "avatarColorHex": "#FFAC30",
                    "isOwner": true
                  },
                  "sources": [
                    {
                      "id": "src_cinemeta",
                      "type": "STREMIO_ADDON",
                      "name": "Cinemeta (Movies & Series)",
                      "baseUrl": "https://v3-cinemeta.strem.io/manifest.json",
                      "enabled": true,
                      "priority": 10,
                      "sortOrder": 0
                    },
                    {
                      "id": "src_demo",
                      "type": "DEMO",
                      "name": "Demo Showcase (Playable)",
                      "baseUrl": "demo://local",
                      "enabled": true,
                      "priority": 90,
                      "sortOrder": 1
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val fileStore = InMemoryFileStore().apply { writeText(legacyJson) }
        val secrets = InMemorySecretStore()
        val store = LocalProfileStore(fileStore, secrets)

        val sources = store.activeProfileState.value.sources
        assertFalse(sources.any { it.id == "src_cinemeta" })
        assertFalse(sources.any { it.id == "src_demo" })
        assertTrue(store.onboardingCompleted.value)
        val tmdb = sources.firstOrNull { it.id == LocalProfileStore.BUILTIN_TMDB_SOURCE_ID }
        assertTrue(tmdb != null && tmdb.enabled)
        assertEquals(LocalProfileStore.BUILTIN_TMDB_URL, tmdb.baseUrl)

        // Built-in TMDB cannot be toggled off or removed
        store.toggleSource(LocalProfileStore.BUILTIN_TMDB_SOURCE_ID, false)
        store.removeSource(LocalProfileStore.BUILTIN_TMDB_SOURCE_ID)
        assertTrue(store.activeProfileState.value.sources.any { it.id == LocalProfileStore.BUILTIN_TMDB_SOURCE_ID && it.enabled })

        // Custom profile picture persists and clears cleanly
        store.updateProfileAvatar(
            profileId = "prof_owner",
            avatarColorHex = "#8AB4F8",
            avatarImagePath = "file:///tmp/avatar.png",
        )
        assertEquals("#8AB4F8", store.activeProfileState.value.profile.avatarColorHex)
        assertEquals("file:///tmp/avatar.png", store.activeProfileState.value.profile.avatarImagePath)

        val reloaded = LocalProfileStore(fileStore, secrets)
        assertEquals("file:///tmp/avatar.png", reloaded.activeProfileState.value.profile.avatarImagePath)

        reloaded.updateProfileAvatar(profileId = "prof_owner", clearImage = true)
        assertEquals(null, reloaded.activeProfileState.value.profile.avatarImagePath)
    }

    @Test
    fun restoresFullCloudViewerStateForReturningViewerAndFormatsTimestamps() = runTest {
        val fileStore = InMemoryFileStore()
        val secrets = InMemorySecretStore()
        val store = LocalProfileStore(fileStore, secrets)

        store.setCloudBaseUrl("andromeda-cloud.example.workers.dev/")
        assertEquals("https://andromeda-cloud.example.workers.dev", store.cloudBaseUrl.value)

        val snapshot = CloudProfileSnapshot(
            playerSettings = PlayerSettings(defaultSpeed = 1.25f, preferredAudioLang = "fra"),
            progress = listOf(
                WatchProgress(
                    canonicalId = "tt15239678",
                    mediaType = MediaType.MOVIE,
                    title = "Dune: Part Two",
                    positionMs = 300_000L,
                    durationMs = 900_000L,
                ),
            ),
            simkl = SimklProfileConfig(
                enabled = true,
                connected = true,
                clientIdStored = true,
                username = "alex_simkl",
            ),
        )

        val restored = store.upsertCloudViewerProfile(
            cloudUserId = "usr_alex_123",
            username = "Alex",
            avatarColorHex = "#30D158",
            avatarImageUrl = "https://example.com/alex.png",
            snapshot = snapshot,
            replaceInitialProfile = true,
        )

        assertEquals("Alex", restored.name)
        assertEquals("usr_alex_123", restored.cloudUserId)
        assertFalse(restored.isAdmin)
        assertFalse(restored.isOwner)
        assertTrue(store.onboardingCompleted.value)
        assertEquals(1.25f, store.activeProfileState.value.playerSettings.defaultSpeed)
        assertEquals("fra", store.activeProfileState.value.playerSettings.preferredAudioLang)
        assertEquals("alex_simkl", store.activeProfileState.value.simkl.username)
        assertEquals(1, store.getContinueWatching().size)
        assertEquals("Never", formatEpochDateTime(null))
        assertTrue(formatEpochDateTime(1764741234567L).contains("2025") || formatEpochDateTime(1764741234567L).contains("2026"))
    }

    @Test
    fun resetOnboardingAndPreserveAdminProfileWhenViewerSignsIn() = runTest {
        val fileStore = InMemoryFileStore()
        val secrets = InMemorySecretStore()
        val store = LocalProfileStore(fileStore, secrets)

        store.createProfile("Admin", "#8AB4F8")
        store.markActiveProfileAsAdmin(true)
        store.markOnboardingCompleted()
        assertTrue(store.onboardingCompleted.value)
        assertTrue(store.activeProfileState.value.profile.isAdmin)

        // Logging out resets onboardingCompleted without deleting the Admin profile
        store.resetOnboardingCompleted()
        assertFalse(store.onboardingCompleted.value)
        assertTrue(store.allProfiles.value.any { it.isAdmin && it.cloudUserId == null })

        // Even if replaceInitialProfile=true, an existing Admin profile is never overwritten by a viewer
        val viewer = store.upsertCloudViewerProfile(
            cloudUserId = "usr_viewer_1",
            username = "Sam",
            avatarColorHex = "#30D158",
            avatarImageUrl = null,
            snapshot = CloudProfileSnapshot(),
            replaceInitialProfile = true,
        )
        assertEquals(2, store.allProfiles.value.size)
        assertTrue(store.allProfiles.value.any { it.isAdmin && it.cloudUserId == null })
        assertFalse(viewer.isAdmin)
        assertEquals("usr_viewer_1", viewer.cloudUserId)

        // Reloading preserves both Admin and Viewer profiles
        val reloaded = LocalProfileStore(fileStore, secrets)
        assertEquals(2, reloaded.allProfiles.value.size)
        assertTrue(reloaded.allProfiles.value.any { it.isAdmin && it.cloudUserId == null })
    }

    @Test
    fun stripsLegacyUntouchedProfile1SeedAndEnforcesUnauthenticatedBoot() = runTest {
        val legacySeedJson = """
            {
              "version": 1,
              "activeProfileId": "prof_owner",
              "onboardingCompleted": true,
              "profiles": [
                {
                  "profile": {
                    "id": "prof_owner",
                    "name": "Profile 1",
                    "avatarColorHex": "#8AB4F8",
                    "isOwner": true,
                    "isAdmin": false
                  }
                }
              ]
            }
        """.trimIndent()
        val fileStore = InMemoryFileStore().apply { writeText(legacySeedJson) }
        val secrets = InMemorySecretStore()
        val store = LocalProfileStore(fileStore, secrets)

        assertTrue(store.allProfiles.value.isEmpty())
        assertEquals(LocalProfileStore.SIGNED_OUT_GUEST_ID, store.activeProfileState.value.profile.id)
        assertFalse(store.onboardingCompleted.value)
    }
}
