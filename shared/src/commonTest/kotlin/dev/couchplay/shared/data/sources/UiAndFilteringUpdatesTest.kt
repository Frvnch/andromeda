package dev.couchplay.shared.data.sources

import dev.couchplay.shared.data.simkl.SimklClient
import dev.couchplay.shared.data.simkl.SimklLibraryBundle
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.model.WatchedIndex
import dev.couchplay.shared.model.WatchedTitleRecord
import dev.couchplay.shared.ui.i18n.EnglishStrings
import dev.couchplay.shared.ui.i18n.FrenchStrings
import io.ktor.client.HttpClient
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class UiAndFilteringUpdatesTest {

    @Test
    fun tvShowsLabelAndLegacyPreferencesDeserialization() {
        assertEquals("TV Shows", EnglishStrings.navTvSeries)
        assertEquals("TV Shows", EnglishStrings.catTvSeries)
        assertEquals("NEW SEASON", EnglishStrings.badgeNewSeason)

        // Legacy saved JSON containing removed General settings keys must still deserialize cleanly
        val json = Json { ignoreUnknownKeys = true }
        val legacyJson = """
            {
              "contentLanguage": "en",
              "uiLanguage": "en",
              "cardHoverEffect": "NETFLIX_STYLE",
              "playTrailersOnHover": true,
              "detailOpenMode": "POPUP",
              "preferencesCompleted": true
            }
        """.trimIndent()
        val parsed = json.decodeFromString(UserPreferences.serializer(), legacyJson)
        assertEquals("en", parsed.contentLanguage)
        assertTrue(parsed.preferencesCompleted)
    }

    @Test
    fun recommendationsExcludeWatchedBySimklTmdbAndImdbIds() {
        val client = SimklClient()
        val watchedBase = WatchedIndex.fromRecords(
            listOf(
                WatchedTitleRecord(type = MediaType.MOVIE, title = "Interstellar", year = 2014, imdbId = "tt0816692"),
                WatchedTitleRecord(type = MediaType.MOVIE, title = "Dune", year = 2021, tmdbId = "438631"),
                WatchedTitleRecord(type = MediaType.SERIES, title = "Silo", year = 2023, simklId = 1944294L),
            ),
        )
        val library = SimklLibraryBundle(
            watched = listOf(
                MediaItem(
                    id = "simkl_99999",
                    sourceId = "simkl",
                    type = MediaType.SERIES,
                    title = "The Expanse",
                    year = 2015,
                    simklId = 99999L,
                ),
            ),
        )
        val effective = client.buildDefensiveWatchedIndex(watchedBase, library, emptyList())

        val candidates = listOf(
            // Watched via imdbId
            MediaItem(id = "tmdb:157336", sourceId = "simkl", type = MediaType.MOVIE, title = "Interstellar", year = 2014, imdbId = "tt0816692"),
            // Watched via tmdbId
            MediaItem(id = "simkl_111", sourceId = "simkl", type = MediaType.MOVIE, title = "Dune", year = 2021, tmdbId = "438631"),
            // Watched via simklId only
            MediaItem(id = "simkl_1944294", sourceId = "simkl", type = MediaType.SERIES, title = "Silo", year = 2023, simklId = 1944294L),
            // Watched via library.watched simklId
            MediaItem(id = "tmdb:63639", sourceId = "simkl", type = MediaType.SERIES, title = "The Expanse", year = 2015, simklId = 99999L),
            // Truly unwatched movie & show
            MediaItem(id = "tt11604190", sourceId = "simkl", type = MediaType.MOVIE, title = "Brand New Unwatched Movie", year = 2025, imdbId = "tt11604190"),
            MediaItem(id = "tt99999999", sourceId = "simkl", type = MediaType.SERIES, title = "Brand New Unwatched Show", year = 2025, imdbId = "tt99999999"),
        )

        val filtered = client.filterOutWatched(candidates, effective)
        assertEquals(listOf("Brand New Unwatched Movie", "Brand New Unwatched Show"), filtered.map { it.title })
    }

    @Test
    fun upcomingFiltersOutObscureZeroVoteEntriesAndSetsUnifiedFlags() {
        val provider = DiscoveryFeedProvider(HttpClient())
        val movieJson = """
            [
              {
                "title": "Avengers: Doomsday",
                "release_date": "2026-12-16",
                "poster": "abc",
                "rank": 0,
                "ids": { "simkl_id": 1001, "imdb": "tt21357150" },
                "ratings": { "simkl": { "votes": 34 } }
              },
              {
                "title": "Random Zero Vote Indie",
                "release_date": "2026-12-10",
                "poster": "def",
                "rank": 0,
                "ids": { "simkl_id": 1002, "imdb": "tt99990001" },
                "ratings": { "simkl": { "votes": 0 } }
              }
            ]
        """.trimIndent()

        val movies = provider.parseSimklCalendarMovies(movieJson, todayIso = "2026-12-05")
        assertEquals(1, movies.size)
        assertEquals("Avengers: Doomsday", movies.first().title)
        assertTrue(movies.first().isUnreleased)
        assertFalse(movies.first().isNewSeason)

        val tvJson = """
            [
              {
                "title": "The Pitt",
                "date": "2027-01-07",
                "poster": "pitt",
                "rank": 97,
                "episode": { "season": 3, "episode": 1 },
                "ids": { "simkl_id": 2001, "imdb": "tt31938062" },
                "ratings": { "simkl": { "votes": 2020 } }
              },
              {
                "title": "Obscure Returning Show",
                "date": "2027-01-08",
                "poster": "obs",
                "rank": 95000,
                "episode": { "season": 2, "episode": 1 },
                "ids": { "simkl_id": 2002, "imdb": "tt99990002" },
                "ratings": { "simkl": { "votes": 1 } }
              }
            ]
        """.trimIndent()

        val shows = provider.parseSimklCalendarTv(tvJson, todayIso = "2026-12-05")
        assertEquals(1, shows.size)
        assertEquals("The Pitt", shows.first().title)
        assertTrue(shows.first().isNewSeason)
        assertFalse(shows.first().isUnreleased)
        assertEquals("2027-01-07", shows.first().releaseDate)
        assertEquals(null, shows.first().badgeLabel)
    }

    @Test
    fun nextDayIsoHandlesMonthAndYearRollover() {
        assertEquals("2026-12-06", DiscoveryFeedProvider.nextDayIso("2026-12-05"))
        assertEquals("2027-01-01", DiscoveryFeedProvider.nextDayIso("2026-12-31"))
        assertEquals("2028-02-29", DiscoveryFeedProvider.nextDayIso("2028-02-28"))
        assertEquals("2027-03-01", DiscoveryFeedProvider.nextDayIso("2027-02-28"))
    }

    @Test
    fun homeFinalizeUpcomingRowDropsMissingDatesAndSortsChronologicallyAfterSelection() {
        val provider = DiscoveryFeedProvider(HttpClient())
        // Input order reflects popularity/anticipation ranking (out of chronological order) + a TBA item
        val anticipatedCandidates = listOf(
            MediaItem(id = "m1", sourceId = "tmdb", type = MediaType.MOVIE, title = "Blockbuster Late", releaseDate = "2026-12-23", isUnreleased = true),
            MediaItem(id = "m_tba", sourceId = "tmdb", type = MediaType.MOVIE, title = "Unknown Date", releaseDate = null, isUnreleased = true),
            MediaItem(id = "s1", sourceId = "tmdb", type = MediaType.SERIES, title = "Returning Earliest", releaseDate = "2026-12-08", isNewSeason = true),
            MediaItem(id = "s2", sourceId = "tmdb", type = MediaType.SERIES, title = "Jan Show", releaseDate = "2027-01-07", isNewSeason = true),
            MediaItem(id = "m2", sourceId = "tmdb", type = MediaType.MOVIE, title = "Mid December", releaseDate = "2026-12-15", isUnreleased = true),
            MediaItem(id = "m_low_prio", sourceId = "tmdb", type = MediaType.MOVIE, title = "Low Popularity Tomorrow", releaseDate = "2026-12-06", isUnreleased = true),
        )
        // Cap to top 4 anticipated dated items FIRST, then sort those 4 chronologically
        val finalized = provider.finalizeUpcomingRow(anticipatedCandidates, todayIso = "2026-12-05", limit = 4)
        assertEquals(
            listOf("Returning Earliest", "Mid December", "Blockbuster Late", "Jan Show"),
            finalized.map { it.title },
        )
        assertEquals(
            listOf("2026-12-08", "2026-12-15", "2026-12-23", "2027-01-07"),
            finalized.map { it.releaseDate },
        )
    }

    @Test
    fun topNavScrollStateHidesOnDownwardScrollAndRevealsOnFastFlickOrReset() {
        val state = dev.couchplay.shared.ui.components.TopNavScrollState(
            hideAfterPx = 96f,
            downTriggerPx = 14f,
            revealNearTopPx = 40f,
            fastUpFlickDistancePx = 220f,
        )
        assertFalse(state.isHidden)
        // Small initial downward scroll keeps nav visible
        state.onVerticalScroll(-50f, nowMs = 1000L)
        assertFalse(state.isHidden)
        // Continued downward scroll past threshold glides nav bar up & hidden
        state.onVerticalScroll(-300f, nowMs = 1050L)
        assertTrue(state.isHidden)
        // Gentle upward scroll keeps nav bar hidden (never obstructs upper cards)
        state.onVerticalScroll(18f, nowMs = 1100L)
        assertTrue(state.isHidden)
        // Fast deliberate upward flick (>220px continuous) reveals nav bar
        state.onVerticalScroll(120f, nowMs = 1140L)
        state.onVerticalScroll(120f, nowMs = 1180L)
        assertFalse(state.isHidden)
        // Hide again, then tab-switch reset restores visibility and scroll depth
        state.onVerticalScroll(-40f, nowMs = 1220L)
        assertTrue(state.isHidden)
        state.reset()
        assertFalse(state.isHidden)
        assertEquals(0f, state.scrollDepthPx)
    }

    @Test
    fun settingsStringsMatchSimplifiedEnAndFrCopy() {
        assertEquals("Log Out", EnglishStrings.logOutBtn)
        assertEquals("Se déconnecter", FrenchStrings.logOutBtn)
        assertEquals("Menu Language", EnglishStrings.uiLanguageLabel)
        assertEquals("Langue des menus", FrenchStrings.uiLanguageLabel)

        assertEquals("TorBox API Key", EnglishStrings.adminTorboxTitle)
        assertEquals("Clé API TorBox", FrenchStrings.adminTorboxTitle)
        assertEquals("Live Sports Add-ons", EnglishStrings.adminSportsTitle)
        assertEquals("Modules Sports en direct", FrenchStrings.adminSportsTitle)
        assertEquals("Add-on URL", EnglishStrings.adminSportsUrlPlaceholder)
        assertEquals("URL du module", FrenchStrings.adminSportsUrlPlaceholder)
        assertEquals("Stream Routing", EnglishStrings.adminStreamRoutingTitle)
        assertEquals("Routage des flux", FrenchStrings.adminStreamRoutingTitle)
        assertEquals("Direct", EnglishStrings.adminRoutingDirect)
        assertEquals("Proxy (Hide IP)", EnglishStrings.adminRoutingProxy)
        assertEquals("Proxy (Masquer IP)", FrenchStrings.adminRoutingProxy)
    }

    @Test
    fun allDiscoverBrandsHaveBundledLocalLogosAndValidTmdbQueryIds() {
        val allBrands = TmdbCatalogProvider.STREAMING_NETWORKS + TmdbCatalogProvider.FILM_STUDIOS
        assertEquals(21, allBrands.size)

        allBrands.forEach { brand ->
            assertNotNull(
                dev.couchplay.shared.ui.components.BrandLogoAssets.drawableFor(brand.id),
                "Missing bundled local logo drawable for brand ${brand.id} (${brand.name})",
            )
            when (brand.kind) {
                BrandKind.NETWORK -> assertTrue(
                    brand.tmdbNetworkId != null || brand.tmdbWatchProviderId != null,
                    "Network ${brand.name} must define a TMDB network or watch provider ID",
                )
                BrandKind.STUDIO -> assertTrue(
                    brand.tmdbCompanyId != null,
                    "Studio ${brand.name} must define a TMDB company ID",
                )
            }
        }
        assertEquals(
            allBrands.map { it.id }.toSet(),
            dev.couchplay.shared.ui.components.BrandLogoAssets.bundledBrandIds,
        )
    }
}
