package dev.couchplay.shared.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.couchplay.shared.data.update.AppUpdateClient
import dev.couchplay.shared.data.update.AppUpdateUiState
import dev.couchplay.shared.data.update.ReleaseFeatureSlide
import dev.couchplay.shared.data.update.UpdateInstallPhase
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors
import dev.couchplay.shared.ui.theme.LocalAndromedaAccent
import kotlin.math.min
import kotlin.math.roundToInt

private fun optInCurrentValue(featureKey: String, preferences: UserPreferences, defaultEnabled: Boolean): Boolean =
    when (featureKey.trim().lowercase()) {
        "show_live_tab" -> preferences.showLiveTab
        "hide_ip" -> preferences.hideIpEnabled
        "show_quebec_filter" -> preferences.showQuebecFilmsFilter
        "reduce_animations" -> preferences.reduceAnimations ?: defaultEnabled
        else -> defaultEnabled
    }

private fun isTabToggleFeature(featureKey: String): Boolean =
    featureKey.trim().lowercase() == "show_live_tab" ||
        featureKey.trim().lowercase() == "show_quebec_filter"

/**
 * Minimalist Pure-OLED "New Update Available" / "What's New" modal:
 * - Zero glow, zero radial gradient wash, zero loud neon icon boxes
 * - Clean miniature Andromeda UI preview cards + crisp typography + hairline borders
 * - Left/Right arrows, swipe gestures on Desktop, D-pad support on TV, and dot indicators
 * - Interactive opt-in customization controls for toggleable features (e.g. LIVE tab, Hide my IP)
 */
@Composable
fun UpdatePromptModal(
    uiState: AppUpdateUiState,
    preferences: UserPreferences = UserPreferences(),
    onToggleFeatureOptIn: (featureKey: String, enabled: Boolean) -> Unit = { _, _ -> },
    onUpdateNow: () -> Unit,
    onLater: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpenPermissionSettings: () -> Unit,
    onResumeInstall: () -> Unit,
    onDismiss: () -> Unit,
    onOpenDirectDownload: (() -> Unit)? = null,
    returnFocusRequester: FocusRequester? = null,
) {
    val _unusedResume = onResumeInstall
    val manifest = uiState.availableManifest ?: return
    val strings = LocalAppStrings.current
    val accent = LocalAndromedaAccent.current
    val isTv = LocalIsTvDevice.current
    val reduceAnimations = LocalReduceAnimations.current

    val primaryActionFocus = remember { FocusRequester() }
    val slides = remember(manifest, strings.isFrench) { manifest.resolvedFeatureSlides(strings.isFrench) }
    var currentSlideIndex by remember(manifest.versionCode, slides.size) { mutableIntStateOf(0) }
    val safeIndex = currentSlideIndex.coerceIn(0, (slides.size - 1).coerceAtLeast(0))
    val activeSlide = slides.getOrNull(safeIndex)

    val pubDateShort = remember(manifest.pub_date, strings.isFrench) {
        manifest.pub_date.take(10).takeIf { it.length == 10 && it[4] == '-' }
            ?.let { dev.couchplay.shared.data.sources.DiscoveryFeedProvider.formatShortDate(it, strings.isFrench) }
    }

    fun stepSlide(delta: Int) {
        if (slides.size <= 1) return
        currentSlideIndex = ((safeIndex + delta) % slides.size + slides.size) % slides.size
    }

    TvDialogWrapper(
        overlayId = "update_prompt_modal",
        onDismissRequest = {
            when {
                uiState.isBusy -> onCancelDownload()
                uiState.phase == UpdateInstallPhase.NEEDS_PERMISSION -> onDismiss()
                else -> onLater()
            }
        },
        dismissible = !uiState.isBusy,
        dismissOnClickOutside = !uiState.isBusy,
        returnFocusRequester = returnFocusRequester,
    ) {
        TvModalFocusEffect(
            focusRequester = primaryActionFocus,
            key = uiState.phase,
        )

        val backdropColor = if (isTv) Color(0xEC000000) else Color(0xCF000000)
        val modalBg = Color(0xFF0B0B0E)
        val modalBorder = Color(0x1CFFFFFF)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backdropColor)
                .clickable(enabled = !uiState.isBusy, onClick = onLater)
                .padding(
                    horizontal = if (isTv) 48.dp else 28.dp,
                    vertical = if (isTv) 18.dp else 28.dp,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(min = if (uiState.isPreviewOnly) 480.dp else 400.dp, max = if (uiState.isPreviewOnly) 660.dp else 520.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(modalBg)
                    .border(1.dp, modalBorder, RoundedCornerShape(22.dp))
                    .clickable(enabled = false, onClick = {})
                    .onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown && slides.size > 1 && uiState.phase == UpdateInstallPhase.AVAILABLE) {
                            when (ev.key) {
                                Key.MediaNext, Key.PageDown -> {
                                    stepSlide(1)
                                    true
                                }
                                Key.MediaPrevious, Key.PageUp -> {
                                    stepSlide(-1)
                                    true
                                }
                                else -> false
                            }
                        } else {
                            false
                        }
                    }
                    .padding(
                        horizontal = if (isTv) 24.dp else 24.dp,
                        vertical = if (isTv) 18.dp else 22.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(if (isTv) 14.dp else 16.dp),
            ) {
                // ── Clean Minimal Header ─────────────────────────────────
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF15151A))
                            .border(1.dp, Color(0x1CFFFFFF), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        AndromedaEmblem(modifier = Modifier.size(22.dp), tint = Color.White)
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = if (uiState.isPreviewOnly) {
                                if (strings.isFrench) "Nouveautés d'Andromeda" else "What's New in Andromeda"
                            } else {
                                strings.updateAvailableTitle
                            },
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val metaLine = buildString {
                            append("v${manifest.version}")
                            if (manifest.versionCode > 0) append(" · Build ${manifest.versionCode}")
                            if (pubDateShort != null) append(" · $pubDateShort")
                            val sizeBytes = uiState.targetArtifact?.sizeBytes ?: 0L
                            if (sizeBytes > 0L) append(" · ${AppUpdateClient.formatBytes(sizeBytes)}")
                        }
                        Text(
                            text = metaLine,
                            fontSize = 12.sp,
                            color = CouchColors.TextMuted,
                        )
                    }

                    if (!uiState.isBusy) {
                        FocusableSurface(
                            onClick = if (uiState.isPreviewOnly) onDismiss else onLater,
                            modifier = Modifier.size(32.dp),
                            shape = CircleShape,
                            containerColor = Color(0xFF18181D),
                            focusedContainerColor = Color(0xFF2B2B33),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = strings.closeBtn,
                                tint = CouchColors.TextSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                // ── Post-Update What's New Carousel (only on first launch after updating or Settings preview) ──
                // When an update is merely available to install, keep the prompt compact & minimal (Pure OLED, zero blue).
                if (uiState.isPreviewOnly && activeSlide != null) {
                    UpdateFeatureCarousel(
                        slide = activeSlide,
                        slideIndex = safeIndex,
                        totalSlides = slides.size,
                        preferences = preferences,
                        isFrench = strings.isFrench,
                        isTv = isTv,
                        reduceAnimations = reduceAnimations,
                        onPrev = { stepSlide(-1) },
                        onNext = { stepSlide(1) },
                        onSelectSlide = { idx -> currentSlideIndex = idx },
                        onToggleOptIn = onToggleFeatureOptIn,
                    )
                } else if (!uiState.isPreviewOnly && uiState.phase == UpdateInstallPhase.AVAILABLE) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF111115))
                            .border(1.dp, Color(0x18FFFFFF), RoundedCornerShape(14.dp))
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                    ) {
                        Text(
                            text = strings.updateAvailableReadyBody.replace("{v}", manifest.version.ifBlank { "next" }),
                            fontSize = 13.5.sp,
                            lineHeight = 20.sp,
                            color = CouchColors.TextSecondary,
                        )
                    }
                }

                // ── Footer Actions / Live Progress ───────────────────────
                when (uiState.phase) {
                    UpdateInstallPhase.AVAILABLE -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (uiState.isPreviewOnly) {
                                TvActionButton(
                                    label = strings.updateDoneBtn,
                                    primary = true,
                                    compact = false,
                                    modifier = Modifier.focusRequester(primaryActionFocus),
                                    onClick = onDismiss,
                                )
                            } else {
                                TvActionButton(
                                    label = strings.updateLaterBtn,
                                    primary = false,
                                    compact = false,
                                    onClick = onLater,
                                )
                                TvActionButton(
                                    label = strings.updateNowShortBtn,
                                    leadingIcon = Icons.Rounded.Download,
                                    primary = true,
                                    compact = false,
                                    modifier = Modifier.focusRequester(primaryActionFocus),
                                    onClick = onUpdateNow,
                                )
                            }
                        }
                    }

                    UpdateInstallPhase.DOWNLOADING,
                    UpdateInstallPhase.VERIFYING,
                    UpdateInstallPhase.INSTALLING,
                    -> {
                        val stageTitle = when (uiState.phase) {
                            UpdateInstallPhase.DOWNLOADING -> strings.updateDownloadingLabel
                            UpdateInstallPhase.VERIFYING -> strings.updateVerifyingLabel
                            else -> strings.updateInstallingLabel
                        }
                        val pctText = uiState.progressFraction?.let { "${(it * 100f).roundToInt()}%" } ?: ""
                        val mbText = if (uiState.totalBytes > 0L) {
                            "${AppUpdateClient.formatBytes(uiState.bytesDownloaded)} / ${AppUpdateClient.formatBytes(uiState.totalBytes)}"
                        } else if (uiState.bytesDownloaded > 0L) {
                            AppUpdateClient.formatBytes(uiState.bytesDownloaded)
                        } else {
                            ""
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF131317))
                                .border(1.dp, Color(0x1CFFFFFF), RoundedCornerShape(12.dp))
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = uiState.statusDetail.ifBlank { stageTitle },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = listOf(pctText, mbText).filter { it.isNotBlank() }.joinToString(" · "),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CouchColors.TextSecondary,
                                )
                            }

                            val frac = uiState.progressFraction
                            if (uiState.phase == UpdateInstallPhase.DOWNLOADING && frac != null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Color(0x24FFFFFF)),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(frac.coerceIn(0.02f, 1f))
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(accent.primary),
                                    )
                                }
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(999.dp)),
                                    color = accent.primary,
                                    trackColor = Color(0x24FFFFFF),
                                )
                            }

                            if (uiState.phase == UpdateInstallPhase.DOWNLOADING) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    TvActionButton(
                                        label = strings.cancelBtn,
                                        primary = false,
                                        compact = true,
                                        modifier = Modifier.focusRequester(primaryActionFocus),
                                        onClick = onCancelDownload,
                                    )
                                }
                            }
                        }
                    }

                    UpdateInstallPhase.NEEDS_PERMISSION -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1A150B))
                                .border(1.dp, Color(0x44F59E0B), RoundedCornerShape(12.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Security,
                                    contentDescription = null,
                                    tint = Color(0xFFFBBF24),
                                    modifier = Modifier.size(17.dp),
                                )
                                Text(
                                    text = strings.updatePermissionTitle,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFFEF3C7),
                                )
                            }
                            Text(
                                text = uiState.errorMessage ?: strings.updatePermissionBody,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                color = Color(0xFFFDE68A),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TvActionButton(
                                label = strings.cancelBtn,
                                primary = false,
                                compact = false,
                                onClick = onDismiss,
                            )
                            TvActionButton(
                                label = strings.updateOpenSettingsBtn,
                                leadingIcon = Icons.Rounded.Settings,
                                primary = true,
                                compact = false,
                                modifier = Modifier.focusRequester(primaryActionFocus),
                                onClick = onOpenPermissionSettings,
                            )
                        }
                    }

                    UpdateInstallPhase.INSTALLED_GUIDED -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF0E1813))
                                .border(1.dp, Color(0x4430D158), RoundedCornerShape(12.dp))
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = CouchColors.WatchedEmerald,
                                modifier = Modifier.size(19.dp),
                            )
                            Text(
                                text = uiState.guidedInstallMessage ?: strings.updateInstallerLaunchedMsg,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                color = Color(0xFFD1FAE5),
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TvActionButton(
                                label = strings.updateDoneBtn,
                                primary = true,
                                compact = false,
                                modifier = Modifier.focusRequester(primaryActionFocus),
                                onClick = onDismiss,
                            )
                        }
                    }

                    UpdateInstallPhase.ERROR -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1A1012))
                                .border(1.dp, Color(0x44FF453A), RoundedCornerShape(12.dp))
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = CouchColors.DangerCoral,
                                modifier = Modifier.size(19.dp),
                            )
                            Text(
                                text = uiState.errorMessage ?: strings.updateOfflineErrorMsg,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                color = Color(0xFFFFE4E6),
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TvActionButton(
                                label = strings.updateLaterBtn,
                                primary = false,
                                compact = onOpenDirectDownload != null,
                                onClick = onLater,
                            )
                            if (onOpenDirectDownload != null && !uiState.fallbackDownloadUrl.isNullOrBlank()) {
                                TvActionButton(
                                    label = strings.updateDirectDownloadBtn,
                                    leadingIcon = Icons.Rounded.Download,
                                    primary = false,
                                    compact = true,
                                    onClick = onOpenDirectDownload,
                                )
                            }
                            TvActionButton(
                                label = strings.retryBtn,
                                leadingIcon = Icons.Rounded.Refresh,
                                primary = true,
                                compact = onOpenDirectDownload != null,
                                modifier = Modifier.focusRequester(primaryActionFocus),
                                onClick = onUpdateNow,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateFeatureCarousel(
    slide: ReleaseFeatureSlide,
    slideIndex: Int,
    totalSlides: Int,
    preferences: UserPreferences,
    isFrench: Boolean,
    isTv: Boolean,
    reduceAnimations: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSelectSlide: (Int) -> Unit,
    onToggleOptIn: (featureKey: String, enabled: Boolean) -> Unit,
) {
    val globalAccent = LocalAndromedaAccent.current
    var dragAccum by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF111115))
                .border(1.dp, Color(0x16FFFFFF), RoundedCornerShape(16.dp))
                .then(
                    if (isTv || totalSlides <= 1) {
                        Modifier
                    } else {
                        Modifier.pointerInput(slideIndex, totalSlides) {
                            detectHorizontalDragGestures(
                                onDragStart = { dragAccum = 0f },
                                onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount },
                                onDragEnd = {
                                    if (dragAccum < -48f) onNext()
                                    else if (dragAccum > 48f) onPrev()
                                    dragAccum = 0f
                                },
                            )
                        }
                    },
                ),
        ) {
            if (reduceAnimations) {
                FeatureSlideCardContent(
                    slide = slide,
                    preferences = preferences,
                    isFrench = isFrench,
                    isTv = isTv,
                    onToggleOptIn = onToggleOptIn,
                )
            } else {
                AnimatedContent(
                    targetState = slide,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(130)) },
                    label = "updateFeatureSlide",
                ) { target ->
                    FeatureSlideCardContent(
                        slide = target,
                        preferences = preferences,
                        isFrench = isFrench,
                        isTv = isTv,
                        onToggleOptIn = onToggleOptIn,
                    )
                }
            }

            if (totalSlides > 1) {
                FocusableSurface(
                    onClick = onPrev,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 12.dp, top = if (isTv) 62.dp else 72.dp)
                        .size(32.dp),
                    shape = CircleShape,
                    containerColor = Color(0xCC09090B),
                    focusedContainerColor = Color(0xFF2C2C34),
                    scaleOnFocus = 1.05f,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = if (isFrench) "Précédent" else "Previous",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
                FocusableSurface(
                    onClick = onNext,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 12.dp, top = if (isTv) 62.dp else 72.dp)
                        .size(32.dp),
                    shape = CircleShape,
                    containerColor = Color(0xCC09090B),
                    focusedContainerColor = Color(0xFF2C2C34),
                    scaleOnFocus = 1.05f,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = if (isFrench) "Suivant" else "Next",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        if (totalSlides > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(totalSlides) { idx ->
                    val active = idx == slideIndex
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .width(if (active) 22.dp else 7.dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (active) globalAccent.primary else Color(0x30FFFFFF))
                            .then(
                                if (isTv) Modifier else Modifier.clickable { onSelectSlide(idx) },
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun FeatureSlideCardContent(
    slide: ReleaseFeatureSlide,
    preferences: UserPreferences,
    isFrench: Boolean,
    isTv: Boolean,
    onToggleOptIn: (featureKey: String, enabled: Boolean) -> Unit,
) {
    val strings = LocalAppStrings.current
    val globalAccent = LocalAndromedaAccent.current
    val visualHeight = if (isTv) 156.dp else 176.dp

    Column(modifier = Modifier.fillMaxWidth()) {
        // Flat Pure-OLED Preview Stage (zero radial glow, zero neon haze)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(visualHeight)
                .background(Color(0xFF070709))
                .border(0.5.dp, Color(0x10FFFFFF)),
            contentAlignment = Alignment.Center,
        ) {
            if (slide.imageUrl.isNotBlank()) {
                AsyncImage(
                    model = slide.imageUrl,
                    contentDescription = slide.localizedTitle(isFrench),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                FeatureMiniPreview(
                    slideId = slide.id,
                    iconKey = slide.icon,
                    accent = globalAccent.primary,
                    onAccent = globalAccent.onPrimary,
                    modifier = Modifier.padding(horizontal = 52.dp, vertical = 18.dp),
                )
            }
        }

        // Crisp Editorial Copy + Clean Inline Opt-In Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = if (isTv) 14.dp else 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val badge = slide.localizedBadge(isFrench)
            if (badge.isNotBlank()) {
                Text(
                    text = badge.uppercase(),
                    color = CouchColors.TextMuted,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.1.sp,
                    maxLines = 1,
                )
            }
            Text(
                text = slide.localizedTitle(isFrench),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = if (isTv) 18.sp else 19.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = slide.localizedCaption(isFrench),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.sp,
                    lineHeight = 18.5.sp,
                ),
                color = CouchColors.TextSecondary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (slide.hasOptIn) {
                val enabled = optInCurrentValue(slide.optInFeatureKey, preferences, slide.optInDefaultEnabled)
                val disableLabel = if (isTabToggleFeature(slide.optInFeatureKey)) {
                    strings.updateOptInKeepHiddenBtn
                } else {
                    strings.updateOptInKeepOffBtn
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF17171C))
                        .border(1.dp, Color(0x18FFFFFF), RoundedCornerShape(10.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = slide.localizedOptInPrompt(isFrench),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FocusableSurface(
                            onClick = { onToggleOptIn(slide.optInFeatureKey, true) },
                            shape = RoundedCornerShape(8.dp),
                            containerColor = if (enabled) globalAccent.primary else Color(0xFF23232A),
                            focusedContainerColor = globalAccent.primary,
                            scaleOnFocus = 1.03f,
                            contentAlignment = Alignment.Center,
                        ) { highlighted ->
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = if (enabled || highlighted) globalAccent.onPrimary else CouchColors.TextSecondary,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = strings.updateOptInEnableBtn,
                                    color = if (enabled || highlighted) globalAccent.onPrimary else CouchColors.TextSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        FocusableSurface(
                            onClick = { onToggleOptIn(slide.optInFeatureKey, false) },
                            shape = RoundedCornerShape(8.dp),
                            containerColor = if (!enabled) Color(0xFF34343D) else Color(0xFF23232A),
                            focusedContainerColor = Color(0xFF42424E),
                            scaleOnFocus = 1.03f,
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VisibilityOff,
                                    contentDescription = null,
                                    tint = if (!enabled) Color.White else CouchColors.TextSecondary,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = disableLabel,
                                    color = if (!enabled) Color.White else CouchColors.TextSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Clean, flat, zero-glow miniature Andromeda UI mockups for each What's New carousel slide.
 */
@Composable
private fun FeatureMiniPreview(
    slideId: String,
    iconKey: String,
    accent: Color,
    onAccent: Color,
    modifier: Modifier = Modifier,
) {
    val key = when {
        slideId.contains("live", true) || iconKey.equals("live", true) -> "live"
        slideId.contains("player", true) || iconKey.equals("movie", true) -> "player"
        slideId.contains("simkl", true) || slideId.contains("list", true) -> "lists"
        slideId.contains("accent", true) || iconKey.equals("palette", true) -> "accent"
        slideId.contains("privacy", true) || slideId.contains("ip", true) || iconKey.equals("shield", true) -> "privacy"
        else -> "details"
    }

    when (key) {
        "live" -> {
            // Minimal pure-black LIVE grid + chat sidebar mockup
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .height(118.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0E0E12))
                    .border(1.dp, Color(0x1CFFFFFF), RoundedCornerShape(10.dp))
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1.7f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(Modifier.size(6.dp).background(Color(0xFFFF2E55), CircleShape))
                        Text("LIVE", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            Triple("Twitch", Color(0xFF9146FF), Color(0xFF22C55E)),
                            Triple("Kick", Color(0xFF53FC18), Color(0xFF22C55E)),
                            Triple("YouTube", Color(0xFFFF0033), Color(0xFFEF4444)),
                        ).forEach { (platformName, dotColor, statusColor) ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF17171C))
                                    .border(0.75.dp, Color(0x16FFFFFF), RoundedCornerShape(6.dp))
                                    .padding(6.dp),
                                verticalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color(0xFF1F1F26))
                                        .padding(horizontal = 6.dp, vertical = 5.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(6.dp)
                                            .background(statusColor, CircleShape),
                                    )
                                    Row(
                                        modifier = Modifier.align(Alignment.Center),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .background(dotColor, CircleShape),
                                        )
                                        Text(
                                            text = platformName,
                                            color = Color.White,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                        )
                                    }
                                }
                                Spacer(Modifier.height(5.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Box(Modifier.size(5.dp).background(dotColor, CircleShape))
                                    Box(Modifier.weight(1f).height(4.dp).background(Color(0x45FFFFFF), RoundedCornerShape(2.dp)))
                                }
                            }
                        }
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(0.85f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF131317))
                        .border(0.75.dp, Color(0x14FFFFFF), RoundedCornerShape(6.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("CHAT", color = CouchColors.TextMuted, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                    listOf(0.82f, 0.64f, 0.90f, 0.56f, 0.76f).forEach { w ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(5.dp).background(Color(0x38FFFFFF), CircleShape))
                            Box(Modifier.fillMaxWidth(w).height(4.dp).background(Color(0x28FFFFFF), RoundedCornerShape(2.dp)))
                        }
                    }
                }
            }
        }

        "player" -> {
            // Miniature universal VOD player base bar with non-overlapping scrub preview bubble
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .height(118.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0E0E12))
                    .border(1.dp, Color(0x1CFFFFFF), RoundedCornerShape(10.dp)),
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    // Bubble aligned cleanly above the 42% scrub point with downward caret
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Spacer(Modifier.weight(0.42f))
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Color(0xFF0B0D14))
                                    .border(1.dp, Color(0xCCFFFFFF), RoundedCornerShape(5.dp))
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "01:14:32",
                                    color = Color.White,
                                    fontSize = 8.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                )
                            }
                            Canvas(modifier = Modifier.size(width = 8.dp, height = 4.dp)) {
                                val path = Path().apply {
                                    moveTo(0f, 0f)
                                    lineTo(size.width, 0f)
                                    lineTo(size.width / 2f, size.height)
                                    close()
                                }
                                drawPath(path, color = Color(0xCCFFFFFF))
                            }
                        }
                        Spacer(Modifier.weight(0.58f))
                    }

                    // Sleek bottom control capsule
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF17171C))
                            .border(0.75.dp, Color(0x18FFFFFF), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(8.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .background(Color(0x28FFFFFF), RoundedCornerShape(2.dp)),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.42f)
                                        .height(3.dp)
                                        .background(Color.White, RoundedCornerShape(2.dp)),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Spacer(Modifier.weight(0.42f))
                                Box(Modifier.size(7.dp).background(Color.White, CircleShape))
                                Spacer(Modifier.weight(0.58f))
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                Box(Modifier.size(18.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(12.dp))
                                }
                                Box(Modifier.width(26.dp).height(2.5.dp).background(Color(0x55FFFFFF), RoundedCornerShape(2.dp)))
                                Text("01:14 / 02:46", color = CouchColors.TextMuted, fontSize = 7.5.sp, fontFamily = FontFamily.Monospace)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                repeat(4) {
                                    Box(Modifier.size(8.dp).background(Color(0x45FFFFFF), RoundedCornerShape(2.dp)))
                                }
                            }
                        }
                    }
                }
            }
        }

        "lists" -> {
            // Miniature Library tabs + 2x2 poster collage list cards
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .height(118.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0E0E12))
                    .border(1.dp, Color(0x1CFFFFFF), RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Watchlist" to false, "Watched" to false, "Lists" to true).forEach { (label, active) ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) accent else Color(0xFF1A1A20))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                color = if (active) onAccent else CouchColors.TextMuted,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    repeat(3) {
                        Column(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(6.dp)).background(Color(0xFF17171C)).padding(2.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF282830), RoundedCornerShape(3.dp)))
                                    Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF202028), RoundedCornerShape(3.dp)))
                                }
                                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF202028), RoundedCornerShape(3.dp)))
                                    Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF2E2E38), RoundedCornerShape(3.dp)))
                                }
                            }
                            Box(Modifier.fillMaxWidth(0.7f).height(4.dp).background(Color(0x40FFFFFF), RoundedCornerShape(2.dp)))
                        }
                    }
                }
            }
        }

        "accent" -> {
            // Minimal flat HSV ring + curated dots + contrast-safe preview pill
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .height(118.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0E0E12))
                    .border(1.dp, Color(0x1CFFFFFF), RoundedCornerShape(10.dp))
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Canvas(modifier = Modifier.size(72.dp)) {
                    val radius = min(size.width, size.height) / 2f - 6.dp.toPx()
                    drawCircle(
                        brush = Brush.sweepGradient(
                            listOf(
                                Color(0xFFFF2E55),
                                Color(0xFFF59E0B),
                                Color(0xFF10B981),
                                Color(0xFF06B6D4),
                                Color(0xFF8B5CF6),
                                Color(0xFFFF2E55),
                            ),
                            center = Offset(size.width / 2f, size.height / 2f),
                        ),
                        radius = radius,
                        style = Stroke(width = 8.dp.toPx()),
                    )
                    drawCircle(color = accent, radius = 14.dp.toPx())
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        listOf(
                            Color(0xFFF59E0B),
                            Color(0xFFFF2E55),
                            Color(0xFF8B5CF6),
                            Color(0xFF10B981),
                            Color(0xFF06B6D4),
                            Color(0xFFFFFFFF),
                        ).forEach { dot ->
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .background(dot, CircleShape)
                                    .border(1.dp, Color(0x35FFFFFF), CircleShape),
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(accent)
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("Button", color = onAccent, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFF1E1E24))
                                .border(1.dp, accent, RoundedCornerShape(7.dp))
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("Focus", color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }

        "privacy" -> {
            // Clean monochrome 3-node IP relay diagram
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .height(118.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0E0E12))
                    .border(1.dp, Color(0x1CFFFFFF), RoundedCornerShape(10.dp))
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                PrivacyNode("DEVICE", active = false, accent = accent)
                Box(Modifier.width(34.dp).height(1.dp).background(Color(0x38FFFFFF)))
                PrivacyNode("RELAY", active = true, accent = accent)
                Box(Modifier.width(34.dp).height(1.dp).background(Color(0x38FFFFFF)))
                PrivacyNode("STREAM", active = false, accent = accent)
            }
        }

        else -> {
            // Miniature Movie Details rotating stills + cast circles
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .height(118.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0E0E12))
                    .border(1.dp, Color(0x1CFFFFFF), RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color(0xFF17171D))
                        .border(0.75.dp, Color(0x14FFFFFF), RoundedCornerShape(7.dp))
                        .padding(10.dp),
                ) {
                    Column(modifier = Modifier.align(Alignment.BottomStart), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.width(92.dp).height(8.dp).background(Color(0xCCFFFFFF), RoundedCornerShape(3.dp)))
                        Box(Modifier.width(134.dp).height(4.dp).background(Color(0x38FFFFFF), RoundedCornerShape(2.dp)))
                    }
                    Row(
                        modifier = Modifier.align(Alignment.BottomEnd),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(Modifier.width(14.dp).height(2.5.dp).background(accent, RoundedCornerShape(2.dp)))
                        repeat(3) {
                            Box(Modifier.width(10.dp).height(2.5.dp).background(Color(0x30FFFFFF), RoundedCornerShape(2.dp)))
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                ) {
                    repeat(5) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .background(Color(0xFF1D1D24), CircleShape)
                                .border(0.75.dp, Color(0x28FFFFFF), CircleShape),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyNode(
    label: String,
    active: Boolean,
    accent: Color,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (active) Color(0xFF18181F) else Color(0xFF141419))
            .border(1.dp, if (active) accent.copy(alpha = 0.7f) else Color(0x20FFFFFF), RoundedCornerShape(9.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (active) {
            Icon(
                imageVector = Icons.Rounded.Security,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(14.dp),
            )
        }
        Text(
            text = label,
            color = if (active) Color.White else CouchColors.TextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.7.sp,
        )
    }
}
