package dev.couchplay.shared.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.data.sources.DiscoverSortOption
import dev.couchplay.shared.data.sources.TmdbCatalogProvider
import dev.couchplay.shared.model.CatalogRow
import dev.couchplay.shared.model.ContentCategory
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.ui.CategoryGridSource
import dev.couchplay.shared.ui.CategoryGridSpec
import dev.couchplay.shared.ui.LocalBrowseViewStateStore
import dev.couchplay.shared.ui.components.PixelStarsBackground
import dev.couchplay.shared.ui.components.FluidShelfSection
import dev.couchplay.shared.ui.components.FocusableSurface
import dev.couchplay.shared.ui.components.LocalDesktopScrollAxisLock
import dev.couchplay.shared.ui.components.LocalIsTvDevice
import dev.couchplay.shared.ui.components.LocalTvBrowseNavCoordinator
import dev.couchplay.shared.ui.components.LocalWatchedIndex
import dev.couchplay.shared.ui.components.PosterCard
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.fluidHorizontalWheelScroll
import dev.couchplay.shared.ui.components.rememberTopLockedTvBringIntoViewSpec
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.rememberCardRestoreFocusRequester
import dev.couchplay.shared.ui.rememberPendingFocusKeyFor
import dev.couchplay.shared.ui.rememberPersistentLazyListState
import dev.couchplay.shared.ui.theme.CouchColors
import kotlinx.coroutines.launch

/**
 * Near-Infinite Category Screen shared by Movies, TV Series, Anime, and Documentary tabs (SPEC §6):
 * - Renders each category's defined horizontal rows with 12–24h page-depth rotation
 * - Strictly hides any 0-item row (Global Empty-State Rule)
 * - Supports horizontal infinite scroll AND clicking `More` to open a full paginated Category Grid
 * - Persists vertical & horizontal scroll positions and D-pad card focus when returning from Details/More
 */
@Composable
fun CatalogScreen(
    title: String,
    pageKey: String,
    category: ContentCategory,
    rows: List<CatalogRow>,
    loading: Boolean,
    selectedProviderId: String? = null,
    unwatchedOnly: Boolean = false,
    onSelectProvider: (String?) -> Unit = {},
    onToggleUnwatchedOnly: (Boolean) -> Unit = {},
    onLoadMoreRow: (rowId: String) -> Unit,
    onOpenCategoryMore: (CategoryGridSpec) -> Unit,
    onOpenDetail: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isTv = LocalIsTvDevice.current
    val strings = LocalAppStrings.current
    val viewStateStore = LocalBrowseViewStateStore.current
    val navCoordinator = LocalTvBrowseNavCoordinator.current
    val watchedIndex = LocalWatchedIndex.current
    val axisLock = LocalDesktopScrollAxisLock.current
    val firstCardFocus = remember { FocusRequester() }
    val firstFilterFocus = remember { FocusRequester() }
    val supportsStreamingFilters = category == ContentCategory.MOVIES || category == ContentCategory.TV_SERIES
    // Enter directly onto the first content/genre row rather than stopping on the All Services filter pill
    val entryFocusTarget = firstCardFocus
    val nonEmptyRows = remember(rows, unwatchedOnly, watchedIndex) {
        rows.mapNotNull { row ->
            val items = if (unwatchedOnly) row.items.filterNot { watchedIndex.isWatched(it) } else row.items
            if (items.isEmpty()) null else row.copy(items = items)
        }
    }
    val pendingFocusKey = rememberPendingFocusKeyFor(pageKey)

    DisposableEffect(navCoordinator, entryFocusTarget) {
        navCoordinator.firstContentFocusRequester = entryFocusTarget
        onDispose {
            if (navCoordinator.firstContentFocusRequester === entryFocusTarget) {
                navCoordinator.firstContentFocusRequester = null
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        PixelStarsBackground(intensity = 0.09f)

        when {
            loading && nonEmptyRows.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    color = Color.White.copy(alpha = 0.78f),
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(28.dp),
                )
            }
            nonEmptyRows.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(strings.noTitlesAvailable, style = MaterialTheme.typography.bodyLarge, color = CouchColors.TextSecondary)
            }
            else -> {
                val scope = rememberCoroutineScope()
                val listState = rememberPersistentLazyListState(key = pageKey, itemCount = nonEmptyRows.size + 1)
                fun snapCatalogToTop() {
                    if (!isTv) return
                    if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) return
                    scope.launch {
                        listState.scrollToItem(0, 0)
                        withFrameNanos { }
                        if (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0) {
                            listState.scrollToItem(0, 0)
                        }
                    }
                }
                DisposableEffect(navCoordinator, listState, isTv) {
                    val scrollTopHandler: () -> Unit = { snapCatalogToTop() }
                    navCoordinator.onScrollToTop = scrollTopHandler
                    onDispose {
                        if (navCoordinator.onScrollToTop === scrollTopHandler) {
                            navCoordinator.onScrollToTop = null
                        }
                    }
                }
                LaunchedEffect(listState, navCoordinator) {
                    snapshotFlow {
                        listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset <= 40
                    }.collect { atTop ->
                        if (atTop) navCoordinator.onScrolledToTop?.invoke()
                        else navCoordinator.onScrolledBelowTop?.invoke()
                    }
                }
                dev.couchplay.shared.ui.components.ProvideTopLockedTvBringIntoViewSpec(
                    isAtTop = { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 },
                ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = if (isTv) 80.dp else 82.dp, bottom = 52.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    item(key = "cat_title_$title", contentType = "category_title") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.displaySmall.copy(fontSize = 28.sp),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 48.dp),
                            )
                            if (supportsStreamingFilters) {
                                val filterRowState = rememberLazyListState()
                                LazyRow(
                                    state = filterRowState,
                                    userScrollEnabled = !axisLock.enabled,
                                    contentPadding = PaddingValues(horizontal = 48.dp, vertical = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fluidHorizontalWheelScroll(filterRowState, axisLock)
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
                                ) {
                                    item(key = "cat_provider_all") {
                                        CatalogFilterPill(
                                            label = strings.discoverAllServices,
                                            selected = selectedProviderId == null,
                                            modifier = Modifier.focusRequester(firstFilterFocus),
                                            onClick = { onSelectProvider(null) },
                                        )
                                    }
                                    items(TmdbCatalogProvider.PRIMARY_STREAMING_SERVICES, key = { "cat_prov_${it.id}" }) { svc ->
                                        CatalogFilterPill(
                                            label = svc.name,
                                            selected = selectedProviderId == svc.id,
                                            onClick = {
                                                onSelectProvider(if (selectedProviderId == svc.id) null else svc.id)
                                            },
                                        )
                                    }
                                    item(key = "cat_unwatched_only") {
                                        CatalogFilterPill(
                                            label = strings.discoverUnwatchedOnly,
                                            selected = unwatchedOnly,
                                            onClick = { onToggleUnwatchedOnly(!unwatchedOnly) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    itemsIndexed(
                        items = nonEmptyRows,
                        key = { _, it -> it.id },
                        contentType = { _, _ -> "poster_shelf" },
                    ) { rowIndex, row ->
                        val moreKey = "more_${row.id}"
                        val moreFocus = rememberCardRestoreFocusRequester(pageKey, moreKey, pendingFocusKey)
                        FluidShelfSection(
                            title = row.title,
                            horizontalPadding = 48.dp,
                            shelfStateKey = "${pageKey}::${row.id}",
                            modifier = if (isTv && rowIndex == 0) {
                                Modifier.onFocusChanged { state ->
                                    if (state.hasFocus) snapCatalogToTop()
                                }
                            } else {
                                Modifier
                            },
                            onUpFromRow = if (rowIndex == 0) {
                                {
                                    if (supportsStreamingFilters) {
                                        runCatching { firstFilterFocus.requestFocus(); true }
                                            .getOrElse { navCoordinator.focusTopNav() }
                                    } else {
                                        navCoordinator.focusTopNav()
                                    }
                                }
                            } else {
                                null
                            },
                            trailingAction = {
                                TvActionButton(
                                    label = strings.moreBtn,
                                    compact = true,
                                    modifier = if (moreFocus != null) Modifier.focusRequester(moreFocus) else Modifier,
                                    onClick = {
                                        viewStateStore.saveScrollPosition(
                                            pageKey,
                                            listState.firstVisibleItemIndex,
                                            listState.firstVisibleItemScrollOffset,
                                        )
                                        viewStateStore.recordClickedCard(pageKey, moreKey)
                                        val isFixed = row.id == "tv_airing_next" || row.sourceId == "simkl" || row.id.startsWith("byw_")
                                        val gridSource = when {
                                            isFixed -> CategoryGridSource.FIXED_LIST
                                            category == ContentCategory.ANIME -> CategoryGridSource.ANILIST_ROW
                                            category == ContentCategory.DOCUMENTARY -> CategoryGridSource.TMDB_DOCUMENTARY
                                            else -> CategoryGridSource.TMDB_ROW
                                        }
                                        val defaultSort = when {
                                            row.id.contains("top_rated") || row.id.contains("top_dramas") ||
                                                row.id.contains("critically_acclaimed") || row.id.contains("miniseries") ->
                                                DiscoverSortOption.TOP_RATED
                                            row.id.contains("trending") -> DiscoverSortOption.TRENDING
                                            else -> DiscoverSortOption.MOST_POPULAR
                                        }
                                        onOpenCategoryMore(
                                            CategoryGridSpec(
                                                id = "${category.name.lowercase()}_${row.id}",
                                                title = row.title,
                                                eyebrow = title,
                                                source = gridSource,
                                                rowId = row.id,
                                                mediaType = row.mediaType ?: row.items.firstOrNull()?.type ?: dev.couchplay.shared.model.MediaType.MOVIE,
                                                sourceId = row.sourceId,
                                                supportsPagination = !isFixed,
                                                supportsSorting = true,
                                                defaultSort = defaultSort,
                                                initialItems = row.items,
                                            ),
                                        )
                                    },
                                )
                            },
                        ) {
                            itemsIndexed(
                                items = row.items,
                                key = { _, item -> "${row.id}_${item.type}_${item.canonicalKey()}" },
                                contentType = { _, _ -> "poster_card" },
                            ) { index, media ->
                                if (index >= row.items.size - 4 && row.items.size >= 8) {
                                    LaunchedEffect(row.id, row.items.size) {
                                        onLoadMoreRow(row.id)
                                    }
                                }
                                val cardKey = "${row.id}::${media.type}:${media.canonicalKey()}"
                                val restoreFocus = rememberCardRestoreFocusRequester(pageKey, cardKey, pendingFocusKey)
                                val effectiveFocus = restoreFocus ?: if (rowIndex == 0 && index == 0) firstCardFocus else null
                                PosterCard(
                                    item = media,
                                    focusRequester = effectiveFocus,
                                    onClick = {
                                        viewStateStore.saveScrollPosition(
                                            pageKey,
                                            listState.firstVisibleItemIndex,
                                            listState.firstVisibleItemScrollOffset,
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
}

@Composable
private fun CatalogFilterPill(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    FocusableSurface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        containerColor = if (selected) Color.White else CouchColors.SurfaceDark,
        focusedContainerColor = Color.White,
        scaleOnFocus = 1.03f,
    ) { focused ->
        Text(
            text = label,
            color = if (selected || focused) CouchColors.BgVoid else CouchColors.TextSecondary,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }
}
