package dev.couchplay.shared.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import coil3.compose.LocalPlatformContext
import dev.couchplay.shared.ui.components.LocalReduceAnimations
import dev.couchplay.shared.ui.components.preloadOptimizedImage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.couchplay.shared.data.sources.AvailableLanguagesInfo
import dev.couchplay.shared.data.sources.StreamMetadataParser
import dev.couchplay.shared.model.CastMember
import dev.couchplay.shared.model.Episode
import dev.couchplay.shared.model.EpisodeKey
import dev.couchplay.shared.model.MediaDetail
import androidx.compose.material.icons.rounded.Groups
import dev.couchplay.shared.data.cloud.WatchPartyCreateResult
import dev.couchplay.shared.ui.components.AndromedaTag
import dev.couchplay.shared.ui.components.AndromedaTagMark
import dev.couchplay.shared.ui.components.AndromedaTagTone
import dev.couchplay.shared.ui.components.WatchPartyCreateModal
import dev.couchplay.shared.ui.components.inferStreamTagStyle
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.MovieCollectionInfo
import dev.couchplay.shared.model.MultiSourceRatings
import dev.couchplay.shared.model.ShowProgressResolver
import dev.couchplay.shared.model.StreamSource
import dev.couchplay.shared.model.TmdbImageUrls
import dev.couchplay.shared.model.WatchProgress
import dev.couchplay.shared.platform.localDateIsoToday
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.components.AndromedaIcons
import dev.couchplay.shared.ui.components.AndromedaTooltip
import dev.couchplay.shared.ui.components.FocusableSurface
import dev.couchplay.shared.ui.components.LocalAppWindowActive
import dev.couchplay.shared.ui.components.LocalDesktopScrollAxisLock
import dev.couchplay.shared.ui.components.LocalFocusTrapRegistry
import dev.couchplay.shared.ui.components.LocalIsTvDevice
import dev.couchplay.shared.ui.components.LocalPlaybackReturnFocus
import dev.couchplay.shared.ui.components.LocalReduceAnimations
import dev.couchplay.shared.ui.components.LocalWatchedIndex
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.TvDialogWrapper
import dev.couchplay.shared.ui.components.TvIconCircleButton
import dev.couchplay.shared.ui.components.TvModalFocusEffect
import dev.couchplay.shared.ui.components.TvPivotBringIntoViewSpec
import dev.couchplay.shared.ui.components.fluidHorizontalWheelScroll
import dev.couchplay.shared.ui.components.matteSurface
import dev.couchplay.shared.ui.components.ResilientCardImage
import dev.couchplay.shared.ui.components.rememberOptimizedImageModel
import dev.couchplay.shared.ui.components.rememberTopLockedTvBringIntoViewSpec
import dev.couchplay.shared.ui.theme.CouchColors
import dev.couchplay.shared.ui.theme.LocalAndromedaAccent
import dev.seyfarth.tablericons.TablerIcons
import dev.seyfarth.tablericons.filled.Bookmark as TablerBookmarkFilled
import dev.seyfarth.tablericons.filled.CircleCheck as TablerCircleCheckFilled
import dev.seyfarth.tablericons.filled.PlayerPlay as TablerPlayFilled
import dev.seyfarth.tablericons.outlined.Bookmark as TablerBookmark
import dev.seyfarth.tablericons.outlined.Calendar as TablerCalendar
import dev.seyfarth.tablericons.outlined.Check as TablerCheck
import dev.seyfarth.tablericons.outlined.LayoutGrid as TablerLayoutGrid
import dev.seyfarth.tablericons.outlined.ListCheck as TablerListCheck
import dev.seyfarth.tablericons.outlined.Lock as TablerLock
import dev.seyfarth.tablericons.outlined.PlaylistAdd as TablerPlaylistAdd
import dev.seyfarth.tablericons.outlined.RotateClockwise as TablerRotate
import dev.seyfarth.tablericons.outlined.Server as TablerServer
import dev.seyfarth.tablericons.outlined.Users as TablerUsers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class DetailSectionTab {
    EPISODES,
    MORE_LIKE_THIS,
    CAST,
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DetailScreen(
    detail: MediaDetail,
    loading: Boolean,
    streams: List<StreamSource>,
    streamsLoading: Boolean,
    multiRatings: MultiSourceRatings? = null,
    torBoxUnavailable: Boolean = false,
    preferredQuality: String = "1080p",
    preferredLanguage: String = "en",
    simklConnected: Boolean = false,
    availableLanguages: AvailableLanguagesInfo = AvailableLanguagesInfo(),
    allProgress: List<WatchProgress> = emptyList(),
    getProgress: (String, Int, Int) -> WatchProgress?,
    onPlayPrimary: (season: Int, episode: Int, episodeTitle: String) -> Unit,
    onPlayTrailer: (youtubeId: String, title: String) -> Unit,
    onFetchStreams: (season: Int, episode: Int) -> Unit,
    onPickStream: (stream: StreamSource, season: Int, episode: Int, episodeTitle: String) -> Unit,
    onToggleWatched: (markWatched: Boolean, season: Int, episode: Int, episodeTitle: String) -> Unit = { _, _, _, _ -> },
    onStartRewatch: () -> Unit = {},
    isInWatchlist: Boolean = false,
    onToggleWatchlist: () -> Unit = {},
    isInAnyCustomList: Boolean = false,
    onOpenAddToList: () -> Unit = {},
    onOpenEpisodeRatings: () -> Unit = {},
    onSelectItem: (MediaItem) -> Unit = {},
    onSelectPerson: (CastMember) -> Unit = {},
    canHostWatchParty: Boolean = false,
    onStartWatchParty: (
        season: Int,
        episode: Int,
        episodeTitle: String,
        allowGuestControls: Boolean,
        allowAccountMembers: Boolean,
        onResult: (WatchPartyCreateResult) -> Unit,
    ) -> Unit = { _, _, _, _, _, _ -> },
    returnFocusTarget: String? = null,
    onConsumeReturnFocusTarget: () -> Unit = {},
    loadMovieBackdrops: suspend (MediaItem) -> List<String> = { emptyList() },
    onShowToast: (String) -> Unit = {},
    onBack: () -> Unit,
    topStartInset: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val accent = LocalAndromedaAccent.current
    val isTv = LocalIsTvDevice.current
    val watchedIndex = LocalWatchedIndex.current
    val focusTrapRegistry = LocalFocusTrapRegistry.current
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val isOverlayBlocking = focusTrapRegistry.hasRootBlockingOverlay
    val item = detail.item
    val todayIso = remember { localDateIsoToday() }

    val progressResolution = remember(detail, allProgress, watchedIndex, simklConnected, todayIso) {
        ShowProgressResolver.resolve(
            detail = detail,
            allProgress = allProgress,
            watchedIndex = watchedIndex,
            todayIso = todayIso,
            simklConnected = simklConnected,
        )
    }
    val isSeriesTargetUnreleased = item.type == MediaType.SERIES && progressResolution.isTargetUnreleased

    var userPickedSeason by remember(item.canonicalKey()) { mutableStateOf(false) }
    var selectedSeasonNum by remember(item.canonicalKey()) {
        mutableIntStateOf(progressResolution.activeSeasonNumber)
    }
    LaunchedEffect(progressResolution.activeSeasonNumber, detail.seasons.size) {
        if (!userPickedSeason && detail.seasons.isNotEmpty()) {
            selectedSeasonNum = progressResolution.activeSeasonNumber
        }
    }

    var showStreamPicker by remember { mutableStateOf(false) }
    var showWatchPartyModal by remember { mutableStateOf(false) }
    var watchPartySeason by remember { mutableStateOf(0) }
    var watchPartyEpisode by remember { mutableStateOf(0) }
    var watchPartyEpTitle by remember { mutableStateOf("") }
    var pendingStreamSeason by remember { mutableIntStateOf(0) }
    var pendingStreamEpisode by remember { mutableIntStateOf(0) }
    var pendingStreamEpTitle by remember { mutableStateOf("") }

    var selectedTab by remember(item.canonicalKey()) {
        mutableStateOf(
            if (item.type == MediaType.SERIES) DetailSectionTab.EPISODES else DetailSectionTab.MORE_LIKE_THIS,
        )
    }

    val primaryFocus = remember { FocusRequester() }
    val backBtnFocus = remember { FocusRequester() }
    val serversBtnFocus = remember { FocusRequester() }
    val ratingsBtnFocus = remember { FocusRequester() }
    val lowerTabFocus = remember { FocusRequester() }
    val activeSeasonFocus = remember { FocusRequester() }
    val firstEpisodeFocus = remember { FocusRequester() }
    val playbackReturnFocus = LocalPlaybackReturnFocus.current
    val detailListState = rememberLazyListState()
    val seasonListState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    var initialFocusApplied by remember(item.canonicalKey()) { mutableStateOf(false) }
    var heroRowHasFocus by remember(item.canonicalKey()) { mutableStateOf(false) }

    // Deterministically focus the primary Play/Resume button (or the Ratings button when returning
    // via Back from EpisodeRatingsScreen) once any opening overlay/dialog has released focus.
    LaunchedEffect(item.canonicalKey(), isOverlayBlocking, windowFocused, returnFocusTarget) {
        if (isOverlayBlocking || !windowFocused) return@LaunchedEffect
        val returningToRatings = returnFocusTarget == "ratings" && item.type == MediaType.SERIES
        if (initialFocusApplied && !returningToRatings) return@LaunchedEffect
        val targetRequester = if (returningToRatings) ratingsBtnFocus else primaryFocus
        runCatching { detailListState.scrollToItem(0, 0) }
        withFrameNanos { }
        val granted = runCatching { targetRequester.requestFocus(); true }.getOrDefault(false)
        if (!granted || !heroRowHasFocus) {
            delay(65L)
            if (!heroRowHasFocus && !focusTrapRegistry.hasRootBlockingOverlay) {
                runCatching { targetRequester.requestFocus() }
            }
        }
        if (!heroRowHasFocus) {
            delay(140L)
            if (!heroRowHasFocus && !focusTrapRegistry.hasRootBlockingOverlay) {
                runCatching { targetRequester.requestFocus() }
            }
        }
        initialFocusApplied = true
        if (returningToRatings) {
            onConsumeReturnFocusTarget()
        }
    }

    // Keep the auto-selected season pill scrolled into view (e.g. Season 3 / Season 5)
    LaunchedEffect(selectedSeasonNum, detail.seasons.size) {
        val idx = detail.seasons.indexOfFirst { it.number == selectedSeasonNum }
        if (idx > 0) {
            runCatching { seasonListState.scrollToItem(idx) }
        }
    }

    val selectedSeason = detail.seasons.firstOrNull { it.number == selectedSeasonNum }
        ?: detail.seasons.firstOrNull()
    val primaryTrailer = detail.trailers.firstOrNull()
        ?: item.trailerYoutubeId?.let { dev.couchplay.shared.model.TrailerInfo(it, "${item.title} — ${strings.heroTrailer}") }

    val hasMoreLikeThis = detail.collection != null || detail.similarItems.isNotEmpty()
    val hasCast = detail.castMembers.isNotEmpty()
    val hasBelowFoldContent = detail.seasons.isNotEmpty() ||
        hasMoreLikeThis ||
        hasCast ||
        loading

    // Progressive darkening strictly as the user scrolls down into Seasons / Episodes below the fold
    // (0f on initial load so the full 100vw x 100vh backdrop shines edge-to-edge with zero half-black split).
    val scrollDarkenAlphaState = remember {
        derivedStateOf {
            if (detailListState.firstVisibleItemIndex > 0) {
                0.68f
            } else {
                (detailListState.firstVisibleItemScrollOffset / 340f).coerceIn(0f, 1f) * 0.68f
            }
        }
    }
    val episodeProgressMap = remember(allProgress, item.canonicalKey(), item.imdbId, item.tmdbId) {
        buildMap<EpisodeKey, WatchProgress> {
            allProgress.forEach { wp ->
                if (ShowProgressResolver.matchesProgress(wp, item)) {
                    put(EpisodeKey(wp.season, wp.episode), wp)
                }
            }
        }
    }

    val leftReadabilityScrim = remember {
        Brush.horizontalGradient(
            0.00f to CouchColors.BgVoid.copy(alpha = 0.84f),
            0.28f to CouchColors.BgVoid.copy(alpha = 0.62f),
            0.54f to CouchColors.BgVoid.copy(alpha = 0.22f),
            0.78f to Color.Transparent,
        )
    }
    val edgeVignetteScrim = remember {
        Brush.verticalGradient(
            0.00f to CouchColors.BgVoid.copy(alpha = 0.42f),
            0.16f to Color.Transparent,
            0.76f to Color.Transparent,
            1.00f to CouchColors.BgVoid.copy(alpha = 0.54f),
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(CouchColors.BgVoid),
    ) {
        val viewportHeight = maxHeight
        val heroStageHeight = if (hasBelowFoldContent) {
            (viewportHeight - 108.dp).coerceAtLeast(minOf(viewportHeight, 620.dp))
        } else {
            viewportHeight
        }

        // Global Full-Screen Fixed Backdrop (applies identically to BOTH macOS Desktop and Android TV):
        // Fills 100vw x 100vh with ContentScale.Crop anchored at center 20% (BiasAlignment(0f, -0.6f)).
        // Movies auto-rotate through up to 8 TMDB textless backdrops using the Home hero carousel's
        // exact 7.5s cadence & zero-blink top-layer crossfade; single-backdrop movies stay static.
        val backdropTargetW = dev.couchplay.shared.platform.homeBackdropWidthPx()
        val art = item.backdropUrl?.takeIf { it.isNotBlank() }
            ?: item.posterUrl?.takeIf { it.isNotBlank() }?.let {
                TmdbImageUrls.upgradeFallbackHeroUrl(it, backdropTargetW)
            }
        val pauseBackdropRotation = showStreamPicker || showWatchPartyModal || isOverlayBlocking || !windowFocused
        DetailRotatingHeroBackdrop(
            movieKey = "${item.type}:${item.canonicalKey()}",
            isMovie = item.type == MediaType.MOVIE,
            primaryArtUrl = art,
            loadBackdrops = { loadMovieBackdrops(item) },
            isPaused = pauseBackdropRotation,
            contentDescription = item.title,
            modifier = Modifier.fillMaxSize(),
        )

        // Balanced cinematic scrim: light global tint + left readability gradient + soft edge vignette
        // Drawn in a single drawBehind pass to minimize full-screen alpha overdraw on Android TV GPUs.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(CouchColors.BgVoid.copy(alpha = 0.16f))
                    drawRect(leftReadabilityScrim)
                    drawRect(edgeVignetteScrim)
                    val darken = scrollDarkenAlphaState.value
                    if (darken > 0.005f) {
                        drawRect(CouchColors.BgVoid.copy(alpha = darken))
                    }
                },
        )

        dev.couchplay.shared.ui.components.ProvideTopLockedTvBringIntoViewSpec(
            isAtTop = { detailListState.firstVisibleItemIndex == 0 && detailListState.firstVisibleItemScrollOffset == 0 },
            lockAllVisible = { heroRowHasFocus },
        ) {
        LazyColumn(
            state = detailListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = if (hasBelowFoldContent) 56.dp else 0.dp),
        ) {
            // Full-Viewport Hero Content Overlay positioned cleanly over the full-screen backdrop
            item(key = "detail_hero", contentType = "detail_hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(heroStageHeight),
                ) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(
                                start = 48.dp,
                                end = 48.dp,
                                top = 76.dp,
                                bottom = if (hasBelowFoldContent) 28.dp else 56.dp,
                            )
                            .widthIn(max = 860.dp),
                    ) {
                        HeroMetadataPanel(
                            item = item,
                            loadingMetadata = loading,
                            modifier = Modifier.weight(1f, fill = false),
                        ) {
                            InlineHeroMetadata(
                                item = item,
                                isWatchedOverride = progressResolution.isFullyWatched,
                                availableLanguagesBadge = availableLanguages.badgeLabel,
                                hasVfq = availableLanguages.hasVfq,
                                showWatchedBadge = false,
                                multiRatings = multiRatings,
                                showRatingLogosInline = true,
                            )
                        }

                        if (detail.cast.isNotEmpty() || !detail.director.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            val credits = buildString {
                                detail.director?.takeIf { it.isNotBlank() }?.let { append("${strings.directedByPrefix} $it") }
                                if (detail.cast.isNotEmpty()) {
                                    if (isNotEmpty()) append("  ·  ")
                                    append("${strings.starringPrefix} ${detail.cast.take(4).joinToString(", ")}")
                                }
                            }
                            Text(
                                text = credits,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CouchColors.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 640.dp),
                            )
                        }

                        Spacer(Modifier.height(18.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .onFocusChanged { state ->
                                    heroRowHasFocus = state.hasFocus
                                    if (state.hasFocus &&
                                        (detailListState.firstVisibleItemIndex > 0 || detailListState.firstVisibleItemScrollOffset > 0)
                                    ) {
                                        scope.launch { detailListState.scrollToItem(0, 0) }
                                    }
                                }
                                .focusProperties {
                                    up = backBtnFocus
                                    if (hasBelowFoldContent) {
                                        down = lowerTabFocus
                                    }
                                },
                        ) {
                            val playS = if (item.type == MediaType.SERIES) progressResolution.targetSeason else 0
                            val playE = if (item.type == MediaType.SERIES) progressResolution.targetEpisode else 0
                            val playEpTitle = if (item.type == MediaType.SERIES) progressResolution.targetEpisodeTitle else ""
                            val primaryLabel = progressResolution.primaryButtonLabel(item.type, strings.isFrench)

                            val iconCircleW = if (isTv) 48.dp else 44.dp
                            val iconCircleH = if (isTv) 48.dp else 42.dp
                            val watchlistGreen = CouchColors.WatchedEmerald
                            val watchlistGreenInk = Color(0xFF051A0C)

                            if (item.type == MediaType.MOVIE && item.isUnreleased && primaryTrailer != null) {
                                TvActionButton(
                                    label = strings.watchTrailerBtn,
                                    primary = true,
                                    leadingIcon = null,
                                    onClick = { onPlayTrailer(primaryTrailer.youtubeId, "${item.title} — ${primaryTrailer.title}") },
                                    modifier = Modifier.focusRequester(primaryFocus),
                                )
                                AndromedaTooltip(label = strings.checkServersBtn) {
                                    FocusableSurface(
                                        onClick = {
                                            pendingStreamSeason = playS
                                            pendingStreamEpisode = playE
                                            pendingStreamEpTitle = playEpTitle
                                            onFetchStreams(playS, playE)
                                            showStreamPicker = true
                                        },
                                        modifier = Modifier.size(width = iconCircleW, height = iconCircleH),
                                        shape = RoundedCornerShape(999.dp),
                                        containerColor = Color(0xCC18181D),
                                        focusedContainerColor = accent.primary,
                                        scaleOnFocus = 1.06f,
                                        contentAlignment = Alignment.Center,
                                    ) { focused ->
                                        Icon(
                                            imageVector = TablerIcons.Outlined.TablerServer,
                                            contentDescription = strings.checkServersBtn,
                                            tint = if (focused) accent.onPrimary else Color.White,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }
                            } else {
                                when {
                                    isSeriesTargetUnreleased -> {
                                        val hasKnownDate = progressResolution.targetAirDateIso != null
                                        val upcomingLabel = ShowProgressResolver.formatUpcomingHeroButtonLabel(
                                            season = playS,
                                            episode = playE,
                                            airDateIso = progressResolution.targetAirDateIso,
                                            isFrench = strings.isFrench,
                                        )
                                        FocusableSurface(
                                            onClick = { onShowToast(strings.episodeNotReleasedToast) },
                                            modifier = Modifier
                                                .height(44.dp)
                                                .focusRequester(primaryFocus),
                                            shape = RoundedCornerShape(14.dp),
                                            containerColor = Color(0x88121215),
                                            focusedContainerColor = Color(0xCC1C1C21),
                                            scaleOnFocus = 1f,
                                            contentAlignment = Alignment.Center,
                                        ) { focused ->
                                            val fg = if (focused) Color.White else Color(0xFFD1D5DB)
                                            Row(
                                                modifier = Modifier
                                                    .border(
                                                        width = 1.dp,
                                                        color = if (focused) Color(0xD9FFFFFF) else Color(0x4DFFFFFF),
                                                        shape = RoundedCornerShape(14.dp),
                                                    )
                                                    .padding(horizontal = 18.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Icon(
                                                    imageVector = if (hasKnownDate) TablerIcons.Outlined.TablerCalendar else TablerIcons.Outlined.TablerLock,
                                                    contentDescription = null,
                                                    tint = fg,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Text(
                                                    text = upcomingLabel,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = fg,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
                                    torBoxUnavailable && !item.isUnreleased -> {
                                        Box(
                                            modifier = Modifier
                                                .height(44.dp)
                                                .clip(RoundedCornerShape(22.dp))
                                                .background(Color(0x18FFFFFF))
                                                .padding(horizontal = 20.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = strings.unavailableOnTorboxTitle,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = CouchColors.TextMuted,
                                            )
                                        }
                                    }
                                    else -> {
                                        TvActionButton(
                                            label = if (item.isUnreleased) strings.checkServersBtn else primaryLabel,
                                            primary = true,
                                            leadingIcon = TablerIcons.Filled.TablerPlayFilled,
                                            onClick = {
                                                playbackReturnFocus.requester = primaryFocus
                                                onPlayPrimary(playS, playE, playEpTitle)
                                            },
                                            modifier = Modifier.focusRequester(primaryFocus),
                                        )
                                    }
                                }
                                if (primaryTrailer != null) {
                                    TvActionButton(
                                        label = strings.heroTrailer,
                                        primary = false,
                                        leadingIcon = null,
                                        onClick = { onPlayTrailer(primaryTrailer.youtubeId, "${item.title} — ${primaryTrailer.title}") },
                                        modifier = if (torBoxUnavailable && !item.isUnreleased && !isSeriesTargetUnreleased) Modifier.focusRequester(primaryFocus) else Modifier,
                                    )
                                }
                                if (canHostWatchParty && !item.isUnreleased && !isSeriesTargetUnreleased && !torBoxUnavailable) {
                                    AndromedaTooltip(label = strings.wpWatchTogetherBtn) {
                                        FocusableSurface(
                                            onClick = {
                                                watchPartySeason = playS
                                                watchPartyEpisode = playE
                                                watchPartyEpTitle = playEpTitle
                                                showWatchPartyModal = true
                                            },
                                            modifier = Modifier.size(width = iconCircleW, height = iconCircleH),
                                            shape = RoundedCornerShape(999.dp),
                                            containerColor = Color(0xCC18181D),
                                            focusedContainerColor = accent.primary,
                                            scaleOnFocus = 1.06f,
                                            contentAlignment = Alignment.Center,
                                        ) { focused ->
                                            Icon(
                                                imageVector = TablerIcons.Outlined.TablerUsers,
                                                contentDescription = strings.wpWatchTogetherBtn,
                                                tint = if (focused) accent.onPrimary else Color.White,
                                                modifier = Modifier.size(19.dp),
                                            )
                                        }
                                    }
                                }
                                // TV Shows ONLY: dedicated Series Graph Episode Ratings heatmap icon button
                                if (item.type == MediaType.SERIES) {
                                    AndromedaTooltip(label = strings.episodeRatingsActionBtn) {
                                        FocusableSurface(
                                            onClick = onOpenEpisodeRatings,
                                            modifier = Modifier
                                                .size(width = iconCircleW, height = iconCircleH)
                                                .focusRequester(ratingsBtnFocus),
                                            shape = RoundedCornerShape(999.dp),
                                            containerColor = Color(0xCC18181D),
                                            focusedContainerColor = accent.primary,
                                            scaleOnFocus = 1.06f,
                                            contentAlignment = Alignment.Center,
                                        ) { focused ->
                                            Icon(
                                                imageVector = TablerIcons.Outlined.TablerLayoutGrid,
                                                contentDescription = strings.episodeRatingsActionBtn,
                                                tint = if (focused) accent.onPrimary else Color.White,
                                                modifier = Modifier.size(19.dp),
                                            )
                                        }
                                    }
                                }
                                // Watched status + Rewatch icon buttons:
                                if (!item.isUnreleased) {
                                    val fullyWatched = progressResolution.isFullyWatched
                                    if (fullyWatched && !progressResolution.isRewatching) {
                                        AndromedaTooltip(label = strings.rewatchBtn) {
                                            FocusableSurface(
                                                onClick = {
                                                    userPickedSeason = false
                                                    onStartRewatch()
                                                },
                                                modifier = Modifier.size(width = iconCircleW, height = iconCircleH),
                                                shape = RoundedCornerShape(999.dp),
                                                containerColor = Color(0xCC18181D),
                                                focusedContainerColor = accent.primary,
                                                scaleOnFocus = 1.06f,
                                                contentAlignment = Alignment.Center,
                                            ) { focused ->
                                                Icon(
                                                    imageVector = TablerIcons.Outlined.TablerRotate,
                                                    contentDescription = strings.rewatchBtn,
                                                    tint = if (focused) accent.onPrimary else Color.White,
                                                    modifier = Modifier.size(19.dp),
                                                )
                                            }
                                        }
                                    }
                                    if (isTv) {
                                        if (fullyWatched) {
                                            DetailWatchedStatusPill(isFrench = strings.isFrench)
                                        }
                                    } else if (item.type == MediaType.SERIES) {
                                        if (fullyWatched) {
                                            DetailWatchedStatusPill(isFrench = strings.isFrench)
                                        }
                                    } else {
                                        AndromedaTooltip(label = if (fullyWatched) strings.badgeWatched else strings.detailMarkWatchedShort) {
                                            FocusableSurface(
                                                onClick = {
                                                    onToggleWatched(!fullyWatched, 0, 0, "")
                                                },
                                                modifier = Modifier.size(width = iconCircleW, height = iconCircleH),
                                                shape = RoundedCornerShape(999.dp),
                                                containerColor = if (fullyWatched) watchlistGreen.copy(alpha = 0.22f) else Color(0xCC18181D),
                                                focusedContainerColor = if (fullyWatched) watchlistGreen else accent.primary,
                                                scaleOnFocus = 1.06f,
                                            ) { focused ->
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .then(
                                                            if (fullyWatched && !focused) {
                                                                Modifier.border(1.dp, watchlistGreen.copy(alpha = 0.80f), RoundedCornerShape(999.dp))
                                                            } else {
                                                                Modifier
                                                            },
                                                        ),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(
                                                        imageVector = if (fullyWatched) TablerIcons.Filled.TablerCircleCheckFilled else TablerIcons.Outlined.TablerCheck,
                                                        contentDescription = if (fullyWatched) strings.badgeWatched else strings.detailMarkWatchedShort,
                                                        tint = when {
                                                            focused && fullyWatched -> watchlistGreenInk
                                                            focused -> accent.onPrimary
                                                            fullyWatched -> watchlistGreen
                                                            else -> Color.White
                                                        },
                                                        modifier = Modifier.size(19.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                // Compact Watchlist toggle button right beside action buttons (always crisp green when added)
                                AndromedaTooltip(label = if (isInWatchlist) strings.detailInWatchlistBtn else strings.detailWatchlistBtn) {
                                    FocusableSurface(
                                        onClick = onToggleWatchlist,
                                        modifier = Modifier.size(width = iconCircleW, height = iconCircleH),
                                        shape = RoundedCornerShape(999.dp),
                                        containerColor = if (isInWatchlist) watchlistGreen.copy(alpha = 0.22f) else Color(0xCC18181D),
                                        focusedContainerColor = if (isInWatchlist) watchlistGreen else accent.primary,
                                        scaleOnFocus = 1.06f,
                                    ) { focused ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .then(
                                                    if (isInWatchlist && !focused) {
                                                        Modifier.border(1.dp, watchlistGreen.copy(alpha = 0.80f), RoundedCornerShape(999.dp))
                                                    } else {
                                                        Modifier
                                                    },
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = if (isInWatchlist) TablerIcons.Filled.TablerBookmarkFilled else TablerIcons.Outlined.TablerBookmark,
                                                contentDescription = if (isInWatchlist) strings.detailInWatchlistBtn else strings.detailWatchlistBtn,
                                                tint = when {
                                                    focused && isInWatchlist -> watchlistGreenInk
                                                    focused -> accent.onPrimary
                                                    isInWatchlist -> watchlistGreen
                                                    else -> Color.White
                                                },
                                                modifier = Modifier.size(19.dp),
                                            )
                                        }
                                    }
                                }
                                // Compact Add-to-Custom-List button (synced to Simkl)
                                AndromedaTooltip(label = strings.addToListBtn) {
                                    FocusableSurface(
                                        onClick = onOpenAddToList,
                                        modifier = Modifier.size(width = iconCircleW, height = iconCircleH),
                                        shape = RoundedCornerShape(999.dp),
                                        containerColor = if (isInAnyCustomList) watchlistGreen.copy(alpha = 0.22f) else Color(0xCC18181D),
                                        focusedContainerColor = if (isInAnyCustomList) watchlistGreen else accent.primary,
                                        scaleOnFocus = 1.06f,
                                    ) { focused ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .then(
                                                    if (isInAnyCustomList && !focused) {
                                                        Modifier.border(1.dp, watchlistGreen.copy(alpha = 0.80f), RoundedCornerShape(999.dp))
                                                    } else {
                                                        Modifier
                                                    },
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = if (isInAnyCustomList) TablerIcons.Outlined.TablerListCheck else TablerIcons.Outlined.TablerPlaylistAdd,
                                                contentDescription = strings.addToListBtn,
                                                tint = when {
                                                    focused && isInAnyCustomList -> watchlistGreenInk
                                                    focused -> accent.onPrimary
                                                    isInAnyCustomList -> watchlistGreen
                                                    else -> Color.White
                                                },
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                }
                                // Compact icon-only Servers button on the far right (hidden when target episode is unreleased)
                                if (!isSeriesTargetUnreleased) {
                                    AndromedaTooltip(label = strings.serversBtn) {
                                        FocusableSurface(
                                            onClick = {
                                                pendingStreamSeason = playS
                                                pendingStreamEpisode = playE
                                                pendingStreamEpTitle = playEpTitle
                                                onFetchStreams(playS, playE)
                                                showStreamPicker = true
                                            },
                                            modifier = Modifier
                                                .size(width = iconCircleW, height = iconCircleH)
                                                .focusRequester(serversBtnFocus)
                                                .then(
                                                    if (torBoxUnavailable && !item.isUnreleased && primaryTrailer == null) {
                                                        Modifier.focusRequester(primaryFocus)
                                                    } else {
                                                        Modifier
                                                    },
                                                ),
                                            shape = RoundedCornerShape(999.dp),
                                            containerColor = Color(0xCC18181D),
                                            focusedContainerColor = accent.primary,
                                            scaleOnFocus = 1.06f,
                                        ) { focused ->
                                            Box(
                                                modifier = Modifier.fillMaxSize(),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = TablerIcons.Outlined.TablerServer,
                                                    contentDescription = strings.serversBtn,
                                                    tint = if (focused) accent.onPrimary else Color.White,
                                                    modifier = Modifier.size(19.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (torBoxUnavailable && !item.isUnreleased && !isSeriesTargetUnreleased) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "${strings.unavailableOnTorboxTitle} — ${strings.unavailableOnTorboxBody}",
                                color = Color(0xFFFFB454),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            // Clean Lower Tab Bar: TV Shows -> Episodes | More like this | Cast; Movies -> More like this | Cast
            if (hasBelowFoldContent) {
                item(key = "detail_section_tabs", contentType = "detail_section_tabs") {
                    val totalEpisodes = remember(detail.seasons) {
                        detail.seasons.sumOf { it.episodes.size }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 48.dp, vertical = 10.dp)
                            .focusProperties {
                                up = primaryFocus
                            },
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (item.type == MediaType.SERIES) {
                            val epTabLabel = if (totalEpisodes > 0) {
                                "${strings.episodesTitle}  $totalEpisodes"
                            } else {
                                strings.episodesTitle
                            }
                            DetailTabButton(
                                label = epTabLabel,
                                selected = selectedTab == DetailSectionTab.EPISODES,
                                modifier = Modifier.focusRequester(lowerTabFocus),
                                onClick = { selectedTab = DetailSectionTab.EPISODES },
                            )
                        }
                        DetailTabButton(
                            label = strings.detailTabMoreLikeThis,
                            selected = selectedTab == DetailSectionTab.MORE_LIKE_THIS,
                            modifier = if (item.type == MediaType.MOVIE) {
                                Modifier.focusRequester(lowerTabFocus)
                            } else {
                                Modifier
                            },
                            onClick = { selectedTab = DetailSectionTab.MORE_LIKE_THIS },
                        )
                        DetailTabButton(
                            label = strings.detailTabCast,
                            selected = selectedTab == DetailSectionTab.CAST,
                            onClick = { selectedTab = DetailSectionTab.CAST },
                        )
                    }
                }
            }

            // Tab 1 (TV Shows): Episodes
            if (item.type == MediaType.SERIES && selectedTab == DetailSectionTab.EPISODES) {
                if (loading && detail.seasons.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                color = Color.White.copy(alpha = 0.72f),
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }

                if (detail.seasons.isNotEmpty()) {
                    item(key = "seasons_bar", contentType = "seasons_bar") {
                        Column(modifier = Modifier.padding(horizontal = 48.dp, vertical = 8.dp)) {
                            val axisLock = LocalDesktopScrollAxisLock.current
                            dev.couchplay.shared.ui.components.ProvideTvPivotRowBringIntoViewSpec {
                            LazyRow(
                                state = seasonListState,
                                userScrollEnabled = !axisLock.enabled,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fluidHorizontalWheelScroll(seasonListState, axisLock)
                                    .focusProperties {
                                        up = lowerTabFocus
                                        if (selectedSeason?.episodes?.isNotEmpty() == true) {
                                            down = firstEpisodeFocus
                                        }
                                    },
                            ) {
                                items(detail.seasons, key = { it.number }) { s ->
                                    val isSelected = s.number == selectedSeasonNum
                                    val isSeasonWatched = s.number in progressResolution.watchedSeasonNumbers
                                    TvActionButton(
                                        label = localizedSeasonLabel(s.number, s.name, strings),
                                        primary = isSelected,
                                        trailingIcon = if (isSeasonWatched) Icons.Rounded.CheckCircle else null,
                                        trailingIconTint = CouchColors.WatchedEmerald,
                                        compact = true,
                                        modifier = if (isSelected) Modifier.focusRequester(activeSeasonFocus) else Modifier,
                                        onClick = {
                                            userPickedSeason = true
                                            selectedSeasonNum = s.number
                                        },
                                    )
                                }
                            }
                            }
                        }
                    }

                    selectedSeason?.let { season ->
                        items(
                            items = season.episodes,
                            key = { it.id },
                            contentType = { "episode" },
                        ) { ep ->
                            val isFirstEp = ep.id == season.episodes.firstOrNull()?.id
                            val epProg = episodeProgressMap[EpisodeKey(ep.season, ep.episode)]
                                ?: getProgress(item.canonicalKey(), ep.season, ep.episode)
                            val epWatched = EpisodeKey(ep.season, ep.episode) in progressResolution.watchedEpisodeKeys ||
                                (!simklConnected && epProg?.completed == true)
                            val epUnreleased = ShowProgressResolver.isEpisodeUnreleased(
                                episode = ep,
                                detail = detail,
                                isWatched = epWatched,
                                todayIso = todayIso,
                            )
                            Box(modifier = Modifier.padding(horizontal = 48.dp, vertical = 5.dp)) {
                                EpisodeRow(
                                    episode = ep,
                                    progress = epProg,
                                    isWatched = epWatched,
                                    isUnreleased = epUnreleased,
                                    showBackdropUrl = item.backdropUrl,
                                    todayIso = todayIso,
                                    firstEpisodeFocusRequester = if (isFirstEp) firstEpisodeFocus else null,
                                    upFocusRequester = if (isFirstEp) activeSeasonFocus else null,
                                    onPlay = { onPlayPrimary(ep.season, ep.episode, ep.title) },
                                    onUnreleasedClick = { onShowToast(strings.episodeNotReleasedToast) },
                                    onPickStreams = {
                                        if (epUnreleased) {
                                            onShowToast(strings.episodeNotReleasedToast)
                                        } else {
                                            pendingStreamSeason = ep.season
                                            pendingStreamEpisode = ep.episode
                                            pendingStreamEpTitle = ep.title
                                            onFetchStreams(ep.season, ep.episode)
                                            showStreamPicker = true
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Tab 2: More like this (Movie Franchise Collection + Similar Titles)
            if (selectedTab == DetailSectionTab.MORE_LIKE_THIS) {
                detail.collection?.takeIf { it.parts.size >= 2 }?.let { collection ->
                    item(key = "movie_collection_row", contentType = "movie_collection_row") {
                        MovieCollectionSection(
                            collection = collection,
                            currentItem = item,
                            onSelectItem = onSelectItem,
                            modifier = Modifier.padding(top = 8.dp, bottom = 18.dp),
                        )
                    }
                }
                if (detail.similarItems.isNotEmpty()) {
                    item(key = "more_like_this_row", contentType = "more_like_this_row") {
                        SimilarTitlesSection(
                            title = strings.detailTabMoreLikeThis,
                            items = detail.similarItems,
                            onSelectItem = onSelectItem,
                            modifier = Modifier.padding(top = 6.dp, bottom = 18.dp),
                        )
                    }
                } else if (loading && detail.collection == null) {
                    item(key = "more_like_this_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                color = Color.White.copy(alpha = 0.72f),
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }

            // Tab 3: Cast (including Director / Creator) — circular portrait grid
            if (selectedTab == DetailSectionTab.CAST) {
                if (detail.castMembers.isNotEmpty()) {
                    val castCols = ((maxWidth - 96.dp) / 118.dp).toInt().coerceIn(3, 10)
                    val castRows = detail.castMembers.chunked(castCols)
                    items(
                        items = castRows,
                        key = { row -> "cast_${row.joinToString("_") { it.id.toString() }}" },
                        contentType = { "cast_row" },
                    ) { rowMembers ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 48.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            rowMembers.forEach { member ->
                                CastCircleCard(
                                    member = member,
                                    onClick = { onSelectPerson(member) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(castCols - rowMembers.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                } else if (loading) {
                    item(key = "cast_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                color = Color.White.copy(alpha = 0.72f),
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }
        }
        }

        // Top-left floating circular Back button with deterministic ArrowDown -> Play routing
        TvIconCircleButton(
            icon = AndromedaIcons.BackArrow,
            contentDescription = strings.backBtn,
            onClick = onBack,
            sizeDp = if (isTv) 44 else 40,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(
                    start = if (isTv) 48.dp else 32.dp + topStartInset,
                    top = if (isTv) 28.dp else 16.dp,
                )
                .focusRequester(backBtnFocus)
                .focusProperties {
                    down = primaryFocus
                    right = primaryFocus
                }
                .onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown) {
                        scope.launch {
                            if (detailListState.firstVisibleItemIndex > 0 || detailListState.firstVisibleItemScrollOffset > 0) {
                                detailListState.scrollToItem(0, 0)
                                withFrameNanos { }
                            }
                            runCatching { primaryFocus.requestFocus() }
                        }
                        true
                    } else {
                        false
                    }
                },
        )

        if (showWatchPartyModal) {
        val wpSub = if (item.type == MediaType.SERIES && watchPartySeason > 0 && watchPartyEpisode > 0) {
            "S${watchPartySeason}E${watchPartyEpisode}" +
                watchPartyEpTitle.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
        } else {
            null
        }
        WatchPartyCreateModal(
            title = item.title,
            subtitle = wpSub,
            onStartParty = { allowGuests, allowMembers, cb ->
                onStartWatchParty(
                    watchPartySeason,
                    watchPartyEpisode,
                    watchPartyEpTitle,
                    allowGuests,
                    allowMembers,
                    cb,
                )
            },
            onDismiss = { showWatchPartyModal = false },
        )
    }

    if (showStreamPicker) {
            StreamPickerModal(
                title = if (pendingStreamSeason > 0) {
                    "${item.title} · S$pendingStreamSeason E$pendingStreamEpisode"
                } else {
                    item.title
                },
                streams = streams,
                loading = streamsLoading,
                preferredQuality = preferredQuality,
                preferredLanguage = preferredLanguage,
                onSelect = { st ->
                    showStreamPicker = false
                    playbackReturnFocus.requester = serversBtnFocus
                    onPickStream(st, pendingStreamSeason, pendingStreamEpisode, pendingStreamEpTitle)
                },
                onClose = { showStreamPicker = false },
                returnFocusRequester = serversBtnFocus,
            )
        }
    }
}

@Composable
private fun DetailWatchedStatusPill(isFrench: Boolean) {
    val strings = LocalAppStrings.current
    val _unused = isFrench
    Box(
        modifier = Modifier.height(44.dp),
        contentAlignment = Alignment.Center,
    ) {
        AndromedaTag(
            text = strings.badgeWatched,
            tone = AndromedaTagTone.EMERALD,
            mark = AndromedaTagMark.EYE,
            compact = false,
            tilted = false,
        )
    }
}

private fun localizedSeasonLabel(
    seasonNumber: Int,
    rawName: String,
    strings: dev.couchplay.shared.ui.i18n.AppStrings,
): String {
    val trimmed = rawName.trim()
    if (!strings.isFrench) return trimmed.ifBlank { "${strings.seasonLabel} $seasonNumber" }
    if (trimmed.isBlank()) return "${strings.seasonLabel} $seasonNumber"
    if (trimmed.equals("Specials", ignoreCase = true)) return strings.seasonSpecialsLabel
    val match = Regex("^Season\\s+(\\d+)$", RegexOption.IGNORE_CASE).matchEntire(trimmed)
    if (match != null) return "${strings.seasonLabel} ${match.groupValues[1]}"
    return trimmed
}

private fun localizedEpisodeTitle(
    episodeNumber: Int,
    rawTitle: String,
    strings: dev.couchplay.shared.ui.i18n.AppStrings,
): String {
    val trimmed = rawTitle.trim()
    if (!strings.isFrench) return trimmed.ifBlank { "${strings.episodeLabel} $episodeNumber" }
    if (trimmed.isBlank()) return "${strings.episodeLabel} $episodeNumber"
    val match = Regex("^Episode\\s+(\\d+)$", RegexOption.IGNORE_CASE).matchEntire(trimmed)
    if (match != null) return "${strings.episodeLabel} ${match.groupValues[1]}"
    return trimmed
}

@Composable
private fun EpisodeRow(
    episode: Episode,
    progress: WatchProgress?,
    isWatched: Boolean,
    isUnreleased: Boolean,
    showBackdropUrl: String?,
    todayIso: String,
    firstEpisodeFocusRequester: FocusRequester? = null,
    upFocusRequester: FocusRequester? = null,
    onPlay: () -> Unit,
    onUnreleasedClick: () -> Unit,
    onPickStreams: () -> Unit,
) {
    val playbackReturnFocus = LocalPlaybackReturnFocus.current
    val strings = LocalAppStrings.current
    val epFocus = firstEpisodeFocusRequester ?: remember(episode.id) { FocusRequester() }
    val parsedAirDate = remember(episode.released) { ShowProgressResolver.parseIsoDate(episode.released) }
    val fallbackShowBackdrop = remember(showBackdropUrl) { TmdbImageUrls.capStillUrl(showBackdropUrl) }
    var epThumbFailed by remember(episode.id, episode.thumbnailUrl) { mutableStateOf(false) }
    var backdropFallbackFailed by remember(episode.id, showBackdropUrl) { mutableStateOf(false) }
    val unreleasedBadgeText = remember(isUnreleased, episode.released, strings.isFrench, todayIso) {
        if (isUnreleased) {
            ShowProgressResolver.formatUnreleasedEpisodeBadge(
                airDateIso = episode.released,
                isFrench = strings.isFrench,
                todayIso = todayIso,
            )
        } else {
            ""
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FocusableSurface(
            onClick = {
                if (isUnreleased) {
                    onUnreleasedClick()
                } else {
                    playbackReturnFocus.requester = epFocus
                    onPlay()
                }
            },
            modifier = Modifier
                .weight(1f)
                .focusRequester(epFocus)
                .then(
                    if (upFocusRequester != null) {
                        Modifier.focusProperties { up = upFocusRequester }
                    } else {
                        Modifier
                    },
                ),
            shape = RoundedCornerShape(14.dp),
            containerColor = if (isUnreleased) Color(0xB8121215) else Color(0xDE121215),
            focusedContainerColor = CouchColors.SurfaceElevated,
            scaleOnFocus = 1.015f,
            recomposeContentOnFocus = false,
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                modifier = Modifier
                    .graphicsLayer { alpha = if (isUnreleased) 0.60f else 1f }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(176.dp)
                        .height(99.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isUnreleased) CouchColors.SurfaceDark else CouchColors.SurfaceElevated),
                ) {
                    if (isUnreleased) {
                        if (!fallbackShowBackdrop.isNullOrBlank() && !backdropFallbackFailed) {
                            key(fallbackShowBackdrop) {
                                ResilientCardImage(
                                    url = fallbackShowBackdrop,
                                    contentDescription = episode.title,
                                    tvWidthPx = 500,
                                    tvHeightPx = 281,
                                    contentScale = ContentScale.Crop,
                                    onFinalError = { backdropFallbackFailed = true },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0x9E09090B)),
                            )
                        }
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xB809090B))
                                    .border(1.dp, Color(0x38FFFFFF), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (parsedAirDate != null) Icons.Rounded.CalendarMonth else Icons.Rounded.Lock,
                                    contentDescription = unreleasedBadgeText,
                                    tint = Color(0xFFE5E7EB),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    } else {
                        val primaryEpThumb = episode.thumbnailUrl?.takeIf { it.isNotBlank() && !epThumbFailed }
                        val fallbackThumb = fallbackShowBackdrop?.takeIf { it.isNotBlank() && !backdropFallbackFailed }
                        val activeThumb = primaryEpThumb ?: fallbackThumb
                        if (activeThumb != null) {
                            key(activeThumb) {
                                ResilientCardImage(
                                    url = activeThumb,
                                    contentDescription = episode.title,
                                    tvWidthPx = 500,
                                    tvHeightPx = 281,
                                    contentScale = ContentScale.Crop,
                                    onFinalError = {
                                        if (primaryEpThumb != null && activeThumb == primaryEpThumb) {
                                            epThumbFailed = true
                                        } else {
                                            backdropFallbackFailed = true
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        } else {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = CouchColors.TextMuted,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }

                        if (!isWatched && progress != null && !progress.completed && progress.positionMs > 5_000L) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .background(Color.White.copy(alpha = 0.25f)),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(progress.progressFraction())
                                        .height(3.dp)
                                        .background(LocalAndromedaAccent.current.primary),
                                )
                            }
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "${episode.episode}.",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = CouchColors.TextMuted,
                        )
                        Text(
                            text = localizedEpisodeTitle(episode.episode, episode.title, strings),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isUnreleased) CouchColors.TextSecondary else CouchColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isWatched) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = strings.badgeWatched,
                                tint = CouchColors.WatchedEmerald,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    if (isUnreleased && unreleasedBadgeText.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0x28FFFFFF))
                                .border(0.75.dp, Color(0x38FFFFFF), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = if (parsedAirDate != null) Icons.Rounded.CalendarMonth else Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = Color(0xFFE5E7EB),
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = unreleasedBadgeText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color(0xFFE5E7EB),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (episode.overview.isNotBlank()) {
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = episode.overview,
                            style = MaterialTheme.typography.bodyMedium,
                            color = CouchColors.TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StreamPickerModal(
    title: String,
    streams: List<StreamSource>,
    loading: Boolean,
    preferredQuality: String = "1080p",
    preferredLanguage: String = "en",
    onSelect: (StreamSource) -> Unit,
    onClose: () -> Unit,
    returnFocusRequester: FocusRequester? = null,
) {
    val strings = LocalAppStrings.current
    val accent = LocalAndromedaAccent.current
    val closeFocus = remember { FocusRequester() }
    val firstStreamFocus = remember { FocusRequester() }
    val serverGroups = remember(streams, preferredLanguage) {
        StreamMetadataParser.groupStreamsByServer(streams, preferredLanguage = preferredLanguage)
    }
    val qualityTiers = remember(serverGroups) {
        val tiers = listOf("4K", "1080p", "720p", "480p").filter { q ->
            serverGroups.any { g -> g.availableQualities.any { it.equals(q, ignoreCase = true) } }
        }
        if (tiers.size > 1) listOf("ALL") + tiers else emptyList()
    }
    var selectedQualityFilter by remember(streams) {
        val def = preferredQuality.takeIf { q ->
            qualityTiers.any { it.equals(q, ignoreCase = true) }
        } ?: "ALL"
        mutableStateOf(def)
    }
    val filteredGroups = remember(serverGroups, selectedQualityFilter) {
        if (selectedQualityFilter == "ALL") serverGroups
        else serverGroups.filter { g ->
            g.availableQualities.any { it.equals(selectedQualityFilter, ignoreCase = true) }
        }.ifEmpty { serverGroups }
    }
    val initialTarget = if (!loading && filteredGroups.isNotEmpty()) firstStreamFocus else closeFocus

    TvDialogWrapper(
        onDismissRequest = onClose,
        overlayId = "detail_stream_picker",
        returnFocusRequester = returnFocusRequester,
    ) {
    TvModalFocusEffect(initialTarget, key = "${loading}_${filteredGroups.size}")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xC8000000)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(640.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(CouchColors.BgDeep)
                .border(1.dp, accent.border.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
                .padding(24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.serversBtn, style = MaterialTheme.typography.titleLarge, color = Color.White)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CouchColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TvIconCircleButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = strings.closeBtn,
                    onClick = onClose,
                    sizeDp = 34,
                    modifier = Modifier.focusRequester(closeFocus),
                )
            }
            if (!loading && qualityTiers.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    qualityTiers.forEach { tier ->
                        val active = selectedQualityFilter.equals(tier, ignoreCase = true)
                        val count = if (tier == "ALL") serverGroups.size else serverGroups.count { g ->
                            g.availableQualities.any { it.equals(tier, ignoreCase = true) }
                        }
                        val label = if (tier == "ALL") {
                            if (strings.isFrench) "Toutes ($count)" else "All ($count)"
                        } else {
                            "$tier ($count)"
                        }
                        FocusableSurface(
                            onClick = { selectedQualityFilter = tier },
                            shape = RoundedCornerShape(999.dp),
                            containerColor = if (active) accent.primary else CouchColors.SurfaceDark,
                            focusedContainerColor = accent.primary,
                            scaleOnFocus = 1.03f,
                            contentAlignment = Alignment.Center,
                        ) { highlighted ->
                            Text(
                                text = label,
                                color = if (active || highlighted) accent.onPrimary else CouchColors.TextSecondary,
                                fontSize = 12.sp,
                                lineHeight = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = Color(0x14FFFFFF))
            Spacer(Modifier.height(14.dp))

            when {
                loading -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = accent.primary,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(28.dp),
                    )
                }
                streams.isEmpty() -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        strings.detailNoServersFound,
                        style = MaterialTheme.typography.bodyLarge,
                        color = CouchColors.TextSecondary,
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(
                            items = filteredGroups,
                            key = { it.groupKey },
                            contentType = { "stream_server" },
                        ) { group ->
                            val isFirst = group.groupKey == filteredGroups.firstOrNull()?.groupKey
                            val qualityHint = if (selectedQualityFilter == "ALL") preferredQuality else selectedQualityFilter
                            val chosen = group.bestVariantFor(qualityHint)
                            FocusableSurface(
                                onClick = { onSelect(chosen) },
                                modifier = if (isFirst) Modifier.focusRequester(firstStreamFocus) else Modifier,
                                shape = RoundedCornerShape(14.dp),
                                containerColor = CouchColors.SurfaceDark,
                                focusedContainerColor = accent.primary,
                                scaleOnFocus = 1.02f,
                                contentAlignment = Alignment.CenterStart,
                            ) { highlighted ->
                                val fg = if (highlighted) accent.onPrimary else CouchColors.TextPrimary
                                val subFg = if (highlighted) accent.onPrimary.copy(alpha = 0.78f) else CouchColors.TextSecondary
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = group.displayName,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = fg,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (group.isCached) TagChip(strings.streamInstantTag, highlighted)
                                        if (group.audioLanguage.isNotBlank()) TagChip(group.audioLanguage, highlighted)
                                        if (group.audioChannels.isNotBlank()) TagChip(group.audioChannels, highlighted)
                                        if (group.hdrTag.isNotBlank()) TagChip(group.hdrTag, highlighted)
                                        if (chosen.sizeTag.isNotBlank()) TagChip(chosen.sizeTag, highlighted)
                                        if (group.forcedSubtitlesLabel.isNotBlank()) {
                                            TagChip(group.forcedSubtitlesLabel, highlighted)
                                        } else if (group.hasSubtitles) {
                                            TagChip(strings.streamSubtitlesTag, highlighted)
                                        }
                                    }
                                    val subMeta = buildList {
                                        add("${strings.streamQualitiesPrefix} ${group.availableQualities.joinToString(", ")}")
                                        if (!group.isCached && group.seeders != null) add("${group.seeders} ${strings.streamSeedersSuffix}")
                                    }.joinToString("  ·  ")
                                    if (subMeta.isNotBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = subMeta,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = subFg,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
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
}

@Composable
private fun TagChip(text: String, highlighted: Boolean) {
    val _unused = highlighted
    val (tone, mark) = inferStreamTagStyle(text)
    AndromedaTag(
        text = text,
        tone = tone,
        mark = mark,
        compact = true,
        tilted = false,
    )
}

@Composable
private fun MultiSourceRatingsStrip(
    multiRatings: MultiSourceRatings?,
    fallbackTmdbRating: Double?,
) {
    val imdb = multiRatings?.imdbScore
    val rtCritics = multiRatings?.rtCritics
    val rtAudience = multiRatings?.rtAudience
    val metacritic = multiRatings?.metacriticScore
    val tmdb = multiRatings?.tmdbScore ?: fallbackTmdbRating?.takeIf { it > 0.0 }
    val hasAny = imdb != null || rtCritics != null || rtAudience != null || metacritic != null || tmdb != null

    // Fixed 24.dp height prevents layout shift when multi-source ratings arrive asynchronously
    Row(
        modifier = Modifier.height(24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!hasAny) return@Row

        if (imdb != null) {
            RatingBadgePill(
                tag = "IMDb",
                value = formatOneDecimal(imdb),
                tagBg = Color(0xFFF5C518),
                tagFg = Color(0xFF121212),
            )
        }
        if (rtCritics != null) {
            val isFresh = rtCritics >= 60
            RatingBadgePill(
                tag = if (isFresh) "🍅 RT" else "🤢 RT",
                value = "$rtCritics%",
                tagBg = if (isFresh) Color(0xFFFA320A) else Color(0xFF5D9E3E),
                tagFg = Color.White,
            )
        }
        if (rtAudience != null && rtCritics == null) {
            RatingBadgePill(
                tag = "🍿",
                value = "$rtAudience%",
                tagBg = Color(0xFF3A3D4D),
                tagFg = Color.White,
            )
        }
        if (metacritic != null) {
            val mcColor = when {
                metacritic >= 61 -> Color(0xFF66CC33)
                metacritic >= 40 -> Color(0xFFFFCC33)
                else -> Color(0xFFFF3B30)
            }
            RatingBadgePill(
                tag = "MC",
                value = metacritic.toString(),
                tagBg = mcColor,
                tagFg = Color(0xFF111111),
            )
        }
        if (tmdb != null && (imdb != null || rtCritics != null || metacritic != null)) {
            RatingBadgePill(
                tag = "TMDB",
                value = formatOneDecimal(tmdb),
                tagBg = Color(0xFF01B4E4),
                tagFg = CouchColors.BgDeep,
            )
        }
    }
}

@Composable
private fun RatingBadgePill(
    tag: String,
    value: String,
    tagBg: Color,
    tagFg: Color,
) {
    Row(
        modifier = Modifier
            .height(22.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xB8121215))
            .border(0.75.dp, Color(0x28FFFFFF), RoundedCornerShape(6.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .background(tagBg)
                .padding(horizontal = 6.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = tag,
                color = tagFg,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
        }
        Text(
            text = value,
            color = CouchColors.TextPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp),
        )
    }
}

private fun formatOneDecimal(value: Double): String {
    val tenths = kotlin.math.round(value * 10.0).toInt()
    val whole = tenths / 10
    val frac = kotlin.math.abs(tenths % 10)
    return "$whole.$frac"
}

@Composable
private fun DetailTabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isTv = LocalIsTvDevice.current
    FocusableSurface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        containerColor = Color.Transparent,
        focusedContainerColor = Color(0x1EFFFFFF),
        scaleOnFocus = if (isTv) 1.05f else 1.04f,
        contentAlignment = Alignment.Center,
    ) { focused ->
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (selected || focused) CouchColors.TextPrimary else CouchColors.TextSecondary,
            )
            Spacer(Modifier.height(5.dp))
            Box(
                modifier = Modifier
                    .width(if (selected) 40.dp else 0.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(if (selected) LocalAndromedaAccent.current.primary else Color.Transparent),
            )
        }
    }
}

@Composable
private fun MovieCollectionSection(
    collection: MovieCollectionInfo,
    currentItem: MediaItem,
    onSelectItem: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val axisLock = LocalDesktopScrollAxisLock.current
    val listState = rememberLazyListState()
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = collection.name,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = CouchColors.TextPrimary,
            modifier = Modifier.padding(horizontal = 48.dp, vertical = 8.dp),
        )
        dev.couchplay.shared.ui.components.ProvideTvPivotRowBringIntoViewSpec {
        LazyRow(
            state = listState,
            userScrollEnabled = !axisLock.enabled,
            contentPadding = PaddingValues(horizontal = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fluidHorizontalWheelScroll(listState, axisLock),
        ) {
            items(
                count = collection.parts.size,
                key = { idx -> "col_${collection.parts[idx].tmdbId ?: collection.parts[idx].id}" },
            ) { idx ->
                val part = collection.parts[idx]
                val isCurrent = (part.tmdbId != null && part.tmdbId == currentItem.tmdbId) ||
                    part.canonicalKey() == currentItem.canonicalKey()
                Column(modifier = Modifier.width(164.dp)) {
                    FocusableSurface(
                        onClick = { if (!isCurrent) onSelectItem(part) },
                        shape = RoundedCornerShape(12.dp),
                        containerColor = CouchColors.SurfaceDark,
                        focusedContainerColor = CouchColors.SurfaceElevated,
                        scaleOnFocus = 1.04f,
                        recomposeContentOnFocus = false,
                        modifier = Modifier
                            .width(164.dp)
                            .height(246.dp),
                    ) {
                        val poster = part.posterUrl
                        if (!poster.isNullOrBlank()) {
                            ResilientCardImage(
                                url = poster,
                                contentDescription = part.title,
                                tvWidthPx = 328,
                                tvHeightPx = 492,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = part.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CouchColors.TextSecondary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(
                        text = if (isCurrent) {
                            strings.detailCollectionYouAreHere
                        } else {
                            "${strings.detailCollectionFilmPrefix} ${idx + 1}"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (isCurrent) CouchColors.TextPrimary else CouchColors.TextMuted,
                        maxLines = 1,
                    )
                    if (isCurrent) {
                        Spacer(Modifier.height(2.dp))
                        Box(
                            modifier = Modifier
                                .width(58.dp)
                                .height(2.dp)
                                .background(LocalAndromedaAccent.current.primary),
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun SimilarTitlesSection(
    title: String,
    items: List<MediaItem>,
    onSelectItem: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val axisLock = LocalDesktopScrollAxisLock.current
    val listState = rememberLazyListState()
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = CouchColors.TextPrimary,
            modifier = Modifier.padding(horizontal = 48.dp, vertical = 8.dp),
        )
        dev.couchplay.shared.ui.components.ProvideTvPivotRowBringIntoViewSpec {
        LazyRow(
            state = listState,
            userScrollEnabled = !axisLock.enabled,
            contentPadding = PaddingValues(horizontal = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fluidHorizontalWheelScroll(listState, axisLock),
        ) {
            items(
                items = items,
                key = { "${it.type}:${it.tmdbId ?: it.canonicalKey()}" },
            ) { sim ->
                FocusableSurface(
                    onClick = { onSelectItem(sim) },
                    shape = RoundedCornerShape(10.dp),
                    containerColor = CouchColors.SurfaceDark,
                    focusedContainerColor = CouchColors.SurfaceElevated,
                    scaleOnFocus = 1.05f,
                    recomposeContentOnFocus = false,
                    modifier = Modifier
                        .width(136.dp)
                        .height(204.dp),
                ) {
                    val poster = sim.posterUrl
                    if (!poster.isNullOrBlank()) {
                        ResilientCardImage(
                            url = poster,
                            contentDescription = sim.title,
                            tvWidthPx = 272,
                            tvHeightPx = 408,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = sim.title,
                                style = MaterialTheme.typography.bodySmall,
                                color = CouchColors.TextMuted,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(10.dp),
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
private fun CastCircleCard(
    member: CastMember,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FocusableSurface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        containerColor = Color.Transparent,
        focusedContainerColor = Color(0x1EFFFFFF),
        scaleOnFocus = 1.05f,
        recomposeContentOnFocus = false,
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(78.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF28282F))
                    .border(
                        width = if (member.isDirectorOrCreator) 1.5.dp else 0.75.dp,
                        color = if (member.isDirectorOrCreator) Color(0xB8F5C518) else Color(0x28FFFFFF),
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                val url = member.profileUrl
                var imageFailed by remember(url) { mutableStateOf(false) }
                if (!url.isNullOrBlank() && !imageFailed) {
                    val model = rememberOptimizedImageModel(url, tvWidthPx = 185, tvHeightPx = 185)
                    AsyncImage(
                        model = model,
                        contentDescription = member.name,
                        contentScale = ContentScale.Crop,
                        onError = { imageFailed = true },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = member.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = CouchColors.TextSecondary,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = member.name,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = CouchColors.TextPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (member.role.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = member.role,
                    fontSize = 11.sp,
                    color = if (member.isDirectorOrCreator) Color(0xFFE5C158) else CouchColors.TextMuted,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Zero-blink dual-layer auto-rotating Movie Details hero backdrop matching the Home main
 * carousel's 7.5s cadence and 280ms opacity crossfade:
 * - Always starts immediately on [primaryArtUrl] (zero delay initial paint).
 * - Fetches movie-only stills in the background and ignores stale callbacks after `movieKey` changes.
 * - Preloads incoming still before crossfading so transitions never flash black or flicker.
 * - Keeps foreground UI stationary and NEVER starts a timer when only 1 backdrop is available,
 *   when [isMovie] is false, or while [isPaused] is true.
 */
@Composable
private fun DetailRotatingHeroBackdrop(
    movieKey: String,
    isMovie: Boolean,
    primaryArtUrl: String?,
    loadBackdrops: suspend () -> List<String>,
    isPaused: Boolean,
    contentDescription: String,
    onPrimaryLoaded: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val platformContext = LocalPlatformContext.current
    val isTv = LocalIsTvDevice.current
    val reduceAnimations = LocalReduceAnimations.current
    val windowActive = LocalAppWindowActive.current
    val backdropWidth = dev.couchplay.shared.platform.homeBackdropWidthPx()
    val backdropHeight = backdropWidth * 9 / 16

    var backdropPool by remember(movieKey, primaryArtUrl) {
        mutableStateOf(listOfNotNull(primaryArtUrl?.takeIf { it.isNotBlank() }))
    }
    var currentIndex by remember(movieKey, primaryArtUrl) { mutableIntStateOf(0) }
    var activeSlot by remember(movieKey, primaryArtUrl) { mutableIntStateOf(0) }
    var slot0Url by remember(movieKey, primaryArtUrl) { mutableStateOf(primaryArtUrl) }
    var slot1Url by remember(movieKey, primaryArtUrl) { mutableStateOf<String?>(null) }
    var transitioning by remember(movieKey, primaryArtUrl) { mutableStateOf(false) }
    val incomingAlpha = remember(movieKey, primaryArtUrl) { Animatable(0f) }

    var pendingSlot by remember(movieKey) { mutableIntStateOf(-1) }
    var pendingUrl by remember(movieKey) { mutableStateOf<String?>(null) }
    var pendingReadyGate by remember(movieKey) { mutableStateOf<CompletableDeferred<Boolean>?>(null) }

    LaunchedEffect(movieKey, isMovie, primaryArtUrl) {
        if (!isMovie) return@LaunchedEffect
        val fetched = runCatching { loadBackdrops() }.getOrDefault(emptyList())
            .filter { it.isNotBlank() }
            .distinct()
        if (fetched.size > 1) {
            backdropPool = fetched
        }
    }

    LaunchedEffect(movieKey, isMovie, backdropPool, isPaused, windowActive, reduceAnimations, isTv, platformContext) {
        if (!isMovie || backdropPool.size <= 1 || isPaused || !windowActive) return@LaunchedEffect
        while (true) {
            delay(7_500L)
            val nextIdx = (currentIndex + 1) % backdropPool.size
            val nextUrl = backdropPool[nextIdx]
            val currentUrl = if (activeSlot == 0) slot0Url else slot1Url
            if (nextUrl == currentUrl) {
                currentIndex = nextIdx
                continue
            }

            // Preload next still off-main-thread before revealing top layer (matching exact cache size)
            val preloaded = preloadOptimizedImage(
                platformContext,
                nextUrl,
                tvWidthPx = backdropWidth,
                tvHeightPx = backdropHeight,
                isTv = isTv,
            )
            if (!preloaded) {
                currentIndex = nextIdx
                continue
            }

            val incomingSlot = 1 - activeSlot
            val readyGate = CompletableDeferred<Boolean>()
            val alreadyLoadedInSlot = (if (incomingSlot == 0) slot0Url else slot1Url) == nextUrl
            if (!alreadyLoadedInSlot) {
                pendingSlot = incomingSlot
                pendingUrl = nextUrl
                pendingReadyGate = readyGate
                incomingAlpha.snapTo(0f)
                transitioning = true
                if (incomingSlot == 0) slot0Url = nextUrl else slot1Url = nextUrl
                val ready = withTimeoutOrNull(600L) { readyGate.await() } ?: false
                if (!ready) {
                    transitioning = false
                    incomingAlpha.snapTo(0f)
                    currentIndex = nextIdx
                    continue
                }
            } else {
                incomingAlpha.snapTo(0f)
                transitioning = true
            }

            if (reduceAnimations) {
                incomingAlpha.snapTo(1f)
            } else {
                incomingAlpha.animateTo(1f, animationSpec = tween(durationMillis = 280))
            }

            activeSlot = incomingSlot
            transitioning = false
            incomingAlpha.snapTo(0f)
            currentIndex = nextIdx
        }
    }

    val model0 = rememberOptimizedImageModel(slot0Url, tvWidthPx = backdropWidth, tvHeightPx = backdropHeight)
    val model1 = rememberOptimizedImageModel(slot1Url, tvWidthPx = backdropWidth, tvHeightPx = backdropHeight)
    val cropAlignment = remember { BiasAlignment(horizontalBias = 0f, verticalBias = -0.6f) }

    Box(modifier = modifier) {
        val slot0IsTop = if (transitioning) activeSlot != 0 else activeSlot == 0
        if (model0 != null) {
            AsyncImage(
                model = model0,
                contentDescription = if (activeSlot == 0) contentDescription else null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Medium,
                alignment = cropAlignment,
                onSuccess = {
                    if (slot0Url == primaryArtUrl) onPrimaryLoaded()
                    if (pendingSlot == 0 && pendingUrl == slot0Url) pendingReadyGate?.complete(true)
                },
                onError = {
                    if (slot0Url == primaryArtUrl) onPrimaryLoaded()
                    if (pendingSlot == 0 && pendingUrl == slot0Url) pendingReadyGate?.complete(false)
                },
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(if (slot0IsTop) 1f else 0f)
                    .graphicsLayer {
                        alpha = when {
                            activeSlot == 0 -> 1f
                            transitioning -> incomingAlpha.value
                            else -> 0f
                        }
                    },
            )
        }
        val slot1IsTop = if (transitioning) activeSlot != 1 else activeSlot == 1
        if (model1 != null) {
            AsyncImage(
                model = model1,
                contentDescription = if (activeSlot == 1) contentDescription else null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Medium,
                alignment = cropAlignment,
                onSuccess = {
                    if (pendingSlot == 1 && pendingUrl == slot1Url) pendingReadyGate?.complete(true)
                },
                onError = {
                    if (pendingSlot == 1 && pendingUrl == slot1Url) pendingReadyGate?.complete(false)
                },
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(if (slot1IsTop) 1f else 0f)
                    .graphicsLayer {
                        alpha = when {
                            activeSlot == 1 -> 1f
                            transitioning -> incomingAlpha.value
                            else -> 0f
                        }
                    },
            )
        }
    }
}
