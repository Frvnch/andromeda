package dev.couchplay.shared.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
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
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import dev.couchplay.shared.data.simkl.SimklClient
import dev.couchplay.shared.data.simkl.SimklCustomList
import dev.couchplay.shared.data.simkl.SimklLibraryBundle
import dev.couchplay.shared.data.simkl.SimklListFetchResult
import dev.couchplay.shared.data.simkl.SimklPlanToWatch
import dev.couchplay.shared.data.simkl.SimklReleaseNotification
import dev.couchplay.shared.data.simkl.SimklSyncStatus
import dev.seyfarth.tablericons.TablerIcons
import dev.seyfarth.tablericons.filled.Heart as TablerHeartFilled
import dev.seyfarth.tablericons.filled.Star as TablerStarFilled
import dev.seyfarth.tablericons.outlined.ArrowsSort as TablerArrowsSort
import dev.seyfarth.tablericons.outlined.Calendar as TablerCalendar
import dev.seyfarth.tablericons.outlined.Check as TablerCheck
import dev.seyfarth.tablericons.outlined.Clock as TablerClock
import dev.seyfarth.tablericons.outlined.DeviceTv as TablerDeviceTv
import dev.seyfarth.tablericons.outlined.Eye as TablerEye
import dev.seyfarth.tablericons.outlined.EyeOff as TablerEyeOff
import dev.seyfarth.tablericons.outlined.FolderPlus as TablerFolderPlus
import dev.seyfarth.tablericons.outlined.Heart as TablerHeart
import dev.seyfarth.tablericons.outlined.List as TablerList
import dev.seyfarth.tablericons.outlined.Movie as TablerMovie
import dev.seyfarth.tablericons.outlined.Plus as TablerPlus
import dev.seyfarth.tablericons.outlined.Refresh as TablerRefresh
import dev.seyfarth.tablericons.outlined.Sparkles as TablerSparkles
import dev.seyfarth.tablericons.outlined.Star as TablerStar
import dev.seyfarth.tablericons.outlined.Trash as TablerTrash
import dev.seyfarth.tablericons.outlined.World as TablerWorld
import dev.couchplay.shared.data.simkl.SimklUserStats
import dev.couchplay.shared.data.simkl.SimklWatchingShow
import dev.couchplay.shared.model.ContentCategory
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.isFutureUnreleased
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.SimklProfileConfig
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.platform.isRepeatedKeyDown
import dev.couchplay.shared.platform.localDateIsoToday
import dev.couchplay.shared.ui.LibrarySortMode
import dev.couchplay.shared.ui.LibraryStatusFilter
import dev.couchplay.shared.ui.LibraryTypeFilter
import dev.couchplay.shared.ui.LibraryUiState
import dev.couchplay.shared.ui.LocalBrowseViewStateStore
import dev.couchplay.shared.ui.NavTab
import dev.couchplay.shared.ui.components.AndromedaIcons
import dev.couchplay.shared.ui.components.AndromedaTooltip
import dev.couchplay.shared.ui.components.FocusableSurface
import dev.couchplay.shared.ui.components.LocalFocusTrapRegistry
import dev.couchplay.shared.ui.components.LocalIsTvDevice
import dev.couchplay.shared.ui.components.LocalTvBrowseNavCoordinator
import dev.couchplay.shared.ui.components.OverlayTrapEntry
import dev.couchplay.shared.ui.components.PixelStarsBackground
import dev.couchplay.shared.ui.components.QuickActionsKeyGate
import dev.couchplay.shared.ui.components.ResilientCardImage
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.tvGridColumnVerticalNav
import dev.couchplay.shared.ui.components.TvDialogWrapper
import dev.couchplay.shared.ui.components.TvModalFocusEffect
import dev.couchplay.shared.ui.components.TvSelectHoldTracker
import dev.couchplay.shared.ui.components.matteSurface
import kotlin.math.roundToInt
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
        LibraryStatusFilter.FAVORITES, LibraryStatusFilter.LISTS ->
            items.sortedWith(
                compareBy<MediaItem> { it.playlistRank ?: Int.MAX_VALUE }
                    .thenBy { if (it.type == MediaType.MOVIE) 0 else 1 }
                    .thenBy { it.title.lowercase() },
            )
        LibraryStatusFilter.UPCOMING ->
            SimklClient.sortUpcomingChronologically(items, excludeMissingDates = false)
        LibraryStatusFilter.WATCHED ->
            items.sortedWith(
                compareBy<MediaItem> { if (it.lastWatchedAt.isNullOrBlank()) 1 else 0 }
                    .thenByDescending { it.lastWatchedAt.orEmpty() }
                    .thenByDescending {
                        it.releaseDate?.takeIf { d -> d.length >= 4 } ?: it.year?.let { y -> "$y-01-01" } ?: ""
                    }
                    .thenBy { it.title.lowercase() },
            )
        LibraryStatusFilter.WATCHLIST ->
            if (items.any { !it.addedToListAt.isNullOrBlank() }) {
                items.sortedWith(
                    compareBy<MediaItem> { if (it.addedToListAt.isNullOrBlank()) 1 else 0 }
                        .thenByDescending { it.addedToListAt.orEmpty() }
                        .thenBy { it.title.lowercase() },
                )
            } else {
                items.toList()
            }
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
    listsCount: Int = 0,
): Pair<LibraryStatusFilter, LibraryTypeFilter> {
    val enabledTypes = buildList {
        add(LibraryTypeFilter.MOVIES)
        add(LibraryTypeFilter.TV_SHOWS)
        if (showAnimePill) add(LibraryTypeFilter.ANIME)
        if (showDocPill) add(LibraryTypeFilter.DOCUMENTARIES)
    }
    val safeType = if (currentType in enabledTypes) currentType else LibraryTypeFilter.MOVIES

    if (currentStatus == LibraryStatusFilter.LISTS) {
        return currentStatus to safeType
    }

    fun baseFor(status: LibraryStatusFilter): List<MediaItem> = when (status) {
        LibraryStatusFilter.WATCHLIST -> watchlistItems
        LibraryStatusFilter.WATCHED -> watchedItems
        LibraryStatusFilter.FAVORITES -> favoritesItems
        LibraryStatusFilter.UPCOMING -> upcomingItems
        LibraryStatusFilter.LISTS -> emptyList()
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
        if (listsCount > 0) {
            return LibraryStatusFilter.LISTS to safeType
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
    onAddSimklList: suspend (String) -> SimklListFetchResult = { SimklListFetchResult(errorMessage = "Unavailable") },
    onCreateSimklList: (name: String, description: String, privacy: String) -> Unit = { _, _, _ -> },
    onSetSimklListHidden: (Long, Boolean) -> Unit = { _, _ -> },
    onRemoveAddedSimklList: (Long) -> Unit = {},
    onRefreshCustomLists: () -> Unit = {},
    upcomingTheatricalMovies: Map<String, dev.couchplay.shared.data.sources.TheatricalMovieHomeReleaseInfo> = emptyMap(),
    onRefreshUpcomingTheatricalMovies: (List<MediaItem>) -> Unit = {},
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

        val todayIso = rememberLibraryDate()
        val allWatchlist = remember(libraryBundle.watchlist, libraryBundle.watching, planToWatch) {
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
        val watchlistCombined = remember(allWatchlist, libraryBundle.upcoming, todayIso) {
            visibleLibraryWatchlist(allWatchlist, libraryBundle.upcoming, todayIso)
        }
        val watchStatus = dev.couchplay.shared.ui.components.LocalWatchStatus.current
        LaunchedEffect(allWatchlist) {
            if (allWatchlist.isNotEmpty()) {
                onRefreshUpcomingTheatricalMovies(allWatchlist)
            }
        }
        fun theatricalInfoFor(item: MediaItem): dev.couchplay.shared.data.sources.TheatricalMovieHomeReleaseInfo? {
            if (upcomingTheatricalMovies.isEmpty() || item.type != MediaType.MOVIE) return null
            upcomingTheatricalMovies[item.canonicalKey()]?.let { return it }
            item.imdbId?.takeIf { it.isNotBlank() }?.let { upcomingTheatricalMovies[it]?.let { info -> return info } }
            item.tmdbId?.takeIf { it.isNotBlank() }?.let { upcomingTheatricalMovies["tmdb:$it"]?.let { info -> return info } }
            return null
        }
        val upcomingFromLibrary = remember(libraryBundle.upcoming, allWatchlist, watchingShows, watchStatus, todayIso, upcomingTheatricalMovies) {
            val fallback = allWatchlist.filter {
                it.isNewEpisode || it.isNewSeason || it.isFutureUnreleased(todayIso)
            }.map { it.copy(isUnreleased = !it.isNewSeason && !it.isNewEpisode, playlistRank = null) }
            val scheduled = (libraryBundle.upcoming + fallback)
                .filter { !SimklClient.isValidIsoDate(it.releaseDate) || it.releaseDate.orEmpty() > todayIso }
            val scheduledKeys = scheduled.map { "${it.type}:${it.canonicalKey()}" }.toHashSet()
            val theatricalWaitingHome = allWatchlist.mapNotNull { movie ->
                if (movie.type != MediaType.MOVIE) return@mapNotNull null
                if ("${movie.type}:${movie.canonicalKey()}" in scheduledKeys) return@mapNotNull null
                if (watchStatus?.status(movie) == dev.couchplay.shared.model.WatchStatus.COMPLETED) return@mapNotNull null
                val info = theatricalInfoFor(movie)?.takeIf { it.isTheatricalOnly } ?: return@mapNotNull null
                movie.copy(
                    isUnreleased = false,
                    releaseDate = info.nextHomeReleaseDate,
                    playlistRank = null,
                )
            }
            val undatedSeasons = watchingShows.mapNotNull { show ->
                val item = show.undatedSeasonItem(scheduled, todayIso) ?: return@mapNotNull null
                item.takeUnless { watchStatus?.status(it) in setOf(
                    dev.couchplay.shared.model.WatchStatus.COMPLETED, dev.couchplay.shared.model.WatchStatus.NEW_EPISODE,
                    dev.couchplay.shared.model.WatchStatus.DROPPED, dev.couchplay.shared.model.WatchStatus.WATCHLIST,
                ) }
            }
            SimklClient.sortUpcomingChronologically(
                items = (scheduled + theatricalWaitingHome + undatedSeasons).distinctBy { "${it.type}:${it.canonicalKey()}" },
                excludeMissingDates = false,
            )
        }

        val isDividedStatus = statusFilter == LibraryStatusFilter.FAVORITES ||
            statusFilter == LibraryStatusFilter.UPCOMING

        val allCustomLists = remember(libraryBundle.customLists, preferences.addedSimklLists) {
            val byId = LinkedHashMap<Long, SimklCustomList>()
            for (l in libraryBundle.customLists) byId[l.id] = l
            for (ref in preferences.addedSimklLists) {
                if (!byId.containsKey(ref.listId)) {
                    byId[ref.listId] = SimklCustomList(
                        id = ref.listId,
                        name = ref.title.ifBlank { "Simkl List #${ref.listId}" },
                        sourceUrl = ref.sourceUrl,
                        isManuallyAdded = true,
                    )
                }
            }
            byId.values.sortedBy { it.name.lowercase() }
        }
        val hiddenListIds = preferences.hiddenSimklListIds
        val visibleCustomLists = remember(allCustomLists, hiddenListIds) {
            allCustomLists.filterNot { it.id in hiddenListIds }
        }
        val hiddenListsCount = allCustomLists.size - visibleCustomLists.size
        val openedList = remember(statusFilter, uiState.openedListId, visibleCustomLists) {
            if (statusFilter == LibraryStatusFilter.LISTS && uiState.openedListId != null) {
                visibleCustomLists.firstOrNull { it.id == uiState.openedListId }
            } else {
                null
            }
        }
        val isListsOverview = statusFilter == LibraryStatusFilter.LISTS && openedList == null

        var showAddListDialog by remember { mutableStateOf(false) }
        var showCreateListDialog by remember { mutableStateOf(false) }
        var activeListMenu by remember { mutableStateOf<SimklListActionRequest?>(null) }
        var autoRefreshedListsOnce by remember { mutableStateOf(false) }

        LaunchedEffect(statusFilter, simklConfig.connected, libraryBundle.customLists.size) {
            if (statusFilter == LibraryStatusFilter.LISTS &&
                simklConfig.connected &&
                libraryBundle.customLists.isEmpty() &&
                !autoRefreshedListsOnce
            ) {
                autoRefreshedListsOnce = true
                onRefreshCustomLists()
            }
        }

        DisposableEffect(focusTrapRegistry, openedList, navCoordinator) {
            if (openedList == null) return@DisposableEffect onDispose { }
            val backHandler: () -> Boolean = {
                onUpdateUiState { it.copy(openedListId = null, userSelectedType = false) }
                true
            }
            val prev = focusTrapRegistry.browseBackToNavHandler
            focusTrapRegistry.browseBackToNavHandler = backHandler
            onDispose {
                if (focusTrapRegistry.browseBackToNavHandler === backHandler) {
                    focusTrapRegistry.browseBackToNavHandler = prev
                }
            }
        }

        val filteredLists = remember(visibleCustomLists, searchText) {
            val q = searchText.trim().lowercase()
            if (q.isEmpty()) visibleCustomLists
            else visibleCustomLists.filter {
                it.name.lowercase().contains(q) || it.description.lowercase().contains(q)
            }
        }

        fun MediaItem.isDocumentaryItem(): Boolean = isLibraryDocumentary()

        // Auto-select a non-empty type tab when opening a custom list (unless user explicitly chose one)
        LaunchedEffect(openedList?.id, openedList?.items?.size, showAnimePill, showDocPill, uiState.userSelectedType) {
            val curList = openedList ?: return@LaunchedEffect
            if (uiState.userSelectedType || curList.items.isEmpty()) return@LaunchedEffect
            val enabledTypes = buildList {
                add(LibraryTypeFilter.MOVIES)
                add(LibraryTypeFilter.TV_SHOWS)
                if (showAnimePill) add(LibraryTypeFilter.ANIME)
                if (showDocPill) add(LibraryTypeFilter.DOCUMENTARIES)
            }
            if (filterLibraryItemsByType(curList.items, effectiveTypeFilter, showDocPill).isEmpty()) {
                val firstPopulated = enabledTypes.firstOrNull { t ->
                    filterLibraryItemsByType(curList.items, t, showDocPill).isNotEmpty()
                }
                if (firstPopulated != null && firstPopulated != typeFilter) {
                    onUpdateUiState { it.copy(typeFilter = firstPopulated) }
                }
            }
        }

        // Smart default tab: skip empty Movies/Films (or empty status tab) automatically when another Library tab has items.
        LaunchedEffect(
            watchlistCombined,
            libraryBundle.watched,
            favoritesCombined,
            upcomingFromLibrary,
            visibleCustomLists.size,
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
            if (statusFilter == LibraryStatusFilter.LISTS) return@LaunchedEffect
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
                listsCount = visibleCustomLists.size,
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
            openedList,
            showDocPill,
            isDividedStatus,
        ) {
            val base = when (statusFilter) {
                LibraryStatusFilter.WATCHLIST -> watchlistCombined
                LibraryStatusFilter.WATCHED -> libraryBundle.watched
                LibraryStatusFilter.FAVORITES -> favoritesCombined
                LibraryStatusFilter.UPCOMING -> upcomingFromLibrary
                LibraryStatusFilter.LISTS -> openedList?.items.orEmpty()
            }
            val typed = if (isDividedStatus) {
                base
            } else {
                filterLibraryItemsByType(base, effectiveTypeFilter, showDocPill)
            }
            val q = searchText.trim().lowercase()
            val queried = if (q.isEmpty()) typed else typed.filter { it.title.lowercase().contains(q) }
            sortLibraryItems(queried, statusFilter, sortMode)
                .distinctBy { "${it.type}:${it.canonicalKey()}" }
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

        val horizontalPad = dev.couchplay.shared.ui.components.TvSafeSpacing.horizontalMargin(isTv, desktopDefault = 44.dp)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = horizontalPad, end = horizontalPad, top = if (isTv) 80.dp else 80.dp),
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
                    icon = TablerIcons.Outlined.TablerMovie,
                )
                SimklStatCard(
                    label = if (userStats.episodesWatched == 1) strings.statEpisodeWatched else strings.statEpisodesWatched,
                    value = userStats.episodesWatched,
                    icon = TablerIcons.Outlined.TablerDeviceTv,
                )
                SimklStatCard(
                    label = if (userStats.totalHoursWatched == 1) strings.statHourWatched else strings.statHoursWatched,
                    value = userStats.totalHoursWatched,
                    icon = TablerIcons.Outlined.TablerClock,
                )
            }

            // Row 1 — Inline Status Pills + Media Type Pills (responsive FlowRow wrap on narrow windows)
            val typeRowEnabled = !isDividedStatus && !isListsOverview
            val listsPillFocusRequester = remember { FocusRequester() }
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
                        icon = if (statusFilter == LibraryStatusFilter.WATCHLIST) TablerIcons.Filled.TablerStarFilled else TablerIcons.Outlined.TablerStar,
                        iconOnly = true,
                        selected = statusFilter == LibraryStatusFilter.WATCHLIST,
                        selectedBg = Color(0xFFD97706),
                        modifier = Modifier.focusRequester(firstStatusPillFocus),
                        onClick = {
                            onUpdateUiState {
                                it.copy(
                                    statusFilter = LibraryStatusFilter.WATCHLIST,
                                    openedListId = null,
                                    userSelectedStatus = true,
                                    userSelectedType = false,
                                )
                            }
                        },
                    )
                    LibraryFilterPill(
                        label = strings.filterWatched,
                        count = libraryBundle.watched.size,
                        icon = TablerIcons.Outlined.TablerCheck,
                        iconOnly = true,
                        selected = statusFilter == LibraryStatusFilter.WATCHED,
                        selectedBg = Color(0xFF16A34A),
                        onClick = {
                            onUpdateUiState {
                                it.copy(
                                    statusFilter = LibraryStatusFilter.WATCHED,
                                    openedListId = null,
                                    userSelectedStatus = true,
                                    userSelectedType = false,
                                )
                            }
                        },
                    )
                    LibraryFilterPill(
                        label = strings.filterFavorites,
                        count = favoritesCombined.size,
                        icon = if (statusFilter == LibraryStatusFilter.FAVORITES) TablerIcons.Filled.TablerHeartFilled else TablerIcons.Outlined.TablerHeart,
                        iconOnly = true,
                        selected = statusFilter == LibraryStatusFilter.FAVORITES,
                        selectedBg = Color(0xFFE11D48),
                        onClick = {
                            onUpdateUiState {
                                it.copy(
                                    statusFilter = LibraryStatusFilter.FAVORITES,
                                    openedListId = null,
                                    userSelectedStatus = true,
                                    userSelectedType = false,
                                )
                            }
                        },
                    )
                    LibraryFilterPill(
                        label = strings.filterUpcoming,
                        count = upcomingFromLibrary.size,
                        icon = TablerIcons.Outlined.TablerCalendar,
                        iconOnly = true,
                        selected = statusFilter == LibraryStatusFilter.UPCOMING,
                        selectedBg = Color(0xFFB45309),
                        onClick = {
                            onUpdateUiState {
                                it.copy(
                                    statusFilter = LibraryStatusFilter.UPCOMING,
                                    openedListId = null,
                                    userSelectedStatus = true,
                                    userSelectedType = false,
                                )
                            }
                        },
                    )
                    LibraryFilterPill(
                        label = strings.filterLists,
                        count = visibleCustomLists.size,
                        icon = TablerIcons.Outlined.TablerList,
                        iconOnly = true,
                        selected = statusFilter == LibraryStatusFilter.LISTS,
                        selectedBg = LocalAndromedaAccent.current.primary,
                        modifier = Modifier
                            .focusRequester(listsPillFocusRequester)
                            .focusProperties {
                                if (typeRowEnabled) right = moviesFocusRequester
                            },
                        onClick = {
                            onUpdateUiState {
                                it.copy(
                                    statusFilter = LibraryStatusFilter.LISTS,
                                    openedListId = null,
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
                        icon = TablerIcons.Outlined.TablerMovie,
                        iconTint = Color(0xFFFF4D6D),
                        iconOnly = true,
                        selected = typeRowEnabled && typeFilter == LibraryTypeFilter.MOVIES,
                        selectedBg = Color(0xFF3A3D4B),
                        enabled = typeRowEnabled,
                        modifier = if (typeRowEnabled) {
                            Modifier
                                .focusRequester(moviesFocusRequester)
                                .focusProperties { left = listsPillFocusRequester }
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
                        icon = TablerIcons.Outlined.TablerDeviceTv,
                        iconTint = Color(0xFFA855F7),
                        iconOnly = true,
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
                            icon = TablerIcons.Outlined.TablerSparkles,
                            iconTint = Color(0xFFF472B6),
                            iconOnly = true,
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
                            icon = TablerIcons.Outlined.TablerWorld,
                            iconTint = Color(0xFF34D399),
                            iconOnly = true,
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

            // Opened List Header (when viewing inside a custom Simkl list in Watchlist layout)
            if (openedList != null) {
                val listCount = maxOf(openedList.itemsCount, openedList.items.size)
                val countUnit = if (listCount == 1) strings.listTitlesCountSingular else strings.listTitlesCountPlural
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FocusableSurface(
                        onClick = {
                            onUpdateUiState { it.copy(openedListId = null, userSelectedType = false) }
                        },
                        shape = CircleShape,
                        containerColor = Color(0xFF211E23),
                        focusedContainerColor = Color.White,
                        scaleOnFocus = 1.05f,
                    ) { focused ->
                        Box(
                            modifier = Modifier.size(38.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = AndromedaIcons.BackArrow,
                                contentDescription = strings.backBtn,
                                tint = if (focused) Color.Black else Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = openedList.name,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "$listCount $countUnit" + if (openedList.authorName.isNotBlank()) " · ${openedList.authorName}" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = CouchColors.TextSecondary,
                            maxLines = 1,
                        )
                    }
                    LibraryIconButton(
                        icon = TablerIcons.Outlined.TablerEyeOff,
                        contentDescription = strings.hideListAction,
                        onClick = { onSetSimklListHidden(openedList.id, true) },
                    )
                    if (openedList.isManuallyAdded) {
                        LibraryIconButton(
                            icon = TablerIcons.Outlined.TablerTrash,
                            contentDescription = strings.removeListAction,
                            onClick = { onRemoveAddedSimklList(openedList.id) },
                        )
                    }
                }
            }

            // Row 3 — Search Input (Click-to-Edit on TV) + Add List (Lists tab) + Sync Action + Sort Dropdown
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
                                    Key.DirectionDown -> {
                                        val hasCards = if (isListsOverview) filteredLists.isNotEmpty() else displayedItems.isNotEmpty()
                                        if (hasCards) runCatching { firstGridCardFocus.requestFocus(); true }.getOrDefault(false)
                                        else false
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
                if (isListsOverview) {
                    LibraryIconButton(
                        icon = TablerIcons.Outlined.TablerPlus,
                        contentDescription = strings.createListBtn,
                        primary = true,
                        onClick = { showCreateListDialog = true },
                    )
                    LibraryIconButton(
                        icon = TablerIcons.Outlined.TablerFolderPlus,
                        contentDescription = strings.importSimklListBtn,
                        onClick = { showAddListDialog = true },
                    )
                    if (hiddenListsCount > 0) {
                        LibraryIconButton(
                            icon = TablerIcons.Outlined.TablerEye,
                            contentDescription = strings.hiddenListsChipTemplate.replace("{n}", hiddenListsCount.toString()),
                            onClick = onOpenSimklSettings,
                        )
                    }
                }
                LibraryIconButton(
                    icon = TablerIcons.Outlined.TablerRefresh,
                    contentDescription = if (isSyncing) strings.librarySyncingBtn else strings.librarySyncBtn,
                    modifier = if (isTv) {
                        Modifier
                            .focusRequester(syncBtnFocus)
                            .focusProperties {
                                left = filterRowFocus
                                if (!isListsOverview) right = sortBtnFocus
                            }
                    } else {
                        Modifier
                    },
                    onClick = { if (!isSyncing) onSyncNow() },
                )
                if (!isListsOverview) {
                    val sortLabel = when (sortMode) {
                        LibrarySortMode.DEFAULT -> when (statusFilter) {
                            LibraryStatusFilter.FAVORITES, LibraryStatusFilter.LISTS -> strings.librarySortPlaylistOrder
                            LibraryStatusFilter.UPCOMING -> strings.librarySortSoonest
                            LibraryStatusFilter.WATCHLIST, LibraryStatusFilter.WATCHED -> strings.librarySortRecentlyAdded
                        }
                        LibrarySortMode.RATING -> strings.librarySortRating
                        LibrarySortMode.NEWEST -> strings.librarySortNewest
                        LibrarySortMode.TITLE_AZ -> strings.librarySortTitleAz
                    }
                    LibraryIconButton(
                        icon = TablerIcons.Outlined.TablerArrowsSort,
                        contentDescription = sortLabel,
                        onClick = {
                            val all = LibrarySortMode.entries
                            val next = all[(all.indexOf(sortMode) + 1) % all.size]
                            onUpdateUiState { it.copy(sortMode = next) }
                        },
                        modifier = if (isTv) {
                            Modifier
                                .focusRequester(sortBtnFocus)
                                .focusProperties { left = syncBtnFocus }
                        } else {
                            Modifier
                        },
                    )
                }
            }

            // Grid, Lists Overview, Loading, Expired Session, Rate-Limited, or Empty State
            val totalLibraryCount = watchlistCombined.size + libraryBundle.watched.size + favoritesCombined.size + upcomingFromLibrary.size + visibleCustomLists.size
            when {
                isListsOverview && filteredLists.isEmpty() -> {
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
                                    .background(LocalAndromedaAccent.current.primary.copy(alpha = 0.14f))
                                    .border(1.dp, LocalAndromedaAccent.current.primary.copy(alpha = 0.36f), RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CollectionsBookmark,
                                    contentDescription = null,
                                    tint = LocalAndromedaAccent.current.primary,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                            Text(
                                text = strings.listsEmptyTitle,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                            )
                            Text(
                                text = strings.listsEmptyBody,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CouchColors.TextSecondary,
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                TvActionButton(
                                    label = strings.createListBtn,
                                    primary = true,
                                    leadingIcon = Icons.Rounded.Add,
                                    onClick = { showCreateListDialog = true },
                                )
                                TvActionButton(
                                    label = strings.importSimklListBtn,
                                    leadingIcon = Icons.Rounded.CollectionsBookmark,
                                    onClick = { showAddListDialog = true },
                                )
                            }
                        }
                    }
                }
                isListsOverview -> {
                    val listsPageKey = "${pageKey}_lists"
                    val listsPendingFocusKey = rememberPendingFocusKeyFor(listsPageKey)
                    val listGridState = rememberPersistentLazyGridState(key = listsPageKey, itemCount = filteredLists.size)
                    val listGridNav = dev.couchplay.shared.ui.components.rememberTvGridColumnNavigator(listGridState)
                    dev.couchplay.shared.ui.components.ProvideTopLockedTvBringIntoViewSpec(
                        isAtTop = { listGridState.firstVisibleItemIndex == 0 && listGridState.firstVisibleItemScrollOffset == 0 },
                    ) {
                    LazyVerticalGrid(
                        state = listGridState,
                        columns = GridCells.Adaptive(248.dp),
                        contentPadding = PaddingValues(
                            top = if (isTv) 10.dp else 4.dp,
                            bottom = 44.dp,
                            start = if (isTv) 4.dp else 0.dp,
                            end = if (isTv) 4.dp else 0.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        itemsIndexed(
                            items = filteredLists,
                            key = { _, l -> "simkl_list_${l.id}" },
                            contentType = { _, _ -> "list_card" },
                        ) { idx, list ->
                            val cardKey = "list_${list.id}"
                            val restoreFocus = rememberCardRestoreFocusRequester(listsPageKey, cardKey, listsPendingFocusKey)
                            val baseFocus = restoreFocus ?: if (idx == 0) firstGridCardFocus else remember(list.id) { FocusRequester() }
                            val effectiveFocus = dev.couchplay.shared.ui.components.rememberTvGridItemFocusRequester(
                                navigator = listGridNav,
                                gridIndex = idx,
                                externalRequester = baseFocus,
                            )
                            Box(
                                modifier = Modifier.tvGridColumnVerticalNav(
                                    enabled = isTv,
                                    navigator = listGridNav,
                                    gridIndex = idx,
                                    firstCardGridIndex = 0,
                                    cardCount = filteredLists.size,
                                ),
                            ) {
                            SimklListThumbnailCard(
                                list = list,
                                focusRequester = effectiveFocus,
                                onClick = {
                                    viewStateStore.saveScrollPosition(
                                        listsPageKey,
                                        listGridState.firstVisibleItemIndex,
                                        listGridState.firstVisibleItemScrollOffset,
                                    )
                                    viewStateStore.recordClickedCard(listsPageKey, cardKey)
                                    onUpdateUiState {
                                        it.copy(
                                            openedListId = list.id,
                                            searchText = "",
                                            userSelectedType = false,
                                        )
                                    }
                                },
                                onLongClick = if (isTv) {
                                    {
                                        activeListMenu = SimklListActionRequest(
                                            list = list,
                                            returnFocusRequester = effectiveFocus,
                                            anchorPositionPx = null,
                                        )
                                    }
                                } else {
                                    null
                                },
                                onSecondaryClick = if (!isTv) {
                                    { anchorPx ->
                                        activeListMenu = SimklListActionRequest(
                                            list = list,
                                            returnFocusRequester = null,
                                            anchorPositionPx = anchorPx,
                                        )
                                    }
                                } else {
                                    null
                                },
                            )
                            }
                        }
                    }
                    }
                }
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
                val gridNav = dev.couchplay.shared.ui.components.rememberTvGridColumnNavigator(gridState)
                dev.couchplay.shared.ui.components.ProvideTopLockedTvBringIntoViewSpec(
                    isAtTop = { gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0 },
                ) {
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
                        var runningGridOffset = 0
                        dividedSections.forEachIndexed { secIdx, section ->
                            val sectionHeaderIndex = runningGridOffset
                            val sectionFirstCardIndex = sectionHeaderIndex + 1
                            runningGridOffset += 1 + section.items.size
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
                                key = { itemIdx, it -> "${section.key}:${it.type}:${it.canonicalKey()}:${it.playlistRank ?: 0}:$itemIdx" },
                                contentType = { _, _ -> "poster_card" },
                            ) { itemIdx, media ->
                                val cardKey = "lib_${section.key}_${media.type}:${media.canonicalKey()}"
                                val gridIdx = sectionFirstCardIndex + itemIdx
                                val restoreFocus = rememberCardRestoreFocusRequester(pageKey, cardKey, pendingFocusKey)
                                val effectiveFocus = dev.couchplay.shared.ui.components.rememberTvGridItemFocusRequester(
                                    navigator = gridNav,
                                    gridIndex = gridIdx,
                                    externalRequester = restoreFocus ?: if (secIdx == 0 && itemIdx == 0) firstGridCardFocus else null,
                                )
                                VerticalDiscoverPosterCard(
                                    item = media,
                                    focusRequester = effectiveFocus,
                                    upcomingTheatricalInfo = if (section.key == "up_movies") theatricalInfoFor(media) else null,
                                    modifier = Modifier.tvGridColumnVerticalNav(
                                        enabled = isTv,
                                        navigator = gridNav,
                                        gridIndex = gridIdx,
                                        firstCardGridIndex = sectionFirstCardIndex,
                                        cardCount = section.items.size,
                                    ),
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
                            key = { itemIdx, it -> "${it.type}:${it.canonicalKey()}:${it.playlistRank ?: 0}:$itemIdx" },
                            contentType = { _, _ -> "poster_card" },
                        ) { itemIdx, media ->
                            val cardKey = "lib_${media.type}:${media.canonicalKey()}"
                            val restoreFocus = rememberCardRestoreFocusRequester(pageKey, cardKey, pendingFocusKey)
                            val effectiveFocus = dev.couchplay.shared.ui.components.rememberTvGridItemFocusRequester(
                                navigator = gridNav,
                                gridIndex = itemIdx,
                                externalRequester = restoreFocus ?: if (itemIdx == 0) firstGridCardFocus else null,
                            )
                            VerticalDiscoverPosterCard(
                                item = media,
                                focusRequester = effectiveFocus,
                                showRankBadge = statusFilter != LibraryStatusFilter.LISTS,
                                modifier = Modifier.tvGridColumnVerticalNav(
                                    enabled = isTv,
                                    navigator = gridNav,
                                    gridIndex = itemIdx,
                                    firstCardGridIndex = 0,
                                    cardCount = displayedItems.size,
                                ),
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

        if (showAddListDialog) {
            AddSimklListDialog(
                onAdd = { raw ->
                    onAddSimklList(raw)
                },
                onDismiss = { showAddListDialog = false },
            )
        }

        if (showCreateListDialog) {
            dev.couchplay.shared.ui.components.CreateSimklListDialog(
                onCreate = { name, desc, privacy ->
                    onCreateSimklList(name, desc, privacy)
                },
                onDismiss = { showCreateListDialog = false },
            )
        }

        activeListMenu?.let { req ->
            SimklListActionsOverlay(
                request = req,
                isTv = isTv,
                onOpen = {
                    val list = req.list
                    activeListMenu = null
                    onUpdateUiState {
                        it.copy(
                            openedListId = list.id,
                            searchText = "",
                            userSelectedType = false,
                        )
                    }
                },
                onHide = {
                    onSetSimklListHidden(req.list.id, true)
                    activeListMenu = null
                },
                onRemove = {
                    onRemoveAddedSimklList(req.list.id)
                    activeListMenu = null
                },
                onDismiss = { activeListMenu = null },
            )
        }
    }
}

private data class SimklListActionRequest(
    val list: SimklCustomList,
    val returnFocusRequester: FocusRequester?,
    val anchorPositionPx: Offset?,
)

@Composable
private fun SimklListThumbnailCard(
    list: SimklCustomList,
    focusRequester: FocusRequester?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onSecondaryClick: ((Offset) -> Unit)?,
) {
    val strings = LocalAppStrings.current
    val accent = LocalAndromedaAccent.current
    val count = maxOf(list.itemsCount, list.items.size)
    val countLabel = if (count == 1) "1 ${strings.listTitlesCountSingular}" else "$count ${strings.listTitlesCountPlural}"
    val collagePosters = remember(list.previewPosters, list.items) {
        if (list.previewPosters.isNotEmpty()) list.previewPosters.take(4)
        else list.items.mapNotNull { it.posterUrl?.takeIf { u -> u.isNotBlank() } }.distinct().take(4)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FocusableSurface(
            onClick = onClick,
            onLongClick = onLongClick,
            onSecondaryClick = onSecondaryClick,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
            shape = RoundedCornerShape(14.dp),
            containerColor = CouchColors.SurfaceDark,
            focusedContainerColor = CouchColors.SurfaceElevated,
            scaleOnFocus = 1.04f,
            recomposeContentOnFocus = false,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    !list.coverUrl.isNullOrBlank() -> {
                        ResilientCardImage(
                            url = list.coverUrl,
                            contentDescription = list.name,
                            tvWidthPx = 480,
                            tvHeightPx = 300,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    collagePosters.size >= 4 -> {
                        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                ResilientCardImage(
                                    url = collagePosters[0],
                                    contentDescription = null,
                                    tvWidthPx = 240,
                                    tvHeightPx = 150,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                )
                                ResilientCardImage(
                                    url = collagePosters[1],
                                    contentDescription = null,
                                    tvWidthPx = 240,
                                    tvHeightPx = 150,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                )
                            }
                            Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                ResilientCardImage(
                                    url = collagePosters[2],
                                    contentDescription = null,
                                    tvWidthPx = 240,
                                    tvHeightPx = 150,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                )
                                ResilientCardImage(
                                    url = collagePosters[3],
                                    contentDescription = null,
                                    tvWidthPx = 240,
                                    tvHeightPx = 150,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                )
                            }
                        }
                    }
                    collagePosters.isNotEmpty() -> {
                        Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            collagePosters.forEach { poster ->
                                ResilientCardImage(
                                    url = poster,
                                    contentDescription = null,
                                    tvWidthPx = 342,
                                    tvHeightPx = 513,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                )
                            }
                        }
                    }
                    else -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(CouchColors.SurfaceDark),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CollectionsBookmark,
                                contentDescription = null,
                                tint = accent.primary.copy(alpha = 0.72f),
                                modifier = Modifier.size(38.dp),
                            )
                        }
                    }
                }

                // Bottom-right count badge (OLED dark, zero blur)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xE00A0A0D))
                        .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = countLabel,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = list.name,
                color = Color.White,
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val metaText = buildString {
                append(if (list.authorName.isNotBlank()) list.authorName else "Simkl")
                if (list.mediaTypeHint.isNotBlank()) append(" · ${list.mediaTypeHint.replaceFirstChar { it.uppercase() }}")
            }
            Text(
                text = metaText,
                color = CouchColors.TextSecondary,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SimklListActionsOverlay(
    request: SimklListActionRequest,
    isTv: Boolean,
    onOpen: () -> Unit,
    onHide: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val focusTrapRegistry = LocalFocusTrapRegistry.current
    if (!isTv && request.anchorPositionPx != null) {
        val density = LocalDensity.current
        val overlayId = remember(request) { focusTrapRegistry.nextOverlayId("desktop_list_menu") }
        DisposableEffect(focusTrapRegistry, overlayId) {
            focusTrapRegistry.pushOverlay(
                OverlayTrapEntry(
                    id = overlayId,
                    dismissible = true,
                    onDismiss = onDismiss,
                    returnFocusRequester = null,
                    blocksAppRoot = false,
                ),
            )
            onDispose { focusTrapRegistry.popOverlay(overlayId) }
        }
        var menuSize by remember(request) { mutableStateOf(IntSize(with(density) { 248.dp.roundToPx() }, with(density) { 180.dp.roundToPx() })) }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(92f)
                .onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Escape || ev.key == Key.Back)) {
                        onDismiss(); true
                    } else false
                }
                .pointerInput(request) {
                    awaitPointerEventScope {
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            if (ev.type == PointerEventType.Scroll) onDismiss()
                        }
                    }
                },
        ) {
            val padPx = with(density) { 12.dp.roundToPx() }
            val clampedX = request.anchorPositionPx.x.roundToInt()
                .coerceIn(padPx, (constraints.maxWidth - menuSize.width - padPx).coerceAtLeast(padPx))
            val clampedY = request.anchorPositionPx.y.roundToInt()
                .coerceIn(padPx, (constraints.maxHeight - menuSize.height - padPx).coerceAtLeast(padPx))
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(request) {
                        awaitPointerEventScope {
                            while (true) {
                                val ev = awaitPointerEvent(PointerEventPass.Main)
                                if (ev.type == PointerEventType.Press) {
                                    ev.changes.forEach { it.consume() }
                                    onDismiss()
                                }
                            }
                        }
                    },
            )
            Column(
                modifier = Modifier
                    .offset { IntOffset(clampedX, clampedY) }
                    .width(248.dp)
                    .onSizeChanged { if (it.width > 0 && it.height > 0) menuSize = it }
                    .shadow(10.dp, RoundedCornerShape(14.dp), ambientColor = Color(0x66000000), spotColor = Color(0x88000000))
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFA121215))
                    .border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(14.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = request.list.name,
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
                HorizontalDivider(color = Color(0x1CFFFFFF), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                ListMenuActionRow(strings.openListAction, Icons.Rounded.CollectionsBookmark, Color.White, false, onOpen)
                ListMenuActionRow(strings.hideListAction, Icons.Rounded.VisibilityOff, Color.White, false, onHide)
                if (request.list.isManuallyAdded) {
                    ListMenuActionRow(strings.removeListAction, Icons.Rounded.DeleteOutline, Color(0xFFFF6B6B), true, onRemove)
                }
            }
        }
    } else {
        val keyGate = remember(request) { QuickActionsKeyGate() }
        val firstFocus = remember { FocusRequester() }
        DisposableEffect(request) {
            onDispose { TvSelectHoldTracker.markReleased() }
        }
        TvDialogWrapper(
            onDismissRequest = onDismiss,
            overlayId = "simkl_list_actions",
            returnFocusRequester = request.returnFocusRequester,
        ) {
            TvModalFocusEffect(focusRequester = firstFocus, key = request)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .onPreviewKeyEvent { ev ->
                        keyGate.onKeyEvent(ev.key, ev.type, ev.isRepeatedKeyDown())
                    },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(min = 360.dp, max = 440.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(CouchColors.SurfaceDark)
                        .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(20.dp))
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = request.list.name,
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    HorizontalDivider(color = Color(0x1AFFFFFF))
                    ListMenuActionRow(
                        label = strings.openListAction,
                        icon = Icons.Rounded.CollectionsBookmark,
                        iconTint = Color.White,
                        destructive = false,
                        modifier = Modifier.focusRequester(firstFocus),
                        onClick = onOpen,
                    )
                    ListMenuActionRow(strings.hideListAction, Icons.Rounded.VisibilityOff, Color.White, false, onHide)
                    if (request.list.isManuallyAdded) {
                        ListMenuActionRow(strings.removeListAction, Icons.Rounded.DeleteOutline, Color(0xFFFF6B6B), true, onRemove)
                    }
                    Text(
                        text = strings.quickActionsBackHint,
                        color = CouchColors.TextMuted,
                        fontSize = 11.sp,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ListMenuActionRow(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    destructive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FocusableSurface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        containerColor = if (destructive) Color(0x1AFF453A) else Color.Transparent,
        focusedContainerColor = if (destructive) Color(0x38FF453A) else Color(0x28FFFFFF),
        scaleOnFocus = 1.0f,
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                color = if (destructive) Color(0xFFFFB4B0) else Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AddSimklListDialog(
    onAdd: suspend (String) -> SimklListFetchResult,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val inputFocus = remember { FocusRequester() }
    var draft by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf("") }

    TvDialogWrapper(
        onDismissRequest = { if (!loading) onDismiss() },
        overlayId = "add_simkl_list_dialog",
    ) {
        TvModalFocusEffect(focusRequester = inputFocus, key = "add_list")
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.76f)),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(min = 380.dp, max = 520.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(CouchColors.SurfaceDark)
                    .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(20.dp))
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = strings.addSimklListTitle,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                )
                Text(
                    text = strings.addSimklListSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CouchColors.TextSecondary,
                )
                TvTextField(
                    value = draft,
                    onValueChange = {
                        draft = it
                        errorMsg = ""
                    },
                    placeholder = strings.addSimklListPlaceholder,
                    modifier = Modifier.fillMaxWidth().focusRequester(inputFocus),
                )
                if (errorMsg.isNotBlank()) {
                    Text(
                        text = errorMsg,
                        color = CouchColors.DangerCoral,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                ) {
                    TvActionButton(
                        label = strings.cancelBtn,
                        compact = true,
                        onClick = { if (!loading) onDismiss() },
                    )
                    TvActionButton(
                        label = if (loading) strings.addingSimklListBtn else strings.adminAddBtn,
                        primary = true,
                        compact = true,
                        onClick = {
                            if (loading || draft.isBlank()) return@TvActionButton
                            loading = true
                            errorMsg = ""
                            scope.launch {
                                val res = onAdd(draft)
                                loading = false
                                if (res.list != null) {
                                    onDismiss()
                                } else {
                                    errorMsg = res.errorMessage.ifBlank { "Could not load Simkl list." }
                                }
                            }
                        },
                    )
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
private fun LibraryIconButton(
    icon: ImageVector,
    contentDescription: String,
    primary: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val isTv = LocalIsTvDevice.current
    val accent = LocalAndromedaAccent.current
    val size = if (isTv) 42.dp else 36.dp
    AndromedaTooltip(label = contentDescription) {
        FocusableSurface(
            onClick = onClick,
            modifier = modifier.size(size),
            shape = CircleShape,
            containerColor = if (primary) accent.primary else Color(0xFF262328),
            focusedContainerColor = if (primary) accent.primary else Color(0xFF484848),
            scaleOnFocus = 1.05f,
            contentAlignment = Alignment.Center,
        ) { _ ->
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = if (primary) accent.onPrimary else Color.White,
                    modifier = Modifier.size(if (isTv) 19.dp else 17.dp),
                )
            }
        }
    }
}

@Composable
private fun LibraryFilterPill(
    label: String,
    count: Int?,
    icon: ImageVector?,
    iconTint: Color? = null,
    iconOnly: Boolean = false,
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
            modifier = Modifier
                .height(34.dp)
                .padding(horizontal = if (iconOnly && icon != null) 11.dp else 13.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = if (selected && enabled) Color.White else (iconTint ?: CouchColors.TextSecondary),
                        modifier = Modifier.size(if (iconOnly) 16.dp else 14.dp),
                    )
                }
                if (!iconOnly || icon == null) {
                    Text(
                        text = label,
                        color = if (selected && enabled) Color.White else CouchColors.TextSecondary,
                        fontSize = labelSize,
                        fontWeight = if (selected && enabled) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        modifier = Modifier.alignBy { it[FirstBaseline] - labelCenterFromBaseline },
                    )
                }
                if (count != null) {
                    val countSize = 11.sp
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 22.dp, minHeight = 22.dp)
                            .background(if (selected && enabled) Color(0x33000000) else Color(0x1CFFFFFF), CircleShape)
                            .padding(horizontal = 6.dp),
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

    AndromedaTooltip(
        label = label,
        enabled = iconOnly && icon != null,
    ) {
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
}

// Refresh the device date while the screen stays open. This never triggers a sync.
@Composable
internal fun rememberLibraryDate(): String = androidx.compose.runtime.produceState(localDateIsoToday()) {
    while (true) {
        kotlinx.coroutines.delay(60_000L)
        value = localDateIsoToday()
    }
}.value

internal fun visibleLibraryWatchlist(
    items: List<MediaItem>, calendar: List<MediaItem>, today: String,
): List<MediaItem> = items.mapNotNull { item ->
    val scheduled = calendar.firstOrNull {
        it.type == item.type && (it.canonicalKey() == item.canonicalKey() ||
            it.simklId != null && it.simklId > 0 && it.simklId == item.simklId ||
            !it.tmdbId.isNullOrBlank() && it.tmdbId == item.tmdbId)
    }
    val air = scheduled ?: item
    when {
        air.isNewEpisode || air.isNewSeason -> item.copy(isUnreleased = false, isNewSeason = false,
            upcomingSeason = 0, upcomingEpisode = 0, releaseDate = item.releaseDate?.takeIf { it <= today })
        SimklClient.isValidIsoDate(air.releaseDate) && air.releaseDate.orEmpty() <= today ->
            item.copy(isUnreleased = false, releaseDate = air.releaseDate)
        air.isFutureUnreleased(today) -> null
        else -> item
    }
}
