package dev.couchplay.shared.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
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
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.couchplay.shared.data.sources.AvailableLanguagesInfo
import dev.couchplay.shared.data.sources.StreamMetadataParser
import dev.couchplay.shared.model.Episode
import dev.couchplay.shared.model.EpisodeKey
import dev.couchplay.shared.model.MediaDetail
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.ShowProgressResolver
import dev.couchplay.shared.model.StreamSource
import dev.couchplay.shared.model.WatchProgress
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.components.FocusableSurface
import dev.couchplay.shared.ui.components.LocalDesktopScrollAxisLock
import dev.couchplay.shared.ui.components.LocalFocusTrapRegistry
import dev.couchplay.shared.ui.components.LocalIsTvDevice
import dev.couchplay.shared.ui.components.LocalPlaybackReturnFocus
import dev.couchplay.shared.ui.components.LocalWatchedIndex
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.TvDialogWrapper
import dev.couchplay.shared.ui.components.TvIconCircleButton
import dev.couchplay.shared.ui.components.TvModalFocusEffect
import dev.couchplay.shared.ui.components.fluidHorizontalWheelScroll
import dev.couchplay.shared.ui.components.liquidGlassSurface
import dev.couchplay.shared.ui.components.ResilientCardImage
import dev.couchplay.shared.ui.components.rememberOptimizedImageModel
import dev.couchplay.shared.ui.theme.CouchColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DetailScreen(
    detail: MediaDetail,
    loading: Boolean,
    streams: List<StreamSource>,
    streamsLoading: Boolean,
    torBoxUnavailable: Boolean = false,
    preferredQuality: String = "1080p",
    preferredLanguage: String = "en",
    availableLanguages: AvailableLanguagesInfo = AvailableLanguagesInfo(),
    allProgress: List<WatchProgress> = emptyList(),
    getProgress: (String, Int, Int) -> WatchProgress?,
    onPlayPrimary: (season: Int, episode: Int, episodeTitle: String) -> Unit,
    onPlayTrailer: (youtubeId: String, title: String) -> Unit,
    onFetchStreams: (season: Int, episode: Int) -> Unit,
    onPickStream: (stream: StreamSource, season: Int, episode: Int, episodeTitle: String) -> Unit,
    onToggleWatched: (markWatched: Boolean, season: Int, episode: Int, episodeTitle: String) -> Unit = { _, _, _, _ -> },
    onStartRewatch: () -> Unit = {},
    onOpenEpisodeRatings: () -> Unit = {},
    returnFocusTarget: String? = null,
    onConsumeReturnFocusTarget: () -> Unit = {},
    onBack: () -> Unit,
    topStartInset: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val isTv = LocalIsTvDevice.current
    val watchedIndex = LocalWatchedIndex.current
    val focusTrapRegistry = LocalFocusTrapRegistry.current
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val isOverlayBlocking = focusTrapRegistry.hasRootBlockingOverlay
    val item = detail.item

    val progressResolution = remember(detail, allProgress, watchedIndex) {
        ShowProgressResolver.resolve(
            detail = detail,
            allProgress = allProgress,
            watchedIndex = watchedIndex,
        )
    }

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
    var pendingStreamSeason by remember { mutableIntStateOf(0) }
    var pendingStreamEpisode by remember { mutableIntStateOf(0) }
    var pendingStreamEpTitle by remember { mutableStateOf("") }
    var logoFailed by remember(item.logoUrl) { mutableStateOf(false) }

    val primaryFocus = remember { FocusRequester() }
    val backBtnFocus = remember { FocusRequester() }
    val serversBtnFocus = remember { FocusRequester() }
    val ratingsBtnFocus = remember { FocusRequester() }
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

    val hasBelowFoldContent = detail.seasons.isNotEmpty() || (loading && item.type == MediaType.SERIES)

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
            (viewportHeight - 108.dp).coerceAtLeast(480.dp)
        } else {
            viewportHeight
        }

        // Global Full-Screen Fixed Backdrop (applies identically to BOTH macOS Desktop and Android TV):
        // Fills 100vw x 100vh with ContentScale.Crop anchored at center 20% (BiasAlignment(0f, -0.6f))
        // and sharp w1280 (TV) / full-res (Mac) artwork with zero blur filters.
        val art = item.backdropUrl ?: item.posterUrl
        val heroModel = rememberOptimizedImageModel(art, tvWidthPx = 1280, tvHeightPx = 720)
        if (heroModel != null) {
            AsyncImage(
                model = heroModel,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(horizontalBias = 0f, verticalBias = -0.6f),
                modifier = Modifier.fillMaxSize(),
            )
        }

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
                        val logoModel = rememberOptimizedImageModel(item.logoUrl, tvWidthPx = 480, tvHeightPx = 140)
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
                                modifier = Modifier.widthIn(max = 640.dp),
                            )
                            Spacer(Modifier.height(10.dp))
                        }

                        InlineHeroMetadata(
                            item = item,
                            isWatchedOverride = progressResolution.isFullyWatched,
                            availableLanguagesBadge = availableLanguages.badgeLabel,
                            hasVfq = availableLanguages.hasVfq,
                        )

                        if (item.overview.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = item.overview,
                                style = MaterialTheme.typography.bodyLarge,
                                color = CouchColors.TextSecondary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 640.dp),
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
                                    if (detail.seasons.isNotEmpty()) {
                                        down = activeSeasonFocus
                                    }
                                },
                        ) {
                            val playS = if (item.type == MediaType.SERIES) progressResolution.targetSeason else 0
                            val playE = if (item.type == MediaType.SERIES) progressResolution.targetEpisode else 0
                            val playEpTitle = if (item.type == MediaType.SERIES) progressResolution.targetEpisodeTitle else ""
                            val primaryLabel = progressResolution.primaryButtonLabel(item.type, strings.isFrench)

                            if (item.isUnreleased && primaryTrailer != null) {
                                TvActionButton(
                                    label = strings.watchTrailerBtn,
                                    primary = true,
                                    leadingIcon = Icons.Rounded.PlayCircleOutline,
                                    onClick = { onPlayTrailer(primaryTrailer.youtubeId, "${item.title} — ${primaryTrailer.title}") },
                                    modifier = Modifier.focusRequester(primaryFocus),
                                )
                                TvActionButton(
                                    label = strings.checkServersBtn,
                                    primary = false,
                                    leadingIcon = Icons.Rounded.Tune,
                                    onClick = {
                                        pendingStreamSeason = playS
                                        pendingStreamEpisode = playE
                                        pendingStreamEpTitle = playEpTitle
                                        onFetchStreams(playS, playE)
                                        showStreamPicker = true
                                    },
                                )
                            } else {
                                if (torBoxUnavailable && !item.isUnreleased) {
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
                                } else {
                                    TvActionButton(
                                        label = if (item.isUnreleased) strings.checkServersBtn else primaryLabel,
                                        primary = true,
                                        leadingIcon = Icons.Rounded.PlayArrow,
                                        onClick = {
                                            playbackReturnFocus.requester = primaryFocus
                                            onPlayPrimary(playS, playE, playEpTitle)
                                        },
                                        modifier = Modifier.focusRequester(primaryFocus),
                                    )
                                }
                                if (primaryTrailer != null) {
                                    TvActionButton(
                                        label = strings.heroTrailer,
                                        primary = false,
                                        leadingIcon = Icons.Rounded.PlayCircleOutline,
                                        onClick = { onPlayTrailer(primaryTrailer.youtubeId, "${item.title} — ${primaryTrailer.title}") },
                                        modifier = if (torBoxUnavailable && !item.isUnreleased) Modifier.focusRequester(primaryFocus) else Modifier,
                                    )
                                }
                                TvActionButton(
                                    label = strings.serversBtn,
                                    primary = false,
                                    leadingIcon = Icons.Rounded.Tune,
                                    modifier = Modifier
                                        .focusRequester(serversBtnFocus)
                                        .then(
                                            if (torBoxUnavailable && !item.isUnreleased && primaryTrailer == null) {
                                                Modifier.focusRequester(primaryFocus)
                                            } else {
                                                Modifier
                                            },
                                        ),
                                    onClick = {
                                        pendingStreamSeason = playS
                                        pendingStreamEpisode = playE
                                        pendingStreamEpTitle = playEpTitle
                                        onFetchStreams(playS, playE)
                                        showStreamPicker = true
                                    },
                                )
                                // TV Shows ONLY: dedicated Series Graph Episode Ratings heatmap button
                                if (item.type == MediaType.SERIES) {
                                    TvActionButton(
                                        label = strings.episodeRatingsActionBtn,
                                        primary = false,
                                        leadingIcon = Icons.Rounded.GridView,
                                        modifier = Modifier.focusRequester(ratingsBtnFocus),
                                        onClick = onOpenEpisodeRatings,
                                    )
                                }
                                // Watched status pill + Rewatch button beside Play / Trailer / Servers:
                                // - Android TV: manual "Mark Watched" pill is removed (episodes/movies auto-mark at 90%).
                                //   Only show a crisp green Watched badge when 100% watched.
                                // - Desktop: Movies retain manual toggle; TV Shows ONLY display the Watched badge
                                //   when 100% of aired episodes across all regular seasons are watched.
                                // - Whenever already watched and not yet in an active rewatch, offer a D-pad-focusable
                                //   "Rewatch" / "Revoir" button.
                                if (!item.isUnreleased) {
                                    val fullyWatched = progressResolution.isFullyWatched
                                    if (fullyWatched && !progressResolution.isRewatching) {
                                        TvActionButton(
                                            label = strings.rewatchBtn,
                                            primary = false,
                                            leadingIcon = Icons.Rounded.Replay,
                                            onClick = {
                                                userPickedSeason = false
                                                onStartRewatch()
                                            },
                                        )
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
                                        TvActionButton(
                                            label = if (fullyWatched) {
                                                "${strings.badgeWatched} ✓"
                                            } else {
                                                strings.detailMarkWatchedShort
                                            },
                                            primary = false,
                                            leadingIcon = Icons.Rounded.CheckCircle,
                                            onClick = {
                                                onToggleWatched(!fullyWatched, 0, 0, "")
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        if (torBoxUnavailable && !item.isUnreleased) {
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

            if (loading && detail.seasons.isEmpty() && item.type == MediaType.SERIES) {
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
                    Column(modifier = Modifier.padding(horizontal = 48.dp, vertical = 12.dp)) {
                        Text(strings.episodesTitle, style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(12.dp))
                        val axisLock = LocalDesktopScrollAxisLock.current
                        LazyRow(
                            state = seasonListState,
                            userScrollEnabled = !axisLock.enabled,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fluidHorizontalWheelScroll(seasonListState, axisLock)
                                .focusProperties {
                                    up = primaryFocus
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
                            epProg?.completed == true
                        Box(modifier = Modifier.padding(horizontal = 48.dp, vertical = 5.dp)) {
                            EpisodeRow(
                                episode = ep,
                                progress = epProg,
                                isWatched = epWatched,
                                firstEpisodeFocusRequester = if (isFirstEp) firstEpisodeFocus else null,
                                upFocusRequester = if (isFirstEp) activeSeasonFocus else null,
                                onPlay = { onPlayPrimary(ep.season, ep.episode, ep.title) },
                                onPickStreams = {
                                    pendingStreamSeason = ep.season
                                    pendingStreamEpisode = ep.episode
                                    pendingStreamEpTitle = ep.title
                                    onFetchStreams(ep.season, ep.episode)
                                    showStreamPicker = true
                                },
                            )
                        }
                    }
                }
            }
        }

        // Top-left floating circular Liquid Glass Back button with deterministic ArrowDown -> Play routing
        TvIconCircleButton(
            icon = Icons.Rounded.ArrowBackIosNew,
            contentDescription = strings.backBtn,
            onClick = onBack,
            sizeDp = 40,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 32.dp + topStartInset, top = 16.dp)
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
    Row(
        modifier = Modifier
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0x2430D158))
            .border(1.dp, Color(0x7030D158), RoundedCornerShape(22.dp))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = CouchColors.WatchedEmerald,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = strings.badgeWatched,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = CouchColors.WatchedEmerald,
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
    firstEpisodeFocusRequester: FocusRequester? = null,
    upFocusRequester: FocusRequester? = null,
    onPlay: () -> Unit,
    onPickStreams: () -> Unit,
) {
    val playbackReturnFocus = LocalPlaybackReturnFocus.current
    val strings = LocalAppStrings.current
    val epFocus = firstEpisodeFocusRequester ?: remember(episode.id) { FocusRequester() }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FocusableSurface(
            onClick = {
                playbackReturnFocus.requester = epFocus
                onPlay()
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
            containerColor = Color(0xDE14161F),
            focusedContainerColor = CouchColors.SurfaceElevated,
            border = BorderStroke(0.75.dp, Color(0x1CFFFFFF)),
            focusedBorder = BorderStroke(2.dp, CouchColors.FocusWhite),
            scaleOnFocus = 1.015f,
            recomposeContentOnFocus = false,
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(176.dp)
                        .height(99.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1A1D26)),
                ) {
                    val epThumbUrl = episode.thumbnailUrl
                    if (!epThumbUrl.isNullOrBlank()) {
                        ResilientCardImage(
                            url = epThumbUrl,
                            contentDescription = episode.title,
                            tvWidthPx = 360,
                            tvHeightPx = 202,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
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
                                    .background(Color.White),
                            )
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
                            color = CouchColors.TextPrimary,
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

        TvIconCircleButton(
            icon = Icons.Rounded.Tune,
            contentDescription = strings.detailSelectStreamDesc,
            onClick = onPickStreams,
            sizeDp = 38,
        )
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
    val closeFocus = remember { FocusRequester() }
    val firstStreamFocus = remember { FocusRequester() }
    val serverGroups = remember(streams, preferredLanguage) {
        StreamMetadataParser.groupStreamsByServer(streams, preferredLanguage = preferredLanguage)
    }
    val initialTarget = if (!loading && serverGroups.isNotEmpty()) firstStreamFocus else closeFocus

    TvDialogWrapper(
        onDismissRequest = onClose,
        overlayId = "detail_stream_picker",
        returnFocusRequester = returnFocusRequester,
    ) {
    TvModalFocusEffect(initialTarget, key = "${loading}_${serverGroups.size}")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(600.dp)
                .liquidGlassSurface(
                    shape = RoundedCornerShape(22.dp),
                    tint = Color(0xEA12141C),
                    elevation = 24.dp,
                )
                .padding(24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.serversBtn, style = MaterialTheme.typography.titleLarge)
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
                        color = Color.White.copy(alpha = 0.72f),
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(26.dp),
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
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(
                            items = serverGroups,
                            key = { it.groupKey },
                            contentType = { "stream_server" },
                        ) { group ->
                            val isFirst = group.groupKey == serverGroups.firstOrNull()?.groupKey
                            val chosen = group.bestVariantFor(preferredQuality)
                            FocusableSurface(
                                onClick = { onSelect(chosen) },
                                modifier = if (isFirst) Modifier.focusRequester(firstStreamFocus) else Modifier,
                                shape = RoundedCornerShape(14.dp),
                                containerColor = CouchColors.SurfaceDark,
                                focusedContainerColor = CouchColors.FocusWhite,
                                border = BorderStroke(0.75.dp, Color(0x14FFFFFF)),
                                focusedBorder = BorderStroke(2.dp, Color.White),
                                scaleOnFocus = 1.02f,
                                contentAlignment = Alignment.CenterStart,
                            ) { highlighted ->
                                val fg = if (highlighted) CouchColors.BgVoid else CouchColors.TextPrimary
                                val subFg = if (highlighted) CouchColors.BgVoid.copy(alpha = 0.7f) else CouchColors.TextSecondary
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
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (highlighted) CouchColors.BgVoid.copy(alpha = 0.14f) else Color(0x1FFFFFFF))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            color = if (highlighted) CouchColors.BgVoid else CouchColors.TextPrimary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
