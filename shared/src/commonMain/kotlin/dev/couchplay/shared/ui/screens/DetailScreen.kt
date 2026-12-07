package dev.couchplay.shared.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircleOutline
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.couchplay.shared.data.sources.StreamMetadataParser
import dev.couchplay.shared.model.Episode
import dev.couchplay.shared.model.MediaDetail
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.StreamSource
import dev.couchplay.shared.model.WatchProgress
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.components.FocusableSurface
import dev.couchplay.shared.ui.components.LocalDesktopScrollAxisLock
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
import kotlinx.coroutines.launch

@Composable
fun DetailScreen(
    detail: MediaDetail,
    loading: Boolean,
    streams: List<StreamSource>,
    streamsLoading: Boolean,
    torBoxUnavailable: Boolean = false,
    preferredQuality: String = "1080p",
    getProgress: (String, Int, Int) -> WatchProgress?,
    onPlayPrimary: (season: Int, episode: Int, episodeTitle: String) -> Unit,
    onPlayTrailer: (youtubeId: String, title: String) -> Unit,
    onFetchStreams: (season: Int, episode: Int) -> Unit,
    onPickStream: (stream: StreamSource, season: Int, episode: Int, episodeTitle: String) -> Unit,
    onToggleWatched: (markWatched: Boolean, season: Int, episode: Int, episodeTitle: String) -> Unit = { _, _, _, _ -> },
    onBack: () -> Unit,
    topStartInset: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val item = detail.item
    var selectedSeasonNum by remember(detail.seasons) {
        mutableIntStateOf(detail.seasons.firstOrNull()?.number ?: 1)
    }
    var showStreamPicker by remember { mutableStateOf(false) }
    var pendingStreamSeason by remember { mutableIntStateOf(0) }
    var pendingStreamEpisode by remember { mutableIntStateOf(0) }
    var pendingStreamEpTitle by remember { mutableStateOf("") }
    var logoFailed by remember(item.logoUrl) { mutableStateOf(false) }

    val primaryFocus = remember { FocusRequester() }
    val serversBtnFocus = remember { FocusRequester() }
    val playbackReturnFocus = LocalPlaybackReturnFocus.current
    val detailListState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(item.canonicalKey()) {
        runCatching { detailListState.scrollToItem(0, 0) }
        runCatching { primaryFocus.requestFocus() }
    }

    val selectedSeason = detail.seasons.firstOrNull { it.number == selectedSeasonNum }
        ?: detail.seasons.firstOrNull()
    val firstEp = selectedSeason?.episodes?.firstOrNull()
    val primaryTrailer = detail.trailers.firstOrNull()
        ?: item.trailerYoutubeId?.let { dev.couchplay.shared.model.TrailerInfo(it, "${item.title} — Trailer") }

    val hasBelowFoldContent = detail.seasons.isNotEmpty() || (loading && item.type == MediaType.SERIES)

    // Progressive darkening strictly as the user scrolls down into Seasons / Episodes below the fold
    // (0f on initial load so the full 100vw x 100vh backdrop shines edge-to-edge with zero half-black split).
    val scrollDarkenAlpha by remember {
        derivedStateOf {
            if (detailListState.firstVisibleItemIndex > 0) {
                0.68f
            } else {
                (detailListState.firstVisibleItemScrollOffset / 340f).coerceIn(0f, 1f) * 0.68f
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CouchColors.BgVoid.copy(alpha = 0.16f))
                .background(leftReadabilityScrim)
                .background(edgeVignetteScrim)
                .drawBehind {
                    val darken = scrollDarkenAlpha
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
            item(key = "detail_hero") {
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
                            .widthIn(max = 640.dp),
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
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (detail.cast.isNotEmpty() || !detail.director.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            val credits = buildString {
                                detail.director?.takeIf { it.isNotBlank() }?.let { append("Directed by $it") }
                                if (detail.cast.isNotEmpty()) {
                                    if (isNotEmpty()) append("  ·  ")
                                    append("Starring ${detail.cast.take(4).joinToString(", ")}")
                                }
                            }
                            Text(
                                text = credits,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CouchColors.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Spacer(Modifier.height(18.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.onFocusChanged { state ->
                                if (state.hasFocus &&
                                    (detailListState.firstVisibleItemIndex > 0 || detailListState.firstVisibleItemScrollOffset > 0)
                                ) {
                                    scope.launch { detailListState.scrollToItem(0, 0) }
                                }
                            },
                        ) {
                            val playS = if (item.type == MediaType.SERIES) firstEp?.season ?: 1 else 0
                            val playE = if (item.type == MediaType.SERIES) firstEp?.episode ?: 1 else 0
                            val playEpTitle = firstEp?.title ?: ""
                            val saved = getProgress(item.canonicalKey(), playS, playE)
                            val primaryLabel = when {
                                saved != null && !saved.completed && saved.positionMs > 5_000L ->
                                    if (item.type == MediaType.SERIES) "Resume S$playS E$playE" else "Resume"
                                item.type == MediaType.SERIES && firstEp != null -> "Play S${firstEp.season} E${firstEp.episode}"
                                else -> "Play"
                            }

                            if (item.isUnreleased && primaryTrailer != null) {
                                TvActionButton(
                                    label = "Watch Trailer",
                                    primary = true,
                                    leadingIcon = Icons.Rounded.PlayCircleOutline,
                                    onClick = { onPlayTrailer(primaryTrailer.youtubeId, "${item.title} — ${primaryTrailer.title}") },
                                    modifier = Modifier.focusRequester(primaryFocus),
                                )
                                TvActionButton(
                                    label = "Check Servers",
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
                                        label = if (item.isUnreleased) "Check Servers" else primaryLabel,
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
                                        label = "Trailer",
                                        primary = false,
                                        leadingIcon = Icons.Rounded.PlayCircleOutline,
                                        onClick = { onPlayTrailer(primaryTrailer.youtubeId, "${item.title} — ${primaryTrailer.title}") },
                                        modifier = if (torBoxUnavailable && !item.isUnreleased) Modifier.focusRequester(primaryFocus) else Modifier,
                                    )
                                }
                                TvActionButton(
                                    label = "Servers",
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
                                if (!item.isUnreleased) {
                                    val watchedIndex = LocalWatchedIndex.current
                                    val isWatched = watchedIndex.isWatched(item) || saved?.completed == true
                                    TvActionButton(
                                        label = if (isWatched) "Watched ✓" else "Mark Watched",
                                        primary = false,
                                        leadingIcon = Icons.Rounded.CheckCircle,
                                        onClick = {
                                            onToggleWatched(
                                                !isWatched,
                                                if (item.type == MediaType.SERIES) playS else 0,
                                                if (item.type == MediaType.SERIES) playE else 0,
                                                if (item.type == MediaType.SERIES) playEpTitle else "",
                                            )
                                        },
                                    )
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
                item(key = "seasons_bar") {
                    Column(modifier = Modifier.padding(horizontal = 48.dp, vertical = 12.dp)) {
                        Text("Episodes", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(12.dp))
                        val axisLock = LocalDesktopScrollAxisLock.current
                        val seasonListState = rememberLazyListState()
                        LazyRow(
                            state = seasonListState,
                            userScrollEnabled = !axisLock.enabled,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fluidHorizontalWheelScroll(seasonListState, axisLock),
                        ) {
                            items(detail.seasons, key = { it.number }) { s ->
                                TvActionButton(
                                    label = s.name,
                                    primary = s.number == selectedSeasonNum,
                                    compact = true,
                                    onClick = { selectedSeasonNum = s.number },
                                )
                            }
                        }
                    }
                }

                selectedSeason?.let { season ->
                    items(season.episodes, key = { it.id }) { ep ->
                        val epProg = getProgress(item.canonicalKey(), ep.season, ep.episode)
                        Box(modifier = Modifier.padding(horizontal = 48.dp, vertical = 5.dp)) {
                            EpisodeRow(
                                episode = ep,
                                progress = epProg,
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

        // Top-left floating circular Liquid Glass Back button
        TvIconCircleButton(
            icon = Icons.Rounded.ArrowBackIosNew,
            contentDescription = "Back",
            onClick = onBack,
            sizeDp = 40,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 32.dp + topStartInset, top = 16.dp),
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
private fun EpisodeRow(
    episode: Episode,
    progress: WatchProgress?,
    onPlay: () -> Unit,
    onPickStreams: () -> Unit,
) {
    val playbackReturnFocus = LocalPlaybackReturnFocus.current
    val epFocus = remember(episode.id) { FocusRequester() }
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
                .focusRequester(epFocus),
            shape = RoundedCornerShape(14.dp),
            containerColor = Color(0xDE14161F),
            focusedContainerColor = CouchColors.SurfaceElevated,
            border = BorderStroke(0.75.dp, Color(0x1CFFFFFF)),
            focusedBorder = BorderStroke(2.dp, CouchColors.FocusWhite),
            scaleOnFocus = 1.015f,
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

                    if (progress != null && !progress.completed && progress.positionMs > 5_000L) {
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
                            text = episode.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = CouchColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (progress?.completed == true) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Watched",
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
            contentDescription = "Select stream",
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
    onSelect: (StreamSource) -> Unit,
    onClose: () -> Unit,
    returnFocusRequester: FocusRequester? = null,
) {
    val closeFocus = remember { FocusRequester() }
    val firstStreamFocus = remember { FocusRequester() }
    val serverGroups = remember(streams) { StreamMetadataParser.groupStreamsByServer(streams) }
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
                    Text("Servers", style = MaterialTheme.typography.titleLarge)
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
                    contentDescription = "Close",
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
                        "No servers returned by active sources. Add a TorBox key, Stremio stream addon, or Jellyfin server in Settings → Sources.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = CouchColors.TextSecondary,
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(serverGroups, key = { it.groupKey }) { group ->
                            val isFirst = group.groupKey == serverGroups.firstOrNull()?.groupKey
                            val chosen = group.bestVariantFor("1080p")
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
                                        if (group.isCached) TagChip("Instant", highlighted)
                                        if (group.audioLanguage.isNotBlank()) TagChip(group.audioLanguage, highlighted)
                                        if (group.audioChannels.isNotBlank()) TagChip(group.audioChannels, highlighted)
                                        if (group.hdrTag.isNotBlank()) TagChip(group.hdrTag, highlighted)
                                        if (chosen.sizeTag.isNotBlank()) TagChip(chosen.sizeTag, highlighted)
                                        if (group.forcedSubtitlesLabel.isNotBlank()) {
                                            TagChip(group.forcedSubtitlesLabel, highlighted)
                                        } else if (group.hasSubtitles) {
                                            TagChip("Subtitles", highlighted)
                                        }
                                    }
                                    val subMeta = buildList {
                                        add("Qualities: ${group.availableQualities.joinToString(", ")}")
                                        if (!group.isCached && group.seeders != null) add("${group.seeders} seeders")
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
