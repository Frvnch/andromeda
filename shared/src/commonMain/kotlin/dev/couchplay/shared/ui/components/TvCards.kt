package dev.couchplay.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.data.sources.DiscoveryFeedProvider
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.WatchProgress
import dev.couchplay.shared.model.WatchedIndex
import dev.couchplay.shared.platform.formatOneDecimal
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors
import dev.couchplay.shared.ui.theme.LocalAndromedaAccent
import dev.seyfarth.tablericons.TablerIcons
import dev.seyfarth.tablericons.outlined.Check as TablerCheck

val LocalWatchedIndex = staticCompositionLocalOf { WatchedIndex.EMPTY }
val LocalCamOnlyKeys = androidx.compose.runtime.compositionLocalOf<Set<String>> { emptySet() }
val LocalResolvedRatings = androidx.compose.runtime.compositionLocalOf<Map<String, dev.couchplay.shared.model.MultiSourceRatings>> { emptyMap() }

fun Map<String, dev.couchplay.shared.model.MultiSourceRatings>.ratingsFor(
    item: MediaItem,
): dev.couchplay.shared.model.MultiSourceRatings? {
    if (isEmpty() || item.isLiveEvent) return null
    this[item.canonicalKey()]?.let { return it }
    item.imdbId?.takeIf { it.isNotBlank() }?.let { this[it]?.let { r -> return r } }
    item.tmdbId?.takeIf { it.isNotBlank() }?.let { this["tmdb:$it"]?.let { r -> return r } }
    return null
}

fun Set<String>.isCamOnlyItem(item: MediaItem): Boolean {
    if (isEmpty() || item.type != MediaType.MOVIE || item.isUnreleased || item.isLiveEvent) return false
    if (item.canonicalKey() in this) return true
    val imdb = item.imdbId?.takeIf { it.isNotBlank() }
    if (imdb != null && imdb in this) return true
    val tmdb = item.tmdbId?.takeIf { it.isNotBlank() }
    if (tmdb != null && "tmdb:$tmdb" in this) return true
    return false
}

private val CardBottomScrimBrush = Brush.verticalGradient(
    0.0f to Color.Transparent,
    0.65f to Color.Transparent,
    1.0f to Color(0x5A000000),
)

private val CardFallbackBrush = Brush.linearGradient(
    0.0f to CouchColors.SurfaceElevated,
    1.0f to CouchColors.BgDeep,
)

private val CwBottomScrimBrush = Brush.verticalGradient(
    0.0f to Color.Transparent,
    0.42f to Color(0x28000000),
    1.0f to Color(0xEB000000),
)

/**
 * SweetFox-inspired 16:9 Widescreen Cinema Media Card:
 * - Edge-to-edge 16:9 backdrop thumbnail (gracefully falls back to posterUrl if backdrop 404s)
 * - Clean rounded 12dp corners with subtle dark-amber badge in top-left for Unreleased / custom tags
 * - Crisp 2-line left-aligned metadata directly beneath: Title + `★ 8.2 · Series · 2026`
 */
@Composable
fun PosterCard(
    item: MediaItem,
    onClick: () -> Unit,
    onFocused: (MediaItem) -> Unit = {},
    onRemove: (() -> Unit)? = null,
    cardWidth: Dp? = 276.dp,
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    val isTv = LocalIsTvDevice.current
    val strings = LocalAppStrings.current
    val quickActions = LocalCardQuickActions.current
    val effectiveFocusRequester = focusRequester ?: if (isTv && quickActions != null) remember(item.id) { FocusRequester() } else null
    val focusedState = remember { mutableStateOf(false) }
    var backdropFailed by remember(item.id, item.backdropUrl) { mutableStateOf(false) }
    var posterFailed by remember(item.id, item.posterUrl) { mutableStateOf(false) }
    val watchStatus = dev.couchplay.shared.ui.components.LocalWatchStatus.current?.status(item)
    val isWatched = watchStatus == dev.couchplay.shared.model.WatchStatus.COMPLETED ||
        watchStatus == null && LocalWatchedIndex.current.isWatched(item)
    val isCamOnly = LocalCamOnlyKeys.current.isCamOnlyItem(item)

    val primaryUrl = if (!backdropFailed && !item.backdropUrl.isNullOrBlank()) {
        item.backdropUrl
    } else if (!posterFailed && !item.posterUrl.isNullOrBlank()) {
        item.posterUrl
    } else {
        null
    }
    val isPortraitFallback = primaryUrl != null && (
        backdropFailed ||
            item.backdropUrl.isNullOrBlank() ||
            (!item.posterUrl.isNullOrBlank() && primaryUrl == item.posterUrl)
    )
    if (isTv) {
        val context = coil3.compose.LocalPlatformContext.current
        androidx.compose.runtime.LaunchedEffect(primaryUrl, isPortraitFallback, context) {
            if (primaryUrl != null && !isPortraitFallback) {
                androidx.compose.runtime.snapshotFlow { focusedState.value }.collect { focused ->
                    if (focused) {
                        // Do not fetch large images for cards the remote scrolls past.
                        kotlinx.coroutines.delay(350L)
                        preloadOptimizedImage(context, primaryUrl, 1280, 720, isTv = true)
                    }
                }
            }
        }
    }

    val colModifier = if (cardWidth != null) modifier.width(cardWidth) else modifier.fillMaxWidth()

    Column(modifier = colModifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
        ) {
            FocusableSurface(
                onClick = onClick,
                onLongClick = if (isTv && quickActions != null) {
                    {
                        quickActions.open(
                            item = item,
                            returnFocusRequester = effectiveFocusRequester,
                            onRemoveFromCurrentlyWatching = onRemove,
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
                            onRemoveFromCurrentlyWatching = onRemove,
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
                containerColor = CouchColors.SurfaceDark,
                focusedContainerColor = CouchColors.SurfaceElevated,
                scaleOnFocus = if (isTv) 1.05f else 1.045f,
                recomposeContentOnFocus = false,
                onFocusedChange = { isF ->
                    focusedState.value = isF
                    if (isF) onFocused(item)
                },
            ) { _ ->
                Box(modifier = Modifier.fillMaxSize()) {
                    if (primaryUrl != null) {
                        if (isPortraitFallback) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(if (isTv) Modifier.background(CouchColors.SurfaceDark) else Modifier.background(CardFallbackBrush)),
                                contentAlignment = Alignment.Center,
                            ) {
                                ResilientCardImage(
                                    url = primaryUrl,
                                    contentDescription = item.title,
                                    tvWidthPx = 342,
                                    tvHeightPx = 513,
                                    contentScale = ContentScale.Fit,
                                    alignment = Alignment.Center,
                                    onFinalError = { posterFailed = true },
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .aspectRatio(2f / 3f, matchHeightConstraintsFirst = true),
                                )
                            }
                        } else {
                            ResilientCardImage(
                                url = primaryUrl,
                                contentDescription = item.title,
                                tvWidthPx = 560,
                                tvHeightPx = 315,
                                contentScale = ContentScale.Crop,
                                alignment = Alignment.Center,
                                onFinalError = { backdropFailed = true },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        // Subtle bottom shadow depth inside thumbnail (skipped on TV to avoid per-card alpha gradient overdraw)
                        if (!isTv) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(CardBottomScrimBrush),
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (isTv) Modifier.background(CouchColors.SurfaceDark) else Modifier.background(CardFallbackBrush))
                                .padding(16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = CouchColors.TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Top-left matte micro-tilt tag badge (deep saturated Parallax Pills style)
                    if (item.isNewSeason || item.isNewEpisode) {
                        AndromedaTag(
                            text = if (item.isNewEpisode) strings.badgeNewEpisode else strings.badgeNewSeason,
                            tone = if (item.isNewEpisode) AndromedaTagTone.TEAL else AndromedaTagTone.AMBER,
                            modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                            mark = AndromedaTagMark.CLAPPER,
                            compact = true,
                            tilted = true,
                        )
                    } else if (item.isUnreleased) {
                        AndromedaTag(
                            text = strings.badgeUnreleased,
                            tone = AndromedaTagTone.INDIGO,
                            modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                            mark = AndromedaTagMark.HOURGLASS,
                            compact = true,
                            tilted = true,
                        )
                    } else if (!item.badgeLabel.isNullOrBlank()) {
                        val (badgeTone, badgeMark) = inferCardBadgeStyle(item.badgeLabel)
                        AndromedaTag(
                            text = item.badgeLabel,
                            tone = badgeTone,
                            modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                            mark = badgeMark,
                            compact = true,
                            tilted = true,
                        )
                        if (isCamOnly && !item.badgeLabel.equals("CAM", ignoreCase = true)) {
                            AndromedaTag(
                                text = "CAM",
                                tone = AndromedaTagTone.TANGERINE,
                                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
                                mark = AndromedaTagMark.CLAPPER,
                                compact = true,
                                tilted = true,
                            )
                        }
                    } else if (isCamOnly) {
                        AndromedaTag(
                            text = "CAM",
                            tone = AndromedaTagTone.TANGERINE,
                            modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                            mark = AndromedaTagMark.CLAPPER,
                            compact = true,
                            tilted = true,
                        )
                    }

                    if (isWatched && !item.isUnreleased && !item.isNewEpisode && !item.isNewSeason && onRemove == null) {
                        WatchedCheckBadge(Modifier.align(Alignment.TopEnd).padding(8.dp))
                    } else if (!item.isUnreleased && !item.isNewEpisode && !item.isNewSeason) {
                        dev.couchplay.shared.ui.components.DynamicWatchBadge(watchStatus, Modifier.align(Alignment.TopEnd).padding(8.dp))
                    }
                }
            }

            if (onRemove != null && !isTv) {
                RemoveWatchingChipButton(
                    onClick = onRemove,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                )
            }
        }

        Spacer(Modifier.height(9.dp))
        PosterCardTitleText(title = item.title, focusedState = focusedState)
        Spacer(Modifier.height(3.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            val typeLabel = if (item.type == MediaType.SERIES) strings.mediaTypeTvShow else strings.mediaTypeMovie
            if (item.isUnreleased || item.isNewSeason || item.isNewEpisode) {
                val shortDt = item.releaseDate?.let { DiscoveryFeedProvider.formatShortDate(it, strings.isFrench) }
                Text(
                    text = when {
                        shortDt != null -> "${strings.outOnPrefix} $shortDt"
                        item.isNewSeason -> if (strings.isFrench) "À déterminer" else "TBD"
                        else -> strings.comingSoonLabel
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = when {
                        item.isNewEpisode -> Color(0xFF67E8F9)
                        item.isNewSeason -> Color(0xFFFBBF24)
                        else -> Color(0xFFA5B4FC)
                    },
                    maxLines = 1,
                )
                Text("·", style = MaterialTheme.typography.bodyMedium, color = CouchColors.TextMuted)
                Text(
                    text = typeLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CouchColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                val resolvedRating = LocalResolvedRatings.current.ratingsFor(item)?.let { it.imdbScore ?: it.tmdbScore } ?: item.rating
                if (resolvedRating != null && resolvedRating > 0.0) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = "Rating",
                        tint = CouchColors.TextSecondary,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = formatOneDecimal(resolvedRating),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = CouchColors.TextSecondary,
                    )
                    Text("·", style = MaterialTheme.typography.bodyMedium, color = CouchColors.TextMuted)
                }
                val tail = if (item.year != null) "$typeLabel · ${item.year}" else typeLabel
                Text(
                    text = tail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CouchColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Isolated 1-node leaf composable for the card title so D-pad focus changes update ONLY the title
 * highlight without recomposing [PosterCard], its [AsyncImage], badges, or the parent [LazyRow].
 */
@Composable
private fun PosterCardTitleText(
    title: String,
    focusedState: State<Boolean>,
) {
    val focused = focusedState.value
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.copy(
            fontSize = 14.5.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
        ),
        color = if (focused) CouchColors.FocusWhite else CouchColors.TextPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * Prominent frosted amber indicator for Hero Showcase & Detail Screen whenever a title is not yet released.
 */
@Composable
fun UnreleasedBadge(
    releaseDate: String?,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val label = if (!releaseDate.isNullOrBlank()) {
        "${strings.badgeUnreleased} · ${DiscoveryFeedProvider.formatShortDate(releaseDate, strings.isFrench)}"
    } else {
        "${strings.badgeUnreleased} · ${strings.comingSoonUpper}"
    }
    AndromedaTag(
        text = label,
        tone = AndromedaTagTone.INDIGO,
        modifier = modifier,
        mark = AndromedaTagMark.NONE,
        compact = false,
        tilted = false,
    )
}

@Composable
internal fun WatchedCheckBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(24.dp)
            .graphicsLayer {
                rotationZ = -2f
                shape = RoundedCornerShape(7.dp)
                clip = true
            }
            .background(AndromedaTagTone.EMERALD.bg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = TablerIcons.Outlined.TablerCheck,
            contentDescription = LocalAppStrings.current.badgeWatched,
            tint = AndromedaTagTone.EMERALD.fg,
            modifier = Modifier.size(14.dp),
        )
    }
}

/**
 * Deep matte Emerald indicator for Hero Showcase & Detail Screen whenever a title is watched.
 */
@Composable
fun WatchedBadge(
    modifier: Modifier = Modifier,
    watching: Boolean = false,
) {
    val strings = LocalAppStrings.current
    AndromedaTag(
        text = if (watching) strings.badgeWatching else strings.badgeWatchedUpper,
        tone = if (watching) AndromedaTagTone.TEAL else AndromedaTagTone.EMERALD,
        modifier = modifier,
        mark = AndromedaTagMark.EYE,
        compact = false,
        tilted = false,
    )
}

/**
 * Sleek circular glass remove button positioned cleanly in the top-right of Currently Watching cards.
 */
@Composable
fun RemoveWatchingChipButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val accent = LocalAndromedaAccent.current
    FocusableSurface(
        onClick = onClick,
        modifier = modifier.size(26.dp),
        shape = CircleShape,
        containerColor = Color(0xC40A0B0F),
        focusedContainerColor = accent.primary,
        scaleOnFocus = 1.12f,
        contentAlignment = Alignment.Center,
    ) { highlighted ->
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = strings.quickActionsRemoveCurrentlyWatching,
            tint = if (highlighted) accent.onPrimary else Color.White,
            modifier = Modifier.size(14.dp),
        )
    }
}

/**
 * 16:9 Apple TV+ Currently Watching Card (supports both local resume progress & Simkl-synced shows)
 * with graceful backdrop -> poster fallback and a top-right Remove button.
 */
@Composable
fun ContinueWatchingCard(
    progress: WatchProgress,
    onClick: () -> Unit,
    onRemove: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val remainMin = ((progress.durationMs - progress.positionMs).coerceAtLeast(0L) / 60_000L)
    val sub = buildString {
        if (progress.mediaType == MediaType.SERIES && progress.season > 0 && progress.episode > 0) {
            if (!progress.isRewatch && progress.positionMs == 0L && progress.durationMs == 0L) {
                append("${strings.simklPlayNextBtn} · ")
            }
            append("S${progress.season} E${progress.episode}")
            if (progress.episodeTitle.isNotBlank()) append(" · ${progress.episodeTitle}")
            if (remainMin > 0) {
                append(" · $remainMin${strings.timeRemainingShortSuffix}")
            } else if (progress.isRewatch && progress.positionMs <= 0L) {
                append(" · ${strings.rewatchStartLabel}")
            }
        } else if (remainMin > 0) {
            append("$remainMin${strings.timeRemainingSuffix}")
        } else if (progress.isRewatch && progress.positionMs <= 0L) {
            append(strings.rewatchStartLabel)
        } else {
            append(strings.resumeBtn)
        }
    }
    val mediaItem = remember(progress) {
        MediaItem(
            id = progress.canonicalId,
            sourceId = "continue_watching",
            type = progress.mediaType,
            title = progress.title,
            posterUrl = progress.posterUrl,
            backdropUrl = progress.backdropUrl,
            imdbId = progress.imdbId,
            tmdbId = progress.tmdbId,
        )
    }
    CurrentlyWatchingCard(
        title = progress.title,
        subtitle = sub,
        backdropUrl = progress.backdropUrl,
        posterUrl = progress.posterUrl,
        progressFraction = if (progress.positionMs > 0L && progress.durationMs > 0L) {
            progress.progressFraction()
        } else {
            null
        },
        badgeLabel = if (progress.isRewatch) strings.rewatchBadge else null,
        mediaItem = mediaItem,
        onClick = onClick,
        onRemove = onRemove,
        focusRequester = focusRequester,
        modifier = modifier,
    )
}

@Composable
fun CurrentlyWatchingCard(
    title: String,
    subtitle: String,
    backdropUrl: String?,
    posterUrl: String?,
    progressFraction: Float? = null,
    badgeLabel: String? = null,
    mediaItem: MediaItem? = null,
    onClick: () -> Unit,
    onRemove: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    val isTv = LocalIsTvDevice.current
    val strings = LocalAppStrings.current
    val quickActions = LocalCardQuickActions.current
    val effectiveFocusRequester = focusRequester ?: if (isTv && quickActions != null && mediaItem != null) remember(title) { FocusRequester() } else null
    var backdropFailed by remember(title, backdropUrl) { mutableStateOf(false) }
    var posterFailed by remember(title, posterUrl) { mutableStateOf(false) }
    val artUrl = when {
        !backdropFailed && !backdropUrl.isNullOrBlank() -> backdropUrl
        !posterFailed && !posterUrl.isNullOrBlank() -> posterUrl
        else -> null
    }
    val isPortraitFallback = artUrl != null && (
        backdropFailed ||
            backdropUrl.isNullOrBlank() ||
            (!posterUrl.isNullOrBlank() && artUrl == posterUrl)
    )

    Box(
        modifier = modifier
            .width(288.dp)
            .height(162.dp),
    ) {
        FocusableSurface(
            onClick = onClick,
            onLongClick = if (isTv && quickActions != null && mediaItem != null) {
                {
                    quickActions.open(
                        item = mediaItem,
                        returnFocusRequester = effectiveFocusRequester,
                        onRemoveFromCurrentlyWatching = onRemove,
                    )
                }
            } else {
                null
            },
            onSecondaryClick = if (!isTv && quickActions != null && mediaItem != null && !mediaItem.isLiveEvent) {
                { anchorPx ->
                    quickActions.open(
                        item = mediaItem,
                        returnFocusRequester = null,
                        onRemoveFromCurrentlyWatching = onRemove,
                        anchorPositionPx = anchorPx,
                    )
                }
            } else {
                null
            },
            modifier = Modifier
                .fillMaxSize()
                .then(if (effectiveFocusRequester != null) Modifier.focusRequester(effectiveFocusRequester) else Modifier),
            shape = RoundedCornerShape(14.dp),
            containerColor = CouchColors.SurfaceDark,
            focusedContainerColor = CouchColors.SurfaceElevated,
            scaleOnFocus = if (isTv) 1.045f else 1.045f,
            recomposeContentOnFocus = false,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (artUrl != null) {
                    if (isPortraitFallback) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (isTv) Modifier.background(CouchColors.SurfaceDark) else Modifier.background(CardFallbackBrush)),
                            contentAlignment = Alignment.Center,
                        ) {
                            ResilientCardImage(
                                url = artUrl,
                                contentDescription = title,
                                tvWidthPx = 342,
                                tvHeightPx = 513,
                                contentScale = ContentScale.Fit,
                                alignment = Alignment.Center,
                                onFinalError = { posterFailed = true },
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .aspectRatio(2f / 3f, matchHeightConstraintsFirst = true),
                            )
                        }
                    } else {
                        ResilientCardImage(
                            url = artUrl,
                            contentDescription = title,
                            tvWidthPx = 560,
                            tvHeightPx = 315,
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.Center,
                            onFinalError = { backdropFailed = true },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (isTv) Modifier.background(CouchColors.SurfaceDark) else Modifier.background(CardFallbackBrush)),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(CwBottomScrimBrush),
                )

                val effectiveCwBadge = badgeLabel?.takeIf { it.isNotBlank() }
                    ?: if (mediaItem != null && LocalCamOnlyKeys.current.isCamOnlyItem(mediaItem)) "CAM" else null
                if (!effectiveCwBadge.isNullOrBlank()) {
                    val isCaughtUp = effectiveCwBadge == dev.couchplay.shared.model.WatchStatus.CAUGHT_UP.label(strings.isFrench)
                    val isEpisodeBadge = effectiveCwBadge == strings.badgeNewEpisode ||
                        effectiveCwBadge == dev.couchplay.shared.model.WatchStatus.NEW_EPISODE.label(strings.isFrench)
                    val (badgeTone, badgeMark) = when {
                        isCaughtUp -> AndromedaTagTone.TEAL to AndromedaTagMark.DOUBLE_CHECK
                        isEpisodeBadge -> AndromedaTagTone.TEAL to AndromedaTagMark.CLAPPER
                        else -> inferCardBadgeStyle(effectiveCwBadge)
                    }
                    AndromedaTag(
                        text = effectiveCwBadge,
                        tone = badgeTone,
                        modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                        mark = badgeMark,
                        compact = true,
                        tilted = true,
                    )
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = CouchColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (badgeLabel == strings.badgeNewEpisode) Color(0xFF67E8F9) else CouchColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (progressFraction != null) {
                        Spacer(Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(1.5.dp))
                                .background(Color.White.copy(alpha = 0.24f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                                    .height(3.dp)
                                    .background(LocalAndromedaAccent.current.primary),
                            )
                        }
                    }
                }
            }
        }

        if (onRemove != null && !isTv) {
            RemoveWatchingChipButton(
                onClick = onRemove,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
            )
        }
    }
}

/**
 * Monochrome Apple TV+ Pill CTA with strict vertical & horizontal optical centering.
 */
internal val SecondaryActionBackground = Color(0xFF262328)
internal val SecondaryActionFocusedBackground = Color(0xFF484848)

@Composable
fun TvActionButton(
    label: String,
    primary: Boolean = false,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    trailingIconTint: Color? = null,
    compact: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAndromedaAccent.current
    val baseBg = if (primary) accent.primary else SecondaryActionBackground
    val focusBg = if (primary) lerp(accent.primary, accent.onPrimary, 0.14f) else SecondaryActionFocusedBackground

    FocusableSurface(
        onClick = onClick,
        modifier = modifier.height(if (compact) 36.dp else 44.dp),
        shape = RoundedCornerShape(if (compact) 11.dp else 14.dp),
        containerColor = baseBg,
        focusedContainerColor = focusBg,
        scaleOnFocus = 1f,
        contentAlignment = Alignment.Center,
    ) { _ ->
        val fg = if (primary) accent.onPrimary else CouchColors.TextPrimary
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = if (compact) 14.dp else 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(if (compact) 16.dp else 19.dp),
                )
                Spacer(Modifier.width(7.dp))
            }
            Text(
                text = label,
                style = if (compact) {
                    MaterialTheme.typography.labelMedium
                } else {
                    MaterialTheme.typography.labelLarge
                },
                color = fg,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            if (trailingIcon != null) {
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    tint = trailingIconTint ?: fg,
                    modifier = Modifier.size(if (compact) 15.dp else 17.dp),
                )
            }
        }
    }
}

@Composable
fun TvIconCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sizeDp: Int = 40,
) {
    val accent = LocalAndromedaAccent.current
    FocusableSurface(
        onClick = onClick,
        modifier = modifier.size(sizeDp.dp),
        shape = CircleShape,
        containerColor = Color(0xB3121215),
        focusedContainerColor = accent.primary,
        scaleOnFocus = 1.06f,
        contentAlignment = Alignment.Center,
    ) { highlighted ->
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (highlighted) accent.onPrimary else CouchColors.TextPrimary,
            modifier = Modifier.size((sizeDp * 0.48f).dp),
        )
    }
}

/**
 * Elastic Rubber Segment wrapper for compact Settings / Filter segmented rows (perfectly vertically centered).
 */
@Composable
fun <T> SegmentedPillRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    autoSelectOnFocus: Boolean = false,
    blockLeftAtStart: Boolean = false,
    blockRightAtEnd: Boolean = false,
    activeItemFocusRequester: FocusRequester? = null,
    downFocusRequester: FocusRequester? = null,
    onItemActivated: ((T) -> Unit)? = null,
) {
    val accent = LocalAndromedaAccent.current
    val segmentItems = remember(options) {
        options.map { RubberSegmentItem(value = it.first, label = it.second) }
    }
    RubberSegmentControl(
        items = segmentItems,
        selected = selected,
        onSelect = onSelect,
        modifier = modifier,
        height = 38.dp,
        cornerRadius = 16.dp,
        trackTint = Color(0xFF1B181D),
        thumbColor = accent.primary,
        activeContentColor = accent.onPrimary,
        inactiveContentColor = CouchColors.TextSecondary,
        horizontalItemPadding = 13.dp,
        autoSelectOnFocus = autoSelectOnFocus,
        blockLeftAtStart = blockLeftAtStart,
        blockRightAtEnd = blockRightAtEnd,
        activeItemFocusRequester = activeItemFocusRequester,
        downFocusRequester = downFocusRequester,
        onItemActivated = onItemActivated,
    )
}

/**
 * Authentic compact IMDb gold rating badge for Hero & Detail metadata lines.
 */
@Composable
fun ImdbRatingBadge(rating: Double) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(CouchColors.AccentStarlight)
                .padding(horizontal = 5.dp, vertical = 1.5.dp),
        ) {
            Text(
                text = "IMDb",
                color = Color(0xFF0A0B0F),
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.2).sp,
                lineHeight = 11.sp,
            )
        }
        Text(
            text = formatOneDecimal(rating),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = CouchColors.TextPrimary,
        )
    }
}
