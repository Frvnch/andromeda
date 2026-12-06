package dev.couchplay.shared

import dev.couchplay.shared.data.cloud.CloudProfileSnapshot
import dev.couchplay.shared.data.simkl.SimklClient
import dev.couchplay.shared.data.sources.BrandKind
import dev.couchplay.shared.data.sources.BrandMediaFilter
import dev.couchplay.shared.data.sources.DiscoverSortOption
import dev.couchplay.shared.data.sources.StreamMetadataParser
import dev.couchplay.shared.data.sources.TmdbCatalogProvider
import dev.couchplay.shared.data.sources.TorBoxProvider
import dev.couchplay.shared.data.storage.LocalProfileStore
import dev.couchplay.shared.model.ContentCategory
import dev.couchplay.shared.model.MediaSourceConfig
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.PlayerSettings
import dev.couchplay.shared.model.SimklProfileConfig
import dev.couchplay.shared.model.SourceType
import dev.couchplay.shared.model.StreamSource
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.model.WatchProgress
import dev.couchplay.shared.platform.KeyValueSecretStore
import dev.couchplay.shared.platform.TextFileStore
import dev.couchplay.shared.ui.components.BrandLogoAssets
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SixFixesVerificationTest {

    private class MemFileStore : TextFileStore {
        var text: String? = null
        override fun readText(): String? = text
        override fun writeText(content: String) { text = content }
    }

    private class MemSecretStore : KeyValueSecretStore {
        val map = LinkedHashMap<String, String>()
        override fun putSecret(key: String, value: String) {
            if (value.isBlank()) map.remove(key) else map[key] = value
        }
        override fun getSecret(key: String): String = map[key] ?: ""
        override fun removeSecret(key: String) { map.remove(key) }
    }

    @Test
    fun verifyAll21BrandsHaveValidTmdbQueryParamsAndOpticalScales() {
        val tmdb = TmdbCatalogProvider()
        val allBrands = TmdbCatalogProvider.STREAMING_NETWORKS + TmdbCatalogProvider.FILM_STUDIOS
        assertEquals(21, allBrands.size)

        for (brand in allBrands) {
            // Optical scale calibration present for every brand
            val (ow, oh) = BrandLogoAssets.opticalScaleFor(brand.id)
            assertTrue(ow in 0.60f..1.00f && oh in 0.65f..1.05f, "Optical scale out of bounds for ${brand.id}")
            assertNotNull(BrandLogoAssets.drawableFor(brand.id), "Missing bundled logo for ${brand.id}")

            // Movie query checks: NEVER send with_networks to /discover/movie; ALWAYS include watch_region=US with watch_providers; NEVER comma-AND multi-IDs
            val movParams = tmdb.buildBrandDiscoverParams(
                brand = brand,
                mediaType = MediaType.MOVIE,
                sortOption = DiscoverSortOption.MOST_POPULAR,
                page = 1,
                lang = "en-US",
                excludeAnim = false,
            )
            if (brand.supportsMovies) {
                assertNotNull(movParams, "Expected movie params for ${brand.name}")
                assertFalse(movParams.containsKey("with_networks"), "${brand.name} must NEVER send with_networks to /discover/movie")
                val idParamCount = listOf("with_networks", "with_companies", "with_watch_providers").count { movParams.containsKey(it) }
                assertEquals(1, idParamCount, "${brand.name} movie query must not combine networks/companies/watch_providers")
                movParams["with_watch_providers"]?.let { wp ->
                    assertFalse(wp.contains(","), "${brand.name} with_watch_providers must use | not ,")
                    assertEquals("US", movParams["watch_region"], "${brand.name} must pass watch_region=US")
                }
                movParams["with_companies"]?.let { wc ->
                    assertFalse(wc.contains(","), "${brand.name} with_companies must use | not ,")
                }
            }

            // TV query checks
            val tvParams = tmdb.buildBrandDiscoverParams(
                brand = brand,
                mediaType = MediaType.SERIES,
                sortOption = DiscoverSortOption.MOST_POPULAR,
                page = 1,
                lang = "en-US",
                excludeAnim = false,
            )
            if (brand.supportsTv) {
                assertNotNull(tvParams, "Expected TV params for ${brand.name}")
                val idParamCount = listOf("with_networks", "with_companies", "with_watch_providers").count { tvParams.containsKey(it) }
                assertEquals(1, idParamCount, "${brand.name} TV query must not combine networks/companies/watch_providers")
                tvParams["with_networks"]?.let { wn ->
                    assertFalse(wn.contains(","), "${brand.name} with_networks must use | not ,")
                }
            }

            // TV-only networks (FX, AMC, Showtime) default directly to TV_SHOWS
            if (brand.kind == BrandKind.NETWORK && !brand.supportsMovies) {
                assertEquals(BrandMediaFilter.TV_SHOWS, brand.defaultMediaFilter, "${brand.name} must default to TV_SHOWS")
            }
        }

        // Explicitly check HBO / Max multi-ID pipe OR separation
        val hbo = TmdbCatalogProvider.STREAMING_NETWORKS.first { it.id == "net_hbo_max" }
        assertEquals("49|3186", hbo.effectiveTvQuery["with_networks"])
        assertEquals("1899|384", hbo.effectiveMovieQuery["with_watch_providers"])
        assertEquals("US", hbo.effectiveMovieQuery["watch_region"])
    }

    @Test
    fun verifyBalancedQualityTiersPreserve4K1080pAnd720pStreams() {
        // Simulate 25 4K DV streams arriving BEFORE 1080p and 720p streams (the exact Torrentio/Comet wall!)
        val rawStreams = buildList {
            for (i in 1..25) {
                add(
                    StreamSource(
                        id = "s_4k_$i",
                        providerId = "tb",
                        providerName = "TorBox · Torrentio",
                        title = "⚡ [TB+] 2160p 4K DV HDR10",
                        description = "Movie.2025.2160p.DV.HDR10 · ${15 + i}.4 GB",
                        url = "https://cdn.example.com/4k/$i.mkv",
                        qualityTag = "4K",
                        sizeTag = "${15 + i}.4 GB",
                        isDirectPlayable = true,
                    ),
                )
            }
            add(
                StreamSource(
                    id = "s_1080_remux",
                    providerId = "tb",
                    providerName = "TorBox · Torrentio",
                    title = "⚡ [TB+] 1080p REMUX",
                    description = "Movie.2025.1080p.REMUX · 28.0 GB",
                    url = "https://cdn.example.com/1080/remux.mkv",
                    qualityTag = "1080p",
                    sizeTag = "28.0 GB",
                    isDirectPlayable = true,
                ),
            )
            add(
                StreamSource(
                    id = "s_1080_good",
                    providerId = "tb",
                    providerName = "TorBox · Torrentio",
                    title = "⚡ [TB+] 1080p WEB-DL",
                    description = "Movie.2025.1080p.WEB-DL · 4.2 GB",
                    url = "https://cdn.example.com/1080/webdl.mkv",
                    qualityTag = "1080p",
                    sizeTag = "4.2 GB",
                    isDirectPlayable = true,
                ),
            )
            add(
                StreamSource(
                    id = "s_720_good",
                    providerId = "tb",
                    providerName = "TorBox · Comet",
                    title = "⚡ [TB+] 720p WEB-DL",
                    description = "Movie.2025.720p.WEB-DL · 1.6 GB",
                    url = "https://cdn.example.com/720/webdl.mkv",
                    qualityTag = "720p",
                    sizeTag = "1.6 GB",
                    isDirectPlayable = true,
                ),
            )
        }.mapIndexed { idx, s -> StreamMetadataParser.enrichStream(s, idx) }

        val balanced = TorBoxProvider.selectBalancedStreams(rawStreams, perTierLimit = 6, maxTotal = 20)
        val qualitiesPresent = balanced.map { it.qualityTag }.toSet()
        assertTrue("4K" in qualitiesPresent, "Balanced list must include 4K")
        assertTrue("1080p" in qualitiesPresent, "Balanced list must include 1080p")
        assertTrue("720p" in qualitiesPresent, "Balanced list must include 720p")

        // Quality picker must expose 4K, 1080p, AND 720p even when currently playing a 4K DV stream!
        val current4k = balanced.first { it.qualityTag == "4K" }
        val qualityOptions = StreamMetadataParser.buildQualityTierOptions(balanced, current4k)
        assertEquals(listOf("4K", "1080p", "720p"), qualityOptions.map { it.qualityTag })
        // Reasonable bitrate 1080p (4.2 GB) must be preferred over 28 GB remux!
        assertEquals("s_1080_good", qualityOptions.first { it.qualityTag == "1080p" }.id)

        // Preferred quality selection works across Auto / 1080p / 720p
        assertEquals("4K", StreamMetadataParser.pickBestStreamForPreferredQuality(rawStreams, "Auto")?.qualityTag)
        assertEquals("s_1080_good", StreamMetadataParser.pickBestStreamForPreferredQuality(rawStreams, "1080p")?.id)
        assertEquals("s_720_good", StreamMetadataParser.pickBestStreamForPreferredQuality(rawStreams, "720p")?.id)
    }

    @Test
    fun verifySignOutRemovesProfileFromSwitcherAndPreservesGlobalConfigs() = runTest {
        val fileStore = MemFileStore()
        val secrets = MemSecretStore()
        val store = LocalProfileStore(fileStore, secrets)

        store.createProfile("Admin", "#8AB4F8")
        store.markActiveProfileAsAdmin(true)
        store.setCloudBaseUrl("https://andromeda-cloud.example.workers.dev")
        secrets.putSecret("tb_key_global", "secret_tb_api_key")
        store.upsertSource(
            MediaSourceConfig(
                id = "src_tb_1",
                type = SourceType.TORBOX,
                name = "TorBox Cloud",
                baseUrl = "https://api.torbox.app",
                torboxTokenKey = "tb_key_global",
            ),
        )
        store.upsertSource(
            MediaSourceConfig(
                id = "src_custom_addon",
                type = SourceType.STREMIO_ADDON,
                name = "Custom Stremio Addon",
                baseUrl = "https://addon.example.com/manifest.json",
            ),
        )
        val adminId = store.activeProfileState.value.profile.id
        secrets.putSecret("simkl_${adminId}_access", "admin_simkl_tok")

        val viewer = store.upsertCloudViewerProfile(
            cloudUserId = "usr_louise",
            username = "Louise",
            avatarColorHex = "#30D158",
            avatarImageUrl = null,
            snapshot = CloudProfileSnapshot(),
        )
        secrets.putSecret("cloud_session_${viewer.id}", "louise_session")
        secrets.putSecret("simkl_${viewer.id}_access", "louise_simkl_tok")
        assertEquals(2, store.allProfiles.value.size)

        // 1. Viewer signs out -> removed from Profile Switcher; Admin remains; Louise's secrets cleared; global TorBox intact
        val afterViewerSignOut = store.signOutAndRemoveProfile(viewer.id)
        assertEquals(1, afterViewerSignOut.size)
        assertEquals(adminId, afterViewerSignOut.first().id)
        assertEquals("", secrets.getSecret("cloud_session_${viewer.id}"))
        assertEquals("", secrets.getSecret("simkl_${viewer.id}_access"))
        assertEquals("secret_tb_api_key", secrets.getSecret("tb_key_global"))
        assertEquals("https://andromeda-cloud.example.workers.dev", store.cloudBaseUrl.value)

        // 2. Last remaining profile (Admin) signs out -> Profile Switcher is empty (0 ghost profiles), global configs still preserved!
        val afterAdminSignOut = store.signOutAndRemoveProfile(adminId)
        assertTrue(afterAdminSignOut.isEmpty())
        assertTrue(store.allProfiles.value.isEmpty())
        assertFalse(store.onboardingCompleted.value)
        assertEquals("", secrets.getSecret("simkl_${adminId}_access"))
        assertEquals("secret_tb_api_key", secrets.getSecret("tb_key_global"))

        // Reloading from disk keeps 0 ghost profiles
        val reloaded = LocalProfileStore(fileStore, secrets)
        assertTrue(reloaded.allProfiles.value.isEmpty())

        // Logging back in inherits preserved global TorBox & Stremio addon configs automatically
        reloaded.upsertCloudViewerProfile(
            cloudUserId = "usr_louise",
            username = "Louise",
            avatarColorHex = "#30D158",
            avatarImageUrl = null,
            snapshot = CloudProfileSnapshot(),
        )
        val restoredSources = reloaded.activeProfileState.value.sources
        assertTrue(restoredSources.any { it.id == "src_tb_1" })
        assertTrue(restoredSources.any { it.id == "src_custom_addon" })
    }

    @Test
    fun verifyUnifiedSimklAllItemsParserPopulatesAllLibraryBuckets() {
        val simkl = SimklClient()
        val payload = """
            {
              "movies": [
                {
                  "status": "plantowatch",
                  "movie": { "title": "Dune: Part Three", "year": 2026, "ids": { "simkl": 1001, "imdb": "tt1111111" } }
                },
                {
                  "status": "completed",
                  "movie": { "title": "Interstellar", "year": 2014, "ids": { "simkl": 1002, "imdb": "tt0816692" } }
                }
              ],
              "shows": [
                {
                  "status": "watching",
                  "watched_episodes_count": 5,
                  "total_episodes_count": 10,
                  "next_to_watch": "S01E06",
                  "show": { "title": "Severance", "year": 2022, "ids": { "simkl": 2001, "imdb": "tt11280740" } }
                },
                {
                  "status": "hold",
                  "watched_episodes_count": 3,
                  "total_episodes_count": 8,
                  "show": { "title": "Dark", "year": 2017, "ids": { "simkl": 2002, "imdb": "tt5753856" } }
                },
                {
                  "status": "completed",
                  "watched_episodes_count": 62,
                  "total_episodes_count": 62,
                  "show": { "title": "Breaking Bad", "year": 2008, "ids": { "simkl": 2003, "imdb": "tt0903747" } }
                }
              ],
              "anime": [
                {
                  "status": "plantowatch",
                  "show": { "title": "Frieren", "year": 2023, "ids": { "simkl": 3001, "imdb": "tt22248376" } }
                }
              ]
            }
        """.trimIndent()

        val result = simkl.parseUnifiedAllItemsJson(payload)
        assertTrue(result.success)
        assertEquals(2, result.library.watched.size)
        assertEquals(3, result.library.watchlist.size) // plantowatch movie + hold show + plantowatch anime
        assertEquals(1, result.library.watching.size)
        assertEquals(1, result.watchingShows.size)
        assertEquals("Severance", result.watchingShows.first().title)
        assertTrue(result.completedIndex.isWatched(result.library.watched.first()))
    }

    @Test
    fun verifyAdminCloudRestoreOverwritesFreshLocalDefaultsAfterSignOut() = runTest {
        val fileStore = MemFileStore()
        val secrets = MemSecretStore()
        val store = LocalProfileStore(fileStore, secrets)

        // Create initial Admin profile then sign out as the only account -> switcher is empty (0 profiles)
        val initialAdmin = store.createProfile("Admin", "#8AB4F8")
        store.markActiveProfileAsAdmin(true)
        store.signOutAndRemoveProfile(initialAdmin.id)
        assertTrue(store.allProfiles.value.isEmpty())

        // Admin logs back in: a fresh local Admin profile is created (its default timestamps are "now")
        val created = store.createProfile("Admin", "#8AB4F8")
        store.switchProfile(created.id)
        store.markActiveProfileAsAdmin(true)
        assertEquals(1, store.allProfiles.value.size)

        // Cloud snapshot saved earlier has OLDER timestamps than the freshly created default profile
        val olderCloudTimestamp = 1_700_000_000_000L
        val cloudSnapshot = CloudProfileSnapshot(
            playerSettings = PlayerSettings(
                preferredQuality = "720p",
                preferredAudioLang = "fra",
                updatedAtMs = olderCloudTimestamp,
            ),
            preferences = UserPreferences(
                contentLanguage = "fr",
                uiLanguage = "fr",
                enabledCategories = setOf(ContentCategory.MOVIES, ContentCategory.TV_SERIES),
                preferencesCompleted = true,
                updatedAtMs = olderCloudTimestamp,
            ),
            progress = listOf(
                WatchProgress(
                    canonicalId = "tmdb:movie:693134",
                    mediaType = MediaType.MOVIE,
                    title = "Dune: Part Two",
                    positionMs = 120_000L,
                    durationMs = 9_000_000L,
                    updatedAtMs = olderCloudTimestamp,
                ),
            ),
            simkl = SimklProfileConfig(
                enabled = true,
                connected = true,
                username = "didier_simkl",
                clientIdStored = true,
                updatedAtMs = olderCloudTimestamp,
            ),
        )

        // Applying cloud state with forceOverwrite=true must restore all cloud settings & Simkl state
        store.applyCloudStateToProfile(
            profileId = created.id,
            username = "Didier",
            avatarColorHex = "#FF9F0A",
            avatarImageUrl = null,
            snapshot = cloudSnapshot,
            lastSyncedAtMs = olderCloudTimestamp,
            forceOverwrite = true,
        )

        val restored = store.activeProfileState.value
        assertEquals("Didier", restored.profile.name)
        assertTrue(restored.profile.isAdmin)
        assertEquals("720p", restored.playerSettings.preferredQuality)
        assertEquals("fra", restored.playerSettings.preferredAudioLang)
        assertEquals("fr", restored.preferences.contentLanguage)
        assertEquals(setOf(ContentCategory.MOVIES, ContentCategory.TV_SERIES), restored.preferences.enabledCategories)
        assertTrue(restored.preferences.preferencesCompleted)
        assertTrue(restored.simkl.connected)
        assertEquals("didier_simkl", restored.simkl.username)
        assertEquals(1, restored.progress.size)
        assertEquals("Dune: Part Two", restored.progress.first().title)
    }

    @Test
    fun verifyViewerCloudUpsertRestoresPreferencesWhenProfileAlreadyExists() = runTest {
        val fileStore = MemFileStore()
        val secrets = MemSecretStore()
        val store = LocalProfileStore(fileStore, secrets)

        // Initial login creates viewer profile with default English prefs
        store.upsertCloudViewerProfile(
            cloudUserId = "usr_alice",
            username = "Alice",
            avatarColorHex = "#30D158",
            avatarImageUrl = null,
            snapshot = CloudProfileSnapshot(),
        )

        // Re-login with updated cloud preferences must also overwrite preferences on the existing cloud profile
        val updatedSnapshot = CloudProfileSnapshot(
            playerSettings = PlayerSettings(preferredQuality = "1080p"),
            preferences = UserPreferences(
                contentLanguage = "fr",
                uiLanguage = "fr",
                enabledCategories = setOf(ContentCategory.MOVIES, ContentCategory.ANIME),
                preferencesCompleted = true,
            ),
            simkl = SimklProfileConfig(enabled = true, connected = true, username = "alice_simkl"),
        )
        store.upsertCloudViewerProfile(
            cloudUserId = "usr_alice",
            username = "Alice",
            avatarColorHex = "#30D158",
            avatarImageUrl = null,
            snapshot = updatedSnapshot,
        )

        val state = store.activeProfileState.value
        assertEquals("fr", state.preferences.contentLanguage)
        assertEquals("fr", state.preferences.uiLanguage)
        assertEquals(setOf(ContentCategory.MOVIES, ContentCategory.ANIME), state.preferences.enabledCategories)
        assertTrue(state.preferences.preferencesCompleted)
        assertTrue(state.simkl.connected)
        assertEquals("alice_simkl", state.simkl.username)
    }
}
