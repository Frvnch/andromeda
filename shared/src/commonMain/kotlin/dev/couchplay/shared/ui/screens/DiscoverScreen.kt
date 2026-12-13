package dev.couchplay.shared.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.data.sources.BrandEntity
import dev.couchplay.shared.data.sources.DiscoverMediaFilter
import dev.couchplay.shared.data.sources.DiscoverSortOption
import dev.couchplay.shared.data.sources.TmdbCatalogProvider
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.platform.formatOneDecimal
import dev.couchplay.shared.ui.DiscoverUiState
import dev.couchplay.shared.ui.LocalBrowseViewStateStore
import dev.couchplay.shared.ui.NavTab
import dev.couchplay.shared.ui.components.BrandLogoImage
import dev.couchplay.shared.ui.components.CrtWarpBackground
import dev.couchplay.shared.ui.components.FocusableSurface
import dev.couchplay.shared.ui.components.LocalCardQuickActions
import dev.couchplay.shared.ui.components.LocalDesktopScrollAxisLock
import dev.couchplay.shared.ui.components.LocalIsTvDevice
import dev.couchplay.shared.ui.components.LocalTvBrowseNavCoordinator
import dev.couchplay.shared.ui.components.LocalWatchedIndex
import dev.couchplay.shared.ui.components.ResilientCardImage
import dev.couchplay.shared.ui.components.SegmentedPillRow
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.fluidHorizontalWheelScroll
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.rememberCardRestoreFocusRequester
import dev.couchplay.shared.ui.rememberPendingFocusKeyFor
import dev.couchplay.shared.ui.rememberPersistentLazyGridState
import dev.couchplay.shared.ui.theme.CouchColors
import kotlinx.coroutines.launch

/**
 * CineLite Live TMDB Catalog Discover Tab (SPEC §8, matches 02-discover-catalog.png):
 * - Header: LIVE TMDB CATALOG eyebrow + All Movies & TV Shows + subtitle
 * - Top-right: Media-type pill switcher (All | Movies | TV Shows | Networks & Studios) + Sort cycle
 * - Genre filter strip: 24 TMDB genres + All Genres + left/right scroll arrow buttons
 * - Infinite vertical poster grid with title, IMDb star rating, year, and Movie/Series label
 */
@Composable
fun DiscoverScreen(
    uiState: DiscoverUiState,
    items: List<MediaItem>,
    brandLogos: Map<String, String> = emptyMap(),
    loading: Boolean,
    showQuebecFilmsSetting: Boolean = false,
    onFilterChanged: (DiscoverMediaFilter, DiscoverSortOption, Int?, Boolean) -> Unit,
    onEnsureLoaded: () -> Unit = {},
    onLoadNextPage: () -> Unit,
    onOpenBrand: (BrandEntity) -> Unit,
    onOpenDetail: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val isTv = LocalIsTvDevice.current
    val scope = rememberCoroutineScope()
    val viewStateStore = LocalBrowseViewStateStore.current
    val navCoordinator = LocalTvBrowseNavCoordinator.current
    val topFilterFocus = remember { FocusRequester() }

    DisposableEffect(navCoordinator, topFilterFocus) {
        navCoordinator.firstContentFocusRequester = topFilterFocus
        onDispose {
            if (navCoordinator.firstContentFocusRequester === topFilterFocus) {
                navCoordinator.firstContentFocusRequester = null
            }
        }
    }

    val mediaFilter = uiState.mediaFilter
    val sortOption = uiState.sortOption
    val selectedGenreId = uiState.selectedGenreId
    val quebecOnly = uiState.quebecOnly && showQuebecFilmsSetting
    val isBrandsMode = mediaFilter == DiscoverMediaFilter.NETWORKS_STUDIOS
    val showQuebecFilmsFilter = showQuebecFilmsSetting &&
        (mediaFilter == DiscoverMediaFilter.MOVIES || mediaFilter == DiscoverMediaFilter.ALL)
    val showQuebecTvFilter = showQuebecFilmsSetting &&
        mediaFilter == DiscoverMediaFilter.TV_SHOWS
    val displayedGenres = remember(mediaFilter) {
        TmdbCatalogProvider.genresForMediaFilter(mediaFilter)
    }

    // Guarantee Discover automatically triggers an initial load if mounted with empty items
    // (e.g., after preference change, profile switch, or settings reset) without looping offline.
    var autoLoadRequestedForKey by remember { mutableStateOf<String?>(null) }
    val filterLoadKey = "${mediaFilter.name}:${sortOption.name}:${selectedGenreId ?: "all"}:$quebecOnly"
    LaunchedEffect(filterLoadKey, isBrandsMode, items.isEmpty(), loading) {
        if (!isBrandsMode && items.isEmpty() && !loading && autoLoadRequestedForKey != filterLoadKey) {
            autoLoadRequestedForKey = filterLoadKey
            onEnsureLoaded()
        } else if (items.isNotEmpty() && autoLoadRequestedForKey == filterLoadKey) {
            autoLoadRequestedForKey = null
        }
    }

    val pageKey = "tab_${NavTab.DISCOVER.name}"
    val pendingFocusKey = rememberPendingFocusKeyFor(pageKey)
    val genreListState = rememberLazyListState()
    val axisLock = LocalDesktopScrollAxisLock.current

    // Keep the preserved active filter pill scrolled into view when switching Movies <-> TV Shows
    LaunchedEffect(mediaFilter, selectedGenreId, quebecOnly, showQuebecFilmsFilter, showQuebecTvFilter) {
        if (isBrandsMode) return@LaunchedEffect
        val hasQuebecPill = showQuebecFilmsFilter || showQuebecTvFilter
        val targetIndex = when {
            quebecOnly && hasQuebecPill -> 1
            selectedGenreId != null -> {
                val gIdx = displayedGenres.indexOfFirst { it.id == selectedGenreId }
                if (gIdx >= 0) (if (hasQuebecPill) 2 else 1) + gIdx else 0
            }
            else -> 0
        }
        val visibleIndices = genreListState.layoutInfo.visibleItemsInfo.map { it.index }
        if (visibleIndices.isNotEmpty() && targetIndex !in visibleIndices) {
            runCatching { genreListState.animateScrollToItem((targetIndex - 1).coerceAtLeast(0)) }
        }
    }

    if (isTv) {
        DisposableEffect(navCoordinator, genreListState) {
            val unregister = navCoordinator.registerCarouselReset {
                if (genreListState.firstVisibleItemIndex != 0 || genreListState.firstVisibleItemScrollOffset != 0) {
                    scope.launch { runCatching { genreListState.scrollToItem(0, 0) } }
                }
            }
            onDispose { unregister() }
        }
    }

    fun triggerReload(
        nextFilter: DiscoverMediaFilter = mediaFilter,
        nextSort: DiscoverSortOption = sortOption,
        nextGenre: Int? = selectedGenreId,
        nextQuebec: Boolean = false,
    ) {
        val effectiveQuebec = nextQuebec && showQuebecFilmsSetting &&
            (nextFilter == DiscoverMediaFilter.MOVIES || nextFilter == DiscoverMediaFilter.TV_SHOWS)
        val effectiveGenre = if (effectiveQuebec) null else nextGenre
        onFilterChanged(nextFilter, nextSort, effectiveGenre, effectiveQuebec)
    }

    Box(modifier = modifier.fillMaxSize()) {
        CrtWarpBackground(intensity = 0.08f)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = if (isTv) 72.dp else 80.dp),
        ) {
            // Header row: Left title + Right filter & sort controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 44.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color(0xFFE50914),
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = strings.discoverEyebrow,
                            color = Color(0xFFE50914),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp,
                        )
                    }
                    Text(
                        text = strings.discoverHeading,
                        style = MaterialTheme.typography.displaySmall.copy(fontSize = 30.sp),
                        color = Color.White,
                    )
                    Text(
                        text = strings.discoverSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CouchColors.TextSecondary,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = if (isTv) {
                        Modifier
                            .onFocusChanged { state ->
                                if (state.hasFocus) navCoordinator.scrollToTop()
                            }
                            .onPreviewKeyEvent { ev ->
                                if (ev.key == Key.DirectionUp && ev.type == KeyEventType.KeyDown) {
                                    navCoordinator.focusTopNav()
                                } else {
                                    false
                                }
                            }
                    } else {
                        Modifier
                    },
                ) {
                    SegmentedPillRow(
                        options = listOf(
                            DiscoverMediaFilter.ALL to strings.discoverAll,
                            DiscoverMediaFilter.MOVIES to strings.discoverMovies,
                            DiscoverMediaFilter.TV_SHOWS to strings.discoverTvShows,
                            DiscoverMediaFilter.NETWORKS_STUDIOS to strings.discoverNetworks,
                        ),
                        selected = mediaFilter,
                        onSelect = { next ->
                            val preserveQuebec = quebecOnly && showQuebecFilmsSetting &&
                                (next == DiscoverMediaFilter.MOVIES || next == DiscoverMediaFilter.TV_SHOWS)
                            val nextGenre = if (preserveQuebec) {
                                null
                            } else {
                                TmdbCatalogProvider.normalizeGenreIdForMediaFilter(selectedGenreId, next)
                            }
                            triggerReload(
                                nextFilter = next,
                                nextGenre = nextGenre,
                                nextQuebec = preserveQuebec,
                            )
                        },
                        activeItemFocusRequester = topFilterFocus,
                    )
                    if (!isBrandsMode) {
                        TvActionButton(
                            label = discoverSortLabel(sortOption, strings),
                            leadingIcon = Icons.Rounded.FilterList,
                            compact = true,
                            onClick = {
                                val entries = DiscoverSortOption.entries
                                val next = entries[(entries.indexOf(sortOption) + 1) % entries.size]
                                triggerReload(nextSort = next, nextQuebec = quebecOnly)
                            },
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(
                color = Color(0x14FFFFFF),
                modifier = Modifier.padding(horizontal = 44.dp),
            )
            Spacer(Modifier.height(12.dp))

            if (!isBrandsMode) {
                // Genre Filter Strip header + left/right scroll arrows
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 44.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${strings.discoverFilterGenre} (${displayedGenres.size} ${strings.discoverAvailableLabel})",
                        color = CouchColors.TextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.sp,
                    )
                    if (!isTv) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            GenreScrollArrow(Icons.Rounded.ChevronLeft) {
                                scope.launch {
                                    val target = (genreListState.firstVisibleItemIndex - 4).coerceAtLeast(0)
                                    genreListState.animateScrollToItem(target)
                                }
                            }
                            GenreScrollArrow(Icons.Rounded.ChevronRight) {
                                scope.launch {
                                    val target = (genreListState.firstVisibleItemIndex + 4)
                                        .coerceAtMost(displayedGenres.size)
                                    genreListState.animateScrollToItem(target)
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Scrollable 24-genre pill strip
                LazyRow(
                    state = genreListState,
                    userScrollEnabled = !axisLock.enabled,
                    contentPadding = PaddingValues(
                        start = 44.dp,
                        end = 44.dp,
                        top = if (isTv) 6.dp else 2.dp,
                        bottom = if (isTv) 6.dp else 2.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fluidHorizontalWheelScroll(genreListState, axisLock),
                ) {
                    item(key = "genre_all") {
                        GenreChipButton(
                            label = strings.discoverAllGenres,
                            selected = selectedGenreId == null && !quebecOnly,
                            onClick = { triggerReload(nextGenre = null, nextQuebec = false) },
                        )
                    }
                    if (showQuebecFilmsFilter) {
                        item(key = "filter_quebec_films") {
                            GenreChipButton(
                                label = strings.discoverQuebecFilms,
                                selected = quebecOnly && mediaFilter == DiscoverMediaFilter.MOVIES,
                                onClick = {
                                    if (quebecOnly && mediaFilter == DiscoverMediaFilter.MOVIES) {
                                        triggerReload(
                                            nextFilter = DiscoverMediaFilter.MOVIES,
                                            nextGenre = null,
                                            nextQuebec = false,
                                        )
                                    } else {
                                        triggerReload(
                                            nextFilter = DiscoverMediaFilter.MOVIES,
                                            nextGenre = null,
                                            nextQuebec = true,
                                        )
                                    }
                                },
                            )
                        }
                    }
                    if (showQuebecTvFilter) {
                        item(key = "filter_quebec_tv") {
                            GenreChipButton(
                                label = strings.discoverQuebecTv,
                                selected = quebecOnly && mediaFilter == DiscoverMediaFilter.TV_SHOWS,
                                onClick = {
                                    if (quebecOnly && mediaFilter == DiscoverMediaFilter.TV_SHOWS) {
                                        triggerReload(
                                            nextFilter = DiscoverMediaFilter.TV_SHOWS,
                                            nextGenre = null,
                                            nextQuebec = false,
                                        )
                                    } else {
                                        triggerReload(
                                            nextFilter = DiscoverMediaFilter.TV_SHOWS,
                                            nextGenre = null,
                                            nextQuebec = true,
                                        )
                                    }
                                },
                            )
                        }
                    }
                    items(displayedGenres, key = { it.id }) { g ->
                        GenreChipButton(
                            label = if (strings.isFrench) g.nameFr else g.nameEn,
                            selected = selectedGenreId == g.id && !quebecOnly,
                            onClick = { triggerReload(nextGenre = g.id, nextQuebec = false) },
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
            }

            if (isBrandsMode) {
                val brandsGridState = rememberPersistentLazyGridState(
                    key = "${pageKey}::brands",
                    itemCount = TmdbCatalogProvider.STREAMING_NETWORKS.size + TmdbCatalogProvider.FILM_STUDIOS.size,
                )
                DisposableEffect(navCoordinator, brandsGridState, isTv) {
                    val scrollTopHandler: () -> Unit = {
                        if (isTv && (brandsGridState.firstVisibleItemIndex != 0 || brandsGridState.firstVisibleItemScrollOffset != 0)) {
                            scope.launch { brandsGridState.scrollToItem(0, 0) }
                        }
                    }
                    navCoordinator.onScrollToTop = scrollTopHandler
                    onDispose {
                        if (navCoordinator.onScrollToTop === scrollTopHandler) navCoordinator.onScrollToTop = null
                    }
                }
                LaunchedEffect(brandsGridState, navCoordinator) {
                    snapshotFlow {
                        brandsGridState.firstVisibleItemIndex == 0 && brandsGridState.firstVisibleItemScrollOffset <= 40
                    }.collect { atTop ->
                        if (atTop) navCoordinator.onScrolledToTop?.invoke()
                        else navCoordinator.onScrolledBelowTop?.invoke()
                    }
                }
                LazyVerticalGrid(
                    state = brandsGridState,
                    columns = GridCells.Adaptive(210.dp),
                    contentPadding = PaddingValues(start = 44.dp, end = 44.dp, top = 6.dp, bottom = 48.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    item(key = "hdr_streaming_networks", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = strings.discoverStreamingNetworks,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier.padding(top = 2.dp, bottom = 2.dp),
                        )
                    }
                    items(
                        items = TmdbCatalogProvider.STREAMING_NETWORKS,
                        key = { it.id },
                        contentType = { "brand_card" },
                    ) { brand ->
                        val cardKey = "brand_${brand.id}"
                        val restoreFocus = rememberCardRestoreFocusRequester(pageKey, cardKey, pendingFocusKey)
                        BrandLogoCard(
                            brand = brand,
                            logoUrl = brandLogos[brand.id],
                            focusRequester = restoreFocus,
                            onClick = {
                                viewStateStore.saveScrollPosition(
                                    "${pageKey}::brands",
                                    brandsGridState.firstVisibleItemIndex,
                                    brandsGridState.firstVisibleItemScrollOffset,
                                )
                                viewStateStore.recordClickedCard(pageKey, cardKey)
                                onOpenBrand(brand)
                            },
                        )
                    }
                    item(key = "hdr_film_studios", span = { GridItemSpan(maxLineSpan) }, contentType = "section_header") {
                        Text(
                            text = strings.discoverFilmStudios,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier.padding(top = 18.dp, bottom = 2.dp),
                        )
                    }
                    items(
                        items = TmdbCatalogProvider.FILM_STUDIOS,
                        key = { it.id },
                        contentType = { "brand_card" },
                    ) { brand ->
                        val cardKey = "brand_${brand.id}"
                        val restoreFocus = rememberCardRestoreFocusRequester(pageKey, cardKey, pendingFocusKey)
                        BrandLogoCard(
                            brand = brand,
                            logoUrl = brandLogos[brand.id],
                            focusRequester = restoreFocus,
                            onClick = {
                                viewStateStore.saveScrollPosition(
                                    "${pageKey}::brands",
                                    brandsGridState.firstVisibleItemIndex,
                                    brandsGridState.firstVisibleItemScrollOffset,
                                )
                                viewStateStore.recordClickedCard(pageKey, cardKey)
                                onOpenBrand(brand)
                            },
                        )
                    }
                }
            } else when {
                loading && items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                }
                items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(strings.discoverNoResults, color = CouchColors.TextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TvActionButton(
                                label = strings.retryBtn,
                                primary = true,
                                compact = true,
                                onClick = {
                                    autoLoadRequestedForKey = null
                                    triggerReload(mediaFilter, sortOption, selectedGenreId, quebecOnly)
                                },
                            )
                            if (mediaFilter != DiscoverMediaFilter.ALL ||
                                sortOption != DiscoverSortOption.MOST_POPULAR ||
                                selectedGenreId != null ||
                                quebecOnly
                            ) {
                                TvActionButton(
                                    label = strings.discoverResetFilters,
                                    compact = true,
                                    onClick = {
                                        autoLoadRequestedForKey = null
                                        triggerReload(
                                            nextFilter = DiscoverMediaFilter.ALL,
                                            nextSort = DiscoverSortOption.MOST_POPULAR,
                                            nextGenre = null,
                                            nextQuebec = false,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
                else -> {
                    val gridState = rememberPersistentLazyGridState(key = pageKey, itemCount = items.size)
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
                    LaunchedEffect(gridState, navCoordinator) {
                        snapshotFlow {
                            gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset <= 40
                        }.collect { atTop ->
                            if (atTop) navCoordinator.onScrolledToTop?.invoke()
                            else navCoordinator.onScrolledBelowTop?.invoke()
                        }
                    }
                    LaunchedEffect(mediaFilter, sortOption, selectedGenreId, quebecOnly) {
                        val saved = viewStateStore.getScrollPosition(pageKey)
                        if (saved.index == 0 && saved.offset == 0 &&
                            (gridState.firstVisibleItemIndex != 0 || gridState.firstVisibleItemScrollOffset != 0)
                        ) {
                            gridState.scrollToItem(0, 0)
                        }
                    }
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(172.dp),
                        contentPadding = PaddingValues(start = 44.dp, end = 44.dp, top = 4.dp, bottom = 44.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(22.dp),
                    ) {
                        itemsIndexed(
                            items = items,
                            key = { _, m -> "${m.type}:${m.canonicalKey()}" },
                            contentType = { _, _ -> "poster_card" },
                        ) { index, media ->
                            if (uiState.hasMore && index >= items.size - 6 && !loading && !uiState.loadingMore) {
                                LaunchedEffect(items.size, filterLoadKey) { onLoadNextPage() }
                            }
                            val cardKey = "card_${media.type}:${media.canonicalKey()}"
                            val restoreFocus = rememberCardRestoreFocusRequester(pageKey, cardKey, pendingFocusKey)
                            VerticalDiscoverPosterCard(
                                item = media,
                                focusRequester = restoreFocus,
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
                        if (uiState.hasMore) {
                            item(key = "discover_load_more", span = { GridItemSpan(maxLineSpan) }, contentType = "load_more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (uiState.loadingMore) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    } else {
                                        TvActionButton(
                                            label = strings.loadMoreBtn,
                                            compact = true,
                                            onClick = onLoadNextPage,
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
}

@Composable
fun BrandLogoCard(
    brand: BrandEntity,
    logoUrl: String?,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    FocusableSurface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(112.dp)
            .semantics { contentDescription = brand.name }
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
        shape = RoundedCornerShape(16.dp),
        containerColor = Color(0xFF141722),
        focusedContainerColor = Color(0xFF1D2130),
        border = BorderStroke(1.dp, Color(0x1CFFFFFF)),
        focusedBorder = BorderStroke(2.dp, Color.White),
        scaleOnFocus = 1.04f,
        showGlassSheen = false,
        recomposeContentOnFocus = false,
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            contentAlignment = Alignment.Center,
        ) {
            BrandLogoImage(
                brand = brand,
                remoteLogoUrl = logoUrl,
                maxWidth = 164.dp,
                maxHeight = 56.dp,
            )
        }
    }
}

@Composable
fun VerticalDiscoverPosterCard(
    item: MediaItem,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    val isTv = LocalIsTvDevice.current
    val strings = LocalAppStrings.current
    val quickActions = LocalCardQuickActions.current
    val effectiveFocusRequester = focusRequester ?: if (isTv && quickActions != null) remember(item.id) { FocusRequester() } else null
    val isWatched = LocalWatchedIndex.current.isWatched(item)
    var posterFailed by remember(item.id, item.posterUrl) { mutableStateOf(false) }
    var backdropFailed by remember(item.id, item.backdropUrl) { mutableStateOf(false) }
    val art = when {
        !posterFailed && !item.posterUrl.isNullOrBlank() -> item.posterUrl
        !backdropFailed && !item.backdropUrl.isNullOrBlank() -> item.backdropUrl
        else -> null
    }
    val cardFocusedState = remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f),
        ) {
            FocusableSurface(
                onClick = onClick,
                onLongClick = if (isTv && quickActions != null) {
                    {
                        quickActions.open(
                            item = item,
                            returnFocusRequester = effectiveFocusRequester,
                            onRemoveFromCurrentlyWatching = null,
                        )
                    }
                } else {
                    null
                },
                onSecondaryClick = if (!isTv && quickActions != null && !item.isLiveEvent) {
                    { anchorPx ->
                        quickActions.open(
                            item = item,
                            returnFocusRequester = null,
                            onRemoveFromCurrentlyWatching = null,
                            anchorPositionPx = anchorPx,
                        )
                    }
                } else {
                    null
                },
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (effectiveFocusRequester != null) Modifier.focusRequester(effectiveFocusRequester) else Modifier),
                shape = RoundedCornerShape(12.dp),
                containerColor = Color(0xFF151722),
                focusedContainerColor = Color(0xFF1E2130),
                border = BorderStroke(1.dp, Color(0x14FFFFFF)),
                focusedBorder = BorderStroke(if (isTv) 3.dp else 2.5.dp, Color.White),
                scaleOnFocus = 1.045f,
                recomposeContentOnFocus = false,
                onFocusedChange = { cardFocusedState.value = it },
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (art != null) {
                        ResilientCardImage(
                            url = art,
                            contentDescription = item.title,
                            tvWidthPx = 340,
                            tvHeightPx = 510,
                            contentScale = ContentScale.Crop,
                            onFinalError = {
                                if (!posterFailed && art == item.posterUrl) {
                                    posterFailed = true
                                } else {
                                    backdropFailed = true
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF181C2A))
                                .padding(12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = CouchColors.TextPrimary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    // Top-left badge: #1..#N playlist rank for Favorites, or unified dark/gold NEW SEASON / UNRELEASED pill
                    when {
                        item.playlistRank != null -> {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xE6F5C518))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = "#${item.playlistRank}",
                                    color = Color(0xFF0A0B0F),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        }
                        item.isNewSeason || item.isUnreleased -> {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xD90A0B0F))
                                    .border(0.75.dp, Color(0x99F5C518), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 7.dp, vertical = 3.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (item.isNewSeason) strings.badgeNewSeason else strings.badgeUnreleased,
                                    color = CouchColors.AccentStarlight,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.4.sp,
                                    lineHeight = 11.sp,
                                )
                            }
                        }
                    }
                    if (isWatched && !item.isUnreleased) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xD9102A18))
                                .padding(horizontal = 7.dp, vertical = 3.dp),
                        ) {
                            Text("✓", color = CouchColors.WatchedEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            DiscoverPosterTitleText(
                title = item.title,
                focusedState = cardFocusedState,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                val typeLabel = if (item.type == MediaType.SERIES) strings.mediaTypeTvShow else strings.mediaTypeMovie
                if (item.isUnreleased || item.isNewSeason) {
                    val shortDt = item.releaseDate?.let {
                        dev.couchplay.shared.data.sources.DiscoveryFeedProvider.formatShortDate(it, strings.isFrench)
                    }
                    Text(
                        text = if (shortDt != null) "${strings.outOnPrefix} $shortDt" else strings.comingSoonLabel,
                        color = CouchColors.AccentStarlight.copy(alpha = 0.92f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                    Text("·", color = CouchColors.TextMuted, fontSize = 11.sp)
                    Text(
                        text = typeLabel,
                        color = CouchColors.TextMuted,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    item.rating?.takeIf { it > 0.0 }?.let { r ->
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = CouchColors.AccentStarlight,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = formatOneDecimal(r),
                            color = CouchColors.TextPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text("/", color = CouchColors.TextMuted, fontSize = 11.sp)
                    }
                    item.year?.let { y ->
                        Text(y.toString(), color = CouchColors.TextMuted, fontSize = 11.5.sp)
                        Text("/", color = CouchColors.TextMuted, fontSize = 11.sp)
                    }
                    Text(
                        text = typeLabel,
                        color = CouchColors.TextMuted,
                        fontSize = 11.5.sp,
                    )
                }
            }
        }
    }
}

/**
 * Isolated 1-node title leaf so D-pad focus changes only recompose the card's title text
 * instead of recomposing [VerticalDiscoverPosterCard], its image painter, and badges.
 */
@Composable
private fun DiscoverPosterTitleText(
    title: String,
    focusedState: State<Boolean>,
) {
    val focused = focusedState.value
    Text(
        text = title,
        color = if (focused) CouchColors.FocusWhite else Color.White.copy(alpha = 0.90f),
        fontSize = 13.sp,
        fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun GenreChipButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FocusableSurface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        containerColor = if (selected) Color.White else Color(0xFF171923),
        focusedContainerColor = Color.White,
        border = BorderStroke(1.dp, if (selected) Color.White else Color(0x1FFFFFFF)),
        focusedBorder = BorderStroke(1.5.dp, Color.White),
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

@Composable
private fun GenreScrollArrow(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    FocusableSurface(
        onClick = onClick,
        modifier = Modifier.size(28.dp),
        shape = CircleShape,
        containerColor = Color(0xFF1A1C26),
        focusedContainerColor = Color.White,
        border = BorderStroke(1.dp, Color(0x1EFFFFFF)),
        focusedBorder = BorderStroke(1.5.dp, Color.White),
        contentAlignment = Alignment.Center,
    ) { focused ->
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (focused) CouchColors.BgVoid else Color.White,
            modifier = Modifier.size(16.dp),
        )
    }
}
