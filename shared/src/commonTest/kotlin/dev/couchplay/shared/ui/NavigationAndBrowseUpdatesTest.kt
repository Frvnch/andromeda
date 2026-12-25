package dev.couchplay.shared.ui

import dev.couchplay.shared.data.sources.AniListProvider
import dev.couchplay.shared.data.sources.BrandKind
import dev.couchplay.shared.data.sources.DiscoverSortOption
import dev.couchplay.shared.data.sources.TmdbCatalogProvider
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.ui.i18n.EnglishStrings
import dev.couchplay.shared.ui.i18n.FrenchStrings
import dev.couchplay.shared.ui.screens.sortLibraryItems
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NavigationAndBrowseUpdatesTest {

    @Test
    fun browseViewStateStorePersistsVerticalHorizontalScrollAndFocusAcrossBack() {
        val store = BrowseViewStateStore()
        val pageKey = "tab_MOVIES"
        val shelfKey = "$pageKey::mov_action_thriller"
        val cardKey = "mov_action_thriller::MOVIE:tt1234567"

        store.saveScrollPosition(pageKey, index = 4, offset = 180)
        store.saveScrollPosition(shelfKey, index = 7, offset = 42)
        store.recordClickedCard(pageKey, cardKey)

        // Simulates returning from Detail via Back
        store.triggerFocusRestoreFor(pageKey)
        assertEquals(SavedScrollPosition(4, 180), store.getScrollPosition(pageKey))
        assertEquals(SavedScrollPosition(7, 42), store.getScrollPosition(shelfKey))
        assertEquals(pageKey to cardKey, store.pendingFocusRestore.value)

        // Consuming restores focus once and clears pending signal
        store.consumeFocusRestore(pageKey, cardKey)
        assertNull(store.pendingFocusRestore.value)
        // Saved scroll offsets remain intact until explicitly cleared
        assertEquals(SavedScrollPosition(4, 180), store.getScrollPosition(pageKey))

        // Clearing prefix resets page + shelves cleanly
        store.resetScrollPositionsWithPrefix(pageKey)
        assertEquals(SavedScrollPosition(0, 0), store.getScrollPosition(pageKey))
        assertEquals(SavedScrollPosition(0, 0), store.getScrollPosition(shelfKey))
    }

    @Test
    fun librarySortingPreservesDefaultsAndReordersEverySortMode() {
        val items = listOf(
            MediaItem(id = "a", sourceId = "simkl", type = MediaType.MOVIE, title = "Zeta", year = 2021, rating = 7.2, releaseDate = "2021-05-01", playlistRank = 2),
            MediaItem(id = "b", sourceId = "simkl", type = MediaType.MOVIE, title = "Alpha", year = 2025, rating = 9.1, releaseDate = "2025-11-12", playlistRank = 3),
            MediaItem(id = "c", sourceId = "simkl", type = MediaType.MOVIE, title = "Midway", year = 2023, rating = 8.4, releaseDate = "2023-03-15", playlistRank = 1),
        )

        // Favorites DEFAULT strictly preserves #1..#3 playlist order
        val favDefault = sortLibraryItems(items, LibraryStatusFilter.FAVORITES, LibrarySortMode.DEFAULT)
        assertEquals(listOf("Midway", "Zeta", "Alpha"), favDefault.map { it.title })

        // Upcoming DEFAULT strictly sorts soonest-to-latest
        val upcomingItems = listOf(
            MediaItem(id = "u1", sourceId = "simkl", type = MediaType.MOVIE, title = "Later", releaseDate = "2027-06-10", isUnreleased = true),
            MediaItem(id = "u2", sourceId = "simkl", type = MediaType.MOVIE, title = "Soonest", releaseDate = "2026-12-10", isUnreleased = true),
            MediaItem(id = "u3", sourceId = "simkl", type = MediaType.MOVIE, title = "Middle", releaseDate = "2027-01-20", isUnreleased = true),
        )
        val upDefault = sortLibraryItems(upcomingItems, LibraryStatusFilter.UPCOMING, LibrarySortMode.DEFAULT)
        assertEquals(listOf("Soonest", "Middle", "Later"), upDefault.map { it.title })

        // Explicit RATING / NEWEST / TITLE_AZ genuinely re-order into new lists
        val byRating = sortLibraryItems(items, LibraryStatusFilter.WATCHLIST, LibrarySortMode.RATING)
        assertEquals(listOf("Alpha", "Midway", "Zeta"), byRating.map { it.title })

        val byNewest = sortLibraryItems(items, LibraryStatusFilter.WATCHLIST, LibrarySortMode.NEWEST)
        assertEquals(listOf("Alpha", "Midway", "Zeta"), byNewest.map { it.title })

        val byTitle = sortLibraryItems(items, LibraryStatusFilter.WATCHED, LibrarySortMode.TITLE_AZ)
        assertEquals(listOf("Alpha", "Midway", "Zeta"), byTitle.map { it.title })

        // Original input list must never be mutated in place
        assertEquals(listOf("Zeta", "Alpha", "Midway"), items.map { it.title })

        // Watched DEFAULT ("Recently Added") strictly sorts descending by lastWatchedAt (newest first)
        val watchedItems = listOf(
            MediaItem(id = "w1", sourceId = "simkl", type = MediaType.MOVIE, title = "No Timestamp", year = 2026, lastWatchedAt = null),
            MediaItem(id = "w2", sourceId = "simkl", type = MediaType.MOVIE, title = "Old Watch", year = 2025, lastWatchedAt = "2026-09-01T10:00:00Z"),
            MediaItem(id = "w3", sourceId = "simkl", type = MediaType.SERIES, title = "Most Recent", year = 2021, lastWatchedAt = "2026-12-24T19:00:00Z"),
            MediaItem(id = "w4", sourceId = "simkl", type = MediaType.MOVIE, title = "Mid Watch", year = 2024, lastWatchedAt = "2026-11-15T12:00:00Z"),
        )
        val watchedSorted = sortLibraryItems(watchedItems, LibraryStatusFilter.WATCHED, LibrarySortMode.DEFAULT)
        assertEquals(
            listOf("Most Recent", "Mid Watch", "Old Watch", "No Timestamp"),
            watchedSorted.map { it.title },
        )

        // Custom LISTS DEFAULT preserves playlistRank order
        val listsDefault = sortLibraryItems(items, LibraryStatusFilter.LISTS, LibrarySortMode.DEFAULT)
        assertEquals(listOf("Midway", "Zeta", "Alpha"), listsDefault.map { it.title })
    }

    @Test
    fun tmdbNetworksAndStudiosHaveVerifiedIdsAndLogoParsing() {
        assertTrue(TmdbCatalogProvider.STREAMING_NETWORKS.size >= 10)
        assertTrue(TmdbCatalogProvider.FILM_STUDIOS.size >= 10)

        val netflix = TmdbCatalogProvider.STREAMING_NETWORKS.firstOrNull { it.name == "Netflix" }
        assertNotNull(netflix)
        assertEquals(BrandKind.NETWORK, netflix.kind)
        assertEquals(213, netflix.tmdbNetworkId)
        assertEquals(8, netflix.tmdbWatchProviderId)

        val a24 = TmdbCatalogProvider.FILM_STUDIOS.firstOrNull { it.name == "A24" }
        assertNotNull(a24)
        assertEquals(BrandKind.STUDIO, a24.kind)
        assertEquals(41077, a24.tmdbCompanyId)

        val provider = TmdbCatalogProvider()
        val parsed = provider.parseTmdbLogoUrl("""{"id":213,"name":"Netflix","logo_path":"/wwemzKWzjKYJFfCeiB57q3r4Bcm.png"}""")
        assertEquals("https://image.tmdb.org/t/p/w500/wwemzKWzjKYJFfCeiB57q3r4Bcm.png", parsed)
    }

    @Test
    fun tmdbAndAniListSortParametersMapAccurately() {
        val tmdb = TmdbCatalogProvider()

        val movieTopRated = LinkedHashMap<String, String>()
        tmdb.applyDiscoverSortParams(movieTopRated, MediaType.MOVIE, DiscoverSortOption.TOP_RATED, todayIso = "2026-12-05")
        assertEquals("vote_average.desc", movieTopRated["sort_by"])
        assertEquals("200", movieTopRated["vote_count.gte"])

        val tvTopRated = LinkedHashMap<String, String>()
        tmdb.applyDiscoverSortParams(tvTopRated, MediaType.SERIES, DiscoverSortOption.TOP_RATED, todayIso = "2026-12-05")
        assertEquals("vote_average.desc", tvTopRated["sort_by"])
        assertEquals("100", tvTopRated["vote_count.gte"])

        val movieNewest = LinkedHashMap<String, String>()
        tmdb.applyDiscoverSortParams(movieNewest, MediaType.MOVIE, DiscoverSortOption.NEWEST, todayIso = "2026-12-05")
        assertEquals("primary_release_date.desc", movieNewest["sort_by"])
        assertEquals("2026-12-05", movieNewest["primary_release_date.lte"])

        val scopedTrending = LinkedHashMap<String, String>()
        tmdb.applyDiscoverSortParams(scopedTrending, MediaType.MOVIE, DiscoverSortOption.TRENDING, isScoped = true, todayIso = "2026-12-05")
        assertEquals("popularity.desc", scopedTrending["sort_by"])
        assertNotNull(scopedTrending["primary_release_date.gte"])
        assertNotEquals("2026-12-05", scopedTrending["primary_release_date.gte"])

        val aniList = AniListProvider()
        assertEquals("[POPULARITY_DESC]", aniList.aniListSortClauseFor(DiscoverSortOption.MOST_POPULAR))
        assertEquals("[SCORE_DESC]", aniList.aniListSortClauseFor(DiscoverSortOption.TOP_RATED))
        assertEquals("[TRENDING_DESC]", aniList.aniListSortClauseFor(DiscoverSortOption.TRENDING))
        assertEquals("[START_DATE_DESC]", aniList.aniListSortClauseFor(DiscoverSortOption.NEWEST))
        assertEquals("[TITLE_ENGLISH]", aniList.aniListSortClauseFor(DiscoverSortOption.TITLE_AZ))
    }

    @Test
    fun localizedStringsExistForDiscoverBrandsMoreAndLibrarySort() {
        assertEquals("More", EnglishStrings.moreBtn)
        assertEquals("Plus", FrenchStrings.moreBtn)
        assertEquals("Streaming & TV Networks", EnglishStrings.discoverStreamingNetworks)
        assertEquals("Chaînes & Plateformes", FrenchStrings.discoverStreamingNetworks)
        assertEquals("Film Studios", EnglishStrings.discoverFilmStudios)
        assertEquals("Studios de cinéma", FrenchStrings.discoverFilmStudios)
        assertEquals("Title A–Z", EnglishStrings.sortTitleAz)
        assertEquals("Titre A–Z", FrenchStrings.sortTitleAz)
    }
}
