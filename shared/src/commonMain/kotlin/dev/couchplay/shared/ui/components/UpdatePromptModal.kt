package dev.couchplay.shared.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.data.update.AppUpdateClient
import dev.couchplay.shared.data.update.AppUpdateUiState
import dev.couchplay.shared.data.update.ReleaseChangeCategory
import dev.couchplay.shared.data.update.ReleaseChangeItem
import dev.couchplay.shared.data.update.UpdateInstallPhase
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors
import kotlin.math.roundToInt

private data class CategoryBadgeStyle(
    val bg: Color,
    val border: Color,
    val text: Color,
)

private fun badgeStyleFor(category: ReleaseChangeCategory): CategoryBadgeStyle = when (category) {
    ReleaseChangeCategory.FEATURE -> CategoryBadgeStyle(
        bg = Color(0x298B5CF6),
        border = Color(0x66A78BFA),
        text = Color(0xFFD8B4FE),
    )
    ReleaseChangeCategory.OPTION -> CategoryBadgeStyle(
        bg = Color(0x290EA5E9),
        border = Color(0x6638BDF8),
        text = Color(0xFF7DD3FC),
    )
    ReleaseChangeCategory.PERFORMANCE -> CategoryBadgeStyle(
        bg = Color(0x2910B981),
        border = Color(0x6634D399),
        text = Color(0xFF6EE7B7),
    )
    ReleaseChangeCategory.UI -> CategoryBadgeStyle(
        bg = Color(0x29F59E0B),
        border = Color(0x66FBBF24),
        text = Color(0xFFFDE68A),
    )
    ReleaseChangeCategory.FIX -> CategoryBadgeStyle(
        bg = Color(0x29F43F5E),
        border = Color(0x66FB7185),
        text = Color(0xFFFDA4AF),
    )
}

/**
 * Focus-trapped, D-Pad & Mouse friendly "Update Available" & Downloading Modal.
 *
 * - Keeps the categorized "What's New" list visible both before and during download.
 * - Uses Andromeda's [TvDialogWrapper] ([FocusTrappedOverlay]) and [FocusableSurface] / [TvActionButton].
 * - Zero blur / zero heavy box-shadow in TV mode so Chromecast HD maintains 60 FPS.
 */
@Composable
fun UpdatePromptModal(
    uiState: AppUpdateUiState,
    onUpdateNow: () -> Unit,
    onLater: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpenPermissionSettings: () -> Unit,
    onResumeInstall: () -> Unit,
    onDismiss: () -> Unit,
    onOpenDirectDownload: (() -> Unit)? = null,
    returnFocusRequester: FocusRequester? = null,
) {
    val manifest = uiState.availableManifest ?: return
    val strings = LocalAppStrings.current
    val isTv = LocalIsTvDevice.current

    val primaryActionFocus = remember { FocusRequester() }
    val changes = remember(manifest) { manifest.resolvedChanges() }
    val summaryPill = remember(manifest, strings.isFrench) {
        manifest.summaryHighlightTag(strings.isFrench)
    }
    val pubDateShort = remember(manifest.pub_date, strings.isFrench) {
        manifest.pub_date.take(10).takeIf { it.length == 10 && it[4] == '-' }
            ?.let { dev.couchplay.shared.data.sources.DiscoveryFeedProvider.formatShortDate(it, strings.isFrench) }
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

        val backdropColor = if (isTv) Color(0xE606070B) else Color(0xBF05060A)
        val modalBg = if (isTv) Color(0xFF0E1018) else Color(0xF511131C)
        val modalBorder = if (isTv) Color(0x33FFFFFF) else Color(0x22FFFFFF)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backdropColor)
                .clickable(
                    enabled = !uiState.isBusy,
                    onClick = onLater,
                )
                .padding(
                    horizontal = if (isTv) 48.dp else 28.dp,
                    vertical = if (isTv) 18.dp else 28.dp,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(min = 460.dp, max = 660.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(modalBg)
                    .border(1.dp, modalBorder, RoundedCornerShape(22.dp))
                    .clickable(enabled = false, onClick = {})
                    .padding(
                        horizontal = if (isTv) 24.dp else 26.dp,
                        vertical = if (isTv) 18.dp else 24.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(if (isTv) 12.dp else 16.dp),
            ) {
                // ── Header: Andromeda vX.Y.Z + Highlight Summary Pill ────────
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF191D2B))
                            .border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        AndromedaEmblem(modifier = Modifier.size(26.dp), tint = Color.White)
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Andromeda v${manifest.version}",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = buildString {
                                    append("Build ${manifest.versionCode}")
                                    if (pubDateShort != null) append(" · $pubDateShort")
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = CouchColors.TextMuted,
                            )
                        }

                        // Automatic Summary Pill (e.g., "New Features & Performance")
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color(0x248AB4F8))
                                    .border(1.dp, Color(0x528AB4F8), RoundedCornerShape(999.dp))
                                    .padding(horizontal = 10.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = summaryPill,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFBFDBFE),
                                    maxLines = 1,
                                )
                            }

                            val sizeBytes = uiState.targetArtifact?.sizeBytes ?: 0L
                            if (sizeBytes > 0L) {
                                Text(
                                    text = AppUpdateClient.formatBytes(sizeBytes),
                                    fontSize = 11.5.sp,
                                    color = CouchColors.TextSecondary,
                                )
                            }
                        }
                    }

                    if (!uiState.isBusy) {
                        FocusableSurface(
                            onClick = onLater,
                            modifier = Modifier.size(34.dp),
                            shape = RoundedCornerShape(999.dp),
                            containerColor = Color(0x14FFFFFF),
                            focusedContainerColor = Color(0x30FFFFFF),
                            border = null,
                            focusedBorder = BorderStroke(1.5.dp, Color.White),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = strings.updateLaterBtn,
                                tint = CouchColors.TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                // ── Categorized "What's New" Scrollable List (Kept Visible During Download) ──
                // Uses weight(1f, fill = false) so the header, permission/error banners, and action
                // buttons always measure first at full natural height and never clip off-screen on 1080p/720p TVs.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = strings.updateWhatsNewHeading,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = CouchColors.TextMuted,
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .heightIn(min = if (isTv) 64.dp else 96.dp, max = if (isTv) 224.dp else 252.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF0A0C12))
                            .border(1.dp, Color(0x18FFFFFF), RoundedCornerShape(14.dp)),
                    ) {
                        if (changes.isEmpty()) {
                            Text(
                                text = manifest.notes.ifBlank { strings.updateGeneralFallbackNote },
                                color = CouchColors.TextSecondary,
                                fontSize = 13.5.sp,
                                lineHeight = 19.sp,
                                modifier = Modifier.padding(14.dp),
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(10.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                items(changes) { item ->
                                    ChangelogItemRow(
                                        item = item,
                                        isFrench = strings.isFrench,
                                        isTv = isTv,
                                    )
                                }
                            }
                        }
                    }
                }

                // ── Live Progress / Permission / Error / Action Footer ───────
                when (uiState.phase) {
                    UpdateInstallPhase.AVAILABLE -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TvActionButton(
                                label = strings.updateLaterBtn,
                                primary = false,
                                compact = false,
                                onClick = onLater,
                            )
                            TvActionButton(
                                label = strings.updateNowBtn,
                                leadingIcon = Icons.Rounded.Download,
                                primary = true,
                                compact = false,
                                modifier = Modifier.focusRequester(primaryActionFocus),
                                onClick = onUpdateNow,
                            )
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
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF141824))
                                .border(1.dp, Color(0x228AB4F8), RoundedCornerShape(14.dp))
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
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = listOf(pctText, mbText).filter { it.isNotBlank() }.joinToString(" · "),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF93C5FD),
                                )
                            }

                            val frac = uiState.progressFraction
                            if (uiState.phase == UpdateInstallPhase.DOWNLOADING && frac != null) {
                                // Flat GPU-light bar (no blur, no shadows)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Color(0x26FFFFFF)),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(frac.coerceIn(0.02f, 1f))
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Color(0xFF60A5FA)),
                                    )
                                }
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp)),
                                    color = Color(0xFF60A5FA),
                                    trackColor = Color(0x26FFFFFF),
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
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0x24F59E0B))
                                .border(1.dp, Color(0x55FBBF24), RoundedCornerShape(14.dp))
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
                                    tint = Color(0xFFFDE68A),
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = strings.updatePermissionTitle,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFFEF3C7),
                                )
                            }
                            Text(
                                text = uiState.errorMessage ?: strings.updatePermissionBody,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                color = Color(0xFFFDE68A),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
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
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0x2210B981))
                                .border(1.dp, Color(0x5534D399), RoundedCornerShape(14.dp))
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF6EE7B7),
                                modifier = Modifier.size(20.dp),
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
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0x22F43F5E))
                                .border(1.dp, Color(0x55FB7185), RoundedCornerShape(14.dp))
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = Color(0xFFFDA4AF),
                                modifier = Modifier.size(20.dp),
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
private fun ChangelogItemRow(
    item: ReleaseChangeItem,
    isFrench: Boolean,
    isTv: Boolean,
) {
    val category = item.resolvedCategory()
    val style = remember(category) { badgeStyleFor(category) }
    val desc = item.localizedDescription(isFrench)
    val rowContent: @Composable (Boolean) -> Unit = { focused ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .widthIn(min = 104.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(style.bg)
                    .border(1.dp, style.border, RoundedCornerShape(999.dp))
                    .padding(horizontal = 9.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = category.label(isFrench),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = style.text,
                    maxLines = 1,
                )
            }
            Text(
                text = desc,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                color = if (focused) Color.White else Color(0xFFE5E9F2),
                modifier = Modifier.weight(1f),
            )
        }
    }

    if (isTv) {
        // Focusable changelog rows make D-pad Up/Down scrolling effortless on Android TV / Chromecast
        FocusableSurface(
            onClick = {},
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            containerColor = Color(0x0AFFFFFF),
            focusedContainerColor = Color(0x1EFFFFFF),
            border = null,
            focusedBorder = BorderStroke(1.5.dp, Color.White),
            scaleOnFocus = 1.0f,
        ) { focused ->
            rowContent(focused)
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0x0AFFFFFF)),
        ) {
            rowContent(false)
        }
    }
}
