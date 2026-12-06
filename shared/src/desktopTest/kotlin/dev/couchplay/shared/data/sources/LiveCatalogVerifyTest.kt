package dev.couchplay.shared.data.sources

import dev.couchplay.shared.data.simkl.SimklClient
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.platform.DesktopSecureStore
import dev.couchplay.shared.platform.createPlatformHttpClient
import dev.couchplay.shared.platform.localDateIsoToday
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LiveCatalogVerifyTest {

    @Test
    fun verifyLiveAnimeSimklAndDocumentaries() = runBlocking {
        if (System.getenv("ANDROMEDA_LIVE_VERIFY") != "true") return@runBlocking

        println("========== 1. LIVE ANILIST 7-ROW VERIFICATION ==========")
        val aniList = AniListProvider()
        val animeRows = aniList.loadAnimeCategoryRows(isFrench = false)
        println("Loaded ${animeRows.size} Anime rows:")
        animeRows.forEachIndexed { idx, row ->
            val preview = row.items.take(3).joinToString(", ") { it.title }
            println("  [${idx + 1}] ${row.title} (${row.items.size} items): $preview")
        }
        assertEquals(7, animeRows.size, "Expected all 7 Anime rows from AniList")
        assertTrue(animeRows.all { it.items.isNotEmpty() }, "All 7 Anime rows must be non-empty")

        println("\n========== 2. LIVE SIMKL FAVORITES VERIFICATION ==========")
        val secretStore = DesktopSecureStore()
        val cid = secretStore.getSecret("simkl_prof_owner_client_id")
        val tok = secretStore.getSecret("simkl_prof_owner_access")
        assertTrue(cid.isNotBlank() && tok.isNotBlank(), "Simkl credentials must be present locally")
        val simkl = SimklClient()
        val (favMovies, favShows) = simkl.fetchRealFavoritesLists(cid, tok)
        println("Favorite Movies (${favMovies.size}):")
        favMovies.forEach { m -> println("  ${m.badgeLabel} [rank=${m.playlistRank}] ${m.title} (${m.year}) [type=${m.type}]") }
        println("Favorite TV Shows (${favShows.size}):")
        favShows.forEach { s -> println("  ${s.badgeLabel} [rank=${s.playlistRank}] ${s.title} (${s.year}) [type=${s.type}]") }
        assertTrue(favMovies.isNotEmpty(), "Favorite Movies must not be empty")
        assertTrue(favShows.isNotEmpty(), "Favorite TV Shows must not be empty")

        println("\n========== 3. LIVE DOCUMENTARY 6-ROW VERIFICATION ==========")
        val tmdb = TmdbCatalogProvider()
        val docRows = tmdb.loadDocumentaryRows(
            cloudBaseUrl = "https://andromeda-cloud.andromeda-cinema.workers.dev",
            prefs = UserPreferences(),
        )
        println("Loaded ${docRows.size} Documentary rows:")
        val allDocKeys = ArrayList<String>()
        docRows.forEachIndexed { idx, row ->
            println("  [${idx + 1}] ${row.title} (${row.items.size} items):")
            row.items.take(5).forEachIndexed { i, m ->
                println("      ${i + 1}. ${m.title} (${m.year ?: "?"}) [${m.type}] genres=${m.genres}")
            }
            allDocKeys.addAll(row.items.map { "${it.type}:${it.canonicalKey()}" })
        }
        assertEquals(6, docRows.size, "Expected all 6 Documentary rows")
        assertEquals(allDocKeys.size, allDocKeys.toSet().size, "No title may duplicate across Documentary rows")
    }

    @Test
    fun verifyLiveRecommendationsUpcomingAndWatchlist() = runBlocking {
        if (System.getenv("ANDROMEDA_LIVE_VERIFY") != "true") return@runBlocking

        val secretStore = DesktopSecureStore()
        val cid = secretStore.getSecret("simkl_prof_owner_client_id")
        val tok = secretStore.getSecret("simkl_prof_owner_access")
        assertTrue(cid.isNotBlank() && tok.isNotBlank(), "Simkl credentials must be present locally")

        val simkl = SimklClient()
        val watching = simkl.fetchWatchingShows(cid, tok)
        val ptw = simkl.fetchPlanToWatch(cid, tok)
        val completedIndex = simkl.fetchCompletedWatchedIndex(cid, tok)
        val library = simkl.fetchLibraryBundle(cid, tok)
        val fullWatched = simkl.buildDefensiveWatchedIndex(completedIndex, library, watching)

        println("========== 4. LIVE RECOMMENDATIONS (ZERO WATCHED) ==========")
        val recs = simkl.fetchPersonalizedRecommendations(
            clientId = cid,
            accessToken = tok,
            watchingShows = watching,
            library = library,
            watchedIndex = fullWatched,
        )
        println("Recommendations returned: ${recs.combined.size} (movies=${recs.movies.size}, shows=${recs.shows.size})")
        recs.combined.take(10).forEachIndexed { idx, m ->
            val leaked = fullWatched.isWatched(m)
            println("  ${idx + 1}. ${m.title} (${m.year ?: "?"}) [${m.type}] watched=$leaked")
            assertFalse(leaked, "Already-watched item leaked into recommendations: ${m.title}")
        }
        assertTrue(recs.combined.isNotEmpty(), "Recommendations should stay populated after excluding watched titles")
        assertTrue(recs.combined.none { fullWatched.isWatched(it) }, "No watched items may remain in recommendations")

        println("\n========== 5. LIVE LIBRARY UPCOMING (DYNAMIC ACROSS PLANTOWATCH / WATCHING / COMPLETED) ==========")
        val calBundle = simkl.syncCalendarsForUserLists(watching, ptw, library.watchlist)
        val calByKey = calBundle.enrichedWatchlist.associateBy { "${it.type}:${it.canonicalKey()}" }
        val mergedCandidates = library.trackedUpcomingCandidates.map { cand ->
            val cal = calByKey["${cand.item.type}:${cand.item.canonicalKey()}"]
            if (cal != null && cand.item.type == MediaType.MOVIE && cand.item.releaseDate == null && cal.releaseDate != null) {
                cand.copy(item = cand.item.copy(releaseDate = cal.releaseDate, isUnreleased = cal.isUnreleased))
            } else {
                cand
            }
        }
        val (resolvedUpcoming, _) = simkl.resolveUpcomingLibraryItems(
            candidates = mergedCandidates,
            clientId = cid,
            cloudBaseUrl = "https://andromeda-cloud.andromeda-cinema.workers.dev",
            forceRefresh = true,
        )
        println("Dynamic Library Upcoming items (${resolvedUpcoming.size}) from ${mergedCandidates.size} tracked candidates:")
        resolvedUpcoming.forEachIndexed { idx, m ->
            val pill = if (m.isNewSeason) "NEW SEASON" else "UNRELEASED"
            val sub = if (m.releaseDate != null) "Out ${DiscoveryFeedProvider.formatShortDate(m.releaseDate)}" else "Coming Soon"
            val kind = if (m.type == MediaType.SERIES) "TV Show" else "Movie"
            println("  ${idx + 1}. [$pill] ${m.title} — $sub · $kind (iso=${m.releaseDate})")
        }
        assertTrue(resolvedUpcoming.isNotEmpty(), "Expected upcoming items from the user's Simkl library")
        // Verify strict ascending chronological order (dated items first in ascending YYYY-MM-DD, TBA at end)
        val libSortKeys = resolvedUpcoming.map { it.releaseDate ?: "9999-12-31" }
        assertEquals(libSortKeys.sorted(), libSortKeys, "Library Upcoming items must be strictly sorted chronologically")

        println("\n========== 6. LIVE HOME UPCOMING & AIRING NEXT ==========")
        val discovery = DiscoveryFeedProvider(createPlatformHttpClient())
        val rows = discovery.loadDiscoveryRows(
            cloudBaseUrl = "https://andromeda-cloud.andromeda-cinema.workers.dev",
            prefs = UserPreferences(),
        )
        val comingSoon = rows.comingSoon
        assertTrue(comingSoon != null && comingSoon.items.isNotEmpty(), "Upcoming & Airing Next row must not be empty")
        println("Upcoming & Airing Next (${comingSoon.items.size} items):")
        comingSoon.items.forEachIndexed { i, m ->
            val pill = if (m.isNewSeason) "NEW SEASON" else "UNRELEASED"
            val sub = if (m.releaseDate != null) "Out ${DiscoveryFeedProvider.formatShortDate(m.releaseDate)}" else "Coming Soon"
            val kind = if (m.type == MediaType.SERIES) "TV Show" else "Movie"
            println("  ${i + 1}. [$pill] ${m.title} — $sub · $kind (iso=${m.releaseDate})")
        }
        assertTrue(comingSoon.items.all { SimklClient.isValidIsoDate(it.releaseDate) }, "Home Upcoming must exclude TBA/missing dates")
        val homeDates = comingSoon.items.mapNotNull { it.releaseDate }
        assertEquals(homeDates.sorted(), homeDates, "Home Upcoming & Airing Next must be strictly sorted chronologically")
    }

    @Test
    fun verifyLiveSearchCarouselsAndAll21DiscoverBrands() = runBlocking {
        if (System.getenv("ANDROMEDA_LIVE_BRAND_SEARCH_VERIFY") != "true") return@runBlocking
        val tmdb = TmdbCatalogProvider()
        val cloudBase = "https://andromeda-cloud.andromeda-cinema.workers.dev"
        val prefs = UserPreferences()

        println("========== A. LIVE SEARCH RECOMMENDED CAROUSELS ==========")
        val searchRows = tmdb.loadSearchRecommendedRows(
            cloudBaseUrl = cloudBase,
            prefs = prefs,
            simklConnected = false,
            simklRecMovies = emptyList(),
            simklRecShows = emptyList(),
            targetPerRow = 20,
        )
        val seenAcrossSearch = HashSet<String>()
        searchRows.forEach { row ->
            println("  Row [${row.id}] '${row.title}': ${row.items.size} cards (sample: ${row.items.take(3).joinToString { it.title }})")
            assertTrue(row.items.size >= 18, "Search row '${row.title}' should have >= 18 cards, got ${row.items.size}")
            row.items.forEach { item ->
                val k = "${item.type}:${item.canonicalKey()}"
                assertTrue(seenAcrossSearch.add(k), "Duplicate item $k across Search carousels!")
            }
        }
        assertTrue(searchRows.size >= 3, "Expected at least 3 Search recommended carousels")

        println("\n========== B. LIVE HBO / MAX ACROSS FILTERS & SORT MODES ==========")
        val hbo = TmdbCatalogProvider.STREAMING_NETWORKS.first { it.id == "net_hbo_max" }
        for (filter in listOf(BrandMediaFilter.ALL, BrandMediaFilter.MOVIES, BrandMediaFilter.TV_SHOWS)) {
            for (sort in listOf(DiscoverSortOption.MOST_POPULAR, DiscoverSortOption.TOP_RATED, DiscoverSortOption.TRENDING)) {
                val items = tmdb.loadBrandCatalog(hbo, filter, sort, page = 1, cloudBaseUrl = cloudBase, prefs = prefs)
                println("  HBO/Max [$filter / $sort]: ${items.size} items (e.g. ${items.take(2).joinToString { it.title }})")
                assertTrue(items.isNotEmpty(), "HBO/Max returned empty for $filter / $sort")
            }
        }

        println("\n========== C. LIVE ALL 21 DISCOVER BRANDS ==========")
        val allBrands = TmdbCatalogProvider.STREAMING_NETWORKS + TmdbCatalogProvider.FILM_STUDIOS
        for (brand in allBrands) {
            val items = tmdb.loadBrandCatalog(
                brand = brand,
                mediaFilter = brand.defaultMediaFilter,
                sortOption = DiscoverSortOption.MOST_POPULAR,
                page = 1,
                cloudBaseUrl = cloudBase,
                prefs = prefs,
            )
            println("  [${brand.kind}] ${brand.name} (${brand.defaultMediaFilter}): ${items.size} items -> ${items.take(3).joinToString { it.title }}")
            assertTrue(items.isNotEmpty(), "Brand '${brand.name}' returned 0 titles!")
        }
    }
}
