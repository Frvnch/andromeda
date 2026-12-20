package dev.couchplay.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.couchplay.shared.ui.PlaybackLaunchStage
import dev.couchplay.shared.ui.PlaybackLaunchState
import dev.couchplay.shared.ui.i18n.AppStrings
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors

internal fun resolvePlaybackLaunchStatusText(
    state: PlaybackLaunchState,
    strings: AppStrings,
): String {
    if (state.stage != PlaybackLaunchStage.ERROR && !state.statusTextOverride.isNullOrBlank()) {
        return state.statusTextOverride
    }
    return when (state.stage) {
        PlaybackLaunchStage.FINDING_STREAMS -> strings.launchFindingStreams
        PlaybackLaunchStage.SELECTING_QUALITY -> {
            val q = state.qualityLabel?.takeIf { it.isNotBlank() }
            if (q != null) {
                strings.playerLoadingQualityTemplate.replace("{q}", q)
            } else {
                strings.launchSelectingQuality
            }
        }
        PlaybackLaunchStage.BUFFERING_VIDEO -> strings.launchBufferingVideo
        PlaybackLaunchStage.ERROR -> when {
            state.isErrorNoStreams -> strings.launchNoStreamsError
            !state.errorMessage.isNullOrBlank() -> state.errorMessage
            else -> strings.launchFailedError
        }
    }
}

/**
 * Full-screen optimistic Playback Loading Overlay shared across BOTH macOS Desktop and Android TV:
 * - Mounts inline in 0ms (`useNativeTvDialog = false`) on the first Play/OK press before any network call.
 * - Traps D-pad / keyboard focus (`blocksAppRoot = true`) so background cards cannot scroll or double-launch.
 * - Shows dimmed backdrop artwork (zero blur filters on TV), title + episode info, an always-animated
 *   lightweight spinner + indeterminate bar (stays animated even when TV "Reduce Animations" is ON),
 *   and live pipeline status text (`Finding streams...` -> `Loading 1080p stream...` -> `Buffering video...`).
 * - Pressing Back/Escape or Cancel aborts in-flight resolution cleanly and restores focus to the trigger button.
 * - On zero streams or failure, displays clear error text with focusable Retry and Back buttons.
 */
@Composable
fun PlaybackLoadingOverlay(
    state: PlaybackLaunchState,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val cancelFocus = remember { FocusRequester() }
    val retryFocus = remember { FocusRequester() }
    val isError = state.stage == PlaybackLaunchStage.ERROR
    val statusText = remember(
        state.stage,
        state.qualityLabel,
        state.statusTextOverride,
        state.isErrorNoStreams,
        state.errorMessage,
        strings,
    ) {
        resolvePlaybackLaunchStatusText(state, strings)
    }

    val backdropVignette = remember {
        Brush.verticalGradient(
            0.0f to Color(0xCC09090B),
            0.45f to Color(0xA609090B),
            1.0f to Color(0xF2000000),
        )
    }

    FocusTrappedOverlay(
        overlayId = "playback_launch_overlay",
        onDismissRequest = onCancel,
        dismissible = true,
        dismissOnClickOutside = false,
        returnFocusRequester = null,
        useNativeTvDialog = false,
        blocksAppRoot = true,
    ) {
        TvModalFocusEffect(
            focusRequester = if (isError && state.canRetry) retryFocus else cancelFocus,
            key = "${state.requestId}_${isError}",
        )

        Box(
            modifier = modifier
                .fillMaxSize()
                .background(CouchColors.BgVoid),
            contentAlignment = Alignment.Center,
        ) {
            // Dimmed full-bleed backdrop artwork (zero blur filters; reuses w780 RAM cache on TV)
            val backdropModel = rememberOptimizedImageModel(
                url = state.backdropUrl,
                tvWidthPx = 960,
                tvHeightPx = 540,
            )
            if (backdropModel != null) {
                AsyncImage(
                    model = backdropModel,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = BiasAlignment(horizontalBias = 0f, verticalBias = -0.6f),
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Dark cinema scrim for crisp legibility over any artwork
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(backdropVignette),
            )

            Column(
                modifier = Modifier
                    .widthIn(max = 580.dp)
                    .padding(horizontal = 36.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                state.episodeSubtitle?.let { epSub ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0x26FFFFFF))
                            .border(0.75.dp, Color(0x38FFFFFF), RoundedCornerShape(999.dp))
                            .padding(horizontal = 14.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = epSub,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.4.sp,
                            ),
                            color = Color(0xFFEFF2FA),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                }

                Text(
                    text = state.title,
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 32.sp,
                        lineHeight = 38.sp,
                    ),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(Modifier.height(28.dp))

                if (!isError) {
                    // Always visibly animated even when TV "Reduce Animations" is enabled
                    CircularProgressIndicator(
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.16f),
                        strokeWidth = 3.dp,
                        strokeCap = StrokeCap.Round,
                        modifier = Modifier.size(42.dp),
                    )

                    Spacer(Modifier.height(20.dp))

                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.5.sp,
                        ),
                        color = Color(0xEBEEF1F8),
                        textAlign = TextAlign.Center,
                    )

                    Spacer(Modifier.height(14.dp))

                    LinearProgressIndicator(
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.14f),
                        strokeCap = StrokeCap.Round,
                        modifier = Modifier
                            .width(240.dp)
                            .height(3.dp)
                            .clip(CircleShape),
                    )

                    Spacer(Modifier.height(14.dp))

                    // Subtle 3-stage pipeline progress pills
                    val activeStep = when (state.stage) {
                        PlaybackLaunchStage.FINDING_STREAMS -> 0
                        PlaybackLaunchStage.SELECTING_QUALITY -> 1
                        PlaybackLaunchStage.BUFFERING_VIDEO -> 2
                        PlaybackLaunchStage.ERROR -> 0
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        repeat(3) { stepIdx ->
                            val reached = stepIdx <= activeStep
                            Box(
                                modifier = Modifier
                                    .width(if (stepIdx == activeStep) 22.dp else 7.dp)
                                    .height(5.dp)
                                    .clip(CircleShape)
                                    .background(if (reached) Color.White else Color.White.copy(alpha = 0.24f)),
                            )
                        }
                    }

                    Spacer(Modifier.height(28.dp))

                    TvActionButton(
                        label = strings.cancelBtn,
                        primary = false,
                        leadingIcon = Icons.Rounded.Close,
                        compact = true,
                        onClick = onCancel,
                        modifier = Modifier.focusRequester(cancelFocus),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color(0x28FF6B6B))
                            .border(1.dp, Color(0x66FF6B6B), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = CouchColors.DangerCoral,
                            modifier = Modifier.size(28.dp),
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Medium,
                            fontSize = 16.sp,
                        ),
                        color = Color(0xF0EEF1F8),
                        textAlign = TextAlign.Center,
                    )

                    Spacer(Modifier.height(26.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (state.canRetry) {
                            TvActionButton(
                                label = strings.retryBtn,
                                primary = true,
                                leadingIcon = Icons.Rounded.Refresh,
                                onClick = onRetry,
                                modifier = Modifier.focusRequester(retryFocus),
                            )
                        }
                        TvActionButton(
                            label = strings.backBtn,
                            primary = !state.canRetry,
                            leadingIcon = AndromedaIcons.BackArrow,
                            onClick = onCancel,
                            modifier = Modifier.focusRequester(cancelFocus),
                        )
                    }
                }
            }
        }
    }
}
