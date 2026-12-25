package dev.couchplay.shared.ui

import dev.couchplay.shared.data.simkl.SimklClient
import dev.couchplay.shared.data.sources.TmdbCatalogProvider
import dev.couchplay.shared.data.sources.parseMovieDetailBackdrops
import dev.couchplay.shared.data.sources.selectDynamicBywSeeds
import dev.couchplay.shared.data.sources.selectRelevantRecommendations
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.data.update.ReleaseChangeItem
import dev.couchplay.shared.data.update.ReleaseFeatureSlide
import dev.couchplay.shared.data.update.ReleaseManifest
import dev.couchplay.shared.data.update.UpdateCheckPersistence
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.SavedAccentSwatchOverride
import dev.couchplay.shared.ui.components.resolveQuickAccentSwatches
import dev.couchplay.shared.ui.theme.AndromedaAccentPalette
import dev.couchplay.shared.ui.theme.colorToHex
import dev.couchplay.shared.ui.theme.colorToHsv
import dev.couchplay.shared.ui.theme.contrastSafeOnAccent
import dev.couchplay.shared.ui.theme.hsvToColor
import dev.couchplay.shared.ui.theme.normalizeAccentHex
import dev.couchplay.shared.ui.theme.parseAccentColor
import androidx.compose.ui.graphics.Color
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PromptIUpgradesTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun accentHexNormalizationHsvRoundTripAndWcagContrast() {
        assertEquals("#FF00AA", normalizeAccentHex("#f0a"))
        assertEquals("#123456", normalizeAccentHex("123456"))
        assertEquals("#F59E0B", normalizeAccentHex("amber"))
        assertNull(normalizeAccentHex("not-a-color"))

        val sample = parseAccentColor("#38BDF8")
        assertNotNull(sample)
        val (h, s, v) = colorToHsv(sample)
        val roundTripped = hsvToColor(h, s, v)
        assertEquals("#38BDF8", colorToHex(roundTripped).uppercase())
        assertTrue(abs(h - 198f) < 2f)

        // Contrast-safe foreground: black on bright colors, white on dark colors
        assertEquals(Color(0xFF000000), contrastSafeOnAccent(Color(0xFFFFFFFF)))
        assertEquals(Color(0xFF000000), contrastSafeOnAccent(Color(0xFFF59E0B)))
        assertEquals(Color(0xFF000000), contrastSafeOnAccent(Color(0xFF06B6D4)))
        assertEquals(Color(0xFFFFFFFF), contrastSafeOnAccent(Color(0xFF000000)))
        assertEquals(Color(0xFFFFFFFF), contrastSafeOnAccent(Color(0xFF1E1B4B)))
        assertEquals(Color(0xFFFFFFFF), contrastSafeOnAccent(Color(0xFF881337)))

        val customPalette = AndromedaAccentPalette.fromHexOrId("#4338CA")
        assertEquals("#4338CA", customPalette.hex)
        assertNull(customPalette.preset)
        assertEquals(Color(0xFFFFFFFF), customPalette.onPrimary)

        val brightIndigo = AndromedaAccentPalette.fromHexOrId("#6366F1")
        assertEquals("#6366F1", brightIndigo.hex)
        assertEquals(Color(0xFF000000), brightIndigo.onPrimary)
    }

    @Test
    fun releaseManifestSlidesDeserializeAndFallbackCleanly() {
        val raw = """
            {
              "version": "1.5.0",
              "versionCode": 25,
              "slides": [
                {
                  "id": "live_tab",
                  "icon": "live",
                  "accentHex": "#FF2E55",
                  "badgeEn": "New Feature",
                  "badgeFr": "Nouveauté",
                  "titleEn": "LIVE Streaming Hub",
                  "titleFr": "Espace LIVE",
                  "captionEn": "Watch Twitch, Kick and YouTube live.",
                  "captionFr": "Regardez Twitch, Kick et YouTube en direct.",
                  "optInFeatureKey": "show_live_tab",
                  "optInPromptEn": "Show the new LIVE tab in your navigation?",
                  "optInPromptFr": "Afficher le nouvel onglet LIVE dans votre navigation ?"
                }
              ]
            }
        """.trimIndent()
        val manifest = json.decodeFromString<ReleaseManifest>(raw)
        val slides = manifest.resolvedFeatureSlides(isFrench = false)
        assertEquals(1, slides.size)
        assertTrue(slides[0].hasOptIn)
        assertEquals("show_live_tab", slides[0].optInFeatureKey)
        assertEquals("Espace LIVE", slides[0].localizedTitle(isFrench = true))

        // Legacy manifest with changes only synthesizes visual slides cleanly
        val legacy = ReleaseManifest(
            version = "1.4.2",
            versionCode = 24,
            changes = listOf(
                ReleaseChangeItem(category = "feature", en = "Watch Twitch and Kick live with unified chat."),
                ReleaseChangeItem(category = "ui", en = "Fresh OLED theme polish."),
            ),
        )
        val synthesized = legacy.resolvedFeatureSlides(isFrench = false)
        assertTrue(synthesized.size >= 2)
        assertTrue(synthesized.any { it.optInFeatureKey == "show_live_tab" })

        // Persistence round-trip for promptedOptInKeys
        val persist = UpdateCheckPersistence(promptedOptInKeys = setOf("show_live_tab"), lastSeenVersionCode = 25)
        val decoded = json.decodeFromString<UpdateCheckPersistence>(json.encodeToString(persist))
        assertEquals(setOf("show_live_tab"), decoded.promptedOptInKeys)
        assertEquals(25, decoded.lastSeenVersionCode)
    }

    @Test
    fun dynamicBywSeedsRotateExcludeRecentAndAllowDiscoverySlots() {
        val seeds = (1..10).map { i ->
            MediaItem(id = "tmdb:$i", sourceId = "tmdb", type = MediaType.MOVIE, title = "Movie $i")
        }
        // Choose a non-omitted slot
        val activeSlot = (1L..10L).first { h ->
            selectDynamicBywSeeds(seeds, shuffleNonce = 3, recentlyUsedSeedKeys = setOf("tmdb:1", "tmdb:2"), bucketHour = h, forceShow = false).isNotEmpty()
        }
        val picked = selectDynamicBywSeeds(
            seeds = seeds,
            shuffleNonce = 3,
            recentlyUsedSeedKeys = setOf("tmdb:1", "tmdb:2"),
            maxCandidates = 4,
            bucketHour = activeSlot,
            forceShow = false,
        )
        assertEquals(4, picked.size)
        assertFalse(picked.any { it.canonicalKey() == "tmdb:1" || it.canonicalKey() == "tmdb:2" })

        // Verify at least one discovery-only slot omits BYW naturally when !forceShow
        val omittedExists = (0L..5L).any { h ->
            selectDynamicBywSeeds(
                seeds = seeds,
                shuffleNonce = 0,
                recentlyUsedSeedKeys = setOf("tmdb:1"),
                bucketHour = h,
                forceShow = false,
            ).isEmpty()
        }
        assertTrue(omittedExists)
    }

    @Test
    fun movieDetailBackdropsPrioritizeTextlessDedupPrimaryAndCapAtEight() {
        val primary = "https://image.tmdb.org/t/p/original/primary.jpg"
        val body = """
            {
              "backdrops": [
                {"file_path": "/en_high.jpg", "width": 1920, "height": 1080, "iso_639_1": "en", "vote_average": 9.5},
                {"file_path": "/primary.jpg", "width": 1920, "height": 1080, "iso_639_1": null, "vote_average": 9.9},
                {"file_path": "/too_small.jpg", "width": 1024, "height": 576, "iso_639_1": null, "vote_average": 9.9},
                {"file_path": "/portrait.jpg", "width": 1300, "height": 2000, "iso_639_1": null, "vote_average": 9.9},
                {"file_path": "/textless_a.jpg", "width": 1920, "height": 1080, "iso_639_1": null, "vote_average": 7.0},
                {"file_path": "/textless_b.jpg", "width": 1280, "height": 720, "iso_639_1": null, "vote_average": 8.0},
                {"file_path": "/textless_c.jpg", "width": 1920, "height": 1080, "iso_639_1": null, "vote_average": 6.5},
                {"file_path": "/textless_d.jpg", "width": 1920, "height": 1080, "iso_639_1": null, "vote_average": 6.0},
                {"file_path": "/textless_e.jpg", "width": 1920, "height": 1080, "iso_639_1": null, "vote_average": 5.5},
                {"file_path": "/textless_f.jpg", "width": 1920, "height": 1080, "iso_639_1": null, "vote_average": 5.0},
                {"file_path": "/textless_g.jpg", "width": 1920, "height": 1080, "iso_639_1": null, "vote_average": 4.5}
              ]
            }
        """.trimIndent()
        val urls = parseMovieDetailBackdrops(body, primary)
        assertEquals(8, urls.size)
        assertEquals("https://image.tmdb.org/t/p/w1280/primary.jpg", urls.first())
        // Primary duplicate must appear only once
        assertEquals(1, urls.count { it.endsWith("/primary.jpg") })
        // Textless stills rank ahead of English title-overlay backdrop
        assertEquals("https://image.tmdb.org/t/p/w1280/textless_b.jpg", urls[1])
        assertEquals("https://image.tmdb.org/t/p/w1280/textless_a.jpg", urls[2])
        assertFalse(urls.any { it.contains("too_small") || it.contains("portrait") || it.contains("en_high") })
    }

    @Test
    fun simklCastPortraitMapParsesAndNormalizesUrls() {
        val body = """
            {
              "cast": [
                {"name": "Denis Villeneuve", "image": "https://cdn.example.com/denis.jpg"},
                {"person": {"name": "Rebecca Ferguson", "avatar": "/avatars/12/34_512.jpg"}}
              ],
              "directors": [
                {"name": "Greta Gerwig", "portrait": "99/88"}
              ]
            }
        """.trimIndent()
        val map = SimklClient.parseSimklCastPortraitMap(body)
        assertEquals("https://cdn.example.com/denis.jpg", map[SimklClient.normalizeTitle("Denis Villeneuve")])
        assertEquals("https://simkl.in/avatars/12/34_512.jpg", map[SimklClient.normalizeTitle("Rebecca Ferguson")])
        assertEquals("https://simkl.in/avatars/99/88_512.jpg", map[SimklClient.normalizeTitle("Greta Gerwig")])
    }

    @Test
    fun customAccentSwatchOverridesMergeAndRevertCleanly() {
        val overrides = listOf(
            SavedAccentSwatchOverride(slotIndex = 2, name = "Neon Mint", hex = "00ffaa"),
            SavedAccentSwatchOverride(slotIndex = 11, name = "Sunset", hex = "#ff6b35"),
        )
        val merged = resolveQuickAccentSwatches(overrides, isFrench = false)
        assertEquals(12, merged.size)
        assertTrue(merged[2].isCustomized)
        assertEquals("Neon Mint", merged[2].label)
        assertEquals("#00FFAA", merged[2].hex)
        assertTrue(merged[11].isCustomized)
        assertEquals("Sunset", merged[11].label)
        assertEquals("#FF6B35", merged[11].hex)
        assertFalse(merged[0].isCustomized)
        assertEquals("Solar Amber", merged[0].label)

        // Single-slot revert restores original preset
        val afterOneRevert = resolveQuickAccentSwatches(overrides.filterNot { it.slotIndex == 2 }, isFrench = false)
        assertFalse(afterOneRevert[2].isCustomized)
        assertEquals("Electric Violet", afterOneRevert[2].label)
        assertTrue(afterOneRevert[11].isCustomized)

        // Revert all restores all defaults
        val afterRevertAll = resolveQuickAccentSwatches(emptyList(), isFrench = true)
        assertTrue(afterRevertAll.none { it.isCustomized })
        assertEquals("Ambre solaire", afterRevertAll[0].label)
    }

    @Test
    fun postUpdateWhatsNewShowsOnlyOnceAfterUpgrade() {
        assertTrue(shouldShowPostUpdateWhatsNew(installedVersionCode = 25, lastSeenVersionCode = 24, preferencesCompleted = true))
        assertFalse(shouldShowPostUpdateWhatsNew(installedVersionCode = 25, lastSeenVersionCode = 25, preferencesCompleted = true))
        assertFalse(shouldShowPostUpdateWhatsNew(installedVersionCode = 24, lastSeenVersionCode = 25, preferencesCompleted = true))
        // Pre-tracking existing user upgrades to build 25 -> show once
        assertTrue(shouldShowPostUpdateWhatsNew(installedVersionCode = 25, lastSeenVersionCode = 0, preferencesCompleted = true))
        // Fresh onboarding install -> do not show What's New carousel on first boot
        assertFalse(shouldShowPostUpdateWhatsNew(installedVersionCode = 25, lastSeenVersionCode = 0, preferencesCompleted = false))
    }

    @Test
    fun hidePre1995FiltersOldMoviesAndTvShows() {
        val items = listOf(
            MediaItem(id = "m1", sourceId = "tmdb", type = MediaType.MOVIE, title = "Classic 1984", year = 1984),
            MediaItem(id = "m2", sourceId = "tmdb", type = MediaType.MOVIE, title = "Boundary 1994", year = 1994),
            MediaItem(id = "m3", sourceId = "tmdb", type = MediaType.MOVIE, title = "Keep 1995", year = 1995),
            MediaItem(id = "m4", sourceId = "tmdb", type = MediaType.MOVIE, title = "Modern 2024", year = 2024),
            MediaItem(id = "t1", sourceId = "tmdb", type = MediaType.SERIES, title = "Friends", year = 1994),
            MediaItem(id = "t2", sourceId = "tmdb", type = MediaType.SERIES, title = "Breaking Bad", year = 2008),
            MediaItem(id = "m5", sourceId = "tmdb", type = MediaType.MOVIE, title = "No Year", year = null),
        )
        val filtered = TmdbCatalogProvider.filterByPreferences(items, UserPreferences(hideMoviesBefore1995 = true))
        assertEquals(listOf("Keep 1995", "Modern 2024", "Breaking Bad", "No Year"), filtered.map { it.title })

        val unfiltered = TmdbCatalogProvider.filterByPreferences(items, UserPreferences(hideMoviesBefore1995 = false))
        assertEquals(7, unfiltered.size)
    }

    @Test
    fun selectRelevantRecommendationsFiltersJunkAndPreservesTiers() {
        val candidates = (1..20).map { idx ->
            MediaItem(
                id = "tmdb:$idx",
                sourceId = "tmdb",
                type = MediaType.MOVIE,
                title = "Top $idx",
                rating = 7.5,
            ) to 500
        } + listOf(
            MediaItem(id = "tmdb:junk1", sourceId = "tmdb", type = MediaType.MOVIE, title = "LowVotes", rating = 8.0) to 5,
            MediaItem(id = "tmdb:junk2", sourceId = "tmdb", type = MediaType.MOVIE, title = "LowRating", rating = 4.2) to 500,
        )
        val picked = selectRelevantRecommendations(
            candidates = candidates,
            recentlyShownKeys = emptySet(),
            rng = kotlin.random.Random(42),
            limit = 12,
            minRating = 6.3,
            minVotes = 100,
        )
        assertEquals(12, picked.size)
        assertFalse(picked.any { it.title == "LowVotes" || it.title == "LowRating" })
        // Top 8 positions stay strictly inside the top 8 relevance tier
        val top8Titles = picked.take(8).map { it.title }.toSet()
        assertEquals((1..8).map { "Top $it" }.toSet(), top8Titles)
    }

    @Test
    fun studioAndNetworkQueriesIncludeVerifiedTvAndParamountProviders() {
        val marvel = TmdbCatalogProvider.findBrandById("studio_marvel")
        assertNotNull(marvel)
        assertEquals("420|38679", marvel.effectiveTvQuery["with_companies"])
        assertEquals("420", marvel.effectiveMovieQuery["with_companies"])

        val warner = TmdbCatalogProvider.findBrandById("studio_warner")
        assertNotNull(warner)
        assertEquals("174|1957", warner.effectiveTvQuery["with_companies"])

        val blumhouse = TmdbCatalogProvider.findBrandById("studio_blumhouse")
        assertNotNull(blumhouse)
        assertEquals("3172|68884", blumhouse.effectiveTvQuery["with_companies"])

        val paramountPlus = TmdbCatalogProvider.findBrandById("net_paramount_plus")
        assertNotNull(paramountPlus)
        assertEquals(2303, paramountPlus.tmdbWatchProviderId)
        assertTrue(paramountPlus.effectiveMovieQuery["with_watch_providers"]?.contains("2303") == true)
    }
}
