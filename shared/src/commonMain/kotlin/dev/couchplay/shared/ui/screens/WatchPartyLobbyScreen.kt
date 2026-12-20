package dev.couchplay.shared.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.couchplay.shared.data.cloud.WatchPartyChatMessage
import dev.couchplay.shared.data.cloud.WatchPartySession
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.ui.components.AndromedaIcons
import dev.couchplay.shared.ui.components.FocusableSurface
import dev.couchplay.shared.ui.components.LocalIsTvDevice
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.TvIconCircleButton
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors
import dev.couchplay.shared.ui.theme.LocalAndromedaAccent
import kotlinx.coroutines.delay
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

@Composable
fun WatchPartyLobbyScreen(
    item: MediaItem,
    session: WatchPartySession,
    season: Int,
    episode: Int,
    episodeTitle: String,
    topStartInset: Dp = 0.dp,
    onStartShow: () -> Unit,
    onSendChat: (String) -> Unit,
    onToggleGuestControls: (Boolean) -> Unit,
    onEndOrLeave: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val accent = LocalAndromedaAccent.current
    val isTv = LocalIsTvDevice.current
    val clipboard = LocalClipboardManager.current

    var copied by remember { mutableStateOf(false) }
    var chatDraft by remember { mutableStateOf("") }
    var startingShow by remember { mutableStateOf(false) }
    val primaryFocus = remember { FocusRequester() }
    val chatListState = rememberLazyListState()

    LaunchedEffect(copied) {
        if (copied) {
            delay(2_200L)
            copied = false
        }
    }

    LaunchedEffect(session.roomCode) {
        runCatching { primaryFocus.requestFocus() }
    }

    LaunchedEffect(session.chatMessages.size) {
        if (session.chatMessages.isNotEmpty()) {
            runCatching {
                chatListState.animateScrollToItem(session.chatMessages.lastIndex)
            }
        }
    }

    val episodeSubtitle = remember(item.type, season, episode, episodeTitle) {
        if (item.type == MediaType.SERIES && season > 0 && episode > 0) {
            buildString {
                append("S$season · E${episode.toString().padStart(2, '0')}")
                if (episodeTitle.isNotBlank()) append(" · $episodeTitle")
            }
        } else {
            null
        }
    }

    val spacedRoomCode = remember(session.roomCode) {
        session.roomCode.uppercase().toCharArray().joinToString(" ")
    }

    val quickReplies = remember(strings.isFrench) {
        if (strings.isFrench) {
            listOf("Salut ! 👋", "Prêt ! 🍿", "2 min svp", "C'est parti ! 🔥", "Test audio 🔊")
        } else {
            listOf("Hello! 👋", "Ready! 🍿", "Give me 2 min", "Let's go! 🔥", "Audio check 🔊")
        }
    }

    val submitChat: () -> Unit = {
        val text = chatDraft.trim()
        if (text.isNotBlank()) {
            onSendChat(text)
            chatDraft = ""
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CouchColors.BgVoid),
    ) {
        // Subtle cinematic dimmed backdrop
        val backdrop = session.backdropUrl.ifBlank { item.backdropUrl.orEmpty() }
            .ifBlank { session.posterUrl.ifBlank { item.posterUrl.orEmpty() } }
        if (backdrop.isNotBlank()) {
            AsyncImage(
                model = backdrop,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                alpha = 0.22f,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xD9000000),
                            Color(0xCC000000),
                            Color(0xF5000000),
                        ),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = if (isTv) 36.dp else 28.dp,
                    end = if (isTv) 36.dp else 28.dp,
                    top = if (isTv) 24.dp else 18.dp,
                    bottom = if (isTv) 24.dp else 22.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = topStartInset),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TvIconCircleButton(
                        icon = AndromedaIcons.BackArrow,
                        contentDescription = if (session.isHost) strings.wpEndPartyBtn else strings.wpLeavePartyBtn,
                        sizeDp = 38,
                        onClick = onEndOrLeave,
                    )

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(accent.soft)
                            .border(1.dp, accent.border, RoundedCornerShape(999.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (session.connected) CouchColors.WatchedEmerald else accent.primary),
                        )
                        Text(
                            text = strings.wpLobbyBadge,
                            color = accent.primary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                        )
                        Text(
                            text = "·",
                            color = accent.primary.copy(alpha = 0.6f),
                            fontSize = 12.sp,
                        )
                        Text(
                            text = if (session.connected) strings.wpLobbyConnected else strings.wpLobbyConnecting,
                            color = if (session.connected) CouchColors.WatchedEmerald else CouchColors.TextSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                FocusableSurface(
                    onClick = onEndOrLeave,
                    shape = RoundedCornerShape(999.dp),
                    containerColor = Color(0x28FF453A),
                    focusedContainerColor = CouchColors.DangerCoral,
                    border = BorderStroke(1.dp, Color(0x55FF453A)),
                    focusedBorder = BorderStroke(1.5.dp, Color.White),
                    contentAlignment = Alignment.Center,
                ) { highlighted ->
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = if (highlighted) Color.White else CouchColors.DangerCoral,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = if (session.isHost) strings.wpEndPartyBtn else strings.wpLeavePartyBtn,
                            color = if (highlighted) Color.White else CouchColors.DangerCoral,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            // Main 2-column Waiting Room body
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 1280.dp)
                        .fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    // LEFT COLUMN: Show info + Room Code + Participants + Start Show CTA
                    Column(
                        modifier = Modifier
                            .weight(0.46f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        // Media summary header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xCC0A0A0D))
                                .border(1.dp, Color(0x1CFFFFFF), RoundedCornerShape(18.dp))
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val poster = session.posterUrl.ifBlank { item.posterUrl.orEmpty() }
                            Box(
                                modifier = Modifier
                                    .width(72.dp)
                                    .aspectRatio(2f / 3f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(CouchColors.SurfaceDark),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (poster.isNotBlank()) {
                                    AsyncImage(
                                        model = poster,
                                        contentDescription = session.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Groups,
                                        contentDescription = null,
                                        tint = accent.primary,
                                        modifier = Modifier.size(28.dp),
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Text(
                                    text = session.title.ifBlank { item.title },
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!episodeSubtitle.isNullOrBlank()) {
                                    Text(
                                        text = episodeSubtitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = accent.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = "${strings.wpLobbyHostTag}: ${session.hostName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CouchColors.TextSecondary,
                                    maxLines = 1,
                                )
                            }
                        }

                        // Shareable Room Code Hero Card
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color(0xE009090C))
                                .border(1.25.dp, accent.border.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
                                .padding(horizontal = 20.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = strings.wpRoomCodeLabel.uppercase(),
                                    color = accent.primary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.2.sp,
                                )
                                if (!isTv) {
                                    FocusableSurface(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(session.roomCode))
                                            copied = true
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        containerColor = if (copied) {
                                            CouchColors.WatchedEmerald.copy(alpha = 0.22f)
                                        } else {
                                            accent.soft
                                        },
                                        focusedContainerColor = accent.primary,
                                        border = BorderStroke(
                                            1.dp,
                                            if (copied) CouchColors.WatchedEmerald.copy(alpha = 0.65f) else accent.border,
                                        ),
                                        focusedBorder = BorderStroke(1.5.dp, Color.White),
                                        contentAlignment = Alignment.Center,
                                    ) { highlighted ->
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Icon(
                                                imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                                contentDescription = strings.wpCopyCodeBtn,
                                                tint = when {
                                                    highlighted -> accent.onPrimary
                                                    copied -> CouchColors.WatchedEmerald
                                                    else -> accent.primary
                                                },
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Text(
                                                text = if (copied) strings.wpCopiedFeedback else strings.wpCopyCodeBtn,
                                                color = when {
                                                    highlighted -> accent.onPrimary
                                                    copied -> CouchColors.WatchedEmerald
                                                    else -> accent.primary
                                                },
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF040406))
                                    .border(1.dp, Color(0x1EFFFFFF), RoundedCornerShape(14.dp))
                                    .padding(vertical = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = spacedRoomCode,
                                    color = Color.White,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 34.sp,
                                    letterSpacing = 4.sp,
                                )
                            }

                            Text(
                                text = strings.wpLobbyShareHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = CouchColors.TextSecondary,
                                lineHeight = 18.sp,
                            )
                        }

                        // Participants list card
                        val participants = session.participants.ifEmpty {
                            listOf(
                                dev.couchplay.shared.data.cloud.WatchPartyParticipant(
                                    id = "self",
                                    name = session.displayName.ifBlank { session.hostName },
                                    isHost = session.isHost,
                                    isGuest = session.isGuest,
                                ),
                            )
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xCC0A0A0D))
                                .border(1.dp, Color(0x1CFFFFFF), RoundedCornerShape(18.dp))
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Groups,
                                    contentDescription = null,
                                    tint = accent.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "${strings.wpParticipantsLabel} (${participants.size})",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                participants.forEach { person ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0x10FFFFFF))
                                            .padding(horizontal = 11.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(CouchColors.WatchedEmerald),
                                        )
                                        Text(
                                            text = person.name.ifBlank { strings.wpLobbyGuestTag },
                                            color = Color.White,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (person.isHost) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(accent.soft)
                                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = strings.wpLobbyHostTag,
                                                    color = accent.primary,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    lineHeight = 11.sp,
                                                )
                                            }
                                        } else if (person.isGuest) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(Color(0x1EFFFFFF))
                                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = strings.wpLobbyGuestTag,
                                                    color = CouchColors.TextSecondary,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    lineHeight = 11.sp,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Host-only live permission toggle
                        if (session.isHost) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xCC0A0A0D))
                                    .border(1.dp, Color(0x1CFFFFFF), RoundedCornerShape(14.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = strings.wpAllowGuestControlsLabel,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                                )
                                Switch(
                                    checked = session.allowGuestControls,
                                    onCheckedChange = onToggleGuestControls,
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

                        // Primary CTA: Start Show (Host) or Waiting Indicator (Guest/Member)
                        if (session.isHost) {
                            val startLabel = if (item.type == MediaType.SERIES) {
                                strings.wpLobbyStartEpisodeBtn
                            } else {
                                strings.wpLobbyStartMovieBtn
                            }
                            TvActionButton(
                                label = if (startingShow) strings.wpStartingPartyBtn else startLabel,
                                leadingIcon = Icons.Rounded.PlayArrow,
                                primary = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(primaryFocus),
                                onClick = {
                                    if (!startingShow) {
                                        startingShow = true
                                        onStartShow()
                                    }
                                },
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(accent.soft)
                                    .border(1.dp, accent.border, RoundedCornerShape(16.dp))
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.HourglassTop,
                                    contentDescription = null,
                                    tint = accent.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = strings.wpLobbyWaitingForHostFmt.replace("%s", session.hostName),
                                    color = Color.White,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }

                    // RIGHT COLUMN: Live Waiting Room Chat
                    Column(
                        modifier = Modifier
                            .weight(0.54f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(0xE009090C))
                            .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(22.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Chat header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ChatBubbleOutline,
                                    contentDescription = null,
                                    tint = accent.primary,
                                    modifier = Modifier.size(19.dp),
                                )
                                Text(
                                    text = strings.wpLobbyChatTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                )
                            }
                            if (session.chatMessages.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Color(0x1AFFFFFF))
                                        .padding(horizontal = 9.dp, vertical = 3.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "${session.chatMessages.size}",
                                        color = CouchColors.TextSecondary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        lineHeight = 12.sp,
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = Color(0x16FFFFFF))

                        // Messages feed
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        ) {
                            if (session.chatMessages.isEmpty()) {
                                Column(
                                    modifier = Modifier.align(Alignment.Center),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ChatBubbleOutline,
                                        contentDescription = null,
                                        tint = CouchColors.TextMuted,
                                        modifier = Modifier.size(34.dp),
                                    )
                                    Text(
                                        text = strings.wpLobbyChatEmpty,
                                        color = CouchColors.TextSecondary,
                                        fontSize = 14.sp,
                                    )
                                }
                            } else {
                                LazyColumn(
                                    state = chatListState,
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(vertical = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    items(
                                        items = session.chatMessages,
                                        key = { it.id.ifBlank { "${it.sentAt}_${it.senderName}_${it.text}" } },
                                    ) { msg ->
                                        WatchPartyChatBubble(
                                            message = msg,
                                            isSelf = !msg.isSystem &&
                                                msg.senderName.equals(session.displayName, ignoreCase = true) &&
                                                msg.isHost == session.isHost,
                                            isFrench = strings.isFrench,
                                            joinedFmt = strings.wpLobbyJoinedFmt,
                                            hostTag = strings.wpLobbyHostTag,
                                        )
                                    }
                                }
                            }
                        }

                        // Quick replies row (great for both Desktop 1-click & Android TV D-pad)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            quickReplies.forEach { preset ->
                                FocusableSurface(
                                    onClick = { onSendChat(preset) },
                                    shape = RoundedCornerShape(999.dp),
                                    containerColor = Color(0x14FFFFFF),
                                    focusedContainerColor = accent.primary,
                                    border = BorderStroke(0.75.dp, Color(0x22FFFFFF)),
                                    focusedBorder = BorderStroke(1.5.dp, Color.White),
                                    contentAlignment = Alignment.Center,
                                ) { focused ->
                                    Text(
                                        text = preset,
                                        color = if (focused) accent.onPrimary else CouchColors.TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }

                        // Message input + Send button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            TvTextField(
                                value = chatDraft,
                                onValueChange = { chatDraft = it },
                                placeholder = strings.wpLobbyChatPlaceholder,
                                singleLine = true,
                                maxChars = 300,
                                modifier = Modifier
                                    .weight(1f)
                                    .onPreviewKeyEvent { event ->
                                        if (event.type == KeyEventType.KeyDown &&
                                            (event.key == Key.Enter || event.key == Key.NumPadEnter)
                                        ) {
                                            submitChat()
                                            true
                                        } else {
                                            false
                                        }
                                    },
                            )

                            val canSend = chatDraft.trim().isNotBlank()
                            FocusableSurface(
                                onClick = submitChat,
                                shape = RoundedCornerShape(12.dp),
                                containerColor = if (canSend) accent.primary else Color(0x1CFFFFFF),
                                focusedContainerColor = Color.White,
                                border = BorderStroke(
                                    1.dp,
                                    if (canSend) accent.border else Color(0x22FFFFFF),
                                ),
                                focusedBorder = BorderStroke(1.5.dp, Color.White),
                                contentAlignment = Alignment.Center,
                            ) { focused ->
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Send,
                                        contentDescription = strings.wpLobbySendBtn,
                                        tint = when {
                                            focused -> CouchColors.BgVoid
                                            canSend -> accent.onPrimary
                                            else -> CouchColors.TextMuted
                                        },
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = strings.wpLobbySendBtn,
                                        color = when {
                                            focused -> CouchColors.BgVoid
                                            canSend -> accent.onPrimary
                                            else -> CouchColors.TextMuted
                                        },
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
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

@Composable
private fun WatchPartyChatBubble(
    message: WatchPartyChatMessage,
    isSelf: Boolean,
    isFrench: Boolean,
    joinedFmt: String,
    hostTag: String,
) {
    val accent = LocalAndromedaAccent.current
    if (message.isSystem) {
        val sysText = when (message.text) {
            "joined" -> joinedFmt.replace("%s", message.senderName.ifBlank { "Guest" })
            else -> message.text
        }
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0x14FFFFFF))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Text(
                    text = sysText,
                    color = CouchColors.TextSecondary,
                    fontSize = 11.5.sp,
                )
            }
        }
        return
    }

    val timeLabel = remember(message.sentAt, isFrench) {
        formatLobbyChatTime(message.sentAt, isFrench)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isSelf) Alignment.End else Alignment.Start,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 14.dp,
                        topEnd = 14.dp,
                        bottomStart = if (isSelf) 14.dp else 4.dp,
                        bottomEnd = if (isSelf) 4.dp else 14.dp,
                    ),
                )
                .background(if (isSelf) accent.primary.copy(alpha = 0.20f) else Color(0x16FFFFFF))
                .border(
                    width = 0.85.dp,
                    color = if (isSelf) accent.border.copy(alpha = 0.55f) else Color(0x1EFFFFFF),
                    shape = RoundedCornerShape(
                        topStart = 14.dp,
                        topEnd = 14.dp,
                        bottomStart = if (isSelf) 14.dp else 4.dp,
                        bottomEnd = if (isSelf) 4.dp else 14.dp,
                    ),
                )
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = message.senderName.ifBlank { "Guest" },
                    color = if (message.isHost) accent.primary else Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (message.isHost) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(accent.soft)
                            .padding(horizontal = 6.dp, vertical = 1.5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = hostTag,
                            color = accent.primary,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 10.sp,
                        )
                    }
                }
                if (timeLabel.isNotBlank()) {
                    Text(
                        text = timeLabel,
                        color = CouchColors.TextMuted,
                        fontSize = 10.5.sp,
                    )
                }
            }
            Text(
                text = message.text,
                color = CouchColors.TextPrimary,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
            )
        }
    }
}

private fun formatLobbyChatTime(epochMs: Long, isFrench: Boolean): String {
    if (epochMs <= 0L) return ""
    return runCatching {
        val dt = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(TimeZone.currentSystemDefault())
        val minPad = dt.minute.toString().padStart(2, '0')
        if (isFrench) {
            val h24 = dt.hour.toString().padStart(2, '0')
            "${h24}h$minPad"
        } else {
            val h12 = when {
                dt.hour == 0 -> 12
                dt.hour > 12 -> dt.hour - 12
                else -> dt.hour
            }
            val amPm = if (dt.hour >= 12) "PM" else "AM"
            "$h12:$minPad $amPm"
        }
    }.getOrDefault("")
}
