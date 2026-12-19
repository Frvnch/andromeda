package dev.couchplay.shared.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import dev.couchplay.shared.data.simkl.SimklClient
import dev.couchplay.shared.data.simkl.SimklPlanToWatch
import dev.couchplay.shared.data.simkl.SimklWatchingShow
import dev.couchplay.shared.data.sources.DiscoverSortOption
import dev.couchplay.shared.data.sources.TmdbCatalogProvider
import dev.couchplay.shared.data.storage.LocalProfileStore
import dev.couchplay.shared.model.CatalogRow
import dev.couchplay.shared.model.ContentCategory
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.MultiSourceRatings
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.model.WatchProgress
import dev.couchplay.shared.platform.formatOneDecimal
import dev.couchplay.shared.resources.Res
import dev.couchplay.shared.resources.rating_imdb
import dev.couchplay.shared.resources.rating_rt
import dev.couchplay.shared.resources.rating_tmdb
import org.jetbrains.compose.resources.painterResource
import dev.couchplay.shared.ui.CategoryGridSource
import dev.couchplay.shared.ui.CategoryGridSpec
import dev.couchplay.shared.ui.LocalBrowseViewStateStore
import dev.couchplay.shared.ui.NavTab
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.rememberCardRestoreFocusRequester
import dev.couchplay.shared.ui.rememberPendingFocusKeyFor
import dev.couchplay.shared.ui.rememberPersistentLazyListState
import dev.couchplay.shared.ui.components.ContinueWatchingCard
import dev.couchplay.shared.ui.components.CrtWarpBackground
import dev.couchplay.shared.ui.components.CurrentlyWatchingCard
import dev.couchplay.shared.ui.components.FluidShelfSection
import dev.couchplay.shared.ui.components.HomeCustomizeModal
import dev.couchplay.shared.ui.components.ImdbRatingBadge
import dev.couchplay.shared.ui.components.LocalIsTvDevice
import dev.couchplay.shared.ui.components.LocalPlaybackReturnFocus
import dev.couchplay.shared.ui.components.LocalReduceAnimations
import dev.couchplay.shared.ui.components.LocalTvBrowseNavCoordinator
import dev.couchplay.shared.ui.components.LocalWatchedIndex
import dev.couchplay.shared.ui.components.PosterCard
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.TvIconCircleButton
import dev.couchplay.shared.ui.components.UnreleasedBadge
import dev.couchplay.shared.ui.components.WatchedBadge
import dev.couchplay.shared.ui.components.liquidGlassSurface
import dev.couchplay.shared.ui.components.preloadOptimizedImage
import dev.couchplay.shared.ui.components.rememberOptimizedImageModel
import dev.couchplay.shared.ui.theme.CouchColors
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private val NoOpHeroFocus: (MediaItem) -> Unit = {}

private sealed interface HomeWatchingEntry {
    val key: String
    data class Local(val progress: WatchProgress) : HomeWatchingEntry {
        override val key: String = "local_${progress.itemProgressKey()}"
    }
    data class Simkl(val show: SimklWatchingShow, val item: MediaItem) : HomeWatchingEntry {
        override val key: String = "simkl_${show.simklId}"
    }
}

@Composable
fun HomeScreen(
    rows: List<CatalogRow>,
    trendingHeroSlides: List<MediaItem> = emptyList(),
    continueWatching: List<WatchProgress>,
    simklConnected: Boolean = false,
    simklWatchingShows: List<SimklWatchingShow> = emptyList(),
    simklPlanToWatch: SimklPlanToWatch = SimklPlanToWatch(),
    simklRecommendations: List<MediaItem> = emptyList(),
    becauseYouWatchedRows: List<CatalogRow> = emptyList(),
    customHomeRowData: Map<String, CatalogRow> = emptyMap(),
    liveSportsNow: List<MediaItem> = emptyList(),
    preferences: UserPreferences = UserPreferences(),
    isDesktop: Boolean = true,
    loading: Boolean,
    onEnrichItem: suspend (MediaItem) -> MediaItem,
    onOpenDetail: (MediaItem) -> Unit,
    onPlayNow: (MediaItem) -> Unit,
    onPlayTrailer: (MediaItem, String) -> Unit,
    onResumeProgress: (WatchProgress) -> Unit,
    onRemoveContinueWatching: (WatchProgress) -> Unit = {},
    onRemoveSimklWatching: (SimklWatchingShow) -> Unit = {},
    onReshuffleRecommendations: () -> Unit = {},
    onUpdatePreferences: (UserPreferences) -> Unit = {},
    onOpenCategoryMore: (CategoryGridSpec) -> Unit = {},
    onOpenLiveSportsTab: () -> Unit = {},
    onOpenSimklSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val unifiedWatching = remember(continueWatching, simklWatchingShows, simklConnected, preferences.dismissedContinueWatching) {
        val entries = ArrayList<HomeWatchingEntry>()
        val seenIds = HashSet<String>()
        val seenTitles = HashSet<String>()
        val dismissed = preferences.dismissedContinueWatching

        continueWatching.forEach { wp ->
            entries.add(HomeWatchingEntry.Local(wp))
            seenIds.add(wp.canonicalId)
            wp.imdbId?.takeIf { it.isNotBlank() }?.let { seenIds.add(it) }
            wp.tmdbId?.takeIf { it.isNotBlank() }?.let { seenIds.add("tmdb:$it") }
            val nt = SimklClient.normalizeTitle(wp.title)
            if (nt.isNotBlank()) seenTitles.add(nt)
        }

        if (simklConnected) {
            simklWatchingShows
                .filter { it.hasUnwatchedEpisodes }
                .forEach { show ->
                    val media = show.toMediaItem()
                    val normTitle = show.title.lowercase().replace(Regex("[^a-z0-9]"), "")
                    val isDismissed = media.canonicalKey() in dismissed ||
                        "simkl_${show.simklId}" in dismissed ||
                        (!show.imdbId.isNullOrBlank() && show.imdbId in dismissed) ||
                        (!show.tmdbId.isNullOrBlank() && "tmdb:${show.tmdbId}" in dismissed) ||
                        (normTitle.length >= 3 && "title:$normTitle" in dismissed)
                    if (isDismissed) return@forEach
                    val duplicate = media.canonicalKey() in seenIds ||
                        (!show.imdbId.isNullOrBlank() && show.imdbId in seenIds) ||
                        (!show.tmdbId.isNullOrBlank() && "tmdb:${show.tmdbId}" in seenIds) ||
                        (show.normalizedTitle.isNotBlank() && show.normalizedTitle in seenTitles)
                    if (!duplicate) {
                        entries.add(HomeWatchingEntry.Simkl(show, media))
                        seenIds.add(media.canonicalKey())
                        if (show.normalizedTitle.isNotBlank()) seenTitles.add(show.normalizedTitle)
                    }
                }
        }
        entries
    }
    // Top Hero Carousel powered by TMDB "Trending Today" (filtered by enabled categories & Animation — SPEC §5.1)
    val heroSlides = remember(trendingHeroSlides, rows) {
        if (trendingHeroSlides.isNotEmpty()) {
            trendingHeroSlides.take(7)
        } else {
            val primaryRows = rows.filter {
                it.items.isNotEmpty() && !it.id.equals("discovery_coming_soon", ignoreCase = true)
            }.ifEmpty { rows.filter { it.items.isNotEmpty() } }
            val moviePool = primaryRows
                .filter { it.mediaType == MediaType.MOVIE }
                .flatMap { it.items }
                .filter { !it.backdropUrl.isNullOrBlank() || !it.posterUrl.isNullOrBlank() }
            val seriesPool = primaryRows
                .filter { it.mediaType == MediaType.SERIES }
                .flatMap { it.items }
                .filter { !it.backdropUrl.isNullOrBlank() || !it.posterUrl.isNullOrBlank() }

            val interleaved = ArrayList<MediaItem>()
            val maxLen = maxOf(moviePool.size, seriesPool.size)
            for (i in 0 until maxLen) {
                if (i < moviePool.size) interleaved.add(moviePool[i])
                if (i < seriesPool.size) interleaved.add(seriesPool[i])
                if (interleaved.size >= 14) break
            }
            val pool = interleaved.ifEmpty { primaryRows.flatMap { it.items } }
            pool.distinctBy { "${it.type}:${it.canonicalKey()}" }.take(7)
        }
    }

    val isTv = LocalIsTvDevice.current
    val reduceAnimations = LocalReduceAnimations.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val viewStateStore = LocalBrowseViewStateStore.current
    val navCoordinator = LocalTvBrowseNavCoordinator.current
    val playbackReturnFocus = LocalPlaybackReturnFocus.current
    val heroPrimaryFocus = remember { FocusRequester() }
    val pageKey = "tab_${NavTab.HOME.name}"
    val pendingFocusKey = rememberPendingFocusKeyFor(pageKey)
    val listState = rememberPersistentLazyListState(key = pageKey, itemCount = rows.size + 1)
    val isHeroVisibleState = remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 260
        }
    }
    // Held as a MutableState and read strictly inside HomeHeroShowcase so hero auto-advance,
    // enrichment, and Desktop shelf-hover updates never recompose HomeScreen or any shelf rows.
    val pendingFocusHeroState = remember { mutableStateOf<MediaItem?>(null) }
    var showCustomizeModal by remember { mutableStateOf(false) }

    fun snapHomeToTop() {
        if (!isTv) return
        if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) return
        scope.launch {
            listState.scrollToItem(0, 0)
            // Re-assert after BringIntoView settles in the next frame so Hero artwork/logo is never clipped
            withFrameNanos { }
            if (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0) {
                listState.scrollToItem(0, 0)
            }
        }
    }

    DisposableEffect(navCoordinator, heroPrimaryFocus, listState, isTv) {
        navCoordinator.firstContentFocusRequester = heroPrimaryFocus
        val scrollTopHandler: () -> Unit = { snapHomeToTop() }
        navCoordinator.onScrollToTop = scrollTopHandler
        onDispose {
            if (navCoordinator.firstContentFocusRequester === heroPrimaryFocus) {
                navCoordinator.firstContentFocusRequester = null
            }
            if (navCoordinator.onScrollToTop === scrollTopHandler) {
                navCoordinator.onScrollToTop = null
            }
        }
    }

    LaunchedEffect(listState, navCoordinator) {
        snapshotFlow {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset <= 40
        }.collect { atTop ->
            if (atTop) {
                navCoordinator.onScrolledToTop?.invoke()
            } else {
                navCoordinator.onScrolledBelowTop?.invoke()
            }
        }
    }

    val partitionedRows = remember(rows, preferences.homeRowOrder, preferences.hiddenHomeRowIds, preferences.customHomeRows) {
        val customIds = preferences.customHomeRows.map { it.id }
        val orderedIds = (preferences.homeRowOrder + UserPreferences.DEFAULT_HOME_ROW_ORDER + customIds)
            .distinct()
            .filterNot { it in preferences.hiddenHomeRowIds }
        val comingSoonRow = rows.firstOrNull { it.id == "discovery_coming_soon" && it.items.isNotEmpty() }
        val animeHomeRow = rows.firstOrNull { it.id == UserPreferences.ROW_ANIME && it.items.isNotEmpty() }
        val otherCatalogRows = rows.filter {
            it.items.isNotEmpty() &&
                it.id != "discovery_coming_soon" &&
                it.id != UserPreferences.ROW_ANIME
        }
        val movieCatalogRows = otherCatalogRows.filter { it.mediaType == MediaType.MOVIE }
        val seriesCatalogRows = otherCatalogRows.filter { it.mediaType == MediaType.SERIES }
        HomePartitionedRows(
            orderedIds = orderedIds,
            comingSoonRow = comingSoonRow,
            animeHomeRow = animeHomeRow,
            otherCatalogRows = otherCatalogRows,
            movieCatalogRows = movieCatalogRows,
            seriesCatalogRows = seriesCatalogRows,
        )
    }

    if (loading && rows.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            CrtWarpBackground(intensity = 0.16f)
            CircularProgressIndicator(
                color = Color.White.copy(alpha = 0.72f),
                strokeWidth = 2.dp,
                modifier = Modifier.size(28.dp),
            )
        }
        return
    }

    val desktopShelfFocusCallback: (MediaItem) -> Unit = remember(isTv) {
        if (isTv) NoOpHeroFocus else { focused -> pendingFocusHeroState.value = focused }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CouchColors.BgVoid),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 56.dp),
        ) {
            // Single seamless Apple TV+ / SweetFox Full-Bleed Hero Carousel (isolated recomposition boundary)
            item(key = "hero_showcase", contentType = "hero_showcase") {
                HomeHeroShowcase(
                    heroSlides = heroSlides,
                    isTv = isTv,
                    reduceAnimations = reduceAnimations,
                    isHeroVisibleState = isHeroVisibleState,
                    pendingFocusHeroState = pendingFocusHeroState,
                    heroPrimaryFocus = heroPrimaryFocus,
                    onSnapHomeToTop = ::snapHomeToTop,
                    onUpToTopNav = { navCoordinator.focusTopNav() },
                    onEnrichItem = onEnrichItem,
                    onOpenDetail = onOpenDetail,
                    onPlayNow = onPlayNow,
                    onPlayTrailer = onPlayTrailer,
                )
            }

            val orderedIds = partitionedRows.orderedIds
            val comingSoonRow = partitionedRows.comingSoonRow
            val animeHomeRow = partitionedRows.animeHomeRow
            val otherCatalogRows = partitionedRows.otherCatalogRows
            val movieCatalogRows = partitionedRows.movieCatalogRows
            val seriesCatalogRows = partitionedRows.seriesCatalogRows
            val emittedRowIds = HashSet<String>()
            val hiddenIds = preferences.hiddenHomeRowIds
            var bywEmitted = false

            // Render Home rows in user-configured order, strictly hiding hidden & 0-item rows
            orderedIds.forEach { slotId ->
                when (slotId) {
                    UserPreferences.ROW_CONTINUE_WATCHING -> if (unifiedWatching.isNotEmpty()) {
                        item(key = "cw_shelf", contentType = "cw_shelf") {
                            FluidShelfSection(
                                title = strings.rowContinueWatching,
                                axisLockDesktopScroll = isDesktop,
                                topPadding = 6.dp,
                                shelfStateKey = "${pageKey}::cw_shelf",
                            ) {
                                items(
                                    items = unifiedWatching,
                                    key = { it.key },
                                    contentType = { if (it is HomeWatchingEntry.Local) "cw_local" else "cw_simkl" },
                                ) { entry ->
                                    val cardKey = "cw_${entry.key}"
                                    val restoreFocus = rememberCardRestoreFocusRequester(pageKey, cardKey, pendingFocusKey)
                                    val cardFocus = restoreFocus ?: remember(cardKey) { FocusRequester() }
                                    when (entry) {
                                        is HomeWatchingEntry.Local -> ContinueWatchingCard(
                                            progress = entry.progress,
                                            focusRequester = cardFocus,
                                            onClick = {
                                                viewStateStore.saveScrollPosition(pageKey, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
                                                viewStateStore.recordClickedCard(pageKey, cardKey)
                                                if (entry.progress.mediaType == MediaType.SERIES) {
                                                    val showItem = MediaItem(
                                                        id = entry.progress.canonicalId,
                                                        sourceId = entry.progress.sourceId.ifBlank { LocalProfileStore.BUILTIN_TMDB_SOURCE_ID },
                                                        type = MediaType.SERIES,
                                                        title = entry.progress.title,
                                                        posterUrl = entry.progress.posterUrl,
                                                        backdropUrl = entry.progress.backdropUrl,
                                                        imdbId = entry.progress.imdbId ?: entry.progress.canonicalId.takeIf { it.startsWith("tt") },
                                                        tmdbId = entry.progress.tmdbId ?: entry.progress.canonicalId.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:"),
                                                    )
                                                    onOpenDetail(showItem)
                                                } else {
                                                    playbackReturnFocus.requester = cardFocus
                                                    onResumeProgress(entry.progress)
                                                }
                                            },
                                            onRemove = { onRemoveContinueWatching(entry.progress) },
                                        )
                                        is HomeWatchingEntry.Simkl -> CurrentlyWatchingCard(
                                            title = entry.show.title,
                                            subtitle = entry.show.nextEpisodeSummary(),
                                            backdropUrl = entry.item.backdropUrl,
                                            posterUrl = entry.item.posterUrl,
                                            progressFraction = null,
                                            badgeLabel = "SIMKL",
                                            mediaItem = entry.item,
                                            focusRequester = cardFocus,
                                            onClick = {
                                                viewStateStore.saveScrollPosition(pageKey, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
                                                viewStateStore.recordClickedCard(pageKey, cardKey)
                                                onOpenDetail(entry.item)
                                            },
                                            onRemove = { onRemoveSimklWatching(entry.show) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    UserPreferences.ROW_SIMKL_RECOMMENDATIONS -> if (simklConnected && simklRecommendations.isNotEmpty()) {
                        item(key = "simkl_recs_shelf", contentType = "poster_shelf") {
                            val moreKey = "more_simkl_recs"
                            val moreFocus = rememberCardRestoreFocusRequester(pageKey, moreKey, pendingFocusKey)
                            FluidShelfSection(
                                title = strings.rowSimklRecs,
                                subtitle = "Simkl",
                                axisLockDesktopScroll = isDesktop,
                                shelfStateKey = "${pageKey}::simkl_recs_shelf",
                                trailingAction = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TvActionButton(
                                            label = strings.rowReshuffle,
                                            compact = true,
                                            onClick = onReshuffleRecommendations,
                                        )
                                        TvActionButton(
                                            label = strings.moreBtn,
                                            compact = true,
                                            modifier = if (moreFocus != null) Modifier.focusRequester(moreFocus) else Modifier,
                                            onClick = {
                                                viewStateStore.saveScrollPosition(pageKey, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
                                                viewStateStore.recordClickedCard(pageKey, moreKey)
                                                onOpenCategoryMore(
                                                    CategoryGridSpec(
                                                        id = "home_simkl_recs",
                                                        title = strings.rowSimklRecs,
                                                        eyebrow = "Simkl",
                                                        source = CategoryGridSource.FIXED_LIST,
                                                        rowId = "simkl_recs_shelf",
                                                        supportsPagination = false,
                                                        supportsSorting = true,
                                                        initialItems = simklRecommendations,
                                                    ),
                                                )
                                            },
                                        )
                                    }
                                },
                            ) {
                                items(
                                    items = simklRecommendations,
                                    key = { "rec_${it.type}_${it.canonicalKey()}" },
                                    contentType = { "poster_card" },
                                ) { media ->
                                    val cardKey = "rec_${media.type}:${media.canonicalKey()}"
                                    val restoreFocus = rememberCardRestoreFocusRequester(pageKey, cardKey, pendingFocusKey)
                                    PosterCard(
                                        item = media,
                                        focusRequester = restoreFocus,
                                        onClick = {
                                            viewStateStore.saveScrollPosition(pageKey, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
                                            viewStateStore.recordClickedCard(pageKey, cardKey)
                                            onOpenDetail(media)
                                        },
                                        onFocused = desktopShelfFocusCallback,
                                    )
                                }
                            }
                        }
                    }

                    // Strict Live Sports isolation: Live Sports ONLY appears inside the Live Sports tab.
                    UserPreferences.ROW_LIVE_SPORTS_NOW -> Unit

                    UserPreferences.ROW_UPCOMING_AIRING -> if (comingSoonRow != null) {
                        emittedRowIds.add(comingSoonRow.id)
                        item(key = comingSoonRow.id, contentType = "poster_shelf") {
                            HomePosterShelf(
                                row = comingSoonRow.copy(title = strings.rowUpcomingAiring),
                                pageKey = pageKey,
                                pendingFocusKey = pendingFocusKey,
                                listState = listState,
                                isDesktop = isDesktop,
                                onOpenDetail = onOpenDetail,
                                onOpenMore = { spec -> onOpenCategoryMore(spec) },
                                onFocused = desktopShelfFocusCallback,
                            )
                        }
                    }

                    UserPreferences.ROW_TRENDING_MOVIES -> movieCatalogRows.firstOrNull { it.id !in emittedRowIds }?.let { row ->
                        emittedRowIds.add(row.id)
                        item(key = row.id, contentType = "poster_shelf") {
                            HomePosterShelf(
                                row = row,
                                pageKey = pageKey,
                                pendingFocusKey = pendingFocusKey,
                                listState = listState,
                                isDesktop = isDesktop,
                                onOpenDetail = onOpenDetail,
                                onOpenMore = { spec -> onOpenCategoryMore(spec) },
                                onFocused = desktopShelfFocusCallback,
                            )
                        }
                    }

                    UserPreferences.ROW_TRENDING_SERIES -> seriesCatalogRows.firstOrNull { it.id !in emittedRowIds }?.let { row ->
                        emittedRowIds.add(row.id)
                        item(key = row.id, contentType = "poster_shelf") {
                            HomePosterShelf(
                                row = row,
                                pageKey = pageKey,
                                pendingFocusKey = pendingFocusKey,
                                listState = listState,
                                isDesktop = isDesktop,
                                onOpenDetail = onOpenDetail,
                                onOpenMore = { spec -> onOpenCategoryMore(spec) },
                                onFocused = desktopShelfFocusCallback,
                            )
                        }
                    }

                    UserPreferences.ROW_ANIME -> if (
                        preferences.isCategoryEnabled(ContentCategory.ANIME) && animeHomeRow != null
                    ) {
                        emittedRowIds.add(animeHomeRow.id)
                        item(key = animeHomeRow.id, contentType = "poster_shelf") {
                            HomePosterShelf(
                                row = animeHomeRow,
                                pageKey = pageKey,
                                pendingFocusKey = pendingFocusKey,
                                listState = listState,
                                isDesktop = isDesktop,
                                onOpenDetail = onOpenDetail,
                                onOpenMore = { spec -> onOpenCategoryMore(spec) },
                                onFocused = desktopShelfFocusCallback,
                            )
                        }
                    }

                    else -> {
                        val customRow = customHomeRowData[slotId]
                        if (customRow != null && customRow.items.isNotEmpty()) {
                            emittedRowIds.add(customRow.id)
                            item(key = customRow.id, contentType = "poster_shelf") {
                                HomePosterShelf(
                                    row = customRow,
                                    pageKey = pageKey,
                                    pendingFocusKey = pendingFocusKey,
                                    listState = listState,
                                    isDesktop = isDesktop,
                                    onOpenDetail = onOpenDetail,
                                    onOpenMore = { spec -> onOpenCategoryMore(spec) },
                                    onFocused = desktopShelfFocusCallback,
                                )
                            }
                        }
                    }
                }

                // Emit "Because You Watched [Title]" shelves right after Continue Watching / Recommended for You
                if (!bywEmitted &&
                    becauseYouWatchedRows.isNotEmpty() &&
                    (slotId == UserPreferences.ROW_SIMKL_RECOMMENDATIONS || slotId == UserPreferences.ROW_CONTINUE_WATCHING)
                ) {
                    bywEmitted = true
                    becauseYouWatchedRows.forEach { bywRow ->
                        if (bywRow.items.isNotEmpty()) {
                            item(key = bywRow.id, contentType = "poster_shelf") {
                                HomePosterShelf(
                                    row = bywRow,
                                    pageKey = pageKey,
                                    pendingFocusKey = pendingFocusKey,
                                    listState = listState,
                                    isDesktop = isDesktop,
                                    onOpenDetail = onOpenDetail,
                                    onOpenMore = { spec -> onOpenCategoryMore(spec) },
                                    onFocused = desktopShelfFocusCallback,
                                )
                            }
                        }
                    }
                }
            }

            if (!bywEmitted && becauseYouWatchedRows.isNotEmpty()) {
                becauseYouWatchedRows.forEach { bywRow ->
                    if (bywRow.items.isNotEmpty()) {
                        item(key = bywRow.id, contentType = "poster_shelf") {
                            HomePosterShelf(
                                row = bywRow,
                                pageKey = pageKey,
                                pendingFocusKey = pendingFocusKey,
                                listState = listState,
                                isDesktop = isDesktop,
                                onOpenDetail = onOpenDetail,
                                onOpenMore = { spec -> onOpenCategoryMore(spec) },
                                onFocused = desktopShelfFocusCallback,
                            )
                        }
                    }
                }
            }

            // Remaining non-empty catalog rows (respecting hidden defaults; never emit empty rows!)
            val remainingRows = otherCatalogRows.filter { row ->
                row.id !in emittedRowIds &&
                    row.items.isNotEmpty() &&
                    row.id !in hiddenIds &&
                    !(row.id.endsWith("_imdbRating") && UserPreferences.ROW_TOP_RATED in hiddenIds) &&
                    !(row.mediaType == MediaType.MOVIE && UserPreferences.ROW_TRENDING_MOVIES in hiddenIds && row.id.contains("popular")) &&
                    !(row.mediaType == MediaType.SERIES && UserPreferences.ROW_TRENDING_SERIES in hiddenIds && row.id.contains("popular"))
            }
            items(
                items = remainingRows,
                key = { it.id },
                contentType = { "poster_shelf" },
            ) { row ->
                HomePosterShelf(
                    row = row,
                    pageKey = pageKey,
                    pendingFocusKey = pendingFocusKey,
                    listState = listState,
                    isDesktop = isDesktop,
                    onOpenDetail = onOpenDetail,
                    onOpenMore = { spec -> onOpenCategoryMore(spec) },
                    onFocused = desktopShelfFocusCallback,
                )
            }

            // Personal Simkl Watchlist rows (only shown when connected AND non-empty — zero empty placeholders!)
            if (simklConnected) {
                if (simklPlanToWatch.movies.isNotEmpty()) {
                    item(key = "simkl_ptw_movies", contentType = "poster_shelf") {
                        HomePosterShelf(
                            row = CatalogRow(
                                id = "simkl_ptw_movies",
                                title = strings.homeSimklMoviesToWatch,
                                sourceId = "simkl",
                                items = simklPlanToWatch.movies,
                                mediaType = MediaType.MOVIE,
                            ),
                            pageKey = pageKey,
                            pendingFocusKey = pendingFocusKey,
                            listState = listState,
                            isDesktop = isDesktop,
                            onOpenDetail = onOpenDetail,
                            onOpenMore = { spec -> onOpenCategoryMore(spec) },
                            onFocused = desktopShelfFocusCallback,
                        )
                    }
                }
                if (simklPlanToWatch.shows.isNotEmpty()) {
                    item(key = "simkl_ptw_shows", contentType = "poster_shelf") {
                        HomePosterShelf(
                            row = CatalogRow(
                                id = "simkl_ptw_shows",
                                title = strings.homeSimklShowsToWatch,
                                sourceId = "simkl",
                                items = simklPlanToWatch.shows,
                                mediaType = MediaType.SERIES,
                            ),
                            pageKey = pageKey,
                            pendingFocusKey = pendingFocusKey,
                            listState = listState,
                            isDesktop = isDesktop,
                            onOpenDetail = onOpenDetail,
                            onOpenMore = { spec -> onOpenCategoryMore(spec) },
                            onFocused = desktopShelfFocusCallback,
                        )
                    }
                }
            }

            // Sleek Customize Home footer bar (accessible via mouse & TV D-pad)
            item(key = "home_customize_bar", contentType = "home_customize_bar") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 48.dp, vertical = 20.dp),
                    horizontalArrangement = Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TvActionButton(
                        label = strings.homeCustomizeBtn,
                        leadingIcon = Icons.Rounded.Tune,
                        compact = true,
                        onClick = { showCustomizeModal = true },
                    )
                }
            }
        }

        if (showCustomizeModal) {
            HomeCustomizeModal(
                preferences = preferences,
                onUpdatePreferences = onUpdatePreferences,
                onDismiss = { showCustomizeModal = false },
            )
        }
    }
}

private data class HomePartitionedRows(
    val orderedIds: List<String>,
    val comingSoonRow: CatalogRow?,
    val animeHomeRow: CatalogRow?,
    val otherCatalogRows: List<CatalogRow>,
    val movieCatalogRows: List<CatalogRow>,
    val seriesCatalogRows: List<CatalogRow>,
)

/**
 * Isolated hero showcase composable so 7.5s carousel rotation, metadata enrichment, and slide
 * transitions recompose strictly this header slot instead of the entire HomeScreen + LazyColumn.
 */
@Composable
private fun HomeHeroShowcase(
    heroSlides: List<MediaItem>,
    isTv: Boolean,
    reduceAnimations: Boolean,
    isHeroVisibleState: State<Boolean>,
    pendingFocusHeroState: MutableState<MediaItem?>,
    heroPrimaryFocus: FocusRequester,
    onSnapHomeToTop: () -> Unit,
    onUpToTopNav: () -> Boolean,
    onEnrichItem: suspend (MediaItem) -> MediaItem,
    onOpenDetail: (MediaItem) -> Unit,
    onPlayNow: (MediaItem) -> Unit,
    onPlayTrailer: (MediaItem, String) -> Unit,
) {
    val platformContext = LocalPlatformContext.current
    val strings = LocalAppStrings.current
    val playbackReturnFocus = LocalPlaybackReturnFocus.current
    val isHeroVisible = isHeroVisibleState.value

    val heroHorizontalScrim = remember {
        Brush.horizontalGradient(
            0.0f to CouchColors.BgVoid,
            0.26f to CouchColors.BgVoid.copy(alpha = 0.86f),
            0.52f to CouchColors.BgVoid.copy(alpha = 0.44f),
            0.78f to Color.Transparent,
            1.0f to Color.Transparent,
        )
    }
    val heroBottomScrim = remember {
        Brush.verticalGradient(
            0.0f to Color.Transparent,
            0.54f to Color.Transparent,
            0.80f to CouchColors.BgVoid.copy(alpha = 0.72f),
            1.0f to CouchColors.BgVoid,
        )
    }

    var carouselIndex by remember(heroSlides.size) { mutableIntStateOf(0) }
    val safeIndex = if (heroSlides.isNotEmpty()) carouselIndex.coerceIn(0, heroSlides.lastIndex) else 0
    var focusedShelfHero by remember { mutableStateOf<MediaItem?>(null) }
    val enrichedHeroMap = remember { mutableStateMapOf<String, MediaItem>() }

    val heroInteraction = remember { MutableInteractionSource() }
    val heroHovered by heroInteraction.collectIsHoveredAsState()

    val baseHero: MediaItem? = focusedShelfHero ?: heroSlides.getOrNull(safeIndex)
    val targetHero: MediaItem? = baseHero?.let { enrichedHeroMap["${it.type}:${it.id}"] ?: it }
    var committedHero by remember { mutableStateOf<MediaItem?>(null) }
    val activeHero: MediaItem? = committedHero ?: targetHero

    LaunchedEffect(heroSlides.size, safeIndex, heroHovered, focusedShelfHero, isHeroVisible) {
        if (heroSlides.size <= 1 || heroHovered || focusedShelfHero != null || !isHeroVisible) {
            return@LaunchedEffect
        }
        delay(7_500L)
        carouselIndex = (safeIndex + 1) % heroSlides.size
    }

    LaunchedEffect(baseHero?.id, safeIndex, heroSlides.size, isHeroVisible, isTv, platformContext) {
        val cur = baseHero ?: return@LaunchedEffect
        val curKey = "${cur.type}:${cur.id}"
        val enrichedCur = if (curKey !in enrichedHeroMap) {
            onEnrichItem(cur).also { enrichedHeroMap[curKey] = it }
        } else {
            enrichedHeroMap.getValue(curKey)
        }
        if (committedHero != null &&
            committedHero?.id == enrichedCur.id &&
            committedHero?.type == enrichedCur.type &&
            committedHero != enrichedCur
        ) {
            preloadOptimizedImage(platformContext, enrichedCur.logoUrl, tvWidthPx = 480, tvHeightPx = 140, isTv = isTv)
            committedHero = enrichedCur
        }
        if (heroSlides.size > 1 && focusedShelfHero == null && isHeroVisible) {
            // Defer off-screen next-slide prewarming slightly on TV so initial frame paint stays uncontested
            if (isTv) delay(450L)
            val next = heroSlides[(safeIndex + 1) % heroSlides.size]
            val nextKey = "${next.type}:${next.id}"
            val enrichedNext = if (nextKey !in enrichedHeroMap) {
                onEnrichItem(next).also { enrichedHeroMap[nextKey] = it }
            } else {
                enrichedHeroMap.getValue(nextKey)
            }
            val nextArt = enrichedNext.backdropUrl ?: enrichedNext.posterUrl
            coroutineScope {
                val artJob = async {
                    preloadOptimizedImage(platformContext, nextArt, tvWidthPx = 960, tvHeightPx = 540, isTv = isTv)
                }
                val logoJob = async {
                    preloadOptimizedImage(platformContext, enrichedNext.logoUrl, tvWidthPx = 480, tvHeightPx = 140, isTv = isTv)
                }
                artJob.await()
                logoJob.await()
            }
        }
    }

    val pendingFocusHero = pendingFocusHeroState.value
    LaunchedEffect(pendingFocusHero?.id) {
        val target = pendingFocusHero ?: return@LaunchedEffect
        delay(180L)
        focusedShelfHero = target
        val key = "${target.type}:${target.id}"
        if (key !in enrichedHeroMap) {
            enrichedHeroMap[key] = onEnrichItem(target)
        }
    }

    val targetArtUrl = targetHero?.backdropUrl ?: targetHero?.posterUrl
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (isTv) 444.dp else 512.dp)
            .then(
                if (isTv) {
                    Modifier.onFocusChanged { state ->
                        if (state.hasFocus) onSnapHomeToTop()
                    }
                } else {
                    Modifier.hoverable(heroInteraction)
                },
            ),
    ) {
        ZeroBlinkHeroBackdrop(
            targetHero = targetHero,
            targetArtUrl = targetArtUrl,
            isTv = isTv,
            reduceAnimations = reduceAnimations,
            onCommitHero = { readyHero -> committedHero = readyHero },
            modifier = Modifier.fillMaxSize(),
        )

        // Combined horizontal + bottom gradient scrims drawn in one pass to cut GPU overdraw on TV
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(heroHorizontalScrim)
                    drawRect(heroBottomScrim)
                },
        )

        val heroOverlayModifier = Modifier
            .align(Alignment.BottomStart)
            .padding(start = 48.dp, end = 240.dp, bottom = 28.dp)
            .widthIn(max = 580.dp)
        if (isTv || reduceAnimations) {
            HeroShowcaseOverlay(
                item = activeHero,
                playFocusRequester = heroPrimaryFocus,
                onUpToTopNav = onUpToTopNav,
                onPlay = {
                    playbackReturnFocus.requester = heroPrimaryFocus
                    activeHero?.let(onPlayNow)
                },
                onTrailer = {
                    val yt = activeHero?.trailerYoutubeId
                    if (activeHero != null && !yt.isNullOrBlank()) onPlayTrailer(activeHero, yt)
                },
                onMoreInfo = { activeHero?.let(onOpenDetail) },
                modifier = heroOverlayModifier,
            )
        } else {
            Crossfade(
                targetState = activeHero,
                animationSpec = tween(durationMillis = 280),
                label = "heroMeta",
                modifier = heroOverlayModifier,
            ) { shownHero ->
                HeroShowcaseOverlay(
                    item = shownHero,
                    playFocusRequester = heroPrimaryFocus,
                    onUpToTopNav = onUpToTopNav,
                    onPlay = {
                        playbackReturnFocus.requester = heroPrimaryFocus
                        shownHero?.let(onPlayNow)
                    },
                    onTrailer = {
                        val yt = shownHero?.trailerYoutubeId
                        if (shownHero != null && !yt.isNullOrBlank()) onPlayTrailer(shownHero, yt)
                    },
                    onMoreInfo = { shownHero?.let(onOpenDetail) },
                )
            }
        }

        // Interactive Carousel Controls: Previous · Animated Pill Dots · Next
        if (heroSlides.size > 1) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 48.dp, bottom = 32.dp)
                    .then(
                        if (isTv) {
                            Modifier.onPreviewKeyEvent { ev ->
                                if (ev.key == Key.DirectionUp && ev.type == KeyEventType.KeyDown) {
                                    onUpToTopNav()
                                } else {
                                    false
                                }
                            }
                        } else {
                            Modifier
                        },
                    )
                    .liquidGlassSurface(
                        shape = RoundedCornerShape(22.dp),
                        tint = Color(0xA60D0F16),
                        elevation = 10.dp,
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TvIconCircleButton(
                    icon = Icons.Rounded.ChevronLeft,
                    contentDescription = strings.homePrevSlideDesc,
                    sizeDp = 30,
                    onClick = {
                        focusedShelfHero = null
                        pendingFocusHeroState.value = null
                        carouselIndex = (safeIndex - 1 + heroSlides.size) % heroSlides.size
                    },
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    heroSlides.indices.forEach { idx ->
                        val selected = focusedShelfHero == null && idx == safeIndex
                        val pillWidth = if (reduceAnimations) {
                            if (selected) 22.dp else 7.dp
                        } else {
                            animateDpAsState(
                                targetValue = if (selected) 22.dp else 7.dp,
                                animationSpec = tween(durationMillis = 260),
                                label = "heroDotW",
                            ).value
                        }
                        Box(
                            modifier = Modifier
                                .width(pillWidth)
                                .height(7.dp)
                                .clip(CircleShape)
                                .background(if (selected) Color.White else Color(0x55FFFFFF))
                                .then(
                                    if (isTv) {
                                        // Prevent 7 invisible 7dp focus stops on TV remote
                                        Modifier.focusProperties { canFocus = false }
                                    } else {
                                        Modifier.clickable {
                                            focusedShelfHero = null
                                            pendingFocusHeroState.value = null
                                            carouselIndex = idx
                                        }
                                    },
                                ),
                        )
                    }
                }

                TvIconCircleButton(
                    icon = Icons.Rounded.ChevronRight,
                    contentDescription = strings.homeNextSlideDesc,
                    sizeDp = 30,
                    onClick = {
                        focusedShelfHero = null
                        pendingFocusHeroState.value = null
                        carouselIndex = (safeIndex + 1) % heroSlides.size
                    },
                )
            }
        }
    }
}

@Composable
private fun HomePosterShelf(
    row: CatalogRow,
    pageKey: String,
    pendingFocusKey: String?,
    listState: androidx.compose.foundation.lazy.LazyListState,
    isDesktop: Boolean,
    onOpenDetail: (MediaItem) -> Unit,
    onOpenMore: (CategoryGridSpec) -> Unit,
    onFocused: (MediaItem) -> Unit,
) {
    val strings = LocalAppStrings.current
    val viewStateStore = LocalBrowseViewStateStore.current
    val moreKey = "more_${row.id}"
    val moreFocus = rememberCardRestoreFocusRequester(pageKey, moreKey, pendingFocusKey)

    FluidShelfSection(
        title = row.title,
        subtitle = if (row.id == "discovery_coming_soon") strings.notYetReleasedLabel else null,
        axisLockDesktopScroll = isDesktop,
        shelfStateKey = "${pageKey}::${row.id}",
        trailingAction = {
            TvActionButton(
                label = strings.moreBtn,
                compact = true,
                modifier = if (moreFocus != null) Modifier.focusRequester(moreFocus) else Modifier,
                onClick = {
                    viewStateStore.saveScrollPosition(pageKey, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
                    viewStateStore.recordClickedCard(pageKey, moreKey)
                    val spec = when {
                        row.id == "discovery_coming_soon" -> CategoryGridSpec(
                            id = "home_${row.id}",
                            title = row.title,
                            eyebrow = strings.navHome,
                            subtitle = strings.notYetReleasedLabel,
                            source = CategoryGridSource.FIXED_LIST,
                            rowId = row.id,
                            mediaType = row.mediaType ?: row.items.firstOrNull()?.type ?: MediaType.MOVIE,
                            sourceId = row.sourceId,
                            supportsPagination = false,
                            supportsSorting = true,
                            initialItems = row.items,
                        )
                        row.id == UserPreferences.ROW_ANIME -> CategoryGridSpec(
                            id = "home_${row.id}",
                            title = row.title,
                            eyebrow = strings.navAnime,
                            source = CategoryGridSource.ANILIST_ROW,
                            rowId = "anime_airing_season",
                            mediaType = MediaType.SERIES,
                            sourceId = row.sourceId,
                            supportsPagination = true,
                            supportsSorting = true,
                            initialItems = row.items,
                        )
                        row.sourceId == "simkl" || row.id.startsWith("byw_") -> CategoryGridSpec(
                            id = "home_${row.id}",
                            title = row.title,
                            eyebrow = if (row.sourceId == "simkl") "Simkl" else strings.navHome,
                            source = CategoryGridSource.FIXED_LIST,
                            rowId = row.id,
                            mediaType = row.mediaType ?: row.items.firstOrNull()?.type ?: MediaType.MOVIE,
                            sourceId = row.sourceId,
                            supportsPagination = false,
                            supportsSorting = true,
                            initialItems = row.items,
                        )
                        row.id.startsWith("custom_row_") -> CategoryGridSpec(
                            id = "home_${row.id}",
                            title = row.title,
                            eyebrow = strings.homeRowCustomBadge,
                            source = CategoryGridSource.CUSTOM_HOME_ROW,
                            rowId = row.id,
                            mediaType = row.mediaType ?: row.items.firstOrNull()?.type ?: MediaType.MOVIE,
                            sourceId = row.sourceId,
                            supportsPagination = true,
                            supportsSorting = true,
                            initialItems = row.items,
                        )
                        else -> CategoryGridSpec(
                            id = "home_${row.id}",
                            title = row.title,
                            eyebrow = strings.navHome,
                            source = CategoryGridSource.HOME_CATALOG_ROW,
                            rowId = row.id,
                            mediaType = row.mediaType ?: row.items.firstOrNull()?.type ?: MediaType.MOVIE,
                            sourceId = row.sourceId,
                            supportsPagination = true,
                            supportsSorting = true,
                            defaultSort = when {
                                row.id == "discovery_recent_movies" || row.id == "discovery_recent_shows" -> DiscoverSortOption.NEWEST
                                row.id.endsWith("_imdbRating") -> DiscoverSortOption.TOP_RATED
                                else -> DiscoverSortOption.MOST_POPULAR
                            },
                            initialItems = row.items,
                        )
                    }
                    onOpenMore(spec)
                },
            )
        },
    ) {
        items(
            items = row.items,
            key = { "${row.id}_${it.id}" },
            contentType = { "poster_card" },
        ) { media ->
            val cardKey = "${row.id}::${media.type}:${media.canonicalKey()}"
            val restoreFocus = rememberCardRestoreFocusRequester(pageKey, cardKey, pendingFocusKey)
            PosterCard(
                item = media,
                focusRequester = restoreFocus,
                onClick = {
                    viewStateStore.saveScrollPosition(pageKey, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
                    viewStateStore.recordClickedCard(pageKey, cardKey)
                    onOpenDetail(media)
                },
                onFocused = onFocused,
            )
        }
    }
}

@Composable
private fun SimklWatchlistPromptCard(
    connected: Boolean,
    onConnectClick: () -> Unit,
) {
    val strings = LocalAppStrings.current
    Row(
        modifier = Modifier
            .padding(start = 48.dp, end = 48.dp, top = 28.dp)
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = RoundedCornerShape(18.dp),
                tint = Color(0xA6141722),
                elevation = 8.dp,
            )
            .padding(horizontal = 22.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.88f),
            modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = strings.homeMySimklWatchlist,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
            )
            Text(
                text = if (connected) {
                    strings.homeSimklWatchlistEmpty
                } else {
                    strings.homeSimklConnectPrompt
                },
                style = MaterialTheme.typography.bodyMedium,
                color = CouchColors.TextSecondary,
            )
        }
        TvActionButton(
            label = if (connected) strings.homeSimklSettingsBtn else strings.homeConnectSimklBtn,
            primary = !connected,
            compact = true,
            onClick = onConnectClick,
        )
    }
}

@Composable
private fun HeroShowcaseOverlay(
    item: MediaItem?,
    playFocusRequester: FocusRequester? = null,
    onUpToTopNav: (() -> Boolean)? = null,
    onPlay: () -> Unit,
    onTrailer: () -> Unit,
    onMoreInfo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (item == null) return
    val isTv = LocalIsTvDevice.current
    val strings = LocalAppStrings.current
    var logoFailed by remember(item.logoUrl) { mutableStateOf(false) }

    val logoModel = rememberOptimizedImageModel(item.logoUrl, tvWidthPx = 480, tvHeightPx = 140)
    Column(modifier = modifier) {
        if (logoModel != null && !logoFailed) {
            AsyncImage(
                model = logoModel,
                contentDescription = item.title,
                contentScale = ContentScale.Fit,
                alignment = Alignment.BottomStart,
                onError = { logoFailed = true },
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .heightIn(max = 86.dp),
            )
            Spacer(Modifier.height(12.dp))
        } else {
            Text(
                text = item.title,
                style = MaterialTheme.typography.displaySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
        }

        InlineHeroMetadata(item = item)

        if (item.overview.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = item.overview,
                style = MaterialTheme.typography.bodyLarge,
                color = CouchColors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.height(18.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = if (isTv && onUpToTopNav != null) {
                Modifier.onPreviewKeyEvent { ev ->
                    if (ev.key == Key.DirectionUp && ev.type == KeyEventType.KeyDown) {
                        onUpToTopNav()
                    } else {
                        false
                    }
                }
            } else {
                Modifier
            },
        ) {
            TvActionButton(
                label = strings.heroPlay,
                primary = true,
                leadingIcon = Icons.Rounded.PlayArrow,
                modifier = if (playFocusRequester != null) Modifier.focusRequester(playFocusRequester) else Modifier,
                onClick = onPlay,
            )
            if (!item.trailerYoutubeId.isNullOrBlank()) {
                TvActionButton(
                    label = strings.heroTrailer,
                    primary = false,
                    leadingIcon = Icons.Rounded.PlayCircleOutline,
                    onClick = onTrailer,
                )
            }
            TvActionButton(
                label = strings.heroDetails,
                primary = false,
                leadingIcon = Icons.Rounded.Info,
                onClick = onMoreInfo,
            )
        }
    }
}

private fun localizeGenreName(genre: String, isFrench: Boolean): String {
    if (!isFrench) return genre
    val chip = TmdbCatalogProvider.DISCOVER_GENRES.firstOrNull { it.nameEn.equals(genre, ignoreCase = true) }
    if (chip != null) return chip.nameFr
    return when {
        genre.equals("TV Movie", ignoreCase = true) -> "Téléfilm"
        genre.equals("Sci-Fi", ignoreCase = true) -> "Science-Fiction"
        else -> genre
    }
}

@Composable
fun InlineHeroMetadata(
    item: MediaItem,
    isWatchedOverride: Boolean? = null,
    availableLanguagesBadge: String? = null,
    hasVfq: Boolean = false,
    showWatchedBadge: Boolean = true,
    multiRatings: MultiSourceRatings? = null,
    showRatingLogosInline: Boolean = false,
) {
    val strings = LocalAppStrings.current
    val parts = buildList {
        add(if (item.type == MediaType.SERIES) strings.mediaTypeTvShow else strings.mediaTypeMovie)
        item.year?.let { add(it.toString()) }
        if (item.type != MediaType.SERIES) {
            item.runtimeMinutes?.takeIf { it > 0 }?.let { mins ->
                val h = mins / 60
                val m = mins % 60
                if (strings.isFrench) {
                    add(if (h > 0) "${h}h ${m} min" else "$m min")
                } else {
                    add(if (h > 0) "${h}h ${m}m" else "${m}m")
                }
            }
        }
        if (item.genres.isNotEmpty()) {
            add(item.genres.take(2).joinToString(", ") { localizeGenreName(it, strings.isFrench) })
        }
    }

    val isWatched = isWatchedOverride ?: LocalWatchedIndex.current.isWatched(item)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (item.isUnreleased) {
            UnreleasedBadge(item.releaseDate)
            Text("·", style = MaterialTheme.typography.labelLarge, color = CouchColors.TextMuted)
        } else if (showWatchedBadge && isWatched) {
            WatchedBadge()
            Text("·", style = MaterialTheme.typography.labelLarge, color = CouchColors.TextMuted)
        }
        if (showRatingLogosInline) {
            val imdbScore = multiRatings?.imdbScore ?: item.rating?.takeIf { it > 0.0 }
            val rtScore = multiRatings?.rtCritics ?: multiRatings?.rtAudience
            val rawTmdbScore = multiRatings?.tmdbScore ?: item.rating?.takeIf { it > 0.0 }
            // Only show TMDB alongside IMDb when the displayed 1-decimal score actually differs
            val tmdbScore = rawTmdbScore?.takeIf { t ->
                imdbScore == null || formatOneDecimal(t) != formatOneDecimal(imdbScore)
            }
            var showedAnyRating = false

            if (imdbScore != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Image(
                        painter = painterResource(Res.drawable.rating_imdb),
                        contentDescription = "IMDb",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.height(15.dp),
                    )
                    Text(
                        text = formatOneDecimal(imdbScore),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                }
                showedAnyRating = true
            }
            if (rtScore != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Image(
                        painter = painterResource(Res.drawable.rating_rt),
                        contentDescription = "Rotten Tomatoes",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.height(16.dp),
                    )
                    Text(
                        text = "$rtScore%",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                }
                showedAnyRating = true
            }
            if (tmdbScore != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Image(
                        painter = painterResource(Res.drawable.rating_tmdb),
                        contentDescription = "TMDB",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.height(14.dp),
                    )
                    Text(
                        text = formatOneDecimal(tmdbScore),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                }
                showedAnyRating = true
            }
            if (showedAnyRating) {
                Text("·", style = MaterialTheme.typography.labelLarge, color = CouchColors.TextMuted)
            }
        } else if (item.rating != null && item.rating > 0.0) {
            ImdbRatingBadge(item.rating)
            Text("·", style = MaterialTheme.typography.labelLarge, color = CouchColors.TextMuted)
        }
        if (!availableLanguagesBadge.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color(0x28FFFFFF))
                    .border(0.75.dp, Color(0x40FFFFFF), RoundedCornerShape(5.dp))
                    .padding(horizontal = 6.dp, vertical = 1.5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (hasVfq && availableLanguagesBadge.contains("FR")) "$availableLanguagesBadge · VFQ" else availableLanguagesBadge,
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.4.sp,
                    lineHeight = 12.sp,
                )
            }
            Text("·", style = MaterialTheme.typography.labelLarge, color = CouchColors.TextMuted)
        }
        Text(
            text = parts.joinToString("  ·  "),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
            color = CouchColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

/**
 * Zero-blink dual-layer double-buffered Home Hero backdrop:
 * - Keeps two persistent GPU-composited backdrop layers mounted at all times (never unmounts the
 *   outgoing slide or swaps a single AsyncImage src while visible).
 * - Preloads & pre-decodes the incoming slide's w780 backdrop + clearlogo into Coil's memory cache
 *   off the main thread, loads it into the hidden inactive slot, waits for its painter to report
 *   ready, and only then reveals the incoming top layer over the solidly opaque (`alpha = 1f`)
 *   outgoing layer underneath (instant 1-frame swap when Reduced Animations is ON; 280ms top-layer-only
 *   opacity fade when OFF). Never produces a black/empty flash or fade-to-black dip.
 */
@Composable
private fun ZeroBlinkHeroBackdrop(
    targetHero: MediaItem?,
    targetArtUrl: String?,
    isTv: Boolean,
    reduceAnimations: Boolean,
    onCommitHero: (MediaItem?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val platformContext = LocalPlatformContext.current
    var activeSlot by remember { mutableIntStateOf(0) }
    var slot0Url by remember { mutableStateOf<String?>(null) }
    var slot1Url by remember { mutableStateOf<String?>(null) }
    var transitioning by remember { mutableStateOf(false) }
    val incomingAlpha = remember { Animatable(0f) }

    // Per-slot painter readiness gates so we never reveal a layer before its AsyncImage painter is painted
    var pendingSlot by remember { mutableIntStateOf(-1) }
    var pendingUrl by remember { mutableStateOf<String?>(null) }
    var pendingReadyGate by remember { mutableStateOf<CompletableDeferred<Boolean>?>(null) }

    LaunchedEffect(targetHero?.id, targetHero?.type, targetArtUrl, isTv, reduceAnimations, platformContext) {
        val currentActiveUrl = if (activeSlot == 0) slot0Url else slot1Url

        if (targetArtUrl.isNullOrBlank()) {
            onCommitHero(targetHero)
            return@LaunchedEffect
        }

        // First slide mount: preload both art & logo then show directly in slot 0
        if (currentActiveUrl == null) {
            coroutineScope {
                val artJob = async {
                    preloadOptimizedImage(platformContext, targetArtUrl, tvWidthPx = 960, tvHeightPx = 540, isTv = isTv)
                }
                val logoJob = async {
                    preloadOptimizedImage(platformContext, targetHero?.logoUrl, tvWidthPx = 480, tvHeightPx = 140, isTv = isTv)
                }
                artJob.await()
                logoJob.await()
            }
            slot0Url = targetArtUrl
            activeSlot = 0
            transitioning = false
            incomingAlpha.snapTo(0f)
            onCommitHero(targetHero)
            return@LaunchedEffect
        }

        // Same backdrop already displayed (e.g. metadata enriched in-place or Prev back mid-transition)
        if (currentActiveUrl == targetArtUrl) {
            transitioning = false
            incomingAlpha.snapTo(0f)
            preloadOptimizedImage(platformContext, targetHero?.logoUrl, tvWidthPx = 480, tvHeightPx = 140, isTv = isTv)
            onCommitHero(targetHero)
            return@LaunchedEffect
        }

        // 1. Pre-decode incoming backdrop + clearlogo in background while outgoing slide stays 100% opaque
        coroutineScope {
            val artJob = async {
                preloadOptimizedImage(platformContext, targetArtUrl, tvWidthPx = 960, tvHeightPx = 540, isTv = isTv)
            }
            val logoJob = async {
                preloadOptimizedImage(platformContext, targetHero?.logoUrl, tvWidthPx = 480, tvHeightPx = 140, isTv = isTv)
            }
            artJob.await()
            logoJob.await()
        }

        // 2. Bind incoming URL to the inactive top slot at alpha = 0f and await painter ready
        val incomingSlot = 1 - activeSlot
        val alreadyHoldingTarget = (if (incomingSlot == 0) slot0Url else slot1Url) == targetArtUrl
        val readyGate = CompletableDeferred<Boolean>()
        if (!alreadyHoldingTarget) {
            pendingSlot = incomingSlot
            pendingUrl = targetArtUrl
            pendingReadyGate = readyGate
            incomingAlpha.snapTo(0f)
            transitioning = true
            if (incomingSlot == 0) slot0Url = targetArtUrl else slot1Url = targetArtUrl
            withTimeoutOrNull(450L) { readyGate.await() }
        } else {
            incomingAlpha.snapTo(0f)
            transitioning = true
        }

        // 3. Commit metadata/logo in lockstep with decoded backdrop and reveal incoming top layer ONLY
        onCommitHero(targetHero)
        if (reduceAnimations) {
            incomingAlpha.snapTo(1f)
        } else {
            incomingAlpha.animateTo(1f, animationSpec = tween(durationMillis = 280))
        }

        // 4. Atomically promote incoming slot to active without any blank or dimmed frame
        activeSlot = incomingSlot
        transitioning = false
        incomingAlpha.snapTo(0f)
    }

    val model0 = rememberOptimizedImageModel(slot0Url, tvWidthPx = 960, tvHeightPx = 540)
    val model1 = rememberOptimizedImageModel(slot1Url, tvWidthPx = 960, tvHeightPx = 540)

    Box(modifier = modifier) {
        if (slot0Url == null && slot1Url == null) {
            CrtWarpBackground(intensity = 0.18f)
        }

        // Persistent Backdrop Layer 0 (dedicated hardware layer)
        val slot0IsTop = if (transitioning) activeSlot != 0 else activeSlot == 0
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(if (slot0IsTop) 1f else 0f)
                .graphicsLayer {
                    alpha = when {
                        activeSlot == 0 -> 1f
                        transitioning -> incomingAlpha.value
                        else -> 0f
                    }
                    clip = false
                },
        ) {
            if (model0 != null) {
                AsyncImage(
                    model = model0,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    onSuccess = {
                        if (pendingSlot == 0 && pendingUrl == slot0Url) {
                            pendingReadyGate?.complete(true)
                        }
                    },
                    onError = {
                        if (pendingSlot == 0 && pendingUrl == slot0Url) {
                            pendingReadyGate?.complete(false)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Persistent Backdrop Layer 1 (dedicated hardware layer)
        val slot1IsTop = if (transitioning) activeSlot != 1 else activeSlot == 1
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(if (slot1IsTop) 1f else 0f)
                .graphicsLayer {
                    alpha = when {
                        activeSlot == 1 -> 1f
                        transitioning -> incomingAlpha.value
                        else -> 0f
                    }
                    clip = false
                },
        ) {
            if (model1 != null) {
                AsyncImage(
                    model = model1,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    onSuccess = {
                        if (pendingSlot == 1 && pendingUrl == slot1Url) {
                            pendingReadyGate?.complete(true)
                        }
                    },
                    onError = {
                        if (pendingSlot == 1 && pendingUrl == slot1Url) {
                            pendingReadyGate?.complete(false)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
