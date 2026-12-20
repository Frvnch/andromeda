package dev.couchplay.shared.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.rounded.Check
import dev.couchplay.shared.data.cloud.WatchPartyCreateResult
import dev.couchplay.shared.data.cloud.WatchPartySession
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors
import dev.couchplay.shared.ui.theme.LocalAndromedaAccent
import kotlinx.coroutines.delay

@Composable
fun WatchPartyCreateModal(
    title: String,
    subtitle: String? = null,
    onStartParty: (
        allowGuestControls: Boolean,
        allowAccountMembers: Boolean,
        onResult: (WatchPartyCreateResult) -> Unit,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val accent = LocalAndromedaAccent.current
    var allowGuestControls by remember { mutableStateOf(false) }
    var allowAccountMembers by remember { mutableStateOf(false) }
    var starting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val primaryFocus = remember { FocusRequester() }

    TvDialogWrapper(
        onDismissRequest = { if (!starting) onDismiss() },
        overlayId = "watch_party_create",
    ) {
        TvModalFocusEffect(primaryFocus)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xB8000000))
                .padding(28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(CouchColors.BgDeep)
                    .border(1.dp, accent.border.copy(alpha = 0.4f), RoundedCornerShape(22.dp))
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Groups,
                        contentDescription = null,
                        tint = accent.primary,
                        modifier = Modifier.size(24.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.wpStartModalTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                        )
                        Text(
                            text = if (!subtitle.isNullOrBlank()) "$title · $subtitle" else title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = CouchColors.TextSecondary,
                            maxLines = 1,
                        )
                    }
                }

                Text(
                    text = strings.wpStartModalDesc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CouchColors.TextSecondary,
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(CouchColors.SurfaceDark)
                        .border(1.dp, Color(0x18FFFFFF), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = strings.wpAllowGuestControlsLabel,
                            color = Color.White,
                            fontSize = 13.5.sp,
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                        )
                        Switch(
                            checked = allowGuestControls,
                            onCheckedChange = { allowGuestControls = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = accent.onPrimary,
                                checkedTrackColor = accent.primary,
                                uncheckedThumbColor = Color(0xCCFFFFFF),
                                uncheckedTrackColor = Color(0x33FFFFFF),
                                uncheckedBorderColor = Color.Transparent,
                            ),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = strings.wpAllowAccountMembersLabel,
                            color = Color.White,
                            fontSize = 13.5.sp,
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                        )
                        Switch(
                            checked = allowAccountMembers,
                            onCheckedChange = { allowAccountMembers = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = accent.onPrimary,
                                checkedTrackColor = accent.primary,
                                uncheckedThumbColor = Color(0xCCFFFFFF),
                                uncheckedTrackColor = Color(0x33FFFFFF),
                                uncheckedBorderColor = Color.Transparent,
                            ),
                        )
                    }
                }

                errorMsg?.let { err ->
                    Text(
                        text = err,
                        color = CouchColors.DangerCoral,
                        fontSize = 13.sp,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                ) {
                    TvActionButton(
                        label = strings.cancelBtn,
                        compact = true,
                        onClick = { if (!starting) onDismiss() },
                    )
                    TvActionButton(
                        label = if (starting) strings.wpCreatingLobbyBtn else strings.wpCreateLobbyBtn,
                        leadingIcon = Icons.Rounded.Groups,
                        primary = true,
                        compact = true,
                        modifier = Modifier.focusRequester(primaryFocus),
                        onClick = {
                            if (starting) return@TvActionButton
                            starting = true
                            errorMsg = null
                            onStartParty(allowGuestControls, allowAccountMembers) { res ->
                                starting = false
                                if (res.success) {
                                    onDismiss()
                                } else {
                                    errorMsg = res.error.ifBlank { "Could not start Watch Party." }
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

/**
 * Subtle, non-intrusive Watch Party HUD pill rendered over the active Video Player
 * across macOS, Windows, and Android TV.
 */
@Composable
fun WatchPartyPlayerHudPill(
    session: WatchPartySession,
    onEndOrLeave: () -> Unit,
    onNotifyCopied: (String) -> Unit = {},
    onOpenDrawer: (() -> Unit)? = null,
    showBufferingNotice: Boolean = true,
    downFocusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val accent = LocalAndromedaAccent.current
    val isTv = LocalIsTvDevice.current
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(2_000L)
            copied = false
        }
    }

    val navDownModifier = if (downFocusRequester != null) {
        Modifier.focusProperties { down = downFocusRequester }
    } else {
        Modifier
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xD909090B))
                .border(1.dp, accent.border, RoundedCornerShape(999.dp))
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val roomBadgeContent: @Composable (Boolean) -> Unit = { highlighted ->
                Row(
                    modifier = Modifier.padding(horizontal = if (onOpenDrawer != null) 6.dp else 0.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (session.connected) CouchColors.WatchedEmerald else CouchColors.AccentStarlight),
                    )
                    Icon(
                        imageVector = Icons.Rounded.Groups,
                        contentDescription = null,
                        tint = if (highlighted) accent.onPrimary else accent.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "${strings.wpRoomPrefix} ${session.roomCode}",
                        color = if (highlighted) accent.onPrimary else Color.White,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        lineHeight = 13.sp,
                    )
                    val count = session.participants.size.coerceAtLeast(1)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (highlighted) Color(0x33000000) else accent.soft)
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "$count",
                            color = if (highlighted) accent.onPrimary else accent.primary,
                            fontSize = 11.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            if (onOpenDrawer != null) {
                FocusableSurface(
                    onClick = onOpenDrawer,
                    modifier = navDownModifier,
                    shape = RoundedCornerShape(999.dp),
                    containerColor = Color.Transparent,
                    focusedContainerColor = accent.primary,
                    focusedBorder = BorderStroke(1.5.dp, Color.White),
                    contentAlignment = Alignment.Center,
                ) { highlighted ->
                    roomBadgeContent(highlighted)
                }
            } else {
                roomBadgeContent(false)
            }

            if (!isTv) {
                FocusableSurface(
                    onClick = {
                        clipboard.setText(AnnotatedString(session.roomCode))
                        copied = true
                        onNotifyCopied(session.roomCode)
                    },
                    shape = RoundedCornerShape(999.dp),
                    containerColor = if (copied) CouchColors.WatchedEmerald.copy(alpha = 0.24f) else Color(0x1FFFFFFF),
                    focusedContainerColor = accent.primary,
                    border = BorderStroke(
                        1.dp,
                        if (copied) CouchColors.WatchedEmerald.copy(alpha = 0.65f) else Color(0x28FFFFFF),
                    ),
                    focusedBorder = BorderStroke(1.5.dp, Color.White),
                    contentAlignment = Alignment.Center,
                ) { highlighted ->
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                            contentDescription = strings.wpCopyCodeBtn,
                            tint = when {
                                highlighted -> accent.onPrimary
                                copied -> CouchColors.WatchedEmerald
                                else -> Color.White
                            },
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = if (copied) strings.wpCopiedFeedback else strings.wpCopyCodeBtn,
                            color = when {
                                highlighted -> accent.onPrimary
                                copied -> CouchColors.WatchedEmerald
                                else -> Color.White
                            },
                            fontSize = 11.5.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            FocusableSurface(
                onClick = onEndOrLeave,
                modifier = navDownModifier,
                shape = RoundedCornerShape(999.dp),
                containerColor = Color(0x2EFF453A),
                focusedContainerColor = CouchColors.DangerCoral,
                border = BorderStroke(1.dp, Color(0x55FF453A)),
                focusedBorder = BorderStroke(1.5.dp, Color.White),
                contentAlignment = Alignment.Center,
            ) { highlighted ->
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = if (highlighted) Color.White else CouchColors.DangerCoral,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = if (session.isHost) strings.wpEndPartyBtn else strings.wpLeavePartyBtn,
                        color = if (highlighted) Color.White else CouchColors.DangerCoral,
                        fontSize = 11.5.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // Buffering toast ("Waiting for Alex to buffer...")
        if (showBufferingNotice) {
            session.bufferingBy?.takeIf { it.isNotBlank() }?.let { name ->
                WatchPartyBufferingBadge(name = name)
            }
        }
    }
}

@Composable
fun WatchPartyBufferingBadge(
    name: String,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xE609090B))
            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(999.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = strings.wpWaitingForBufferFmt.replace("%s", name),
            color = CouchColors.TextPrimary,
            fontSize = 12.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}
