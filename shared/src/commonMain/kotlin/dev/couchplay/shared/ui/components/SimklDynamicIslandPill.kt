package dev.couchplay.shared.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.couchplay.shared.data.simkl.SimklCandidate
import dev.couchplay.shared.model.Episode
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors
import dev.couchplay.shared.ui.theme.LocalAndromedaAccent

@Composable
fun SimklDynamicIslandPill(
    visible: Boolean,
    candidate: SimklCandidate?,
    countdownFraction: Float,
    confirmed: Boolean,
    confirmedMessage: String,
    onClickConfirm: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val reduceAnimations = LocalReduceAnimations.current
    val strings = LocalAppStrings.current
    AnimatedVisibility(
        visible = visible && candidate != null,
        enter = if (reduceAnimations) {
            EnterTransition.None
        } else {
            slideInHorizontally(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                initialOffsetX = { it + 60 },
            ) + fadeIn()
        },
        exit = if (reduceAnimations) {
            ExitTransition.None
        } else {
            slideOutHorizontally(targetOffsetX = { it + 60 }) + fadeOut()
        },
        modifier = modifier,
    ) {
        if (candidate == null) return@AnimatedVisibility
        val accent = if (confirmed) CouchColors.WatchedEmerald else CouchColors.AccentStarlight
        val targetSweep = if (confirmed) 360f else (countdownFraction.coerceIn(0f, 1f) * 360f)
        val sweep = if (reduceAnimations) {
            targetSweep
        } else {
            animateFloatAsState(
                targetValue = targetSweep,
                label = "simklRing",
            ).value
        }

        Row(
            modifier = Modifier
                .height(48.dp)
                .liquidGlassSurface(
                    shape = RoundedCornerShape(24.dp),
                    tint = Color(0xDC11131B),
                    highlighted = confirmed,
                    elevation = 16.dp,
                )
                .clickable(enabled = !confirmed, onClick = onClickConfirm)
                .padding(start = 9.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(modifier = Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.size(30.dp)) {
                    drawCircle(color = Color.White.copy(alpha = 0.12f))
                    drawArc(
                        color = accent,
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(1.5.dp.toPx(), 1.5.dp.toPx()),
                        size = Size(size.width - 3.dp.toPx(), size.height - 3.dp.toPx()),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
                Icon(
                    imageVector = if (confirmed) Icons.Rounded.Check else Icons.Rounded.Movie,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(15.dp),
                )
            }

            Column(modifier = Modifier.width(164.dp)) {
                Text(
                    text = if (confirmed) confirmedMessage else candidate.title,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (confirmed) strings.simklSyncedLabel else candidate.subtitleLabel(),
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.5.sp),
                    color = CouchColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.18f))
                    .border(0.75.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = if (confirmed) strings.badgeWatched else strings.detailMarkWatchedShort,
                    color = accent,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
fun AutoPlayNextOverlay(
    visible: Boolean,
    nextEpisode: Episode?,
    secondsRemaining: Int,
    totalSeconds: Int,
    onPlayNow: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceAnimations = LocalReduceAnimations.current
    val strings = LocalAppStrings.current
    val accent = LocalAndromedaAccent.current
    val playNowFocus = remember { FocusRequester() }
    LaunchedEffect(visible) {
        if (visible) runCatching { playNowFocus.requestFocus() }
    }

    AnimatedVisibility(
        visible = visible && nextEpisode != null,
        enter = if (reduceAnimations) EnterTransition.None else fadeIn(),
        exit = if (reduceAnimations) ExitTransition.None else fadeOut(),
        modifier = modifier,
    ) {
        if (nextEpisode == null) return@AnimatedVisibility
        FocusTrappedOverlay(
            overlayId = "player_autoplay_next",
            onDismissRequest = onCancel,
            dismissible = true,
            dismissOnClickOutside = false,
            useNativeTvDialog = false,
            blocksAppRoot = false,
        ) {
            TvModalFocusEffect(playNowFocus, key = nextEpisode.id)
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.BottomEnd,
            ) {
                Column(
                    modifier = Modifier
                        .padding(end = 36.dp, bottom = 36.dp)
                        .width(344.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xEE09090D))
                        .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(18.dp))
                        .padding(16.dp),
                ) {
            Text(
                text = "${strings.simklUpNextPrefix} ${secondsRemaining}S",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.0.sp,
                ),
                color = accent.primary,
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!nextEpisode.thumbnailUrl.isNullOrBlank()) {
                    val thumbModel = rememberOptimizedImageModel(
                        url = nextEpisode.thumbnailUrl,
                        tvWidthPx = 208,
                        tvHeightPx = 116,
                    )
                    AsyncImage(
                        model = thumbModel,
                        contentDescription = nextEpisode.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .width(104.dp)
                            .height(58.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(0.75.dp, Color(0x22FFFFFF), RoundedCornerShape(10.dp)),
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "S${nextEpisode.season} · E${nextEpisode.episode}",
                        style = MaterialTheme.typography.labelMedium,
                        color = CouchColors.TextMuted,
                    )
                    Text(
                        text = nextEpisode.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            val frac = if (totalSeconds > 0) {
                1f - (secondsRemaining.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
            } else {
                1f
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(Color.White.copy(alpha = 0.16f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(frac)
                        .height(3.dp)
                        .background(accent.primary),
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TvActionButton(
                    label = strings.simklPlayNextBtn,
                    primary = true,
                    leadingIcon = Icons.Rounded.PlayArrow,
                    compact = true,
                    onClick = onPlayNow,
                    modifier = Modifier.focusRequester(playNowFocus),
                )
                TvActionButton(
                    label = strings.cancelBtn,
                    primary = false,
                    compact = true,
                    onClick = onCancel,
                )
            }
                }
            }
        }
    }
}
