package dev.couchplay.shared.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.data.simkl.SimklClient
import dev.couchplay.shared.data.simkl.SimklLibraryBundle
import dev.couchplay.shared.data.simkl.SimklPlanToWatch
import dev.couchplay.shared.data.simkl.SimklReleaseNotification
import dev.couchplay.shared.data.simkl.SimklSyncStatus
import dev.couchplay.shared.data.simkl.SimklUserStats
import dev.couchplay.shared.data.simkl.SimklWatchingShow
import dev.couchplay.shared.model.ContentCategory
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.SimklProfileConfig
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.platform.localDateIsoToday
import dev.couchplay.shared.ui.LibrarySortMode
import dev.couchplay.shared.ui.LibraryStatusFilter
import dev.couchplay.shared.ui.LibraryTypeFilter
import dev.couchplay.shared.ui.LibraryUiState
import dev.couchplay.shared.ui.LocalBrowseViewStateStore
import dev.couchplay.shared.ui.NavTab
import dev.couchplay.shared.ui.components.PixelStarsBackground
import dev.couchplay.shared.ui.components.FocusableSurface
import dev.couchplay.shared.ui.components.LocalFocusTrapRegistry
import dev.couchplay.shared.ui.components.LocalIsTvDevice
import dev.couchplay.shared.ui.components.LocalTvBrowseNavCoordinator
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.matteSurface
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.rememberCardRestoreFocusRequester
import dev.couchplay.shared.ui.rememberPendingFocusKeyFor
import dev.couchplay.shared.ui.rememberPersistentLazyGridState
import dev.couchplay.shared.ui.theme.LocalAndromedaAccent
import dev.couchplay.shared.ui.theme.CouchColors
import kotlinx.coroutines.launch

internal fun sortLibraryItems(
    items: List<MediaItem>,
    statusFilter: LibraryStatusFilter,
    sortMode: LibrarySortMode,
): List<MediaItem> = when (sortMode) {
    LibrarySortMode.DEFAULT -> when (statusFilter) {
        LibraryStatusFilter.FAVORITES ->
            items.sortedWith(
                compareBy<MediaItem> { if (it.type == MediaType.MOVIE) 0 else 1 }
                    .thenBy { it.playlistRank ?: Int.MAX_VALUE }
                    .thenBy { it.title.lowercase() },
            )
        LibraryStatusFilter.UPCOMING ->
            SimklClient.sortUpcomingChronologically(items, excludeMissingDates = false)
        LibraryStatusFilter.WATCHLIST, LibraryStatusFilter.WATCHED -> items.toList()
    }
    LibrarySortMode.RATING -> items.sortedWith(
        compareByDescending<MediaItem> { it.rating ?: -1.0 }
            .thenByDescending { it.year ?: 0 }
            .thenBy { it.title.lowercase() },
    )
    LibrarySortMode.NEWEST -> items.sortedWith(
        compareByDescending<MediaItem> {
            it.releaseDate?.takeIf { d -> d.length >= 4 } ?: it.year?.let { y -> "$y-01-01" } ?: ""
        }
            .thenByDescending { it.rating ?: 0.0 }
            .thenBy { it.title.lowercase() },
    )
    LibrarySortMode.TITLE_AZ -> items.sortedWith(
        compareBy<MediaItem> { it.title.lowercase() }
            .thenByDescending { it.year ?: 0 },
    )
}

private data class LibrarySection(
    val key: String,
    val title: String,
    val items: List<MediaItem>,
)

private fun MediaItem.isLibraryDocumentary(): Boolean =
    isDocumentary || genres.any { it.equals("Documentary", ignoreCase = true) }

internal fun filterLibraryItemsByType(
    items: List<MediaItem>,
    typeFilter: LibraryTypeFilter,
    showDocPill: Boolean,
): List<MediaItem> = when (typeFilter) {
    LibraryTypeFilter.MOVIES -> items.filter {
        it.type == MediaType.MOVIE && !it.isAnime && (!showDocPill || !it.isLibraryDocumentary())
    }
    LibraryTypeFilter.TV_SHOWS -> items.filter {
        it.type == MediaType.SERIES && !it.isAnime && (!showDocPill || !it.isLibraryDocumentary())
    }
    LibraryTypeFilter.ANIME -> items.filter { it.isAnime }
    LibraryTypeFilter.DOCUMENTARIES -> items.filter { it.isLibraryDocumentary() }
}

/**
 * Smart Default Library Tab resolver:
 * - Never lands on an empty tab (e.g. empty Movies / Films) when another enabled tab (e.g. TV Shows) has items.
 * - Within Watchlist/Watched, skips empty media type tabs in order: Movies -> TV Shows -> Anime -> Documentaries.
 * - If the default status tab itself has 0 items across all types (and user hasn't explicitly chosen a status tab),
 *   falls back to the first non-empty status tab (Watchlist -> Watched -> Favorites -> Upcoming) and its first non-empty type.
 */
internal fun resolveSmartDefaultLibrarySelection(
    currentStatus: LibraryStatusFilter,
    currentType: LibraryTypeFilter,
    watchlistItems: List<MediaItem>,
    watchedItems: List<MediaItem>,
    favoritesItems: List<MediaItem>,
    upcomingItems: List<MediaItem>,
    showAnimePill: Boolean,
    showDocPill: Boolean,
    allowStatusSwitch: Boolean = true,
): Pair<LibraryStatusFilter, LibraryTypeFilter> {
    val enabledTypes = buildList {
        add(LibraryTypeFilter.MOVIES)
        add(LibraryTypeFilter.TV_SHOWS)
        if (showAnimePill) add(LibraryTypeFilter.ANIME)
        if (showDocPill) add(LibraryTypeFilter.DOCUMENTARIES)
    }
    val safeType = if (currentType in enabledTypes) currentType else LibraryTypeFilter.MOVIES

    fun baseFor(status: LibraryStatusFilter): List<MediaItem> = when (status) {
        LibraryStatusFilter.WATCHLIST -> watchlistItems
        LibraryStatusFilter.WATCHED -> watchedItems
        LibraryStatusFilter.FAVORITES -> favoritesItems
        LibraryStatusFilter.UPCOMING -> upcomingItems
    }

    fun isDivided(status: LibraryStatusFilter): Boolean =
        status == LibraryStatusFilter.FAVORITES || status == LibraryStatusFilter.UPCOMING

    fun firstNonEmptyTypeFor(status: LibraryStatusFilter): LibraryTypeFilter? {
        val base = baseFor(status)
        if (base.isEmpty()) return null
        if (isDivided(status)) return safeType
        if (filterLibraryItemsByType(base, safeType, showDocPill).isNotEmpty()) return safeType
        return enabledTypes.firstOrNull { t -> filterLibraryItemsByType(base, t, showDocPill).isNotEmpty() }
    }

    // 1. Keep current status if its current type or another enabled type has items
    firstNonEmptyTypeFor(currentStatus)?.let { pickedType ->
        return currentStatus to pickedType
    }

    // 2. If entire current status is empty and status auto-switch is allowed, pick first non-empty status tab
    if (allowStatusSwitch) {
        val statusOrder = listOf(
            LibraryStatusFilter.WATCHLIST,
            LibraryStatusFilter.WATCHED,
            LibraryStatusFilter.FAVORITES,
            LibraryStatusFilter.UPCOMING,
        )
        for (st in statusOrder) {
            if (st == currentStatus) continue
            firstNonEmptyTypeFor(st)?.let { pickedType ->
                return st to pickedType
            }
        }
    }

    return currentStatus to safeType
}

/**
 * Library Tab:
 * - Disconnected state routes straight to Settings > Connections.
 * - Top Stats Summary: strictly 3 Simkl API stat cards (Movies Watched, Episodes Watched, Hours Watched).
 * - 2-Row Filter Bar:
 *     Row 1 (Inline Status + Media Type):
 *       [Watchlist | Watched | Favorites | Upcoming]  [Movies | TV Shows | [Anime] | [Documentaries]]
 *       (responsive FlowRow wrap on narrow windows; Media Type greyed-out & D-pad skipped on Favorites & Upcoming)
 *     Row 2: Search input + Sources pill + Sort cycle
 * - Persists active filters, sort, search text, scroll offset, and D-pad card focus across Detail navigation.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SimklScreen(
    uiState: LibraryUiState,
    onUpdateUiState: ((LibraryUiState) -> LibraryUiState) -> Unit,
    simklConfig: SimklProfileConfig,
    watchingShows: List<SimklWatchingShow>,
    planToWatch: SimklPlanToWatch,
    releaseNotifications: List<SimklReleaseNotification>,
    userStats: SimklUserStats = SimklUserStats(),
    libraryBundle: SimklLibraryBundle = SimklLibraryBundle(),
    syncStatus: SimklSyncStatus = SimklSyncStatus.IDLE,
    syncErrorMessage: String? = null,
    preferences: UserPreferences = UserPreferences(),
    isDesktop: Boolean = true,
    onOpenDetail: (MediaItem) -> Unit,
    onSyncNow: () -> Unit,
    onOpenSimklSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val isTv = LocalIsTvDevice.current
    val scope = rememberCoroutineScope()
    val viewStateStore = LocalBrowseViewStateStore.current
    val navCoordinator = LocalTvBrowseNavCoordinator.current
    val focusTrapRegistry = LocalFocusTrapRegistry.current
    val pageKey = "tab_${NavTab.SIMKL.name}"
    val pendingFocusKey = rememberPendingFocusKeyFor(pageKey)
    val connectBtnFocus = remember { FocusRequester() }
    val firstStatusPillFocus = remember { FocusRequester() }
    val filterRowFocus = remember { FocusRequester() }
    val firstGridCardFocus = remember { FocusRequester() }

    DisposableEffect(navCoordinator, simklConfig.connected, connectBtnFocus, firstStatusPillFocus) {
        val target = if (simklConfig.connected) firstStatusPillFocus else connectBtnFocus
        navCoordinator.firstContentFocusRequester = target
        onDispose {
            if (navCoordinator.firstContentFocusRequester === target) {
                navCoordinator.firstContentFocusRequester = null
            }
        }
    }

    val statusFilter = uiState.statusFilter
    val typeFilter = uiState.typeFilter
    val searchText = uiState.searchText
    val sortMode = uiState.sortMode

    val showAnimePill = preferences.isCategoryEnabled(ContentCategory.ANIME)
    val showDocPill = preferences.isCategoryEnabled(ContentCategory.DOCUMENTARY)

    // Synchronously resolve disabled type filters so frame 1 never renders a falsely empty view
    val effectiveTypeFilter = when {
        typeFilter == LibraryTypeFilter.ANIME && !showAnimePill -> LibraryTypeFilter.MOVIES
        typeFilter == LibraryTypeFilter.DOCUMENTARIES && !showDocPill -> LibraryTypeFilter.MOVIES
        else -> typeFilter
    }

    // Auto-fallback to Movies if Anime or Documentary is disabled in Settings > General while selected
    LaunchedEffect(showAnimePill, showDocPill, typeFilter) {
        if (effectiveTypeFilter != typeFilter) {
            onUpdateUiState { it.copy(typeFilter = effectiveTypeFilter) }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        PixelStarsBackground(intensity = 0.09f)

        // Disconnected State: "Connect to Simkl" navigates directly to Settings > Connections
        if (!simklConfig.connected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 48.dp, vertical = if (isTv) 76.dp else 86.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 540.dp)
                        .matteSurface(
                            shape = RoundedCornerShape(24.dp),
                            tint = Color(0xFF222222),
                        )
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = LocalAndromedaAccent.current.primary,
                        modifier = Modifier.size(40.dp),
                    )
                    Text(
                        text = strings.libraryConnectTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                    )
                    Text(
                        text = strings.libraryConnectBody,
                        style = MaterialTheme.typography.bodyLarge,
                        color = CouchColors.TextSecondary,
                    )
                    Spacer(Modifier.height(6.dp))
                    TvActionButton(
                        label = strings.libraryConnectButton,
                        primary = true,
                        leadingIcon = Icons.Rounded.AutoAwesome,
                        modifier = Modifier
                            .focusRequester(connectBtnFocus)
                            .then(
                                if (isTv) {
                                    Modifier.onPreviewKeyEvent { ev ->
                                        if (ev.key == Key.DirectionUp && ev.type == KeyEventType.KeyDown) {
                                            navCoordinator.focusTopNav()
                                        } else {
                                            false
                                        }
                                    }
                                } else {
                                    Modifier
                                },
                            ),
                        onClick = onOpenSimklSettings,
                    )
                }
            }
            return
        }

        val todayIso = remember { localDateIsoToday() }
        val todayYear = remember(todayIso) { todayIso.take(4).toIntOrNull() ?: 2026 }

        val watchlistCombined = remember(libraryBundle.watchlist, libraryBundle.watching, planToWatch) {
            val base = if (libraryBundle.watchlist.isNotEmpty() || libraryBundle.watching.isNotEmpty()) {
                libraryBundle.watchlist + libraryBundle.watching
            } else {
                planToWatch.movies + planToWatch.shows
            }
            base.distinctBy { "${it.type}:${it.canonicalKey()}" }
        }
        val favoritesCombined = remember(libraryBundle.favoriteMovies, libraryBundle.favoriteShows) {
            libraryBundle.favoriteMovies + libraryBundle.favoriteShows
        }
        val upcomingFromLibrary = remember(libraryBundle.upcoming, watchlistCombined, todayIso, todayYear) {
            val resolved = libraryBundle.upcoming
            val baseUpcoming = if (resolved.isNotEmpty()) {
                resolved
            } else {
                watchlistCombined.mapNotNull { item ->
                    val hasFutureDate = SimklClient.isValidIsoDate(item.releaseDate) && (item.releaseDate ?: "") > todayIso
                    val hasFutureYear = item.year != null && item.year > todayYear
                    val isUpcomingItem = item.isUnreleased || item.isNewSeason || hasFutureDate || hasFutureYear
                    if (!isUpcomingItem) return@mapNotNull null
                    when {
                        item.isNewSeason -> item.copy(isNewSeason = true, isUnreleased = false, playlistRank = null)
                        else -> item.copy(isUnreleased = true, isNewSeason = false, playlistRank = null)
                    }
                }
            }
            SimklClient.sortUpcomingChronologically(
                items = baseUpcoming.distinctBy { "${it.type}:${it.canonicalKey()}" },
                excludeMissingDates = false,
            )
        }

        val isDividedStatus = statusFilter == LibraryStatusFilter.FAVORITES ||
            statusFilter == LibraryStatusFilter.UPCOMING

        fun MediaItem.isDocumentaryItem(): Boolean = isLibraryDocumentary()

        // Smart default tab: skip empty Movies/Films (or empty status tab) automatically when another Library tab has items.
        LaunchedEffect(
            watchlistCombined,
            libraryBundle.watched,
            favoritesCombined,
            upcomingFromLibrary,
            statusFilter,
            effectiveTypeFilter,
            uiState.userSelectedStatus,
            uiState.userSelectedType,
            searchText,
            showAnimePill,
            showDocPill,
        ) {
            if (searchText.isNotBlank()) return@LaunchedEffect
            if (uiState.userSelectedType) return@LaunchedEffect
            val (nextStatus, nextType) = resolveSmartDefaultLibrarySelection(
                currentStatus = statusFilter,
                currentType = effectiveTypeFilter,
                watchlistItems = watchlistCombined,
                watchedItems = libraryBundle.watched,
                favoritesItems = favoritesCombined,
                upcomingItems = upcomingFromLibrary,
                showAnimePill = showAnimePill,
                showDocPill = showDocPill,
                allowStatusSwitch = !uiState.userSelectedStatus,
            )
            if (nextStatus != statusFilter || nextType != typeFilter) {
                onUpdateUiState {
                    it.copy(
                        statusFilter = nextStatus,
                        typeFilter = nextType,
                    )
                }
            }
        }

        val displayedItems = remember(
            statusFilter,
            effectiveTypeFilter,
            searchText,
            sortMode,
            libraryBundle,
            watchlistCombined,
            favoritesCombined,
            upcomingFromLibrary,
            showDocPill,
            isDividedStatus,
        ) {
            val base = when (statusFilter) {
                LibraryStatusFilter.WATCHLIST -> watchlistCombined
                LibraryStatusFilter.WATCHED -> libraryBundle.watched
                LibraryStatusFilter.FAVORITES -> favoritesCombined
                LibraryStatusFilter.UPCOMING -> upcomingFromLibrary
            }
            val typed = if (isDividedStatus) {
                base
            } else {
                filterLibraryItemsByType(base, effectiveTypeFilter, showDocPill)
            }
            val q = searchText.trim().lowercase()
            val queried = if (q.isEmpty()) typed else typed.filter { it.title.lowercase().contains(q) }
            sortLibraryItems(queried, statusFilter, sortMode)
        }

        val dividedSections = remember(
            displayedItems,
            statusFilter,
            strings.isFrench,
            showAnimePill,
            showDocPill,
        ) {
            when (statusFilter) {
                LibraryStatusFilter.FAVORITES -> buildList {
                    val favMovies = displayedItems.filter { it.type == MediaType.MOVIE }
                    val favShows = displayedItems.filter { it.type == MediaType.SERIES && !it.isAnime }
                    val favAnime = displayedItems.filter { it.type == MediaType.SERIES && it.isAnime }
                    if (favMovies.isNotEmpty()) {
                        add(LibrarySection("fav_movies", strings.libSectionFavMovies, favMovies))
                    }
                    if (favShows.isNotEmpty()) {
                        add(LibrarySection("fav_shows", strings.libSectionFavShows, favShows))
                    }
                    if (favAnime.isNotEmpty()) {
                        add(LibrarySection("fav_anime", strings.libSectionFavAnime, favAnime))
                    }
                }
                LibraryStatusFilter.UPCOMING -> buildList {
                    val upDocs = if (showDocPill) displayedItems.filter { it.isDocumentaryItem() } else emptyList()
                    val upDocKeys = upDocs.map { "${it.type}:${it.canonicalKey()}" }.toSet()
                    val remaining = displayedItems.filterNot { "${it.type}:${it.canonicalKey()}" in upDocKeys }
                    val upAnime = if (showAnimePill) remaining.filter { it.isAnime } else emptyList()
                    val upMovies = remaining.filter { it.type == MediaType.MOVIE && !it.isAnime }
                    val upShows = remaining.filter { it.type == MediaType.SERIES && (!showAnimePill || !it.isAnime) }
                    if (upMovies.isNotEmpty()) {
                        add(LibrarySection("up_movies", strings.libSectionUpcomingMovies, upMovies))
                    }
                    if (upShows.isNotEmpty()) {
                        add(LibrarySection("up_shows", strings.libSectionUpcomingShows, upShows))
                    }
                    if (upAnime.isNotEmpty()) {
                        add(LibrarySection("up_anime", strings.libSectionUpcomingAnime, upAnime))
                    }
                    if (upDocs.isNotEmpty()) {
                        add(LibrarySection("up_docs", strings.libSectionUpcomingDocs, upDocs))
                    }
                }
                else -> emptyList()
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 44.dp, end = 44.dp, top = if (isTv) 72.dp else 80.dp),
            verticalArrangement = Arrangement.spacedBy(if (isTv) 10.dp else 14.dp),
        ) {
            // Top Row: Library Title (broken standalone top-right Sync button removed — use Row 3 Sync action)
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = strings.libraryTitle,
                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 26.sp),
                    color = Color.White,
                )
                if (simklConfig.username.isNotBlank()) {
                    Text(
                        text = "Simkl · ${simklConfig.username}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = CouchColors.TextSecondary,
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SimklStatCard(
                    label = if (userStats.moviesWatched == 1) strings.statMovieWatched else strings.statMoviesWatched,
                    value = userStats.moviesWatched,
                    icon = Icons.Rounded.Movie,
                )
                SimklStatCard(
                    label = if (userStats.episodesWatched == 1) strings.statEpisodeWatched else strings.statEpisodesWatched,
                    value = userStats.episodesWatched,
                    icon = Icons.Rounded.Tv,
                )
                SimklStatCard(
                    label = if (userStats.totalHoursWatched == 1) strings.statHourWatched else strings.statHoursWatched,
                    value = userStats.totalHoursWatched,
                    icon = Icons.Rounded.Schedule,
                )
            }

            // Row 1 — Inline Status Pills + Media Type Pills (responsive FlowRow wrap on narrow windows)
            val typeRowEnabled = !isDividedStatus
            val upcomingFocusRequester = remember { FocusRequester() }
            val moviesFocusRequester = remember { FocusRequester() }

            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isTv) {
                            Modifier
                                .onFocusChanged { state ->
                                    if (state.hasFocus) navCoordinator.scrollToTop()
                                }
                                .onPreviewKeyEvent { ev ->
                                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    when (ev.key) {
                                        Key.DirectionUp -> navCoordinator.focusTopNav()
                                        Key.DirectionDown -> runCatching { filterRowFocus.requestFocus(); true }.getOrDefault(false)
                                        else -> false
                                    }
                                }
                        } else {
                            Modifier
                        },
                    ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Group 1 — Status Pills: Watchlist | Watched | Favorites | Upcoming
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .height(if (isTv) 46.dp else 42.dp)
                        .then(if (!isTv) Modifier.clip(RoundedCornerShape(14.dp)) else Modifier)
                        .background(Color(0xFF211E23), RoundedCornerShape(14.dp))
                        .border(1.dp, Color(0x18FFFFFF), RoundedCornerShape(14.dp))
                        .padding(horizontal = if (isTv) 6.dp else 4.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LibraryFilterPill(
                        label = strings.filterWatchlist,
                        count = watchlistCombined.size,
                        icon = Icons.Rounded.Star,
                        selected = statusFilter == LibraryStatusFilter.WATCHLIST,
                        selectedBg = Color(0xFFD97706),
                        modifier = Modifier.focusRequester(firstStatusPillFocus),
                        onClick = {
                            onUpdateUiState {
                                it.copy(
                                    statusFilter = LibraryStatusFilter.WATCHLIST,
                                    userSelectedStatus = true,
                                    userSelectedType = false,
                                )
                            }
                        },
                    )
                    LibraryFilterPill(
                        label = strings.filterWatched,
                        count = libraryBundle.watched.size,
                        icon = Icons.Rounded.Check,
                        selected = statusFilter == LibraryStatusFilter.WATCHED,
                        selectedBg = Color(0xFF16A34A),
                        onClick = {
                            onUpdateUiState {
                                it.copy(
                                    statusFilter = LibraryStatusFilter.WATCHED,
                                    userSelectedStatus = true,
                                    userSelectedType = false,
                                )
                            }
                        },
                    )
                    LibraryFilterPill(
                        label = strings.filterFavorites,
                        count = favoritesCombined.size,
                        icon = Icons.Rounded.Favorite,
                        selected = statusFilter == LibraryStatusFilter.FAVORITES,
                        selectedBg = Color(0xFFE11D48),
                        onClick = {
                            onUpdateUiState {
                                it.copy(
                                    statusFilter = LibraryStatusFilter.FAVORITES,
                                    userSelectedStatus = true,
                                    userSelectedType = false,
                                )
                            }
                        },
                    )
                    LibraryFilterPill(
                        label = strings.filterUpcoming,
                        count = upcomingFromLibrary.size,
                        icon = Icons.Rounded.CalendarMonth,
                        selected = statusFilter == LibraryStatusFilter.UPCOMING,
                        selectedBg = Color(0xFFB45309),
                        modifier = Modifier
                            .focusRequester(upcomingFocusRequester)
                            .focusProperties {
                                if (typeRowEnabled) right = moviesFocusRequester
                            },
                        onClick = {
                            onUpdateUiState {
                                it.copy(
                                    statusFilter = LibraryStatusFilter.UPCOMING,
                                    userSelectedStatus = true,
                                    userSelectedType = false,
                                )
                            }
                        },
                    )
                }

                // Group 2 — Media Type Pills: Movies | TV Shows | [Anime] | [Documentaries]
                // Visually greyed out, non-clickable, and skipped by D-pad focus when inside divided tabs (Favorites & Upcoming)
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .height(if (isTv) 46.dp else 42.dp)
                        .alpha(if (typeRowEnabled) 1f else 0.36f)
                        .focusProperties { canFocus = typeRowEnabled }
                        .then(if (!isTv) Modifier.clip(RoundedCornerShape(14.dp)) else Modifier)
                        .background(Color(0xFF211E23), RoundedCornerShape(14.dp))
                        .border(1.dp, Color(0x18FFFFFF), RoundedCornerShape(14.dp))
                        .padding(horizontal = if (isTv) 6.dp else 4.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LibraryFilterPill(
                        label = strings.discoverMovies,
                        count = null,
                        icon = Icons.Rounded.Movie,
                        iconTint = Color(0xFFFF4D6D),
                        selected = typeRowEnabled && typeFilter == LibraryTypeFilter.MOVIES,
                        selectedBg = Color(0xFF3A3D4B),
                        enabled = typeRowEnabled,
                        modifier = if (typeRowEnabled) {
                            Modifier
                                .focusRequester(moviesFocusRequester)
                                .focusProperties { left = upcomingFocusRequester }
                        } else {
                            Modifier
                        },
                        onClick = {
                            onUpdateUiState {
                                it.copy(typeFilter = LibraryTypeFilter.MOVIES, userSelectedType = true)
                            }
                        },
                    )
                    LibraryFilterPill(
                        label = strings.discoverTvShows,
                        count = null,
                        icon = Icons.Rounded.Tv,
                        iconTint = Color(0xFFA855F7),
                        selected = typeRowEnabled && typeFilter == LibraryTypeFilter.TV_SHOWS,
                        selectedBg = Color(0xFF3A3D4B),
                        enabled = typeRowEnabled,
                        onClick = {
                            onUpdateUiState {
                                it.copy(typeFilter = LibraryTypeFilter.TV_SHOWS, userSelectedType = true)
                            }
                        },
                    )
                    if (showAnimePill) {
                        LibraryFilterPill(
                            label = strings.filterAnime,
                            count = null,
                            icon = Icons.Rounded.AutoAwesome,
                            iconTint = Color(0xFFF472B6),
                            selected = typeRowEnabled && typeFilter == LibraryTypeFilter.ANIME,
                            selectedBg = Color(0xFF3A3D4B),
                            enabled = typeRowEnabled,
                            onClick = {
                                onUpdateUiState {
                                    it.copy(typeFilter = LibraryTypeFilter.ANIME, userSelectedType = true)
                                }
                            },
                        )
                    }
                    if (showDocPill) {
                        LibraryFilterPill(
                            label = strings.filterDocumentaries,
                            count = null,
                            icon = Icons.Rounded.Public,
                            iconTint = Color(0xFF34D399),
                            selected = typeRowEnabled && typeFilter == LibraryTypeFilter.DOCUMENTARIES,
                            selectedBg = Color(0xFF3A3D4B),
                            enabled = typeRowEnabled,
                            onClick = {
                                onUpdateUiState {
                                    it.copy(typeFilter = LibraryTypeFilter.DOCUMENTARIES, userSelectedType = true)
                                }
                            },
                        )
                    }
                }
            }

            // Row 3 — Search Input (Click-to-Edit on TV) + Sync Action + Sort Dropdown
            val syncBtnFocus = remember { FocusRequester() }
            val sortBtnFocus = remember { FocusRequester() }
            val isSyncing = syncStatus == SimklSyncStatus.SYNCING
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isTv) {
                            Modifier.onPreviewKeyEvent { ev ->
                                if (focusTrapRegistry.activeTextEditDismiss != null) return@onPreviewKeyEvent false
                                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when (ev.key) {
                                    Key.DirectionUp -> runCatching { firstStatusPillFocus.requestFocus(); true }.getOrDefault(false)
                                    Key.DirectionDown -> if (displayedItems.isNotEmpty()) {
                                        runCatching { firstGridCardFocus.requestFocus(); true }.getOrDefault(false)
                                    } else {
                                        false
                                    }
                                    else -> false
                                }
                            }
                        } else {
                            Modifier
                        },
                    ),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TvTextField(
                    value = searchText,
                    onValueChange = { next -> onUpdateUiState { it.copy(searchText = next) } },
                    placeholder = strings.librarySearchPlaceholder,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(filterRowFocus)
                        .then(
                            if (isTv) Modifier.focusProperties { right = syncBtnFocus } else Modifier,
                        ),
                )
                TvActionButton(
                    label = if (isSyncing) strings.librarySyncingBtn else strings.librarySyncBtn,
                    leadingIcon = Icons.Rounded.Refresh,
                    compact = true,
                    modifier = if (isTv) {
                        Modifier
                            .focusRequester(syncBtnFocus)
                            .focusProperties {
                                left = filterRowFocus
                                right = sortBtnFocus
                            }
                    } else {
                        Modifier
                    },
                    onClick = { if (!isSyncing) onSyncNow() },
                )
                val sortLabel = when (sortMode) {
                    LibrarySortMode.DEFAULT -> when (statusFilter) {
                        LibraryStatusFilter.FAVORITES -> strings.librarySortPlaylistOrder
                        LibraryStatusFilter.UPCOMING -> strings.librarySortSoonest
                        LibraryStatusFilter.WATCHLIST, LibraryStatusFilter.WATCHED -> strings.librarySortRecentlyAdded
                    }
                    LibrarySortMode.RATING -> strings.librarySortRating
                    LibrarySortMode.NEWEST -> strings.librarySortNewest
                    LibrarySortMode.TITLE_AZ -> strings.librarySortTitleAz
                }
                TvActionButton(
                    label = sortLabel,
                    leadingIcon = Icons.AutoMirrored.Rounded.Sort,
                    compact = true,
                    modifier = if (isTv) {
                        Modifier
                            .focusRequester(sortBtnFocus)
                            .focusProperties { left = syncBtnFocus }
                    } else {
                        Modifier
                    },
                    onClick = {
                        val all = LibrarySortMode.entries
                        val next = all[(all.indexOf(sortMode) + 1) % all.size]
                        onUpdateUiState { it.copy(sortMode = next) }
                    },
                )
            }

            // Grid, Loading, Expired Session, Rate-Limited, or Empty State
            val totalLibraryCount = watchlistCombined.size + libraryBundle.watched.size + favoritesCombined.size + upcomingFromLibrary.size
            when {
                syncStatus == SimklSyncStatus.AUTH_EXPIRED && totalLibraryCount == 0 -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.widthIn(max = 460.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0x24FF6B6B))
                                    .border(1.dp, Color(0x4DFF6B6B), RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = CouchColors.DangerCoral,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                            Text(
                                text = strings.simklSessionExpiredTitle,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                            )
                            Text(
                                text = strings.simklSessionExpiredBody,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CouchColors.TextSecondary,
                            )
                            Spacer(Modifier.height(4.dp))
                            TvActionButton(
                                label = strings.simklReconnectBtn,
                                primary = true,
                                leadingIcon = Icons.Rounded.AutoAwesome,
                                onClick = onOpenSimklSettings,
                            )
                        }
                    }
                }
                syncStatus == SimklSyncStatus.SYNCING && displayedItems.isEmpty() && totalLibraryCount == 0 -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(32.dp),
                            )
                            Text(
                                text = strings.simklSyncingLibrary,
                                style = MaterialTheme.typography.titleMedium,
                                color = CouchColors.TextSecondary,
                            )
                        }
                    }
                }
                syncStatus == SimklSyncStatus.RATE_LIMITED && displayedItems.isEmpty() && totalLibraryCount == 0 -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.widthIn(max = 460.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0x24F59E0B))
                                    .border(1.dp, Color(0x4DF59E0B), RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = Color(0xFFF59E0B),
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                            Text(
                                text = strings.simklRateLimitedTitle,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                            )
                            Text(
                                text = syncErrorMessage ?: strings.simklRateLimitedBody,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CouchColors.TextSecondary,
                            )
                            Spacer(Modifier.height(4.dp))
                            TvActionButton(
                                label = strings.simklRetrySyncBtn,
                                primary = true,
                                leadingIcon = Icons.Rounded.Refresh,
                                onClick = onSyncNow,
                            )
                        }
                    }
                }
                displayedItems.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.widthIn(max = 420.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0x1E30D158))
                                .border(1.dp, Color(0x4030D158), RoundedCornerShape(16.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = CouchColors.WatchedEmerald,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        Text(
                            text = strings.libraryEmptyTitle,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                        Text(
                            text = strings.libraryEmptyBody,
                            style = MaterialTheme.typography.bodyMedium,
                            color = CouchColors.TextSecondary,
                        )
                    }
                }
                }
                else -> {
                val gridState = rememberPersistentLazyGridState(key = pageKey, itemCount = displayedItems.size)
                DisposableEffect(navCoordinator, gridState, isTv) {
                    val scrollTopHandler: () -> Unit = {
                        if (isTv && (gridState.firstVisibleItemIndex != 0 || gridState.firstVisibleItemScrollOffset != 0)) {
                            scope.launch { gridState.scrollToItem(0, 0) }
                        }
                    }
                    navCoordinator.onScrollToTop = scrollTopHandler
                    onDispose {
                        if (navCoordinator.onScrollToTop === scrollTopHandler) navCoordinator.onScrollToTop = null
                    }
                }
                LaunchedEffect(gridState, navCoordinator, isTv) {
                    val topThresholdPx = if (isTv) 15 else 40
                    snapshotFlow {
                        gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset <= topThresholdPx
                    }.collect { atTop ->
                        if (atTop) navCoordinator.onScrolledToTop?.invoke()
                        else navCoordinator.onScrolledBelowTop?.invoke()
                    }
                }
                LaunchedEffect(statusFilter, typeFilter, sortMode, searchText) {
                    val saved = viewStateStore.getScrollPosition(pageKey)
                    if (saved.index == 0 && saved.offset == 0 &&
                        (gridState.firstVisibleItemIndex != 0 || gridState.firstVisibleItemScrollOffset != 0)
                    ) {
                        gridState.scrollToItem(0, 0)
                    }
                }
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(168.dp),
                    contentPadding = PaddingValues(
                        top = if (isTv) 10.dp else 4.dp,
                        bottom = 44.dp,
                        start = if (isTv) 4.dp else 0.dp,
                        end = if (isTv) 4.dp else 0.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    if (isDividedStatus && dividedSections.isNotEmpty()) {
                        dividedSections.forEachIndexed { secIdx, section ->
                            item(key = "hdr_${section.key}", span = { GridItemSpan(maxLineSpan) }, contentType = "section_header") {
                                Text(
                                    text = section.title,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    modifier = Modifier.padding(
                                        top = if (secIdx == 0) 4.dp else 12.dp,
                                        bottom = 2.dp,
                                    ),
                                )
                            }
                            itemsIndexed(
                                items = section.items,
                                key = { _, it -> "${section.key}:${it.type}:${it.canonicalKey()}:${it.playlistRank ?: 0}" },
                                contentType = { _, _ -> "poster_card" },
                            ) { itemIdx, media ->
                                val cardKey = "lib_${section.key}_${media.type}:${media.canonicalKey()}"
                                val restoreFocus = rememberCardRestoreFocusRequester(pageKey, cardKey, pendingFocusKey)
                                val effectiveFocus = restoreFocus ?: if (secIdx == 0 && itemIdx == 0) firstGridCardFocus else null
                                VerticalDiscoverPosterCard(
                                    item = media,
                                    focusRequester = effectiveFocus,
                                    onClick = {
                                        viewStateStore.saveScrollPosition(
                                            pageKey,
                                            gridState.firstVisibleItemIndex,
                                            gridState.firstVisibleItemScrollOffset,
                                        )
                                        viewStateStore.recordClickedCard(pageKey, cardKey)
                                        onOpenDetail(media)
                                    },
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = displayedItems,
                            key = { _, it -> "${it.type}:${it.canonicalKey()}:${it.playlistRank ?: 0}" },
                            contentType = { _, _ -> "poster_card" },
                        ) { itemIdx, media ->
                            val cardKey = "lib_${media.type}:${media.canonicalKey()}"
                            val restoreFocus = rememberCardRestoreFocusRequester(pageKey, cardKey, pendingFocusKey)
                            val effectiveFocus = restoreFocus ?: if (itemIdx == 0) firstGridCardFocus else null
                            VerticalDiscoverPosterCard(
                                item = media,
                                focusRequester = effectiveFocus,
                                onClick = {
                                    viewStateStore.saveScrollPosition(
                                        pageKey,
                                        gridState.firstVisibleItemIndex,
                                        gridState.firstVisibleItemScrollOffset,
                                    )
                                    viewStateStore.recordClickedCard(pageKey, cardKey)
                                    onOpenDetail(media)
                                },
                            )
                        }
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun SimklStatCard(
    label: String,
    value: Int,
    icon: ImageVector,
) {
    val countColor = LocalAndromedaAccent.current.primary
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF211E23))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = CouchColors.TextSecondary,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = countColor, fontWeight = FontWeight.Bold)) {
                    append(value.toString())
                }
                append(" ")
                append(label)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = CouchColors.TextSecondary,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun LibraryFilterPill(
    label: String,
    count: Int?,
    icon: ImageVector?,
    iconTint: Color? = null,
    selected: Boolean,
    selectedBg: Color,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val labelSize = 13.sp
    val labelCenterFromBaseline = with(LocalDensity.current) { (labelSize * 0.36f).roundToPx() }
    val pillContent: @Composable () -> Unit = {
        Box(
            modifier = Modifier.height(34.dp).padding(horizontal = 13.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected && enabled) Color.White else (iconTint ?: CouchColors.TextSecondary),
                        modifier = Modifier.size(14.dp).alignBy { it.measuredHeight / 2 },
                    )
                }
                Text(
                    text = label,
                    color = if (selected && enabled) Color.White else CouchColors.TextSecondary,
                    fontSize = labelSize,
                    fontWeight = if (selected && enabled) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier.alignBy { it[FirstBaseline] - labelCenterFromBaseline },
                )
                if (count != null) {
                    val countSize = 11.sp
                    Box(
                        modifier = Modifier
                            .alignBy { it.measuredHeight / 2 }
                            .sizeIn(minWidth = 23.dp, minHeight = 23.dp)
                            .background(if (selected && enabled) Color(0x33000000) else Color(0x1CFFFFFF), CircleShape)
                            .padding(horizontal = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = count.toString(),
                            color = if (selected && enabled) Color.White else CouchColors.TextMuted,
                            fontSize = countSize,
                            lineHeight = countSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier.layout { measurable, constraints ->
                                val text = measurable.measure(constraints)
                                val digitCenter = text[FirstBaseline] - (countSize * 0.36f).roundToPx()
                                layout(text.width, text.height) {
                                    text.placeRelative(0, text.height / 2 - digitCenter)
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    if (!enabled) {
        Box(
            modifier = modifier
                .focusProperties { canFocus = false }
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            pillContent()
        }
        return
    }

    FocusableSurface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        containerColor = if (selected) selectedBg else Color.Transparent,
        focusedContainerColor = if (selected) selectedBg else Color(0x28FFFFFF),
        scaleOnFocus = 1.03f,
        recomposeContentOnFocus = false,
    ) {
        pillContent()
    }
}
