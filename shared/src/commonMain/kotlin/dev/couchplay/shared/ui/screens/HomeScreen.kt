package dev.couchplay.shared.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import dev.couchplay.shared.ui.components.isCamOnlyItem
import dev.couchplay.shared.ui.components.ratingsFor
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
import dev.couchplay.shared.ui.components.FocusableSurface
import dev.couchplay.shared.ui.components.PixelStarsBackground
import dev.couchplay.shared.ui.components.CurrentlyWatchingCard
import dev.couchplay.shared.ui.components.FluidShelfSection
import dev.couchplay.shared.ui.components.HomeCustomizeModal
import dev.couchplay.shared.ui.components.ImdbRatingBadge
import dev.couchplay.shared.ui.components.LocalAppWindowActive
import dev.couchplay.shared.ui.components.LocalIsTvDevice
import dev.couchplay.shared.ui.components.LocalPlaybackReturnFocus
import dev.couchplay.shared.ui.components.LocalReduceAnimations
import dev.couchplay.shared.ui.components.LocalTvBrowseNavCoordinator
import dev.couchplay.shared.ui.components.LocalWatchedIndex
import dev.couchplay.shared.ui.components.PosterCard
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.UnreleasedBadge
import dev.couchplay.shared.ui.components.label
import dev.couchplay.shared.model.WatchStatus
import dev.couchplay.shared.model.ShowProgressResolver
import dev.couchplay.shared.ui.components.matteSurface
import dev.couchplay.shared.ui.components.preloadOptimizedImage
import dev.couchplay.shared.ui.components.rememberOptimizedImageModel
import dev.couchplay.shared.ui.components.rememberTopLockedTvBringIntoViewSpec
import dev.couchplay.shared.ui.theme.CouchColors
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull


private sealed interface HomeWatchingEntry {
    val key: String
    data class Local(val progress: WatchProgress) : HomeWatchingEntry {
        override val key: String = "local_${progress.itemProgressKey()}"
    }
    data class Simkl(val show: SimklWatchingShow?, val item: MediaItem) : HomeWatchingEntry {
        override val key: String = "watching_${item.canonicalKey()}"
    }
}

@Composable
fun HomeScreen(
    rows: List<CatalogRow>,
    trendingHeroSlides: List<MediaItem> = emptyList(),
    continueWatching: List<WatchProgress>,
    simklConnected: Boolean = false,
    simklWatchingShows: List<SimklWatchingShow> = emptyList(),
    upcomingShows: List<MediaItem> = emptyList(),
    simklPlanToWatch: SimklPlanToWatch = SimklPlanToWatch(),
    simklRecommendations: List<MediaItem> = emptyList(),
    becauseYouWatchedRows: List<CatalogRow> = emptyList(),
    customHomeRowData: Map<String, CatalogRow> = emptyMap(),
    liveSportsNow: List<MediaItem> = emptyList(),
    preferences: UserPreferences = UserPreferences(),
    isDesktop: Boolean = true,
    loading: Boolean,
    onEnrichItem: suspend (MediaItem) -> MediaItem,
    loadBackdrops: suspend (MediaItem) -> List<String>,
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
    val today = rememberLibraryDate()
    val watchStatus = dev.couchplay.shared.ui.components.LocalWatchStatus.current
    val unifiedWatching = remember(continueWatching, simklWatchingShows, upcomingShows, today, simklConnected, preferences.dismissedContinueWatching, watchStatus) {
        val entries = ArrayList<HomeWatchingEntry>()
        val seenIds = HashSet<String>()
        val seenTitles = HashSet<String>()
        val dismissed = preferences.dismissedContinueWatching

        continueWatching.forEach { wp ->
            if (wp.mediaType == MediaType.SERIES) {
                val item = MediaItem(id = wp.canonicalId, title = wp.title, sourceId = wp.sourceId,
                    type = wp.mediaType, imdbId = wp.imdbId, tmdbId = wp.tmdbId)
                val status = watchStatus?.status(item)
                if (!wp.isRewatch && status in setOf(WatchStatus.DROPPED, WatchStatus.WATCHLIST, WatchStatus.COMPLETED)) return@forEach
                // Synthetic next-episode entries must not crowd out a real dated reminder.
                if (!wp.isRewatch && wp.positionMs <= 0 && status == WatchStatus.CAUGHT_UP) return@forEach
                val futureSeason = upcomingShows.any { it.sameSeries(item) && it.isNewSeason && it.releaseDate.orEmpty() > today }
                if (futureSeason && wp.positionMs <= 0) return@forEach
            }
            entries.add(HomeWatchingEntry.Local(wp))
            seenIds.add(wp.canonicalId)
            wp.imdbId?.takeIf { it.isNotBlank() }?.let { seenIds.add(it) }
            wp.tmdbId?.takeIf { it.isNotBlank() }?.let { seenIds.add("tmdb:$it") }
            val nt = SimklClient.normalizeTitle(wp.title)
            if (nt.isNotBlank()) seenTitles.add(nt)
        }

        if (simklConnected) {
            simklWatchingShows
                .forEach { show ->
                    val media = show.continueWatchingItem(upcomingShows, today) ?: return@forEach
                    val status = watchStatus?.status(media)
                    if (show.dismissedFromHome(media, dismissed) || status == WatchStatus.DROPPED ||
                        status == WatchStatus.WATCHLIST ||
                        status == WatchStatus.COMPLETED && !show.isActiveRewatch) return@forEach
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
        watchStatus?.trackedDetails()?.forEach { detail ->
            val item = detail.item
            if (item.canonicalKey() in seenIds || item.canonicalKey() in dismissed ||
                SimklClient.normalizeTitle(item.title) in seenTitles ||
                simklWatchingShows.any { it.toMediaItem().sameSeries(item) }) return@forEach
            val future = detail.seasons.flatMap { it.episodes }
                .filter { it.season > 0 && ShowProgressResolver.parseIsoDate(it.released).orEmpty() > today }
                .minByOrNull { it.released.orEmpty() }
            val status = watchStatus.status(item)
            if (status == WatchStatus.CAUGHT_UP && (future == null || future.episode == 1)) return@forEach
            entries.add(HomeWatchingEntry.Simkl(null, if (future != null && status == WatchStatus.CAUGHT_UP) {
                item.copy(releaseDate = future.released, upcomingSeason = future.season, upcomingEpisode = future.episode)
            } else item.copy(releaseDate = null)))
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
    val titleContext = LocalPlatformContext.current
    // Card focus can prefetch artwork but never change the featured slide.
    val warmShelfLogo: (MediaItem) -> Unit = remember(scope, titleContext, isTv) {
        var job: kotlinx.coroutines.Job? = null
        val warm: (MediaItem) -> Unit = { card ->
            job?.cancel()
            if (!card.logoUrl.isNullOrBlank()) job = scope.launch {
                delay(180L)
                prepareHeroTitle(titleContext, card.logoUrl, isTv)
            }
        }
        warm
    }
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
    var showCustomizeModal by remember { mutableStateOf(false) }
    var heroHasFocus by remember { mutableStateOf(false) }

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
            PixelStarsBackground(intensity = 0.16f)
            CircularProgressIndicator(
                color = Color.White.copy(alpha = 0.72f),
                strokeWidth = 2.dp,
                modifier = Modifier.size(28.dp),
            )
        }
        return
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(CouchColors.BgVoid),
    ) {
        val heroHeight = minOf(maxHeight, maxWidth * 9f / 16f).coerceAtLeast(400.dp)
        PixelStarsBackground(intensity = 0.24f)
        dev.couchplay.shared.ui.components.ProvideTopLockedTvBringIntoViewSpec(
            isAtTop = { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 },
            lockAllVisible = { heroHasFocus },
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
                    heroHeight = heroHeight,
                    loadBackdrops = loadBackdrops,
                    isTv = isTv,
                    reduceAnimations = reduceAnimations,
                    isHeroVisibleState = isHeroVisibleState,
                    heroPrimaryFocus = heroPrimaryFocus,
                    onSnapHomeToTop = ::snapHomeToTop,
                    onHeroFocusChanged = { heroHasFocus = it },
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
                                            title = entry.item.title,
                                            subtitle = entry.item.releaseDate?.let { date ->
                                                val label = if (entry.item.upcomingSeason > 0 && entry.item.upcomingEpisode > 0)
                                                    "S${entry.item.upcomingSeason} E${entry.item.upcomingEpisode}" else strings.outOnPrefix
                                                "$label · ${dev.couchplay.shared.data.sources.DiscoveryFeedProvider.formatShortDate(date, strings.isFrench)}"
                                            } ?: if (entry.item.upcomingEpisode > 0) "S${entry.item.upcomingSeason} E${entry.item.upcomingEpisode}"
                                            else entry.show?.nextEpisodeSummary() ?: WatchStatus.WATCHING.label(strings.isFrench),
                                            backdropUrl = entry.item.backdropUrl,
                                            posterUrl = entry.item.posterUrl,
                                            progressFraction = null,
                                            badgeLabel = when (watchStatus?.status(entry.item)) {
                                                WatchStatus.CAUGHT_UP -> WatchStatus.CAUGHT_UP.label(strings.isFrench)
                                                WatchStatus.NEW_EPISODE -> WatchStatus.NEW_EPISODE.label(strings.isFrench)
                                                else -> if (entry.item.isNewEpisode && entry.item.releaseDate != null) strings.badgeNewEpisode else null
                                            },
                                            mediaItem = entry.item,
                                            focusRequester = cardFocus,
                                            onClick = {
                                                viewStateStore.saveScrollPosition(pageKey, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
                                                viewStateStore.recordClickedCard(pageKey, cardKey)
                                                onOpenDetail(entry.item)
                                            },
                                            onRemove = entry.show?.let { show -> { onRemoveSimklWatching(show) } },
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
                                        onFocused = warmShelfLogo,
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
                                onFocused = warmShelfLogo,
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
                                onFocused = warmShelfLogo,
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
                                onFocused = warmShelfLogo,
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
                                onFocused = warmShelfLogo,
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
                                    onFocused = warmShelfLogo,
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
                                    onFocused = warmShelfLogo,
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
                                onFocused = warmShelfLogo,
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
                    onFocused = warmShelfLogo,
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
                            onFocused = warmShelfLogo,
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
                            onFocused = warmShelfLogo,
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
    heroHeight: androidx.compose.ui.unit.Dp,
    heroSlides: List<MediaItem>,
    isTv: Boolean,
    reduceAnimations: Boolean,
    isHeroVisibleState: State<Boolean>,
    heroPrimaryFocus: FocusRequester,
    onSnapHomeToTop: () -> Unit,
    onHeroFocusChanged: (Boolean) -> Unit = {},
    onUpToTopNav: () -> Boolean,
    onEnrichItem: suspend (MediaItem) -> MediaItem,
    loadBackdrops: suspend (MediaItem) -> List<String>,
    onOpenDetail: (MediaItem) -> Unit,
    onPlayNow: (MediaItem) -> Unit,
    onPlayTrailer: (MediaItem, String) -> Unit,
) {
    val platformContext = LocalPlatformContext.current
    val strings = LocalAppStrings.current
    val playbackReturnFocus = LocalPlaybackReturnFocus.current
    val artWidth = dev.couchplay.shared.platform.homeBackdropWidthPx()
    val artHeight = artWidth * 9 / 16
    val isHeroVisible = isHeroVisibleState.value

    val heroHorizontalScrim = remember {
        Brush.horizontalGradient(
            0.0f to CouchColors.BgVoid,
            0.26f to CouchColors.BgVoid.copy(alpha = 0.65f),
            0.52f to CouchColors.BgVoid.copy(alpha = 0.30f),
            0.78f to Color.Transparent,
            1.0f to Color.Transparent,
        )
    }
    val heroBottomScrim = remember {
        Brush.verticalGradient(
            0.0f to Color.Transparent,
            0.54f to Color.Transparent,
            0.84f to CouchColors.BgVoid.copy(alpha = 0.46f),
            1.0f to CouchColors.BgVoid,
        )
    }

    var carouselStep by remember(heroSlides.size) { mutableIntStateOf(0) }
    val safeIndex = carouselStep % heroSlides.size.coerceAtLeast(1)
    val cycle = carouselStep / heroSlides.size.coerceAtLeast(1)
    val galleries = remember(heroSlides) { mutableStateMapOf<String, List<String>>() }
    fun artwork(item: MediaItem, round: Int): String? {
        return selectHeroBackdrop(galleries[item.galleryKey()], round, item.backdropUrl ?: item.posterUrl)
    }
    // Load only the visible and upcoming galleries. A shuffled order stays stable
    // for this visit, including during preloading, hover pauses and recomposition.
    LaunchedEffect(heroSlides, safeIndex, isHeroVisible) {
        if (!isHeroVisible || heroSlides.isEmpty()) return@LaunchedEffect
        repeat(minOf(2, heroSlides.size)) { offset ->
            val slide = heroSlides[(safeIndex + offset) % heroSlides.size]
            val key = slide.galleryKey()
            if (key !in galleries) launch { galleries[key] = loadBackdrops(slide).shuffled() }
        }
    }
    val enrichedHeroMap = remember { mutableStateMapOf<String, MediaItem>() }

    val heroInteraction = remember { MutableInteractionSource() }
    val heroHovered by heroInteraction.collectIsHoveredAsState()

    val baseHero: MediaItem? = heroSlides.getOrNull(safeIndex)
    val targetHero: MediaItem? = baseHero?.let { enrichedHeroMap["${it.type}:${it.id}"] ?: it }
    var committedHero by remember { mutableStateOf<MediaItem?>(null) }
    val activeHero = (committedHero ?: targetHero)?.let { enrichedHeroMap["${it.type}:${it.id}"] ?: it }

    val singleGallery = heroSlides.singleOrNull()?.let { galleries[it.galleryKey()].orEmpty().size > 1 } == true
    val windowActive = LocalAppWindowActive.current
    val slideProgress = remember(heroSlides, carouselStep) { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(heroSlides, carouselStep, singleGallery, heroHovered, isHeroVisible, windowActive, reduceAnimations) {
        if ((heroSlides.size <= 1 && !singleGallery) || heroHovered || !isHeroVisible || !windowActive) {
            return@LaunchedEffect
        }
        val remaining = ((1f - slideProgress.value) * 7_500).toInt()
        if (reduceAnimations) {
            delay(remaining.toLong())
        } else {
            slideProgress.animateTo(1f, tween(remaining, easing = androidx.compose.animation.core.LinearEasing))
        }
        carouselStep++
    }

    val upcoming = heroSlides.getOrNull((safeIndex + 1) % heroSlides.size.coerceAtLeast(1))
    val nextArt = upcoming?.let { artwork(it, (carouselStep + 1) / heroSlides.size) }
    LaunchedEffect(baseHero?.id, baseHero?.type, safeIndex, nextArt, heroSlides.size, isHeroVisible, isTv, platformContext, artWidth) {
        val cur = baseHero ?: return@LaunchedEffect
        val curKey = "${cur.type}:${cur.id}"
        val enrichedCur = if (curKey !in enrichedHeroMap) {
            onEnrichItem(cur).also { enrichedHeroMap[curKey] = it }
        } else {
            enrichedHeroMap.getValue(curKey)
        }
        prepareHeroTitle(platformContext, enrichedCur.logoUrl, isTv)
        if (heroSlides.size > 1 && isHeroVisible) {
            // Defer off-screen next-slide prewarming slightly on TV so initial frame paint stays uncontested
            if (isTv) delay(450L)
            val next = heroSlides[(safeIndex + 1) % heroSlides.size]
            val nextKey = "${next.type}:${next.id}"
            val enrichedNext = if (nextKey !in enrichedHeroMap) {
                onEnrichItem(next).also { enrichedHeroMap[nextKey] = it }
            } else {
                enrichedHeroMap.getValue(nextKey)
            }
            coroutineScope {
                val artJob = async {
                    preloadOptimizedImage(platformContext, nextArt, tvWidthPx = artWidth, tvHeightPx = artHeight, isTv = isTv)
                }
                val logoJob = async {
                    prepareHeroTitle(platformContext, enrichedNext.logoUrl, isTv)
                }
                artJob.await()
                logoJob.await()
            }
        }
    }

    val targetArtUrl = baseHero?.let { artwork(it, cycle) } ?: targetHero?.backdropUrl ?: targetHero?.posterUrl
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heroHeight)
            .then(
                if (isTv) {
                    Modifier.onFocusChanged { state ->
                        onHeroFocusChanged(state.hasFocus)
                        if (state.hasFocus) onSnapHomeToTop()
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        ZeroBlinkHeroBackdrop(
            targetHero = targetHero,
            targetArtUrl = targetArtUrl,
            artWidth = artWidth,
            artHeight = artHeight,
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
            .padding(start = 48.dp, end = 240.dp, top = 78.dp, bottom = 28.dp)
            .widthIn(max = if (isTv) 580.dp else 640.dp)
            .then(if (isTv) Modifier else Modifier.hoverable(heroInteraction))
        HeroShowcaseOverlay(
            item = activeHero,
            loadingMetadata = activeHero != null && "${activeHero.type}:${activeHero.id}" !in enrichedHeroMap,
            reduceAnimations = reduceAnimations,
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

        if (heroSlides.size > 1) {
            HeroSlideProgressIndicator(
                slideCount = heroSlides.size,
                safeIndex = safeIndex,
                slideProgress = slideProgress,
                isTv = isTv,
                nextSlideDesc = strings.homeNextSlideDesc,
                onUpToTopNav = onUpToTopNav,
                onNext = { carouselStep++ },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 48.dp, bottom = 32.dp),
            )
        }
    }
}

/**
 * Isolated hero slide progress indicator that reads [slideProgress] strictly during the draw/layer
 * phase (`graphicsLayer { scaleX = ... }`) so the 7.5s linear timer never recomposes [HomeHeroShowcase].
 */
@Composable
private fun HeroSlideProgressIndicator(
    slideCount: Int,
    safeIndex: Int,
    slideProgress: Animatable<Float, *>,
    isTv: Boolean,
    nextSlideDesc: String,
    onUpToTopNav: () -> Boolean,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accentColor = dev.couchplay.shared.ui.theme.LocalAndromedaAccent.current.primary
    FocusableSurface(
        onClick = onNext,
        modifier = modifier
            .semantics { contentDescription = "$nextSlideDesc · ${safeIndex + 1}/$slideCount" }
            .then(
                if (isTv) Modifier.onPreviewKeyEvent { ev ->
                    ev.key == Key.DirectionUp && ev.type == KeyEventType.KeyDown && onUpToTopNav()
                } else Modifier,
            ),
        shape = RoundedCornerShape(12.dp),
        containerColor = Color.Transparent,
        focusedContainerColor = Color.Transparent,
        scaleOnFocus = 1f,
    ) { highlighted ->
        val barHeight = if (highlighted) 5.dp else 3.dp
        val barWidth = if (isTv) 19.dp else 23.dp
        Row(
            modifier = Modifier.padding(horizontal = 9.dp).height(29.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            for (index in 0 until slideCount) {
                Box(
                    modifier = Modifier
                        .width(barWidth)
                        .height(barHeight)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.28f)),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(0f, 0.5f)
                                scaleX = when {
                                    index < safeIndex -> 1f
                                    index == safeIndex -> slideProgress.value.coerceIn(0f, 1f)
                                    else -> 0f
                                }
                            }
                            .background(accentColor),
                    )
                }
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
            .matteSurface(
                shape = RoundedCornerShape(18.dp),
                tint = Color(0xFF222222),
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
    loadingMetadata: Boolean,
    reduceAnimations: Boolean,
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
    Column(modifier = modifier) {
        if (reduceAnimations) {
            HeroMetadataPanel(item, Modifier.weight(1f, fill = false), loadingMetadata)
        } else {
            AnimatedContent(
                targetState = item,
                contentKey = { it.canonicalKey() },
                transitionSpec = {
                    (fadeIn(tween(240)) togetherWith fadeOut(tween(150))).using(SizeTransform(clip = false))
                },
                modifier = Modifier.weight(1f, fill = false),
                label = "heroMetadata",
            ) { HeroMetadataPanel(it, loadingMetadata = loadingMetadata) }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = if (isTv && onUpToTopNav != null) {
                Modifier.onPreviewKeyEvent { ev ->
                    ev.key == Key.DirectionUp && ev.type == KeyEventType.KeyDown && onUpToTopNav()
                }
            } else Modifier,
        ) {
            TvActionButton(
                label = strings.heroPlay,
                primary = true,
                leadingIcon = null,
                modifier = if (playFocusRequester != null) Modifier.focusRequester(playFocusRequester) else Modifier,
                onClick = onPlay,
            )
            val hasTrailer = !item.trailerYoutubeId.isNullOrBlank()
            AnimatedVisibility(
                visible = hasTrailer,
                enter = if (reduceAnimations) androidx.compose.animation.EnterTransition.None else expandHorizontally(expandFrom = Alignment.Start) + fadeIn(),
                exit = if (reduceAnimations) androidx.compose.animation.ExitTransition.None else shrinkHorizontally(shrinkTowards = Alignment.Start) + fadeOut(),
            ) {
                TvActionButton(
                    label = strings.heroTrailer,
                    leadingIcon = null,
                    modifier = Modifier.padding(start = 12.dp).focusProperties { canFocus = hasTrailer },
                    onClick = onTrailer,
                )
            }
            TvActionButton(
                label = strings.heroDetails,
                leadingIcon = null,
                modifier = Modifier.padding(start = 12.dp),
                onClick = onMoreInfo,
            )
        }
    }
}

@Composable
internal fun HeroMetadataPanel(
    item: MediaItem,
    modifier: Modifier = Modifier,
    loadingMetadata: Boolean = false,
    metadata: @Composable () -> Unit = { InlineHeroMetadata(item = item) },
) {
    // Detail pages have more rating badges, so constrain only the title and synopsis.
    val textWidth = if (LocalIsTvDevice.current) 580.dp else 640.dp
    Column(modifier) {
        Box(Modifier.widthIn(max = textWidth)) {
            HeroTitle(item, loadingMetadata)
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.height(26.dp), contentAlignment = Alignment.CenterStart) {
            metadata()
        }
        if (item.overview.isNotBlank()) {
            BoxWithConstraints(Modifier.widthIn(max = textWidth).padding(top = 8.dp)) {
                val measurer = androidx.compose.ui.text.rememberTextMeasurer()
                val body = MaterialTheme.typography.bodyLarge
                val preferred = if (LocalIsTvDevice.current) 15 else 17
                val style = remember(item.overview, constraints, body, preferred, measurer) {
                    (preferred downTo 13).map { size ->
                        body.copy(fontSize = size.sp, lineHeight = (size * 1.4f).sp)
                    }.first { candidate ->
                        candidate.fontSize == 13.sp ||
                            !measurer.measure(item.overview, candidate, constraints = constraints).hasVisualOverflow
                    }
                }
                Text(
                    text = item.overview,
                    style = style,
                    color = CouchColors.TextPrimary,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            }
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

    val statusView = dev.couchplay.shared.ui.components.LocalWatchStatus.current
    val status = statusView?.status(item)
    val isWatched = status == WatchStatus.COMPLETED ||
        statusView == null && (isWatchedOverride ?: LocalWatchedIndex.current.isWatched(item))
    val isCamOnly = dev.couchplay.shared.ui.components.LocalCamOnlyKeys.current.isCamOnlyItem(item)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (item.isUnreleased) {
            UnreleasedBadge(item.releaseDate)
            Text("·", style = MaterialTheme.typography.labelLarge, color = CouchColors.TextMuted)
        } else if (isCamOnly) {
            dev.couchplay.shared.ui.components.AndromedaTag(
                text = "CAM",
                tone = dev.couchplay.shared.ui.components.AndromedaTagTone.TANGERINE,
                mark = dev.couchplay.shared.ui.components.AndromedaTagMark.CLAPPER,
                compact = true,
                tilted = false,
            )
            Text("·", style = MaterialTheme.typography.labelLarge, color = CouchColors.TextMuted)
        } else if (showWatchedBadge && isWatched) {
            dev.couchplay.shared.ui.components.WatchedCheckBadge()
            Text("·", style = MaterialTheme.typography.labelLarge, color = CouchColors.TextMuted)
        } else if (showWatchedBadge && (status == WatchStatus.CAUGHT_UP ||
                status == WatchStatus.NEW_EPISODE)) {
            dev.couchplay.shared.ui.components.DynamicWatchBadge(status)
            Text("·", style = MaterialTheme.typography.labelLarge, color = CouchColors.TextMuted)
        }
        val effectiveMultiRatings = multiRatings ?: dev.couchplay.shared.ui.components.LocalResolvedRatings.current.ratingsFor(item)
        if (showRatingLogosInline || effectiveMultiRatings != null) {
            val imdbScore = effectiveMultiRatings?.imdbScore
            val rtScore = effectiveMultiRatings?.rtCritics ?: effectiveMultiRatings?.rtAudience
            val rawTmdbScore = effectiveMultiRatings?.tmdbScore ?: item.rating?.takeIf { it > 0.0 }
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Image(
                    painter = painterResource(Res.drawable.rating_tmdb),
                    contentDescription = "TMDB",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.height(14.dp),
                )
                Text(
                    text = formatOneDecimal(item.rating),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                )
            }
            Text("·", style = MaterialTheme.typography.labelLarge, color = CouchColors.TextMuted)
        }
        if (!availableLanguagesBadge.isNullOrBlank()) {
            Text(
                text = if (hasVfq && availableLanguagesBadge.contains("FR")) "$availableLanguagesBadge · VFQ" else availableLanguagesBadge,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
            )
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
 * - Preloads & pre-decodes the incoming slide's display-sized backdrop + clearlogo into Coil's memory cache
 *   off the main thread, loads it into the hidden inactive slot, waits for its painter to report
 *   ready, and only then reveals the incoming top layer over the solidly opaque (`alpha = 1f`)
 *   outgoing layer underneath (instant 1-frame swap when Reduced Animations is ON; 280ms top-layer-only
 *   opacity fade when OFF). Never produces a black/empty flash or fade-to-black dip.
 */
@Composable
private fun ZeroBlinkHeroBackdrop(
    targetHero: MediaItem?,
    targetArtUrl: String?,
    artWidth: Int,
    artHeight: Int,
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

    LaunchedEffect(targetHero?.id, targetHero?.type, targetArtUrl, isTv, reduceAnimations, platformContext, artWidth) {
        val currentActiveUrl = if (activeSlot == 0) slot0Url else slot1Url

        if (targetArtUrl.isNullOrBlank()) {
            onCommitHero(targetHero)
            return@LaunchedEffect
        }

        // Keep the outgoing slide visible until both art and logo have loaded.
        val readyUrl = coroutineScope {
            val logo = async {
                prepareHeroTitle(platformContext, targetHero?.logoUrl, isTv)
            }
            val fallback = targetHero?.backdropUrl ?: targetHero?.posterUrl
            val loaded = currentActiveUrl == targetArtUrl ||
                preloadOptimizedImage(platformContext, targetArtUrl, artWidth, artHeight, isTv)
            logo.await()
            if (!loaded && fallback != null && fallback != targetArtUrl) {
                preloadOptimizedImage(platformContext, fallback, artWidth, artHeight, isTv)
                fallback
            } else targetArtUrl
        }
        if (currentActiveUrl == null || currentActiveUrl == readyUrl) {
            if (currentActiveUrl == null) {
                slot0Url = readyUrl
                activeSlot = 0
            }
            transitioning = false
            incomingAlpha.snapTo(0f)
            onCommitHero(targetHero)
            return@LaunchedEffect
        }

        // 2. Bind incoming URL to the inactive top slot at alpha = 0f and await painter ready
        val incomingSlot = 1 - activeSlot
        val alreadyHoldingTarget = (if (incomingSlot == 0) slot0Url else slot1Url) == readyUrl
        val readyGate = CompletableDeferred<Boolean>()
        if (!alreadyHoldingTarget) {
            pendingSlot = incomingSlot
            pendingUrl = readyUrl
            pendingReadyGate = readyGate
            incomingAlpha.snapTo(0f)
            transitioning = true
            if (incomingSlot == 0) slot0Url = readyUrl else slot1Url = readyUrl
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

    val model0 = rememberOptimizedImageModel(slot0Url, tvWidthPx = artWidth, tvHeightPx = artHeight)
    val model1 = rememberOptimizedImageModel(slot1Url, tvWidthPx = artWidth, tvHeightPx = artHeight)

    Box(modifier = modifier) {
        if (slot0Url == null && slot1Url == null) {
            PixelStarsBackground(intensity = 0.18f)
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
                HeroBackdropImage(model0, isTv) { ready ->
                    if (pendingSlot == 0 && pendingUrl == slot0Url) {
                        pendingReadyGate?.complete(ready)
                    }
                }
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
                HeroBackdropImage(model1, isTv) { ready ->
                    if (pendingSlot == 1 && pendingUrl == slot1Url) {
                        pendingReadyGate?.complete(ready)
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroBackdropImage(model: Any, isTv: Boolean, onReady: (Boolean) -> Unit) {
    var ratio by remember(model) { mutableStateOf(0f) }
    AsyncImage(
        model = model,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        filterQuality = FilterQuality.Medium,
        alignment = AbsoluteAlignment.CenterRight,
        onSuccess = {
            val image = it.result.image
            if (image.height > 0) ratio = image.width.toFloat() / image.height
            onReady(true)
        },
        onError = { onReady(false) },
        modifier = Modifier.fillMaxSize().then(
            if (isTv) Modifier else Modifier.drawWithContent {
                val width = size.height * ratio
                if (width > 0f && width < size.width) {
                    // Extend only the shaded left margin. Anchor both passes at the same
                    // source pixel so the join stays continuous as the window resizes.
                    val margin = width * 0.10f
                    val join = size.width - width + margin
                    clipRect(right = join) {
                        scale(join / margin, 1f, pivot = Offset(join, 0f)) {
                            this@drawWithContent.drawContent()
                        }
                    }
                    clipRect(left = join) { this@drawWithContent.drawContent() }
                } else {
                    drawContent()
                }
            },
        ),
    )
}

private fun MediaItem.galleryKey() = "$type:${tmdbId ?: id}"

internal fun selectHeroBackdrop(options: List<String>?, round: Int, fallback: String?): String? =
    if (options.isNullOrEmpty()) fallback else options[round % options.size]
