package dev.couchplay.desktop.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent as ComposeKeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.data.cloud.IpRelayClient
import dev.couchplay.shared.ui.components.AlertToastCard
import dev.couchplay.shared.ui.components.AlertToastVariant
import dev.couchplay.shared.ui.components.inferAlertToastVariant
import dev.couchplay.shared.ui.components.splitAlertToastMessage
import dev.couchplay.shared.data.cloud.WatchPartyRemoteCommand
import dev.couchplay.shared.data.cloud.WatchPartySession
import dev.couchplay.shared.data.simkl.SimklCandidate
import dev.couchplay.shared.data.simkl.SimklClient
import dev.couchplay.shared.data.sources.TorBoxDurationValidator
import dev.couchplay.shared.data.sources.TorBoxProvider
import dev.couchplay.shared.model.CastMember
import dev.couchplay.shared.model.Episode
import dev.couchplay.shared.model.MediaDetail
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaSegment
import dev.couchplay.shared.model.PlayerSettings
import dev.couchplay.shared.model.SimklProfileConfig
import dev.couchplay.shared.model.StreamSource
import dev.couchplay.shared.model.SubtitleLanguageFilter
import dev.couchplay.shared.model.SubtitleTrackOption
import dev.couchplay.shared.platform.clearDesktopImageMemoryCache
import dev.couchplay.shared.ui.components.AndromedaIcons
import dev.couchplay.shared.ui.components.LocalFocusTrapRegistry
import dev.couchplay.shared.ui.components.PauseXRayCastStrip
import dev.couchplay.shared.ui.components.SkipSegmentOverlayPill
import dev.couchplay.shared.ui.components.SubtitleDelayControlsRow
import dev.couchplay.shared.ui.components.WatchPartyBufferingBadge
import dev.couchplay.shared.ui.components.WatchPartyPlayerHudPill
import dev.couchplay.shared.ui.components.WiseBatCubeLoader
import dev.couchplay.shared.ui.components.activeSkippableSegment
import dev.couchplay.shared.ui.components.effectiveCreditsStartMs
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors
import dev.couchplay.shared.ui.theme.LocalAndromedaAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.awt.BorderLayout
import java.awt.Canvas
import java.awt.Color as AwtColor
import java.awt.Cursor
import java.awt.Graphics
import java.awt.MouseInfo
import java.awt.Point
import java.awt.Toolkit
import java.awt.Window
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.MouseMotionAdapter
import java.awt.image.BufferedImage
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.swing.JPanel
import javax.swing.SwingUtilities
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private enum class WinPlayerPopover {
    NONE,
    SUBTITLES,
    AUDIO,
    QUALITY,
    SERVERS,
    EPISODES,
    WATCH_PARTY,
}

private data class WinToastFeedback(
    val icon: ImageVector,
    val label: String,
    val durationMs: Long = 850L,
    val id: Long = System.nanoTime(),
)

private val WIN_PLAYBACK_SPEEDS = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
private val WIN_SUB_COLOR_SWATCHES = listOf(
    0xFFFFFFFFL to "#FFFFFF",
    0xFFFFD166L to "#FFD166",
    0xFF7FA6FFL to "#7FA6FF",
    0xFFFFF176L to "#FFF176",
)

private const val LIVE_SERVER_WATCHDOG_MS = 10_000L
private const val VOD_SERVER_WATCHDOG_MS = 14_000L
private const val HUD_AUTO_HIDE_MS = 2_500L
private const val MOUSE_MOVE_THRESHOLD_PX = 3

// Mac-matched Frosted Dark Charcoal HUD Palette (mirrors macOS CinemaPlayerView.swift darkAqua .hudWindow)
private val MacGlassBarSurface = Color(0xD41B1B1F)
private val MacGlassPopoverSurface = Color(0xEB1B1B1F)
private val MacGlassBorder = Color(0x33FFFFFF)
private val MacActiveYellow = Color(0xFFF5C417)
private val MacAmberAccent = Color(0xFFF59E0B)
private val MacTopFade = Brush.verticalGradient(
    0.0f to Color(0xAD000000),
    1.0f to Color.Transparent,
)
private val HudGlassSurface = MacGlassBarSurface
private val HudPopoverSurface = MacGlassPopoverSurface
private val HudGlassRim = MacGlassBorder
private val HudGlassRimStrong = Color(0x47FFFFFF)
private val HudGlassSheen = Brush.verticalGradient(
    0.0f to Color(0x10FFFFFF),
    0.40f to Color(0x03FFFFFF),
    1.0f to Color.Transparent,
)
private val HudTopEdgeFade = MacTopFade
private val HudBottomEdgeFade = Brush.verticalGradient(
    0.0f to Color.Transparent,
    0.35f to Color(0x48000000),
    0.72f to Color(0xB8000000),
    1.0f to Color(0xE6000000),
)
private val HudLiveCrimson = Color(0xFFE50914)

private class WinPlaybackTrackingRefs {
    @Volatile var autoWatched90Triggered: Boolean = false
    @Volatile var simklTriggered: Boolean = false
    @Volatile var accumulatedPlayMs: Long = 0L
}

/**
 * Native In-Window Windows Cinema Player powered by bundled `libmpv-2.dll` (zero-copy D3D11VA)
 * with a macOS / Android TV parity floating transparent HUD overlay.
 *
 * Architecture:
 * - Video surface (`SwingPanel` + AWT `Canvas` HWND) stays permanently locked at `100% x 100%`
 *   of the player viewport at all times — showing or hiding controls, popovers, or loading cards
 *   NEVER resizes, shifts, letterboxes, or squeezes the video frame by even 1 pixel.
 * - Floating HUD renders inside an owned, modeless, per-pixel transparent [WindowsPlayerOverlayHost]
 *   synced cleanly to the video `Canvas` screen bounds, animating visibility purely via GPU
 *   `graphicsLayer { alpha }` and hiding the overlay window once faded out so Windows DWM engages
 *   Direct Flip / MPO directly on `libmpv`'s D3D11 swapchain.
 * - Snappy 2.5s HUD + cursor auto-hide with physical `>= 3px` screen-coordinate delta filtering
 *   and zero Compose recompositions on mousemove or background playback ticks.
 */
@Composable
internal fun WindowsEmbeddedPlayerScreen(
    hostWindow: Window,
    item: MediaItem,
    detail: MediaDetail?,
    stream: StreamSource,
    allStreams: List<StreamSource>,
    externalSubtitles: List<SubtitleTrackOption>,
    season: Int,
    episode: Int,
    episodeTitle: String,
    startPositionMs: Long,
    expectedRuntimeSec: Int? = null,
    playerSettings: PlayerSettings,
    preferredLanguage: String,
    simklConfig: SimklProfileConfig,
    segments: List<MediaSegment> = emptyList(),
    searchingExternalSubtitles: Boolean = false,
    watchPartySession: WatchPartySession? = null,
    watchPartyRemoteCommands: kotlinx.coroutines.flow.SharedFlow<WatchPartyRemoteCommand>? = null,
    onWatchPartyMediaReady: () -> Unit = {},
    onWatchPartyUserAction: (isPlaying: Boolean, positionMs: Long, isSeek: Boolean) -> Unit = { _, _, _ -> },
    onWatchPartyLocalPlaybackState: (isPlaying: Boolean, positionMs: Long) -> Unit = { _, _ -> },
    onWatchPartyCaption: (String) -> Unit = {},
    onWatchPartyLocalBuffering: (isBuffering: Boolean) -> Unit = {},
    onWatchPartyToggleGuestControls: (allow: Boolean) -> Unit = {},
    onWatchPartyEndOrLeave: () -> Unit = {},
    onSearchExternalSubtitles: () -> Unit = {},
    onRememberAudioTrack: (audioLang: String?, labelHint: String?) -> Unit = { _, _ -> },
    onRememberSubtitleTrack: (subtitleLang: String?, subtitlesOff: Boolean) -> Unit = { _, _ -> },
    onRememberStream: (StreamSource) -> Unit = {},
    onUpdateSettings: (PlayerSettings) -> Unit,
    onSaveProgress: (positionMs: Long, durationMs: Long, streamUrl: String) -> Unit,
    onSwitchStream: (StreamSource, Long) -> Unit,
    onIpRelayDirectFallback: () -> Unit = {},
    onPlayEpisode: (Episode) -> Unit,
    onResolveSimklCandidate: suspend (MediaItem, Int, Int, String) -> SimklCandidate?,
    onConfirmSimklMark: suspend (SimklCandidate) -> Pair<Boolean, String>,
    onFirstFrameRendered: () -> Unit,
    onExit: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val strings = LocalAppStrings.current
    val focusTrapRegistry = LocalFocusTrapRegistry.current
    val parentCompositionLocalContext = currentCompositionLocalContext
    val effectivePrefLang = remember(preferredLanguage, playerSettings.preferredAudioLang) {
        playerSettings.preferredAudioLang.ifBlank { preferredLanguage }
    }

    // Strictly explicit live flag — never treat VOD movies/shows as live
    val initialIsLive = item.isLiveEvent || stream.isLive

    // Immediately dismiss CouchPlayApp's generic loading overlay so the heavyweight Win32 Canvas
    // HWND never conflicts with a Compose dialog on hostWindow; the floating HUD renders our
    // cinema cube loader / server search card directly over the black video canvas.
    LaunchedEffect(stream.id, season, episode) {
        onFirstFrameRendered()
    }

    val fullscreenController = remember(hostWindow) { WindowsFullscreenController(hostWindow) }
    var isFullscreen by remember { mutableStateOf(fullscreenController.isFullscreen) }
    val latestSegments by rememberUpdatedState(segments)
    var activeSkipSegment by remember(item.canonicalKey(), season, episode) { mutableStateOf<MediaSegment?>(null) }
    var activePopover by remember(item.canonicalKey(), season, episode) {
        mutableStateOf(WinPlayerPopover.NONE)
    }
    var controlsVisible by remember { mutableStateOf(true) }
    var scrubbing by remember { mutableStateOf(false) }
    var toastFeedback by remember { mutableStateOf<WinToastFeedback?>(null) }

    // Non-Compose interaction timestamp so 500-1000Hz Windows mouse moves trigger ZERO recompositions
    val lastInteractionMsRef = remember { AtomicLong(System.currentTimeMillis()) }
    val lastCanvasClickMsRef = remember { AtomicLong(0L) }
    val exitGuard = remember(item.canonicalKey(), season, episode, stream.id) { AtomicBoolean(false) }

    // Physical screen pointer coordinates to filter synthetic Windows WM_MOUSEMOVE events (< 3px)
    val lastMouseScreenCoords = remember {
        val pt = runCatching { MouseInfo.getPointerInfo()?.location }.getOrNull()
        intArrayOf(pt?.x ?: Int.MIN_VALUE, pt?.y ?: Int.MIN_VALUE)
    }

    // Plain non-Compose refs for background tick bookkeeping (0 Snapshot writes/sec while watching!)
    val trackingRefs = remember(item.canonicalKey(), season, episode) { WinPlaybackTrackingRefs() }

    val activeEpisodeKey = "${item.canonicalKey()}:S${season}E${episode}"
    // Bind progress saves strictly to the episode that started this session (never mutable next-episode callbacks).
    val episodeSaveProgress = remember(activeEpisodeKey, stream.id) { onSaveProgress }
    var mediaReadyForEpisode by remember(activeEpisodeKey, stream.id) { mutableStateOf(false) }
    var episodeSwitchInProgress by remember(activeEpisodeKey, stream.id) { mutableStateOf(false) }

    val nextEpisode = remember(detail, season, episode) { findWindowsNextEpisode(detail, season, episode) }
    var autoPlayDismissed by remember(activeEpisodeKey, stream.id) { mutableStateOf(false) }
    var autoPlayVisible by remember(activeEpisodeKey, stream.id) { mutableStateOf(false) }
    var autoPlaySecondsLeft by remember(activeEpisodeKey, stream.id) { mutableIntStateOf(playerSettings.autoPlayCountdownSec) }

    val balancedStreams = remember(allStreams, stream.id, effectivePrefLang, initialIsLive) {
        val base = if (initialIsLive) {
            val direct = allStreams.filter { it.url.isNotBlank() && it.isDirectPlayable }
            val merged = if (direct.any { it.id == stream.id }) direct else listOf(stream) + direct
            merged.distinctBy { it.id }
        } else {
            TorBoxProvider.selectBalancedStreams(
                streams = allStreams,
                perTierLimit = 6,
                maxTotal = 24,
                pinnedStreamId = stream.id,
                preferredLanguage = effectivePrefLang,
            )
        }
        if (base.any { it.id == stream.id }) base else listOf(stream) + base
    }

    // Active stream managed in-place so server failover never tears down the locked Canvas HWND
    var activeStream by remember(item.canonicalKey(), season, episode) { mutableStateOf(stream) }
    var failedStreamIds by remember(item.canonicalKey(), season, episode) {
        mutableStateOf<Set<String>>(emptySet())
    }
    var failedStreamUrls by remember(item.canonicalKey(), season, episode) {
        mutableStateOf<Set<String>>(emptySet())
    }
    var durationRejectedStreamIds by remember(item.canonicalKey(), season, episode) {
        mutableStateOf<Set<String>>(emptySet())
    }
    var manualOverrideStreamIds by remember(item.canonicalKey(), season, episode) {
        mutableStateOf<Set<String>>(emptySet())
    }
    var validResumePosMs by remember(item.canonicalKey(), season, episode) {
        mutableStateOf(if (initialIsLive) 0L else startPositionMs.coerceAtLeast(0L))
    }
    val currentStreamDurationRejectedRef = remember(item.canonicalKey(), season, episode) { AtomicBoolean(false) }
    var autoFailoverEnabled by remember(item.canonicalKey(), season, episode) {
        mutableStateOf(true)
    }
    var serverAttemptGen by remember(item.canonicalKey(), season, episode) {
        mutableIntStateOf(1)
    }
    var allServersFailedError by remember(item.canonicalKey(), season, episode) {
        mutableStateOf<String?>(null)
    }
    var activeLoadGen by remember(item.canonicalKey(), season, episode) {
        mutableIntStateOf(1)
    }

    val filteredExternalSubs = remember(externalSubtitles) {
        SubtitleLanguageFilter.filterAndSortExternalSubtitles(externalSubtitles)
    }
    val seasonEpisodes = remember(detail, season) {
        val allDetailEps = detail?.seasons?.flatMap { it.episodes } ?: emptyList()
        when {
            allDetailEps.isEmpty() -> emptyList()
            allDetailEps.size <= 60 -> allDetailEps
            else -> detail?.seasons?.firstOrNull { it.number == season }?.episodes
                ?: detail?.seasons?.firstOrNull()?.episodes
                ?: emptyList()
        }
    }

    val subtitleLabel = remember(season, episode, episodeTitle, activeStream.providerName, activeStream.qualityTag) {
        if (season > 0 && episode > 0) {
            buildString {
                append("S$season · E${episode.toString().padStart(2, '0')}")
                if (episodeTitle.isNotBlank()) append(" · $episodeTitle")
            }
        } else {
            listOf(activeStream.providerName, activeStream.qualityTag)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
        }
    }

    // Always-fresh State holders for callbacks/parameters read inside the floating overlay window
    val latestActiveStream by rememberUpdatedState(activeStream)
    val latestPlayerSettings by rememberUpdatedState(playerSettings)
    val latestExpectedRuntimeSec by rememberUpdatedState(expectedRuntimeSec)
    val latestExternalSubs by rememberUpdatedState(filteredExternalSubs)
    val latestBalancedStreams by rememberUpdatedState(balancedStreams)
    val latestSeasonEpisodes by rememberUpdatedState(seasonEpisodes)
    val latestNextEpisode by rememberUpdatedState(nextEpisode)
    val latestSubtitleLabel by rememberUpdatedState(subtitleLabel)
    val latestStrings by rememberUpdatedState(strings)
    val latestOnUpdateSettings by rememberUpdatedState(onUpdateSettings)
    val latestOnSaveProgress by rememberUpdatedState(onSaveProgress)
    val latestOnSwitchStream by rememberUpdatedState(onSwitchStream)
    val latestOnIpRelayDirectFallback by rememberUpdatedState(onIpRelayDirectFallback)
    val latestOnPlayEpisode by rememberUpdatedState(onPlayEpisode)
    val latestOnExit by rememberUpdatedState(onExit)
    val latestWatchPartySession by rememberUpdatedState(watchPartySession)
    val latestOnWatchPartyMediaReady by rememberUpdatedState(onWatchPartyMediaReady)
    val latestOnWatchPartyUserAction by rememberUpdatedState(onWatchPartyUserAction)
    val latestOnWatchPartyLocalPlaybackState by rememberUpdatedState(onWatchPartyLocalPlaybackState)
    val latestOnWatchPartyCaption by rememberUpdatedState(onWatchPartyCaption)
    val latestOnWatchPartyLocalBuffering by rememberUpdatedState(onWatchPartyLocalBuffering)
    val latestOnWatchPartyToggleGuestControls by rememberUpdatedState(onWatchPartyToggleGuestControls)
    val latestOnWatchPartyEndOrLeave by rememberUpdatedState(onWatchPartyEndOrLeave)

    val isApplyingRemoteSyncRef = remember { AtomicBoolean(false) }
    val wpMediaReadyReportedRef = remember(activeEpisodeKey, stream.id) { AtomicBoolean(false) }
    var lastEnabledEmbeddedSubId by remember(activeEpisodeKey, stream.id) { mutableStateOf<Int?>(null) }
    var lastEnabledExternalSub by remember(activeEpisodeKey, stream.id) { mutableStateOf<SubtitleTrackOption?>(null) }
    val onDurationRejectedCallbackRef = remember(item.canonicalKey(), season, episode) {
        arrayOfNulls<(Long, Int) -> Unit>(1)
    }

    // Single libmpv engine per media item / episode — server switches reuse the locked HWND cleanly
    val engine = remember(item.canonicalKey(), season, episode, stream.id) {
        var tickSaveCounter = 0
        var wasPlaying = true
        WindowsMpvEngine(
            preferredAudioLang = effectivePrefLang,
            preferredSubLang = if (watchPartySession?.isHost == false) "off" else playerSettings.preferredSubLang,
            onFirstFrame = {
                scope.launch(Dispatchers.Main) {
                    if (currentStreamDurationRejectedRef.get()) return@launch
                    if (!episodeSwitchInProgress) {
                        mediaReadyForEpisode = true
                    }
                    onFirstFrameRendered()
                }
            },
            onDurationReady = { durMs, loadGen ->
                scope.launch(Dispatchers.Main) {
                    onDurationRejectedCallbackRef[0]?.invoke(durMs, loadGen)
                }
            },
            onTick1s = { posMs, durMs, playing ->
                if (episodeSwitchInProgress) return@WindowsMpvEngine
                if (currentStreamDurationRejectedRef.get()) return@WindowsMpvEngine
                if (latestWatchPartySession != null && !isApplyingRemoteSyncRef.get()) {
                    latestOnWatchPartyLocalPlaybackState(playing, posMs)
                }
                if (initialIsLive) return@WindowsMpvEngine
                if (durMs > 0L && !TorBoxDurationValidator.validate(
                        isTorBox = TorBoxProvider.isTorBoxStream(latestActiveStream),
                        isLive = initialIsLive,
                        actualDurationSec = durMs / 1000.0,
                        expectedRuntimeSec = latestExpectedRuntimeSec,
                    ).valid
                ) {
                    currentStreamDurationRejectedRef.set(true)
                    return@WindowsMpvEngine
                }
                if (durMs > 0L && (playing || posMs > 0L)) {
                    mediaReadyForEpisode = true
                    if (posMs > 0L) validResumePosMs = posMs
                }
                if (!mediaReadyForEpisode || durMs <= 0L) return@WindowsMpvEngine
                val urlForSave = latestActiveStream.url
                if (playing) {
                    trackingRefs.accumulatedPlayMs += 1_000L
                    tickSaveCounter++
                    if (tickSaveCounter % 10 == 0 && durMs > 0L) {
                        episodeSaveProgress(posMs, durMs, urlForSave)
                    }
                } else if (wasPlaying && durMs > 0L) {
                    episodeSaveProgress(posMs, durMs, urlForSave)
                }
                wasPlaying = playing

                // Auto-mark watched (local + cloud + Simkl) once playback reaches 90%
                if (!trackingRefs.autoWatched90Triggered &&
                    durMs >= 30_000L && (posMs.toFloat() / durMs.toFloat()) >= 0.90f
                ) {
                    trackingRefs.autoWatched90Triggered = true
                    trackingRefs.simklTriggered = true
                    episodeSaveProgress(posMs, durMs, urlForSave)
                }

                // Secondary Simkl completion check if threshold < 90%
                if (simklConfig.enabled && simklConfig.connected &&
                    !trackingRefs.simklTriggered && !trackingRefs.autoWatched90Triggered &&
                    durMs >= 180_000L && !autoPlayVisible &&
                    SimklClient.shouldTriggerCompletionPrompt(
                        posMs,
                        durMs,
                        trackingRefs.accumulatedPlayMs,
                        simklConfig.thresholdPct,
                    )
                ) {
                    trackingRefs.simklTriggered = true
                    scope.launch {
                        val cand = onResolveSimklCandidate(item, season, episode, episodeTitle)
                        if (cand != null && simklConfig.autoMark) {
                            onConfirmSimklMark(cand)
                        }
                    }
                }

                val nextSkip = if (!initialIsLive) activeSkippableSegment(latestSegments, posMs) else null
                if (activeSkipSegment != nextSkip) {
                    scope.launch(Dispatchers.Main) { activeSkipSegment = nextSkip }
                }
                val creditsStart = effectiveCreditsStartMs(latestSegments, durMs)
                if (autoPlayVisible && creditsStart != null && posMs < creditsStart - 3_000L) {
                    scope.launch(Dispatchers.Main) { autoPlayVisible = false }
                }
                val upNext = latestNextEpisode
                if (upNext != null && latestPlayerSettings.autoPlayNext && !autoPlayDismissed &&
                    !autoPlayVisible && creditsStart != null && posMs >= creditsStart && posMs < durMs
                ) {
                    scope.launch(Dispatchers.Main) {
                        activePopover = WinPlayerPopover.NONE
                        autoPlaySecondsLeft = latestPlayerSettings.autoPlayCountdownSec
                        autoPlayVisible = true
                    }
                }
            },
            onEnded = { dur ->
                if (initialIsLive || episodeSwitchInProgress || currentStreamDurationRejectedRef.get()) return@WindowsMpvEngine
                if (dur > 0L && !TorBoxDurationValidator.validate(
                        isTorBox = TorBoxProvider.isTorBoxStream(latestActiveStream),
                        isLive = initialIsLive,
                        actualDurationSec = dur / 1000.0,
                        expectedRuntimeSec = latestExpectedRuntimeSec,
                    ).valid
                ) {
                    currentStreamDurationRejectedRef.set(true)
                    return@WindowsMpvEngine
                }
                if (mediaReadyForEpisode && dur > 0L) {
                    trackingRefs.autoWatched90Triggered = true
                    episodeSaveProgress(dur, dur, latestActiveStream.url)
                }
                val upNext = latestNextEpisode
                if (mediaReadyForEpisode && upNext != null && latestPlayerSettings.autoPlayNext && !autoPlayDismissed) {
                    scope.launch(Dispatchers.Main) {
                        autoPlaySecondsLeft = latestPlayerSettings.autoPlayCountdownSec
                        autoPlayVisible = true
                    }
                }
            },
        )
    }

    // Structural state ONLY (never changes on per-second playback ticks -> 0 root recompositions)
    val playbackState by engine.state.collectAsState()
    LaunchedEffect(engine, watchPartySession?.isHost, watchPartySession?.connected) {
        if (watchPartySession?.isHost != true || !watchPartySession.connected) return@LaunchedEffect
        var previous: String? = null
        while (true) {
            val text = kotlinx.coroutines.withContext(Dispatchers.IO) { engine.currentCaption() }
            if (previous != text) latestOnWatchPartyCaption(text)
            previous = text
            delay(100)
        }
    }

    val isLiveStream = initialIsLive
    val fatalErrorMessage = playbackState.errorMessage ?: allServersFailedError
    val hasFatalError = fatalErrorMessage != null

    val canvasRef = remember(engine) { arrayOfNulls<Canvas>(1) }
    val canvasComponentListenerRef = remember(engine) { arrayOfNulls<ComponentAdapter>(1) }
    val canvasMouseListenerRef = remember(engine) { arrayOfNulls<MouseAdapter>(1) }
    val canvasMouseMotionListenerRef = remember(engine) { arrayOfNulls<MouseMotionAdapter>(1) }
    val canvasKeyListenerRef = remember(engine) { arrayOfNulls<KeyAdapter>(1) }
    val overlayHostRef = remember(engine) { arrayOfNulls<WindowsPlayerOverlayHost>(1) }
    val attachedCanvasFlag = remember(engine) { booleanArrayOf(false) }

    fun detachCanvasListeners() {
        val c = canvasRef[0]
        if (c != null) {
            canvasComponentListenerRef[0]?.let { runCatching { c.removeComponentListener(it) } }
            canvasMouseListenerRef[0]?.let { runCatching { c.removeMouseListener(it) } }
            canvasMouseMotionListenerRef[0]?.let { runCatching { c.removeMouseMotionListener(it) } }
            canvasKeyListenerRef[0]?.let { runCatching { c.removeKeyListener(it) } }
            runCatching {
                c.ignoreRepaint = false
                c.cursor = Cursor.getDefaultCursor()
            }
        }
        canvasComponentListenerRef[0] = null
        canvasMouseListenerRef[0] = null
        canvasMouseMotionListenerRef[0] = null
        canvasKeyListenerRef[0] = null
        canvasRef[0] = null
    }

    val hiddenCursor = remember {
        runCatching {
            val blank = BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB)
            Toolkit.getDefaultToolkit().createCustomCursor(blank, Point(0, 0), "andromeda-blank")
        }.getOrNull()
    }

    fun showToast(icon: ImageVector, label: String, durationMs: Long = 850L) {
        toastFeedback = WinToastFeedback(icon = icon, label = label, durationMs = durationMs)
    }

    // Auto-clear feedback toast
    LaunchedEffect(toastFeedback?.id) {
        val t = toastFeedback
        if (t != null) {
            delay(t.durationMs)
            toastFeedback = null
        }
    }

    fun wakeControls() {
        lastInteractionMsRef.set(System.currentTimeMillis())
        if (!controlsVisible) {
            controlsVisible = true
        }
    }

    /**
     * Ignores synthetic Windows WM_MOUSEMOVE events where physical cursor coordinates
     * moved by less than [MOUSE_MOVE_THRESHOLD_PX] pixels.
     */
    fun handlePhysicalPointerMove(screenX: Int, screenY: Int) {
        val prevX = lastMouseScreenCoords[0]
        val prevY = lastMouseScreenCoords[1]
        if (prevX == Int.MIN_VALUE ||
            abs(screenX - prevX) >= MOUSE_MOVE_THRESHOLD_PX ||
            abs(screenY - prevY) >= MOUSE_MOVE_THRESHOLD_PX
        ) {
            lastMouseScreenCoords[0] = screenX
            lastMouseScreenCoords[1] = screenY
            wakeControls()
        }
    }

    fun toggleFullscreen() {
        isFullscreen = fullscreenController.toggle()
        wakeControls()
        overlayHostRef[0]?.syncBounds(bringToFront = true)
        // Follow-up sync after Windows DWM finishes frame-change layout transition
        scope.launch(Dispatchers.Main) {
            delay(60L)
            overlayHostRef[0]?.syncBounds(bringToFront = true)
            delay(140L)
            overlayHostRef[0]?.syncBounds(bringToFront = true)
        }
    }

    fun saveAndExit() {
        if (!exitGuard.compareAndSet(false, true)) return
        WindowsWakeLock.release()
        val st = engine.state.value
        val posMs = engine.currentPositionMs()
        val durMs = engine.currentDurationMs()
        if (!initialIsLive && !st.isLiveStream && !currentStreamDurationRejectedRef.get() && mediaReadyForEpisode && durMs > 0L) {
            episodeSaveProgress(posMs, durMs, latestActiveStream.url)
        }
        overlayHostRef[0]?.dispose()
        overlayHostRef[0] = null
        SwingUtilities.invokeLater {
            detachCanvasListeners()
            runCatching { hostWindow.cursor = Cursor.getDefaultCursor() }
        }
        fullscreenController.restoreIfNeeded()
        isFullscreen = false
        latestOnExit()
    }

    fun findNextUntriedServer(
        currentId: String,
        failedIds: Set<String>,
        failedUrls: Set<String>,
    ): StreamSource? {
        val streams = latestBalancedStreams
        if (streams.isEmpty()) return null
        val startIdx = (streams.indexOfFirst { it.id == currentId } + 1).coerceAtLeast(0)
        for (offset in streams.indices) {
            val candidate = streams[(startIdx + offset) % streams.size]
            if (candidate.id !in failedIds && candidate.url !in failedUrls && candidate.url.isNotBlank()) {
                return candidate
            }
        }
        return null
    }

    fun switchServerInPlace(chosen: StreamSource, manual: Boolean) {
        val wasRejected = currentStreamDurationRejectedRef.get()
        allServersFailedError = null
        currentStreamDurationRejectedRef.set(false)
        mediaReadyForEpisode = false
        activeStream = chosen
        if (manual) {
            manualOverrideStreamIds = manualOverrideStreamIds + chosen.id
            failedStreamIds = failedStreamIds - chosen.id
            failedStreamUrls = failedStreamUrls - chosen.url
            autoFailoverEnabled = true
        }
        val curPos = engine.currentPositionMs()
        val resumeMs = if (isLiveStream) {
            0L
        } else if (!manual && wasRejected) {
            validResumePosMs
        } else if (curPos > 1_000L) {
            curPos
        } else {
            validResumePosMs.coerceAtLeast(startPositionMs)
        }
        val gen = engine.loadNewServer(
            url = chosen.url,
            headers = chosen.headers,
            startPositionMs = resumeMs,
            defaultSpeed = if (isLiveStream) 1.0f else latestPlayerSettings.defaultSpeed,
            isLive = isLiveStream,
        )
        activeLoadGen = gen
        serverAttemptGen++
        wakeControls()
    }

    fun handleServerAttemptFailure(reason: String) {
        val directFallbackUrl = latestActiveStream.directFallbackUrl
            ?.takeIf { it.isNotBlank() && it != latestActiveStream.url && it !in failedStreamUrls }
        val canFallbackDirect = !isLiveStream &&
            directFallbackUrl != null &&
            !currentStreamDurationRejectedRef.get() &&
            IpRelayClient.isLikelyProxyFailureReason(reason)
        if (canFallbackDirect && directFallbackUrl != null) {
            failedStreamUrls = failedStreamUrls + latestActiveStream.url
            showToast(Icons.Rounded.Warning, latestStrings.ipProtectionFallbackNotice, durationMs = 4_500L)
            latestOnIpRelayDirectFallback()
            switchServerInPlace(
                latestActiveStream.copy(url = directFallbackUrl, directFallbackUrl = null),
                manual = false,
            )
            return
        }
        val failedNow = failedStreamIds + latestActiveStream.id
        val failedUrlsNow = failedStreamUrls + latestActiveStream.url
        failedStreamIds = failedNow
        failedStreamUrls = failedUrlsNow
        val next = if (autoFailoverEnabled) {
            findNextUntriedServer(latestActiveStream.id, failedNow, failedUrlsNow)
        } else {
            null
        }
        if (next != null) {
            switchServerInPlace(next, manual = false)
            return
        }
        val total = latestBalancedStreams.size.coerceAtLeast(1)
        allServersFailedError = if (total > 1) {
            if (latestStrings.isFrench) {
                "Aucun serveur fonctionnel trouvé (${failedNow.size}/$total testés) — $reason"
            } else {
                "No working server found (${failedNow.size}/$total tested) — $reason"
            }
        } else {
            reason
        }
        controlsVisible = true
        onFirstFrameRendered()
    }

    onDurationRejectedCallbackRef[0] = { durMs, loadGen ->
        if (!episodeSwitchInProgress && !initialIsLive && loadGen == activeLoadGen) {
            val isTb = TorBoxProvider.isTorBoxStream(latestActiveStream)
            val check = TorBoxDurationValidator.validate(
                isTorBox = isTb,
                isLive = initialIsLive,
                actualDurationSec = durMs / 1000.0,
                expectedRuntimeSec = latestExpectedRuntimeSec,
            )
            if (!check.valid) {
                currentStreamDurationRejectedRef.set(true)
                durationRejectedStreamIds = durationRejectedStreamIds + latestActiveStream.id
                if (latestActiveStream.id in manualOverrideStreamIds) {
                    // Respect explicit manual user choice, keeping progress/watched writes blocked
                    showToast(
                        Icons.Rounded.Sync,
                        TorBoxDurationValidator.manualShortClipWarning(latestStrings.isFrench, durMs / 1000.0),
                        durationMs = 3_200L,
                    )
                } else {
                    engine.stopCurrentMedia()
                    val failedNow = failedStreamIds + latestActiveStream.id
                    val failedUrlsNow = failedStreamUrls + latestActiveStream.url
                    failedStreamIds = failedNow
                    failedStreamUrls = failedUrlsNow
                    val next = if (autoFailoverEnabled) {
                        findNextUntriedServer(latestActiveStream.id, failedNow, failedUrlsNow)
                    } else {
                        null
                    }
                    if (next != null) {
                        showToast(
                            Icons.Rounded.Sync,
                            TorBoxDurationValidator.failoverToastMessage(latestStrings.isFrench),
                            durationMs = 3_200L,
                        )
                        switchServerInPlace(next, manual = false)
                    } else {
                        handleServerAttemptFailure(
                            if (latestStrings.isFrench) {
                                "Les serveurs TorBox sont encore en téléchargement ou invalides."
                            } else {
                                "All TorBox servers are still downloading or returned invalid clips."
                            },
                        )
                    }
                }
            }
        }
    }

    fun restartAutoServerSearch() {
        manualOverrideStreamIds = emptySet()
        durationRejectedStreamIds = emptySet()
        currentStreamDurationRejectedRef.set(false)
        val next = findNextUntriedServer(latestActiveStream.id, failedStreamIds, failedStreamUrls)
            ?: latestBalancedStreams.firstOrNull().also {
                failedStreamIds = emptySet()
                failedStreamUrls = emptySet()
            }
            ?: return
        autoFailoverEnabled = true
        activePopover = WinPlayerPopover.NONE
        if (engine.state.value.errorMessage != null) {
            latestOnSwitchStream(next, if (isLiveStream) 0L else validResumePosMs)
        } else {
            switchServerInPlace(next, manual = true)
        }
    }

    fun isTextInputFocused(): Boolean {
        val owner = java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner
        return owner is javax.swing.text.JTextComponent
    }

    fun guardWatchPartyControlAllowed(): Boolean {
        val wp = latestWatchPartySession ?: return true
        if (wp.canControlPlayback) return true
        showToast(Icons.Rounded.Groups, latestStrings.wpGuestControlsHint)
        wakeControls()
        return false
    }

    fun userTogglePlayPause(): Boolean? {
        if (!guardWatchPartyControlAllowed()) return null
        val nowPlaying = engine.togglePlayPause()
        if (latestWatchPartySession != null && !isApplyingRemoteSyncRef.get()) {
            latestOnWatchPartyUserAction(nowPlaying, engine.currentPositionMs(), false)
        }
        return nowPlaying
    }

    fun userSeekBy(deltaSeconds: Double) {
        if (!guardWatchPartyControlAllowed()) return
        val cur = engine.currentPositionMs()
        val dur = engine.currentDurationMs()
        val target = (cur + (deltaSeconds * 1000.0).toLong()).let {
            if (dur > 0L) it.coerceIn(0L, dur) else it.coerceAtLeast(0L)
        }
        if (isLiveStream || engine.state.value.isLiveStream) engine.seekLiveBy(deltaSeconds) else engine.seekBy(deltaSeconds)
        if (latestWatchPartySession != null && !isApplyingRemoteSyncRef.get()) {
            latestOnWatchPartyUserAction(engine.state.value.playing, target, true)
        }
    }

    fun userSeekTo(targetMs: Long) {
        if (!guardWatchPartyControlAllowed()) return
        val clamped = targetMs.coerceAtLeast(0L)
        engine.seekTo(clamped)
        if (latestWatchPartySession != null && !isApplyingRemoteSyncRef.get()) {
            latestOnWatchPartyUserAction(engine.state.value.playing, clamped, true)
        }
    }

    fun toggleSubtitles() {
        if (latestWatchPartySession?.isHost == false) return
        val st = engine.state.value
        val activeEmb = st.subtitleTracks.firstOrNull { it.selected && !it.external }
        val activeExtId = st.activeExternalSubId
        if (activeEmb != null || activeExtId != null) {
            if (activeEmb != null) lastEnabledEmbeddedSubId = activeEmb.id
            if (activeExtId != null) {
                latestExternalSubs.firstOrNull { it.id == activeExtId }?.let { lastEnabledExternalSub = it }
            }
            engine.selectEmbeddedSubtitleTrack(null)
            onRememberSubtitleTrack(null, true)
            showToast(
                Icons.Rounded.Subtitles,
                if (latestStrings.isFrench) "Sous-titres désactivés" else "Subtitles Off",
            )
            wakeControls()
            return
        }

        val restoreEmb = lastEnabledEmbeddedSubId?.let { id -> st.subtitleTracks.firstOrNull { !it.external && it.id == id } }
        val restoreExt = lastEnabledExternalSub?.let { ext -> latestExternalSubs.firstOrNull { it.id == ext.id } }
        val pref = latestPlayerSettings.preferredSubLang.trim().lowercase()
        val matchLang = if (pref.isNotBlank() && pref != "off" && pref != "none") pref else effectivePrefLang.trim().lowercase()
        val wantFr = matchLang.startsWith("fr") || matchLang.contains("french") || matchLang.contains("français")

        val chosenEmb = restoreEmb
            ?: st.subtitleTracks.firstOrNull { !it.external && ((wantFr && it.lang.lowercase().startsWith("fr")) || (!wantFr && it.lang.lowercase().startsWith("en"))) }
            ?: st.subtitleTracks.firstOrNull { !it.external }
        val chosenExt = restoreExt
            ?: latestExternalSubs.firstOrNull { (wantFr && it.language.lowercase().startsWith("fr")) || (!wantFr && it.language.lowercase().startsWith("en")) }
            ?: latestExternalSubs.firstOrNull()

        when {
            chosenEmb != null -> {
                lastEnabledEmbeddedSubId = chosenEmb.id
                engine.selectEmbeddedSubtitleTrack(chosenEmb.id)
                onRememberSubtitleTrack(chosenEmb.lang.ifBlank { chosenEmb.displayLabel }, false)
                showToast(Icons.Rounded.Subtitles, chosenEmb.displayLabel)
            }
            chosenExt != null -> {
                lastEnabledExternalSub = chosenExt
                engine.loadExternalSubtitle(chosenExt)
                onRememberSubtitleTrack(chosenExt.language.ifBlank { chosenExt.label }, false)
                showToast(Icons.Rounded.Subtitles, chosenExt.label.ifBlank { chosenExt.language.uppercase() })
            }
            else -> {
                showToast(Icons.Rounded.Subtitles, latestStrings.playerNoSubtitlesAvailable)
            }
        }
        wakeControls()
    }

    fun handleUnifiedKeyCode(keyCode: Int): Boolean {
        return when (keyCode) {
            KeyEvent.VK_SPACE -> {
                val skipSeg = if (!isLiveStream && !engine.state.value.isLiveStream && engine.state.value.playing) {
                    activeSkippableSegment(latestSegments, engine.currentPositionMs())
                } else {
                    null
                }
                if (skipSeg != null) {
                    if (guardWatchPartyControlAllowed()) {
                        userSeekTo(skipSeg.endMs)
                        activeSkipSegment = null
                        showToast(
                            icon = Icons.Rounded.SkipNext,
                            label = if (skipSeg.type == dev.couchplay.shared.model.MediaSegmentType.RECAP) {
                                latestStrings.playerSkipRecap
                            } else {
                                latestStrings.playerSkipIntro
                            },
                        )
                    }
                    true
                } else {
                    val nowPlaying = userTogglePlayPause() ?: return true
                    showToast(
                        icon = if (nowPlaying) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        label = if (nowPlaying) latestStrings.playerPlay else latestStrings.playerPause,
                    )
                    wakeControls()
                    true
                }
            }
            KeyEvent.VK_K, WindowsMediaKeyBridge.VK_MEDIA_PLAY_PAUSE -> {
                val nowPlaying = userTogglePlayPause() ?: return true
                showToast(
                    icon = if (nowPlaying) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    label = if (nowPlaying) latestStrings.playerPlay else latestStrings.playerPause,
                )
                wakeControls()
                true
            }
            WindowsMediaKeyBridge.VK_MEDIA_STOP -> {
                if (guardWatchPartyControlAllowed()) {
                    engine.setPaused(true)
                    if (latestWatchPartySession != null && !isApplyingRemoteSyncRef.get()) {
                        latestOnWatchPartyUserAction(false, engine.currentPositionMs(), false)
                    }
                    val st = engine.state.value
                    val durMs = engine.currentDurationMs()
                    if (!initialIsLive && !st.isLiveStream && mediaReadyForEpisode && durMs > 0L) {
                        episodeSaveProgress(engine.currentPositionMs(), durMs, latestActiveStream.url)
                    }
                }
                wakeControls()
                true
            }
            KeyEvent.VK_LEFT, KeyEvent.VK_J -> {
                if (!guardWatchPartyControlAllowed()) return true
                userSeekBy(-10.0)
                showToast(Icons.Rounded.Replay10, "-10s")
                wakeControls()
                true
            }
            KeyEvent.VK_RIGHT, KeyEvent.VK_L -> {
                if (!guardWatchPartyControlAllowed()) return true
                userSeekBy(10.0)
                showToast(Icons.Rounded.Forward10, "+10s")
                wakeControls()
                true
            }
            KeyEvent.VK_UP -> {
                val nextVol = (engine.state.value.volume + 5).coerceIn(0, 150)
                engine.setVolume(nextVol)
                showToast(Icons.AutoMirrored.Rounded.VolumeUp, "$nextVol%")
                wakeControls()
                true
            }
            KeyEvent.VK_DOWN -> {
                val nextVol = (engine.state.value.volume - 5).coerceIn(0, 150)
                engine.setVolume(nextVol)
                showToast(
                    icon = if (nextVol == 0) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeDown,
                    label = "$nextVol%",
                )
                wakeControls()
                true
            }
            KeyEvent.VK_M -> {
                val willMute = !engine.state.value.muted
                engine.toggleMute()
                showToast(
                    icon = if (willMute) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    label = if (willMute) {
                        if (latestStrings.isFrench) "Muet" else "Muted"
                    } else {
                        "${engine.state.value.volume}%"
                    },
                )
                wakeControls()
                true
            }
            KeyEvent.VK_C -> {
                toggleSubtitles()
                true
            }
            KeyEvent.VK_F, KeyEvent.VK_F11 -> {
                toggleFullscreen()
                true
            }
            KeyEvent.VK_ESCAPE -> {
                when {
                    activePopover != WinPlayerPopover.NONE -> {
                        activePopover = WinPlayerPopover.NONE
                        wakeControls()
                    }
                    fullscreenController.isFullscreen -> toggleFullscreen()
                    else -> saveAndExit()
                }
                true
            }
            else -> false
        }
    }

    fun handleComposeKeyEvent(ev: ComposeKeyEvent): Boolean {
        if (ev.type != KeyEventType.KeyDown) return false
        if (isTextInputFocused()) return false
        val hasMod = ev.isCtrlPressed || ev.isMetaPressed || ev.isAltPressed
        if (hasMod && ev.key != Key.F11) return false
        val awtCode = when (ev.key) {
            Key.Spacebar -> KeyEvent.VK_SPACE
            Key.K -> KeyEvent.VK_K
            Key.J -> KeyEvent.VK_J
            Key.L -> KeyEvent.VK_L
            Key.C -> KeyEvent.VK_C
            Key.F -> KeyEvent.VK_F
            Key.F11 -> KeyEvent.VK_F11
            Key.M -> KeyEvent.VK_M
            Key.DirectionLeft -> KeyEvent.VK_LEFT
            Key.DirectionRight -> KeyEvent.VK_RIGHT
            Key.DirectionUp -> KeyEvent.VK_UP
            Key.DirectionDown -> KeyEvent.VK_DOWN
            Key.Escape, Key.Back -> KeyEvent.VK_ESCAPE
            else -> return false
        }
        return handleUnifiedKeyCode(awtCode)
    }

    // Only show a server-failover pill if the initially selected server actually failed inside libmpv.
    // On initial launch (when PlaybackLoadingOverlay already verified & selected the stream), never
    // flash a duplicate "Looking for a working server..." box — show only a clean minimal spinner
    // until the first video frame arrives.
    val serverSearchStatus = remember(
        playbackState.firstFrameReady,
        fatalErrorMessage,
        activeStream.id,
        failedStreamIds,
        balancedStreams,
        strings.isFrench,
    ) {
        if (playbackState.firstFrameReady || fatalErrorMessage != null || failedStreamIds.isEmpty()) {
            null
        } else {
            val total = balancedStreams.size.coerceAtLeast(1)
            val idx = balancedStreams.indexOfFirst { it.id == activeStream.id }.coerceAtLeast(0) + 1
            val shortName = activeStream.displayServerName.ifBlank { activeStream.title }
                .replace("\r\n", " · ")
                .replace("\n", " · ")
                .trim()
                .take(30)
            val headline = if (strings.isFrench) {
                "Basculement vers un serveur de secours…"
            } else {
                "Switching to backup server…"
            }
            val detailLine = if (total > 1) {
                val prefix = if (strings.isFrench) "Serveur $idx sur $total" else "Server $idx of $total"
                if (shortName.isNotBlank()) "$prefix · $shortName" else prefix
            } else {
                shortName
            }
            headline to detailLine
        }
    }
    val latestServerSearchStatus by rememberUpdatedState(serverSearchStatus)

    val effectiveHudVisible = controlsVisible ||
        !playbackState.playing ||
        activePopover != WinPlayerPopover.NONE ||
        hasFatalError

    val hasNonHudOverlay = serverSearchStatus != null ||
        (!playbackState.firstFrameReady && !hasFatalError) ||
        (playbackState.buffering && playbackState.firstFrameReady && !hasFatalError) ||
        toastFeedback != null ||
        (autoPlayVisible && nextEpisode != null) ||
        !watchPartySession?.bufferingBy.isNullOrBlank() ||
        hasFatalError

    val shouldOverlayWindowBeVisible = effectiveHudVisible || hasNonHudOverlay

    // Keep Windows display awake strictly while video is actively playing
    LaunchedEffect(playbackState.playing, fatalErrorMessage) {
        WindowsWakeLock.setActive(playbackState.playing && fatalErrorMessage == null)
    }

    // Watch Party: report media-ready once per playback load for authoritative late-joiner catch-up
    LaunchedEffect(playbackState.firstFrameReady, watchPartySession?.roomCode) {
        if (playbackState.firstFrameReady && watchPartySession != null && wpMediaReadyReportedRef.compareAndSet(false, true)) {
            latestOnWatchPartyMediaReady()
        }
    }

    // Watch Party: report local buffering transitions cleanly (excluding remote-sync seeks)
    LaunchedEffect(playbackState.buffering, playbackState.firstFrameReady, watchPartySession?.roomCode) {
        if (playbackState.firstFrameReady && watchPartySession != null && !isApplyingRemoteSyncRef.get()) {
            latestOnWatchPartyLocalBuffering(playbackState.buffering)
        }
    }

    // Watch Party: apply authoritative remote play/pause/seek commands without re-broadcasting loops
    LaunchedEffect(watchPartyRemoteCommands, engine) {
        val flow = watchPartyRemoteCommands ?: return@LaunchedEffect
        flow.collect { cmd ->
            when (cmd) {
                is WatchPartyRemoteCommand.ApplySync -> {
                    isApplyingRemoteSyncRef.set(true)
                    if (cmd.forceSeek) {
                        engine.seekTo((cmd.positionSec * 1000.0).toLong().coerceAtLeast(0L))
                    }
                    engine.setPaused(!cmd.isPlaying)
                    if (!cmd.actorName.isNullOrBlank()) {
                        showToast(
                            Icons.Rounded.Groups,
                            "${cmd.actorName} · ${if (cmd.isPlaying) latestStrings.playerPlay else latestStrings.playerPause}",
                        )
                    }
                    scope.launch {
                        delay(550L)
                        isApplyingRemoteSyncRef.set(false)
                    }
                }
                is WatchPartyRemoteCommand.RoomEnded -> Unit
            }
        }
    }

    // Sync HUD visibility into libmpv poll loop so hidden HUD skips timeline emissions completely
    LaunchedEffect(effectiveHudVisible, engine) {
        engine.setHudVisible(effectiveHudVisible)
    }

    // Once first video frame renders, enable ignoreRepaint on the AWT Canvas so Windows AWT
    // WM_PAINT never collides with libmpv's D3D11 flip-model swapchain.
    LaunchedEffect(playbackState.firstFrameReady, canvasRef[0]) {
        val c = canvasRef[0] ?: return@LaunchedEffect
        val ready = playbackState.firstFrameReady
        SwingUtilities.invokeLater {
            runCatching { c.ignoreRepaint = ready }
        }
    }

    // Hide mouse cursor cleanly across Canvas, HostWindow, and Floating Overlay when HUD hides
    // (always keep cursor visible while the Play Next Episode card is on screen so clicks land cleanly)
    LaunchedEffect(effectiveHudVisible, autoPlayVisible, playbackState.firstFrameReady, hasFatalError) {
        val shouldHide = !effectiveHudVisible && !autoPlayVisible && playbackState.firstFrameReady && !hasFatalError
        val targetCursor = if (shouldHide && hiddenCursor != null) hiddenCursor else Cursor.getDefaultCursor()
        overlayHostRef[0]?.setCursor(targetCursor)
        SwingUtilities.invokeLater {
            runCatching {
                canvasRef[0]?.cursor = targetCursor
                hostWindow.cursor = targetCursor
            }
        }
    }

    // Manage floating overlay window visibility:
    // - Show immediately (0ms delay) whenever HUD or any overlay element becomes visible.
    // - Wait for the 190ms GPU opacity fade-out + 1 frame flush before hiding the overlay window
    //   so Windows DWM engages zero-overhead Direct Flip / MPO directly on libmpv's D3D11 surface.
    LaunchedEffect(shouldOverlayWindowBeVisible) {
        val host = overlayHostRef[0] ?: return@LaunchedEffect
        if (shouldOverlayWindowBeVisible) {
            host.setOverlayVisible(true)
        } else {
            delay(230L)
            host.setOverlayVisible(false)
        }
    }

    // React immediately when libmpv signals a server open failure before first frame
    LaunchedEffect(playbackState.failedGeneration, playbackState.loadFailedReason) {
        val failGen = playbackState.failedGeneration
        if (failGen > 0 && failGen == activeLoadGen && !playbackState.firstFrameReady && fatalErrorMessage == null) {
            handleServerAttemptFailure(
                playbackState.loadFailedReason
                    ?: if (strings.isFrench) "Le serveur n'a pas répondu." else "Server failed to open stream.",
            )
        }
    }

    // Async per-server timeout watchdog
    LaunchedEffect(serverAttemptGen, activeStream.id, playbackState.firstFrameReady, fatalErrorMessage) {
        if (playbackState.firstFrameReady || fatalErrorMessage != null) return@LaunchedEffect
        val timeoutMs = if (isLiveStream) LIVE_SERVER_WATCHDOG_MS else VOD_SERVER_WATCHDOG_MS
        delay(timeoutMs)
        val latest = engine.state.value
        if (!latest.firstFrameReady && latest.errorMessage == null && allServersFailedError == null) {
            handleServerAttemptFailure(
                if (strings.isFrench) {
                    "Délai de connexion dépassé (${timeoutMs / 1000} s)"
                } else {
                    "Server timed out after ${timeoutMs / 1000}s"
                },
            )
        }
    }

    // Live subtitle style sync
    LaunchedEffect(playerSettings.subtitleStyle) {
        engine.applySubtitleStyle(playerSettings.subtitleStyle)
    }

    // Clean 2.5s auto-hide decoupled strictly from playback ticks AND high-frequency mouse moves
    LaunchedEffect(
        controlsVisible,
        playbackState.playing,
        playbackState.firstFrameReady,
        activePopover,
        scrubbing,
        hasFatalError,
    ) {
        if (!controlsVisible) return@LaunchedEffect
        if (!playbackState.playing ||
            !playbackState.firstFrameReady ||
            activePopover != WinPlayerPopover.NONE ||
            scrubbing ||
            hasFatalError
        ) {
            return@LaunchedEffect
        }
        while (true) {
            val elapsed = System.currentTimeMillis() - lastInteractionMsRef.get()
            val remaining = HUD_AUTO_HIDE_MS - elapsed
            if (remaining <= 0L) {
                if (playbackState.playing &&
                    playbackState.firstFrameReady &&
                    activePopover == WinPlayerPopover.NONE &&
                    !scrubbing &&
                    !hasFatalError
                ) {
                    controlsVisible = false
                }
                break
            }
            delay(remaining.coerceIn(50L, HUD_AUTO_HIDE_MS))
        }
    }

    fun triggerWindowsEpisodeSwitch(ep: Episode) {
        if (episodeSwitchInProgress) return
        episodeSwitchInProgress = true
        WindowsWakeLock.release()
        autoPlayVisible = false
        autoPlayDismissed = true
        activePopover = WinPlayerPopover.NONE
        if (exitGuard.compareAndSet(false, true)) {
            val durMs = engine.currentDurationMs()
            if (!initialIsLive && !currentStreamDurationRejectedRef.get() && mediaReadyForEpisode && durMs > 0L) {
                episodeSaveProgress(engine.currentPositionMs(), durMs, latestActiveStream.url)
            }
        }
        engine.setPaused(true)
        fullscreenController.restoreIfNeeded()
        latestOnPlayEpisode(ep)
    }

    // Auto-select matching Forced external subtitle once when no embedded subtitle is active
    // (without calling onRememberSubtitleTrack so forced auto-select never converts into full subs).
    var didAutoSelectExternalSubForLoad by remember(activeLoadGen) { mutableStateOf(false) }
    LaunchedEffect(activeLoadGen, playbackState.firstFrameReady, playbackState.subtitleTracks, filteredExternalSubs) {
        if (didAutoSelectExternalSubForLoad || isLiveStream || !playbackState.firstFrameReady) return@LaunchedEffect
        if (watchPartySession?.isHost == false) return@LaunchedEffect
        if (playbackState.activeExternalSubId != null || playbackState.subtitleTracks.any { it.selected }) {
            didAutoSelectExternalSubForLoad = true
            return@LaunchedEffect
        }
        if (filteredExternalSubs.isEmpty()) return@LaunchedEffect
        didAutoSelectExternalSubForLoad = true
        val match = SubtitleLanguageFilter.pickStartupSubtitleTrack(
            tracks = filteredExternalSubs,
            preferredSubLang = latestPlayerSettings.preferredSubLang,
            preferredAudioOrAppLang = effectivePrefLang,
            languageOf = { it.language },
            labelOf = { it.label },
            isExternalOf = { true },
        )
        if (match != null) {
            engine.loadExternalSubtitle(match)
        }
    }

    // Auto-play next episode countdown
    LaunchedEffect(autoPlayVisible, activeEpisodeKey, stream.id) {
        val target = nextEpisode
        if (!autoPlayVisible || target == null || episodeSwitchInProgress) return@LaunchedEffect
        while (autoPlaySecondsLeft > 0 && autoPlayVisible && !episodeSwitchInProgress) {
            delay(1_000L)
            autoPlaySecondsLeft--
        }
        if (autoPlayVisible && !episodeSwitchInProgress) {
            triggerWindowsEpisodeSwitch(target)
        }
    }

    // Owned per-pixel transparent floating HUD overlay synced to the locked 100% x 100% Canvas
    DisposableEffect(hostWindow, engine) {
        val host = WindowsPlayerOverlayHost(
            hostWindow = hostWindow,
            fullscreenController = fullscreenController,
            compositionLocalContext = parentCompositionLocalContext,
            anchorProvider = { canvasRef[0] },
            onPreviewKeyEvent = { ev -> handleComposeKeyEvent(ev) },
            content = {
                val overlayState by engine.state.collectAsState()
                val overlayFatalErr = overlayState.errorMessage ?: allServersFailedError
                val showHudTarget = controlsVisible ||
                    !overlayState.playing ||
                    activePopover != WinPlayerPopover.NONE ||
                    overlayFatalErr != null

                WindowsFloatingPlayerHud(
                    engine = engine,
                    playbackState = overlayState,
                    title = item.title,
                    subtitleLabel = latestSubtitleLabel,
                    isLiveStream = isLiveStream,
                    isFullscreen = isFullscreen,
                    activeSkipSegment = activeSkipSegment,
                    castMembers = detail?.castMembers.orEmpty(),
                    searchingExternalSubtitles = searchingExternalSubtitles,
                    watchPartySession = latestWatchPartySession,
                    onWatchPartyEndOrLeave = { latestOnWatchPartyEndOrLeave() },
                    onWatchPartyToggleGuestControls = { allow -> latestOnWatchPartyToggleGuestControls(allow) },
                    onNotifyCopied = { code ->
                        showToast(Icons.Rounded.ContentCopy, "${latestStrings.wpCopiedFeedback} $code")
                    },
                    showHudTarget = showHudTarget,
                    activePopover = activePopover,
                    serverSearchStatus = latestServerSearchStatus,
                    toastFeedback = toastFeedback,
                    fatalErrorMessage = overlayFatalErr,
                    autoPlayVisible = autoPlayVisible,
                    autoPlaySecondsLeft = autoPlaySecondsLeft,
                    nextEpisode = latestNextEpisode,
                    streams = latestBalancedStreams,
                    activeStreamId = activeStream.id,
                    failedStreamIds = failedStreamIds,
                    durationRejectedStreamIds = durationRejectedStreamIds,
                    externalSubtitles = latestExternalSubs,
                    episodes = latestSeasonEpisodes,
                    currentSeason = season,
                    currentEpisode = episode,
                    playerSettings = latestPlayerSettings,
                    onPhysicalPointerMove = { sx, sy -> handlePhysicalPointerMove(sx, sy) },
                    onWakeControls = { wakeControls() },
                    onVideoSingleClick = {
                        val now = System.currentTimeMillis()
                        val prevCanvasClick = lastCanvasClickMsRef.getAndSet(0L)
                        if (prevCanvasClick > 0L && now - prevCanvasClick <= 340L) {
                            // Second click of a double-click started while overlay was hidden:
                            // undo the first click's pause toggle and enter/exit fullscreen cleanly.
                            userTogglePlayPause()
                            toggleFullscreen()
                        } else {
                            wakeControls()
                            if (activePopover != WinPlayerPopover.NONE) {
                                activePopover = WinPlayerPopover.NONE
                            } else {
                                userTogglePlayPause()
                            }
                        }
                    },
                    onVideoDoubleClick = { toggleFullscreen() },
                    onTogglePlayPause = { userTogglePlayPause() },
                    onSeekBy = { delta -> userSeekBy(delta) },
                    onSeekTo = { targetMs -> userSeekTo(targetMs) },
                    onBack = { saveAndExit() },
                    onScrubbingChanged = { active -> scrubbing = active },
                    onTogglePopover = { target ->
                        wakeControls()
                        if (target == WinPlayerPopover.SUBTITLES && latestWatchPartySession?.isHost == false) {
                            showToast(Icons.Rounded.Groups, latestStrings.wpHostSubtitles)
                        } else {
                            activePopover = if (activePopover == target) WinPlayerPopover.NONE else target
                        }
                    },
                    onClosePopover = {
                        activePopover = WinPlayerPopover.NONE
                        wakeControls()
                    },
                    onToggleFullscreen = { toggleFullscreen() },
                    onSkipSegment = { seg ->
                        if (guardWatchPartyControlAllowed()) {
                            userSeekTo(seg.endMs)
                            activeSkipSegment = null
                        }
                    },
                    onSearchExternalSubtitles = onSearchExternalSubtitles,
                    onSelectAudio = { trackId ->
                        val chosen = engine.state.value.audioTracks.firstOrNull { it.id == trackId }
                        engine.selectAudioTrack(trackId)
                        onRememberAudioTrack(chosen?.lang?.ifBlank { chosen.displayLabel }, chosen?.displayLabel)
                        activePopover = WinPlayerPopover.NONE
                        wakeControls()
                    },
                    onSelectEmbeddedSub = select@{ trackId ->
                        if (latestWatchPartySession?.isHost == false) return@select
                        val chosen = trackId?.let { id -> engine.state.value.subtitleTracks.firstOrNull { it.id == id } }
                        engine.selectEmbeddedSubtitleTrack(trackId)
                        onRememberSubtitleTrack(chosen?.lang?.ifBlank { chosen.displayLabel }, trackId == null)
                        wakeControls()
                    },
                    onSelectExternalSub = select@{ sub ->
                        if (latestWatchPartySession?.isHost == false) return@select
                        engine.loadExternalSubtitle(sub)
                        onRememberSubtitleTrack(sub.language.ifBlank { sub.label }, false)
                        wakeControls()
                    },
                    onSelectSpeed = { spd ->
                        engine.setSpeed(spd)
                        activePopover = WinPlayerPopover.NONE
                        showToast(Icons.Rounded.Speed, formatSpeedLabel(spd))
                        wakeControls()
                    },
                    onUpdateSettings = { updated ->
                        latestOnUpdateSettings(updated)
                        wakeControls()
                    },
                    onSwitchStream = { chosen ->
                        val st = engine.state.value
                        val liveNow = initialIsLive || st.isLiveStream
                        val curPos = engine.currentPositionMs()
                        val curDur = engine.currentDurationMs()
                        if (!liveNow && !currentStreamDurationRejectedRef.get() && mediaReadyForEpisode && curDur > 0L) {
                            episodeSaveProgress(curPos, curDur, latestActiveStream.url)
                        }
                        activePopover = WinPlayerPopover.NONE
                        onRememberStream(chosen)
                        if (overlayState.errorMessage != null) {
                            latestOnSwitchStream(chosen, if (liveNow) 0L else curPos)
                        } else {
                            switchServerInPlace(chosen, manual = true)
                        }
                    },
                    onAutoTestServers = { restartAutoServerSearch() },
                    onPlayEpisode = { ep ->
                        triggerWindowsEpisodeSwitch(ep)
                    },
                    onCancelAutoPlay = {
                        autoPlayDismissed = true
                        autoPlayVisible = false
                    },
                )
            },
        )
        overlayHostRef[0] = host
        canvasRef[0]?.let { host.attachCanvas(it) }
        onDispose {
            overlayHostRef[0] = null
            host.dispose()
        }
    }

    // Hardware Bluetooth AVRCP & media-key bridge (works regardless of which window holds focus)
    DisposableEffect(engine) {
        val bridge = WindowsMediaKeyBridge(
            onPlayPause = { handleUnifiedKeyCode(WindowsMediaKeyBridge.VK_MEDIA_PLAY_PAUSE) },
            onStop = { handleUnifiedKeyCode(WindowsMediaKeyBridge.VK_MEDIA_STOP) },
        )
        bridge.start()
        onDispose { bridge.dispose() }
    }

    // Escape / Back priority: close popover -> exit fullscreen -> save progress & exit player
    DisposableEffect(focusTrapRegistry, engine, fullscreenController) {
        focusTrapRegistry.activePlayerBackHandler = {
            when {
                activePopover != WinPlayerPopover.NONE -> {
                    activePopover = WinPlayerPopover.NONE
                    wakeControls()
                    true
                }
                fullscreenController.isFullscreen -> {
                    toggleFullscreen()
                    true
                }
                else -> {
                    saveAndExit()
                    true
                }
            }
        }
        onDispose {
            WindowsWakeLock.release()
            focusTrapRegistry.activePlayerBackHandler = null
            onDurationRejectedCallbackRef[0] = null
            overlayHostRef[0]?.dispose()
            overlayHostRef[0] = null
            SwingUtilities.invokeLater {
                detachCanvasListeners()
                runCatching { hostWindow.cursor = Cursor.getDefaultCursor() }
            }
            fullscreenController.restoreIfNeeded()
            if (exitGuard.compareAndSet(false, true)) {
                val st = engine.state.value
                val durMs = engine.currentDurationMs()
                if (!initialIsLive && !st.isLiveStream && mediaReadyForEpisode && durMs > 0L) {
                    episodeSaveProgress(engine.currentPositionMs(), durMs, latestActiveStream.url)
                }
            }
            engine.dispose()
            clearDesktopImageMemoryCache(trimOnly = false)
        }
    }

    // ── Locked 100% x 100% Native Video Viewport (ZERO Pushing, ZERO Squeezing, ZERO Reflows) ──
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { ev -> handleComposeKeyEvent(ev) },
    ) {
        key(item.canonicalKey(), season, episode, stream.id) {
            SwingPanel(
                background = Color.Black,
                modifier = Modifier.fillMaxSize(),
                factory = {
                    val container = JPanel(BorderLayout()).apply {
                        background = AwtColor.BLACK
                        isOpaque = true
                    }
                    val canvas = object : Canvas() {
                        override fun paint(g: Graphics) {
                            // Solid black ONLY before first frame so Windows never flashes white;
                            // ignoreRepaint takes over once libmpv renders its first D3D11 frame.
                            if (!engine.state.value.firstFrameReady) {
                                g.color = AwtColor.BLACK
                                g.fillRect(0, 0, width, height)
                            }
                        }

                        override fun update(g: Graphics) {
                            paint(g)
                        }

                        override fun addNotify() {
                            super.addNotify()
                            overlayHostRef[0]?.attachCanvas(this)
                            if (!attachedCanvasFlag[0]) {
                                attachedCanvasFlag[0] = true
                                SwingUtilities.invokeLater {
                                    if (isDisplayable) {
                                        val initialStream = latestActiveStream
                                        engine.attachAndPlay(
                                            canvas = this,
                                            url = initialStream.url,
                                            headers = initialStream.headers,
                                            startPositionMs = if (initialIsLive) 0L else startPositionMs,
                                            defaultSpeed = if (initialIsLive) 1.0f else latestPlayerSettings.defaultSpeed,
                                            subtitleStyle = latestPlayerSettings.subtitleStyle,
                                            isLive = initialIsLive,
                                        )
                                        activeLoadGen = engine.state.value.loadGeneration
                                    }
                                }
                            }
                        }

                        override fun removeNotify() {
                            detachCanvasListeners()
                            super.removeNotify()
                        }
                    }
                    canvas.background = AwtColor.BLACK
                    canvas.isFocusable = true
                    canvasRef[0] = canvas
                    overlayHostRef[0]?.attachCanvas(canvas)

                    val compListener = object : ComponentAdapter() {
                        override fun componentShown(e: ComponentEvent?) {
                            overlayHostRef[0]?.syncBounds(bringToFront = false)
                            if (!attachedCanvasFlag[0] && canvas.isDisplayable) {
                                attachedCanvasFlag[0] = true
                                val initialStream = latestActiveStream
                                engine.attachAndPlay(
                                    canvas = canvas,
                                    url = initialStream.url,
                                    headers = initialStream.headers,
                                    startPositionMs = if (initialIsLive) 0L else startPositionMs,
                                    defaultSpeed = if (initialIsLive) 1.0f else latestPlayerSettings.defaultSpeed,
                                    subtitleStyle = latestPlayerSettings.subtitleStyle,
                                    isLive = initialIsLive,
                                )
                                activeLoadGen = engine.state.value.loadGeneration
                            }
                        }
                    }
                    canvasComponentListenerRef[0] = compListener
                    canvas.addComponentListener(compListener)

                    val mouseListener = object : MouseAdapter() {
                        override fun mouseClicked(e: MouseEvent) {
                            canvas.requestFocusInWindow()
                            val clickCount = e.clickCount
                            val now = System.currentTimeMillis()
                            SwingUtilities.invokeLater {
                                wakeControls()
                                if (clickCount >= 2) {
                                    lastCanvasClickMsRef.set(0L)
                                    toggleFullscreen()
                                } else {
                                    lastCanvasClickMsRef.set(now)
                                    engine.togglePlayPause()
                                }
                            }
                        }
                    }
                    canvasMouseListenerRef[0] = mouseListener
                    canvas.addMouseListener(mouseListener)

                    val mouseMotionListener = object : MouseMotionAdapter() {
                        override fun mouseMoved(e: MouseEvent) {
                            val sx = e.xOnScreen
                            val sy = e.yOnScreen
                            SwingUtilities.invokeLater {
                                handlePhysicalPointerMove(sx, sy)
                            }
                        }
                    }
                    canvasMouseMotionListenerRef[0] = mouseMotionListener
                    canvas.addMouseMotionListener(mouseMotionListener)

                    val keyListener = object : KeyAdapter() {
                        override fun keyPressed(e: KeyEvent) {
                            val code = e.keyCode
                            val hasMod = e.isControlDown || e.isMetaDown || e.isAltDown
                            if (hasMod && code != KeyEvent.VK_F11) return
                            if (isTextInputFocused()) return
                            SwingUtilities.invokeLater {
                                handleUnifiedKeyCode(code)
                            }
                        }
                    }
                    canvasKeyListenerRef[0] = keyListener
                    canvas.addKeyListener(keyListener)

                    container.add(canvas, BorderLayout.CENTER)
                    container
                },
            )
        }
    }
}

// ════════════════════════════════════════════════════════════════════════════════
// Floating Per-Pixel Transparent Cinema HUD (1:1 macOS & Android TV Parity)
// ════════════════════════════════════════════════════════════════════════════════

@Composable
private fun WindowsFloatingPlayerHud(
    engine: WindowsMpvEngine,
    playbackState: WindowsMpvPlaybackState,
    title: String,
    subtitleLabel: String,
    isLiveStream: Boolean,
    isFullscreen: Boolean,
    activeSkipSegment: MediaSegment? = null,
    castMembers: List<CastMember> = emptyList(),
    searchingExternalSubtitles: Boolean = false,
    watchPartySession: WatchPartySession? = null,
    onWatchPartyEndOrLeave: () -> Unit = {},
    onWatchPartyToggleGuestControls: (Boolean) -> Unit = {},
    onNotifyCopied: (String) -> Unit = {},
    showHudTarget: Boolean,
    activePopover: WinPlayerPopover,
    serverSearchStatus: Pair<String, String>?,
    toastFeedback: WinToastFeedback?,
    fatalErrorMessage: String?,
    autoPlayVisible: Boolean,
    autoPlaySecondsLeft: Int,
    nextEpisode: Episode?,
    streams: List<StreamSource>,
    activeStreamId: String,
    failedStreamIds: Set<String>,
    durationRejectedStreamIds: Set<String> = emptySet(),
    externalSubtitles: List<SubtitleTrackOption>,
    episodes: List<Episode>,
    currentSeason: Int,
    currentEpisode: Int,
    playerSettings: PlayerSettings,
    onPhysicalPointerMove: (Int, Int) -> Unit,
    onWakeControls: () -> Unit,
    onVideoSingleClick: () -> Unit,
    onVideoDoubleClick: () -> Unit,
    onTogglePlayPause: () -> Unit = {},
    onSeekBy: (Double) -> Unit = {},
    onSeekTo: (Long) -> Unit = {},
    onBack: () -> Unit,
    onScrubbingChanged: (Boolean) -> Unit,
    onTogglePopover: (WinPlayerPopover) -> Unit,
    onClosePopover: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onSkipSegment: (MediaSegment) -> Unit = {},
    onSearchExternalSubtitles: () -> Unit = {},
    onSelectAudio: (Int) -> Unit,
    onSelectEmbeddedSub: (Int?) -> Unit,
    onSelectExternalSub: (SubtitleTrackOption) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onUpdateSettings: (PlayerSettings) -> Unit,
    onSwitchStream: (StreamSource) -> Unit,
    onAutoTestServers: () -> Unit,
    onPlayEpisode: (Episode) -> Unit,
    onCancelAutoPlay: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val accent = LocalAndromedaAccent.current

    // Pure GPU opacity animation (zero layout reflow, zero video resize)
    val hudAlpha by animateFloatAsState(
        targetValue = if (showHudTarget) 1f else 0f,
        animationSpec = tween(durationMillis = if (showHudTarget) 140 else 190),
        label = "winHudAlpha",
    )
    val hasSeekableLiveDvr = isLiveStream && playbackState.liveSeekable

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent()
                        if (ev.type == PointerEventType.Move) {
                            val pt = runCatching { MouseInfo.getPointerInfo()?.location }.getOrNull()
                            if (pt != null) {
                                onPhysicalPointerMove(pt.x, pt.y)
                            }
                        }
                    }
                }
            },
    ) {
        // 1. Open-Video Click / Double-Click Catcher (underneath floating HUD chrome)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(fatalErrorMessage) {
                    if (fatalErrorMessage != null) return@pointerInput
                    detectTapGestures(
                        onTap = { onVideoSingleClick() },
                        onDoubleTap = { onVideoDoubleClick() },
                    )
                },
        )

        // 2. Centered States: Error Card / Backup Failover Pill / Minimal Buffering Ring / Paused Cinema Controls
        if (fatalErrorMessage != null && activePopover == WinPlayerPopover.NONE) {
            WindowsFloatingErrorCard(
                message = fatalErrorMessage,
                hasMultipleServers = streams.size > 1,
                hasServers = streams.isNotEmpty(),
                onAutoTest = onAutoTestServers,
                onOpenServers = { onTogglePopover(WinPlayerPopover.SERVERS) },
                onBack = onBack,
                modifier = Modifier.align(Alignment.Center),
            )
        } else if (serverSearchStatus != null && activePopover == WinPlayerPopover.NONE) {
            // Slim, modern Pure OLED backup-server failover pill (only shown when server 1 actually failed)
            Row(
                modifier = Modifier
                    .align(Alignment.Center)
                    .widthIn(min = 260.dp, max = 440.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(HudPopoverSurface)
                    .border(BorderStroke(1.dp, HudGlassRim), RoundedCornerShape(999.dp))
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                CircularProgressIndicator(
                    color = accent.primary,
                    trackColor = Color(0x22FFFFFF),
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(22.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = serverSearchStatus.first,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (serverSearchStatus.second.isNotBlank()) {
                        Text(
                            text = serverSearchStatus.second,
                            color = CouchColors.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        } else if ((!playbackState.firstFrameReady || playbackState.buffering) &&
            fatalErrorMessage == null &&
            activePopover == WinPlayerPopover.NONE
        ) {
            // Mac-matched 3D white wireframe cube buffering loader
            WiseBatCubeLoader(
                modifier = Modifier.align(Alignment.Center),
                size = 52.dp,
            )
        } else if (!playbackState.playing &&
            playbackState.firstFrameReady &&
            fatalErrorMessage == null &&
            activePopover == WinPlayerPopover.NONE &&
            !autoPlayVisible
        ) {
            // Single centered Mac-glass circular Play button (matches CinemaPlayerView.swift)
            var bigPlayHovered by remember { mutableStateOf(false) }
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(if (bigPlayHovered) Color(0xE028282E) else MacGlassBarSurface)
                    .border(BorderStroke(0.75.dp, MacGlassBorder), CircleShape)
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                when (awaitPointerEvent().type) {
                                    PointerEventType.Enter -> bigPlayHovered = true
                                    PointerEventType.Exit -> bigPlayHovered = false
                                    else -> Unit
                                }
                            }
                        }
                    }
                    .clickable {
                        onWakeControls()
                        onTogglePlayPause()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = AndromedaIcons.PlayerPlay,
                    contentDescription = strings.playerPlay,
                    tint = Color.White,
                    modifier = Modifier.size(34.dp).offset(x = 2.dp),
                )
            }
        }

        // Pause "X-Ray" Cast Strip (Desktop default ON, zero blur, never on Live Sports)
        if (!playbackState.playing &&
            !playbackState.buffering &&
            !isLiveStream &&
            fatalErrorMessage == null &&
            activePopover == WinPlayerPopover.NONE &&
            !autoPlayVisible &&
            castMembers.isNotEmpty()
        ) {
            PauseXRayCastStrip(
                castMembers = castMembers,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 32.dp, bottom = if (hudAlpha > 0.01f) 132.dp else 28.dp),
            )
        }

        // Floating Skip Intro / Skip Recap pill (Spacebar or click to skip)
        if (activeSkipSegment != null &&
            !isLiveStream &&
            activePopover == WinPlayerPopover.NONE &&
            !autoPlayVisible &&
            fatalErrorMessage == null
        ) {
            SkipSegmentOverlayPill(
                segment = activeSkipSegment,
                isTv = false,
                onSkip = { onSkipSegment(activeSkipSegment) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 32.dp, bottom = if (hudAlpha > 0.01f) 132.dp else 32.dp),
            )
        }

        // Brief Action Feedback Toast anchored cleanly at top center (AlertToast design)
        if (toastFeedback != null) {
            val (title, description) = remember(toastFeedback.label) {
                splitAlertToastMessage(toastFeedback.label)
            }
            val (variant, iconOverride) = when (toastFeedback.icon) {
                Icons.Rounded.Warning -> AlertToastVariant.WARNING to null
                Icons.Rounded.ContentCopy -> AlertToastVariant.SUCCESS to null
                else -> {
                    val inferred = inferAlertToastVariant(toastFeedback.label)
                    if (inferred == AlertToastVariant.WARNING || inferred == AlertToastVariant.ERROR) {
                        inferred to null
                    } else {
                        AlertToastVariant.INFO to toastFeedback.icon
                    }
                }
            }
            AlertToastCard(
                variant = variant,
                title = title,
                description = description,
                iconOverride = iconOverride,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 24.dp, start = 24.dp, end = 24.dp)
                    .widthIn(min = 200.dp, max = 440.dp),
            )
        }

        // Standalone Watch Party buffering indicator (visible even when HUD fades out)
        watchPartySession?.takeUnless { it.isHost }?.caption?.takeIf { it.isNotBlank() }?.let { caption ->
            Text(
                text = caption,
                color = Color.White,
                fontSize = 24.sp,
                lineHeight = 29.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 36.dp, vertical = 64.dp)
                    .background(Color.Black.copy(alpha = 0.72f)).padding(horizontal = 8.dp),
            )
        }

        watchPartySession?.bufferingBy?.takeIf { it.isNotBlank() && hudAlpha <= 0.01f }?.let { bufName ->
            WatchPartyBufferingBadge(
                name = bufName,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 20.dp, end = 28.dp),
            )
        }

        // 3. Minimal Mac-Matched Top Bar (88dp fade + 34dp Back circle + Title & Subtitle + Watch Party)
        if (hudAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .height(88.dp)
                    .graphicsLayer { alpha = hudAlpha }
                    .background(MacTopFade)
                    .padding(horizontal = 24.dp, vertical = 14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f, fill = false),
                    ) {
                        WindowsFloatingBackButton(
                            contentDescription = strings.backBtn,
                            onClick = onBack,
                        )
                        Column(
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                            modifier = Modifier.weight(1f, fill = false),
                        ) {
                            Text(
                                text = title,
                                color = Color.White,
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (subtitleLabel.isNotBlank()) {
                                Text(
                                    text = subtitleLabel,
                                    color = Color(0xADFFFFFF),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    watchPartySession?.let { wp ->
                        WatchPartyPlayerHudPill(
                            session = wp,
                            onEndOrLeave = onWatchPartyEndOrLeave,
                            onNotifyCopied = onNotifyCopied,
                            onOpenDrawer = { onTogglePopover(WinPlayerPopover.WATCH_PARTY) },
                            showBufferingNotice = true,
                        )
                    }
                }
            }
        }

        // 4. Floating Auto-Play Next Episode Card (zero video squeeze)
        if (autoPlayVisible && nextEpisode != null && activePopover == WinPlayerPopover.NONE) {
            WindowsFloatingAutoPlayCard(
                episode = nextEpisode,
                secondsLeft = autoPlaySecondsLeft,
                onPlayNow = { onPlayEpisode(nextEpisode) },
                onCancel = onCancelAutoPlay,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 32.dp, bottom = if (hudAlpha > 0.05f) 132.dp else 28.dp),
            )
        }

        // 5. Floating Popover Card (Subtitles & Style / Audio / Quality / Servers / Episodes / Watch Party)
        if (activePopover != WinPlayerPopover.NONE) {
            WindowsFloatingPopoverCard(
                popover = activePopover,
                isFrench = strings.isFrench,
                isLiveStream = isLiveStream,
                playbackState = playbackState,
                externalSubtitles = externalSubtitles,
                streams = streams,
                activeStreamId = activeStreamId,
                failedStreamIds = failedStreamIds,
                durationRejectedStreamIds = durationRejectedStreamIds,
                episodes = episodes,
                currentSeason = currentSeason,
                currentEpisode = currentEpisode,
                playerSettings = playerSettings,
                searchingExternalSubtitles = searchingExternalSubtitles,
                watchPartySession = watchPartySession,
                onWatchPartyToggleGuestControls = onWatchPartyToggleGuestControls,
                onWatchPartyEndOrLeave = onWatchPartyEndOrLeave,
                onNotifyCopied = onNotifyCopied,
                onSearchExternalSubtitles = onSearchExternalSubtitles,
                onClose = onClosePopover,
                onSelectAudio = onSelectAudio,
                onSelectEmbeddedSub = onSelectEmbeddedSub,
                onSelectExternalSub = onSelectExternalSub,
                onSelectSpeed = onSelectSpeed,
                onUpdateSettings = onUpdateSettings,
                onSwitchStream = onSwitchStream,
                onAutoTestServers = onAutoTestServers,
                onPlayEpisode = onPlayEpisode,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 32.dp, bottom = 114.dp),
            )
        }

        // 6. Mac-Matched Floating Frosted Bottom Bar (no heavy black gradient box underneath)
        // Mounted & collecting `engine.timeline` ONLY while visible (`hudAlpha > 0.01f`) ->
        // ZERO Compose recompositions during steady-state playback!
        if (hudAlpha > 0.01f && fatalErrorMessage == null && (playbackState.firstFrameReady || activePopover != WinPlayerPopover.NONE)) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .graphicsLayer { alpha = hudAlpha },
                contentAlignment = Alignment.BottomCenter,
            ) {
                WindowsFloatingBottomCapsule(
                    engine = engine,
                    playbackState = playbackState,
                    isLiveStream = isLiveStream,
                    isFullscreen = isFullscreen,
                    activePopover = activePopover,
                    hasServers = streams.isNotEmpty(),
                    hasEpisodes = episodes.isNotEmpty() && !isLiveStream,
                    hasWatchParty = watchPartySession != null,
                    onScrubbingChanged = onScrubbingChanged,
                    onWakeControls = onWakeControls,
                    onTogglePlayPause = onTogglePlayPause,
                    onSeekBy = onSeekBy,
                    onSeekTo = onSeekTo,
                    onTogglePopover = onTogglePopover,
                    onToggleFullscreen = onToggleFullscreen,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                )
            }
        }
    }
}

/**
 * Redesigned Airy Open-Cinema Bottom Transport Dock (Pure OLED Black + dynamic [LocalAndromedaAccent]).
 * Collects [WindowsMpvEngine.timeline] ONLY while visible (`hudAlpha > 0.01f`).
 */
@Composable
private fun WindowsFloatingBottomCapsule(
    engine: WindowsMpvEngine,
    playbackState: WindowsMpvPlaybackState,
    isLiveStream: Boolean,
    isFullscreen: Boolean,
    activePopover: WinPlayerPopover,
    hasServers: Boolean,
    hasEpisodes: Boolean,
    hasWatchParty: Boolean = false,
    onScrubbingChanged: (Boolean) -> Unit,
    onWakeControls: () -> Unit,
    onTogglePlayPause: () -> Unit = {},
    onSeekBy: (Double) -> Unit = {},
    onSeekTo: (Long) -> Unit = {},
    onTogglePopover: (WinPlayerPopover) -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val accent = LocalAndromedaAccent.current
    val timeline by engine.timeline.collectAsState()
    var scrubbingLocal by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var hoverFraction by remember { mutableStateOf<Float?>(null) }
    var hoverTrackX by remember { mutableFloatStateOf(0f) }
    var showTotalInsteadOfRemaining by remember { mutableStateOf(false) }

    val isBehindLive = isLiveStream && timeline.behindLiveSec > 18L
    val showScrubTrack = !isLiveStream
    val hasActiveSub = playbackState.subtitleTracks.any { it.selected } ||
        playbackState.activeExternalSubId != null

    val durMs = timeline.durationMs.coerceAtLeast(0L)
    val displayPosMs = if (scrubbingLocal && !isLiveStream && durMs > 0L) {
        (scrubFraction.coerceIn(0f, 1f) * durMs.toFloat()).roundToLong()
    } else {
        timeline.positionMs.coerceAtLeast(0L)
    }
    val remainingMs = (durMs - displayPosMs).coerceAtLeast(0L)

    val currentScrubFraction = when {
        scrubbingLocal -> scrubFraction
        durMs > 0L -> (timeline.positionMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f)
        else -> 0f
    }

    val activePreviewFraction = when {
        scrubbingLocal -> scrubFraction
        hoverFraction != null -> hoverFraction
        else -> null
    }
    val tooltipText = activePreviewFraction?.let { hf ->
        if (!isLiveStream && durMs > 0L) {
            formatWinPlayerTime((hf.coerceIn(0f, 1f) * durMs.toFloat()).roundToLong())
        } else {
            null
        }
    }

    val density = LocalDensity.current
    var bubbleWidthPx by remember { mutableIntStateOf(0) }

    BoxWithConstraints(modifier = modifier) {
        val barWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val innerPadPx = with(density) { 18.dp.toPx() }
        val trackWidthPx = (barWidthPx - innerPadPx * 2f).coerceAtLeast(1f)
        // Chromecast-parity Floating Scrub Timestamp Preview Bubble anchored above cursor/drag X
        if (showScrubTrack && tooltipText != null) {
            val anchorX = if (scrubbingLocal) {
                innerPadPx + scrubFraction.coerceIn(0f, 1f) * trackWidthPx
            } else {
                innerPadPx + hoverTrackX.coerceIn(0f, trackWidthPx)
            }
            val halfW = bubbleWidthPx / 2f
            val clampedLeft = (anchorX - halfW)
                .coerceIn(0f, (barWidthPx - bubbleWidthPx).coerceAtLeast(0f))
                .roundToInt()
            val bubbleLiftPx = with(density) { 44.dp.toPx().roundToInt() }
            val caretOffsetPx = (anchorX - clampedLeft).coerceIn(
                with(density) { 10.dp.toPx() },
                (bubbleWidthPx - with(density) { 10.dp.toPx() }).coerceAtLeast(with(density) { 10.dp.toPx() }),
            )

            Column(
                modifier = Modifier
                    .zIndex(10f)
                    .align(Alignment.TopStart)
                    .offset { IntOffset(clampedLeft, -bubbleLiftPx) },
            ) {
                Box(
                    modifier = Modifier
                        .onSizeChanged { sz -> if (sz.width > 0) bubbleWidthPx = sz.width }
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xF50B0D14))
                        .border(BorderStroke(1.5.dp, Color.White), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tooltipText,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                    )
                }
                Canvas(
                    modifier = Modifier
                        .width(with(density) { bubbleWidthPx.coerceAtLeast(20).toDp() })
                        .height(6.dp),
                ) {
                    val cx = caretOffsetPx.coerceIn(6.dp.toPx(), (size.width - 6.dp.toPx()).coerceAtLeast(6.dp.toPx()))
                    val tri = Path().apply {
                        moveTo(cx - 5.dp.toPx(), 0f)
                        lineTo(cx + 5.dp.toPx(), 0f)
                        lineTo(cx, 5.5.dp.toPx())
                        close()
                    }
                    drawPath(tri, color = Color.White)
                }
            }
        }

        // Single macOS-standard floating frosted dark charcoal control bar (RoundedCornerShape 18dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(MacGlassBarSurface)
                .background(HudGlassSheen)
                .border(BorderStroke(0.75.dp, MacGlassBorder), RoundedCornerShape(18.dp))
                .pointerInput(Unit) { detectTapGestures { onWakeControls() } }
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Row 1: Full-width precision scrub rail (VOD only — completely hidden on LIVE / Live Sports)
            if (showScrubTrack) {
                WindowsPrecisionTrackRail(
                    fraction = currentScrubFraction,
                    enabled = durMs > 0L,
                    activeColor = Color.White,
                    restingHeightDp = 4f,
                    hoverHeightDp = 6.5f,
                    knobSizeDp = 13f,
                    showHoverPreview = true,
                    onHoverChanged = { frac, localX ->
                        hoverFraction = frac
                        hoverTrackX = localX
                    },
                    onChange = { frac ->
                        onWakeControls()
                        scrubbingLocal = true
                        onScrubbingChanged(true)
                        scrubFraction = frac
                    },
                    onCommit = { frac ->
                        if (durMs > 0L) {
                            val target = (frac.coerceIn(0f, 1f) * durMs.toFloat()).roundToLong()
                            onSeekTo(target)
                        }
                        scrubbingLocal = false
                        onScrubbingChanged(false)
                    },
                    modifier = Modifier.fillMaxWidth().height(16.dp),
                )
            }

            // Row 2: Unified macOS-standard Left & Right Control Clusters
            Row(
                modifier = Modifier.fillMaxWidth().height(36.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    // Primary circular white Play/Pause button (34dp matching macOS)
                    Surface(
                        onClick = {
                            onWakeControls()
                            onTogglePlayPause()
                        },
                        shape = CircleShape,
                        color = Color.White,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (playbackState.playing) AndromedaIcons.PlayerPause else AndromedaIcons.PlayerPlay,
                                contentDescription = if (playbackState.playing) strings.playerPause else strings.playerPlay,
                                tint = Color(0xFF09090B),
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }

                    if (!isLiveStream) {
                        WindowsHudIconButton(
                            icon = Icons.Rounded.Replay10,
                            contentDescription = strings.playerBack10s,
                            iconSizeDp = 19,
                            onClick = {
                                onWakeControls()
                                onSeekBy(-10.0)
                            },
                        )
                        WindowsHudIconButton(
                            icon = Icons.Rounded.Forward10,
                            contentDescription = strings.playerForward10s,
                            iconSizeDp = 19,
                            onClick = {
                                onWakeControls()
                                onSeekBy(10.0)
                            },
                        )
                    }

                    // Compact crimson LIVE / DIRECT jump-back pill
                    if (isLiveStream) {
                        val livePillLabel = if (isBehindLive) {
                            if (timeline.behindLiveSec > 0L) {
                                "${strings.playerLiveBadge} • -${formatWinPlayerTime(timeline.behindLiveSec * 1000L)}"
                            } else {
                                strings.playerBackToLive
                            }
                        } else {
                            strings.playerLiveBadge
                        }
                        Surface(
                            onClick = {
                                onWakeControls()
                                engine.jumpToSafeLiveEdge()
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isBehindLive) Color(0x24FFFFFF) else HudLiveCrimson,
                            border = if (isBehindLive) BorderStroke(1.dp, Color(0x61FFFFFF)) else null,
                        ) {
                            Row(
                                modifier = Modifier.height(25.dp).padding(horizontal = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (isBehindLive) Color(0xFFD0D5E0) else Color.White),
                                )
                                Text(
                                    text = livePillLabel,
                                    color = Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.4.sp,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    // Mute + inline 72dp volume slider (matching macOS)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        val volIcon = when {
                            playbackState.muted || playbackState.volume == 0 -> AndromedaIcons.PlayerVolumeOff
                            playbackState.volume < 50 -> AndromedaIcons.PlayerVolumeDown
                            else -> AndromedaIcons.PlayerVolumeUp
                        }
                        WindowsHudIconButton(
                            icon = volIcon,
                            contentDescription = "Mute",
                            iconSizeDp = 18,
                            onClick = {
                                onWakeControls()
                                engine.toggleMute()
                            },
                        )
                        WindowsPrecisionTrackRail(
                            fraction = if (playbackState.muted) 0f else (playbackState.volume.coerceIn(0, 100) / 100f),
                            enabled = true,
                            activeColor = Color.White,
                            restingHeightDp = 3.5f,
                            hoverHeightDp = 5.5f,
                            knobSizeDp = 11f,
                            showHoverPreview = false,
                            onChange = { frac ->
                                onWakeControls()
                                onScrubbingChanged(true)
                                engine.setVolume((frac * 100f).roundToInt())
                            },
                            onCommit = { frac ->
                                engine.setVolume((frac * 100f).roundToInt())
                                onScrubbingChanged(false)
                            },
                            modifier = Modifier.width(72.dp).height(16.dp),
                        )
                    }

                    // VOD-only elapsed / total tabular timestamp matching macOS (click to toggle remaining)
                    if (!isLiveStream) {
                        val elapsedText = formatWinPlayerTime(displayPosMs)
                        val rightText = if (durMs > 0L) {
                            if (showTotalInsteadOfRemaining) {
                                "-${formatWinPlayerTime(remainingMs)}"
                            } else {
                                formatWinPlayerTime(durMs)
                            }
                        } else {
                            "0:00"
                        }
                        Text(
                            text = "$elapsedText / $rightText",
                            color = Color(0xDBFFFFFF),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    onWakeControls()
                                    showTotalInsteadOfRemaining = !showTotalInsteadOfRemaining
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                }

                // Right Cluster: Unified macOS icon order & spacing
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (!isLiveStream) {
                        WindowsHudIconButton(
                            icon = AndromedaIcons.PlayerSubtitles,
                            contentDescription = strings.playerSubtitles,
                            active = activePopover == WinPlayerPopover.SUBTITLES || hasActiveSub,
                            onClick = { onTogglePopover(WinPlayerPopover.SUBTITLES) },
                        )
                    }

                    WindowsHudIconButton(
                        icon = AndromedaIcons.PlayerAudio,
                        contentDescription = strings.playerAudio,
                        active = activePopover == WinPlayerPopover.AUDIO,
                        onClick = { onTogglePopover(WinPlayerPopover.AUDIO) },
                    )

                    if (hasServers && !isLiveStream) {
                        WindowsHudIconButton(
                            icon = AndromedaIcons.PlayerQuality,
                            contentDescription = if (strings.isFrench) "Qualité" else "Quality",
                            active = activePopover == WinPlayerPopover.QUALITY,
                            onClick = { onTogglePopover(WinPlayerPopover.QUALITY) },
                        )
                    }

                    if (isLiveStream || hasServers) {
                        WindowsHudIconButton(
                            icon = AndromedaIcons.PlayerServers,
                            contentDescription = if (isLiveStream) strings.playerSources else strings.playerServers,
                            active = activePopover == WinPlayerPopover.SERVERS,
                            onClick = { onTogglePopover(WinPlayerPopover.SERVERS) },
                        )
                    }

                    if (hasEpisodes) {
                        WindowsHudIconButton(
                            icon = AndromedaIcons.PlayerEpisodes,
                            contentDescription = strings.playerEpisodes,
                            active = activePopover == WinPlayerPopover.EPISODES,
                            onClick = { onTogglePopover(WinPlayerPopover.EPISODES) },
                        )
                    }

                    if (hasWatchParty) {
                        WindowsHudIconButton(
                            icon = AndromedaIcons.PlayerWatchParty,
                            contentDescription = strings.wpDrawerTitle,
                            active = activePopover == WinPlayerPopover.WATCH_PARTY,
                            onClick = { onTogglePopover(WinPlayerPopover.WATCH_PARTY) },
                        )
                    }

                    WindowsHudIconButton(
                        icon = if (isFullscreen) AndromedaIcons.PlayerFullscreenExit else AndromedaIcons.PlayerFullscreenEnter,
                        contentDescription = if (strings.isFrench) "Plein écran" else "Fullscreen",
                        active = false,
                        iconSizeDp = 17,
                        onClick = onToggleFullscreen,
                    )
                }
            }
        }
    }
}

@Composable
private fun WindowsCenterGhostButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    var hovered by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (hovered) Color(0xCC18181E) else Color(0x990A0A0D))
            .border(BorderStroke(1.dp, if (hovered) HudGlassRimStrong else HudGlassRim), CircleShape)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        when (awaitPointerEvent().type) {
                            PointerEventType.Enter -> hovered = true
                            PointerEventType.Exit -> hovered = false
                            else -> Unit
                        }
                    }
                }
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun WindowsFloatingBackButton(
    contentDescription: String,
    onClick: () -> Unit,
) {
    var hovered by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(if (hovered) Color(0xE028282E) else MacGlassBarSurface)
            .border(BorderStroke(0.75.dp, MacGlassBorder), CircleShape)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        when (awaitPointerEvent().type) {
                            PointerEventType.Enter -> hovered = true
                            PointerEventType.Exit -> hovered = false
                            else -> Unit
                        }
                    }
                }
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = AndromedaIcons.BackArrow,
            contentDescription = contentDescription,
            tint = Color.White.copy(alpha = 0.92f),
            modifier = Modifier.size(17.dp),
        )
    }
}

@Composable
private fun WindowsHudIconButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean = false,
    iconSizeDp: Int = 18,
    onClick: () -> Unit,
) {
    var hovered by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(if (hovered) Color(0x26FFFFFF) else Color.Transparent)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        when (awaitPointerEvent().type) {
                            PointerEventType.Enter -> hovered = true
                            PointerEventType.Exit -> hovered = false
                            else -> Unit
                        }
                    }
                }
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val accent = LocalAndromedaAccent.current
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) accent.primary else Color(0xE6FFFFFF),
            modifier = Modifier.size(iconSizeDp.dp),
        )
    }
}

/**
 * macOS `ScrubTrackView` parity precision scrub & volume rail:
 * - Expands smoothly from `restingHeightDp` -> `hoverHeightDp` on hover/drag.
 * - Optional ghost hover preview tracking cursor X + floating timestamp tooltip callback.
 * - Crisp circular white knob on hover/drag.
 */
@Composable
private fun WindowsPrecisionTrackRail(
    fraction: Float,
    enabled: Boolean,
    activeColor: Color,
    restingHeightDp: Float,
    hoverHeightDp: Float,
    knobSizeDp: Float,
    showHoverPreview: Boolean,
    onHoverChanged: ((Float?, Float) -> Unit)? = null,
    onChange: (Float) -> Unit,
    onCommit: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val clamped = fraction.coerceIn(0f, 1f)
    var hovered by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var dragFrac by remember { mutableFloatStateOf(clamped) }
    var hoverFrac by remember { mutableStateOf<Float?>(null) }
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent()
                        val w = size.width.coerceAtLeast(1).toFloat()
                        when (ev.type) {
                            PointerEventType.Enter -> {
                                hovered = true
                                val x = ev.changes.firstOrNull()?.position?.x ?: 0f
                                val f = (x / w).coerceIn(0f, 1f)
                                hoverFrac = f
                                onHoverChanged?.invoke(f, x)
                            }
                            PointerEventType.Move -> {
                                val x = ev.changes.firstOrNull()?.position?.x ?: 0f
                                val f = (x / w).coerceIn(0f, 1f)
                                hoverFrac = f
                                onHoverChanged?.invoke(f, x)
                            }
                            PointerEventType.Exit -> {
                                hovered = false
                                if (!dragging) {
                                    hoverFrac = null
                                    onHoverChanged?.invoke(null, 0f)
                                }
                            }
                            else -> Unit
                        }
                    }
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val w = size.width.coerceAtLeast(1).toFloat()
                    val f = (offset.x / w).coerceIn(0f, 1f)
                    onChange(f)
                    onCommit(f)
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        val w = size.width.coerceAtLeast(1).toFloat()
                        dragFrac = (offset.x / w).coerceIn(0f, 1f)
                        hoverFrac = dragFrac
                        onHoverChanged?.invoke(dragFrac, offset.x.coerceIn(0f, w))
                        onChange(dragFrac)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val w = size.width.coerceAtLeast(1).toFloat()
                        val x = change.position.x.coerceIn(0f, w)
                        dragFrac = (x / w).coerceIn(0f, 1f)
                        hoverFrac = dragFrac
                        onHoverChanged?.invoke(dragFrac, x)
                        onChange(dragFrac)
                    },
                    onDragEnd = {
                        dragging = false
                        if (!hovered) {
                            hoverFrac = null
                            onHoverChanged?.invoke(null, 0f)
                        }
                        onCommit(dragFrac)
                    },
                    onDragCancel = {
                        dragging = false
                        if (!hovered) {
                            hoverFrac = null
                            onHoverChanged?.invoke(null, 0f)
                        }
                        onCommit(dragFrac)
                    },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val activeFrac = if (dragging) dragFrac else clamped
        val trackHeight = if (hovered || dragging) hoverHeightDp.dp else restingHeightDp.dp
        val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val knobSize = knobSizeDp.dp
        val knobPx = with(density) { knobSize.toPx() }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0x38FFFFFF)),
        ) {
            if (showHoverPreview && enabled) {
                val hf = hoverFrac
                if (hf != null && hf > activeFrac) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(hf)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0x4DFFFFFF)),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth(activeFrac)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (enabled) activeColor else Color(0x55FFFFFF)),
            )
        }

        if (enabled && (hovered || dragging)) {
            val knobOffsetX = ((activeFrac * widthPx) - knobPx * 0.5f)
                .coerceIn(0f, (widthPx - knobPx).coerceAtLeast(0f))
                .roundToInt()
            Box(
                modifier = Modifier
                    .offset { IntOffset(knobOffsetX, 0) }
                    .size(knobSize)
                    .clip(CircleShape)
                    .background(Color.White),
            )
        }
    }
}

/**
 * Floating macOS-parity popover anchored cleanly above the right side of the bottom capsule
 * (Subtitles & Style, Audio Tracks, Playback Speed, Quality & Servers, Episodes).
 * Floats OVER the video — zero horizontal video squeezing!
 */
@Composable
private fun WindowsFloatingPopoverCard(
    popover: WinPlayerPopover,
    isFrench: Boolean,
    isLiveStream: Boolean = false,
    playbackState: WindowsMpvPlaybackState,
    externalSubtitles: List<SubtitleTrackOption>,
    streams: List<StreamSource>,
    activeStreamId: String,
    failedStreamIds: Set<String>,
    durationRejectedStreamIds: Set<String> = emptySet(),
    episodes: List<Episode>,
    currentSeason: Int,
    currentEpisode: Int,
    playerSettings: PlayerSettings,
    searchingExternalSubtitles: Boolean = false,
    watchPartySession: WatchPartySession? = null,
    onWatchPartyToggleGuestControls: (Boolean) -> Unit = {},
    onWatchPartyEndOrLeave: () -> Unit = {},
    onNotifyCopied: (String) -> Unit = {},
    onSearchExternalSubtitles: () -> Unit = {},
    onClose: () -> Unit,
    onSelectAudio: (Int) -> Unit,
    onSelectEmbeddedSub: (Int?) -> Unit,
    onSelectExternalSub: (SubtitleTrackOption) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onUpdateSettings: (PlayerSettings) -> Unit,
    onSwitchStream: (StreamSource) -> Unit,
    onAutoTestServers: () -> Unit,
    onPlayEpisode: (Episode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val accent = LocalAndromedaAccent.current
    val multiSeason = remember(episodes) { episodes.map { it.season }.distinct().size > 1 }
    val activeStreamObj = remember(streams, activeStreamId) { streams.firstOrNull { it.id == activeStreamId } }
    var selectedQualityFilter by remember(activeStreamId) {
        mutableStateOf(activeStreamObj?.qualityTag?.trim().orEmpty())
    }
    val headerTitle = when (popover) {
        WinPlayerPopover.SUBTITLES -> strings.playerSubtitles
        WinPlayerPopover.AUDIO -> strings.playerAudioTracks
        WinPlayerPopover.QUALITY -> if (isFrench) "Qualité" else "Quality"
        WinPlayerPopover.SERVERS -> {
            if (isLiveStream) {
                strings.playerSources
            } else {
                val q = selectedQualityFilter.trim()
                if (q.isNotBlank() && streams.any { it.qualityTag.equals(q, ignoreCase = true) }) {
                    "${strings.playerServers} · $q"
                } else {
                    strings.playerServers
                }
            }
        }
        WinPlayerPopover.EPISODES -> if (!multiSeason && currentSeason > 0) {
            "${strings.playerEpisodes} · ${strings.seasonLabel} $currentSeason"
        } else {
            strings.playerEpisodes
        }
        WinPlayerPopover.WATCH_PARTY -> strings.wpDrawerTitle
        WinPlayerPopover.NONE -> ""
    }

    val popoverMaxHeight = when (popover) {
        WinPlayerPopover.SERVERS, WinPlayerPopover.EPISODES -> 460.dp
        else -> 640.dp
    }

    Column(
        modifier = modifier
            .width(410.dp)
            .heightIn(max = popoverMaxHeight)
            .clip(RoundedCornerShape(18.dp))
            .background(MacGlassPopoverSurface)
            .background(HudGlassSheen)
            .border(BorderStroke(0.75.dp, MacGlassBorder), RoundedCornerShape(18.dp))
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = headerTitle,
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            WindowsHudIconButton(
                icon = AndromedaIcons.PlayerClose,
                contentDescription = strings.closeBtn,
                iconSizeDp = 14,
                onClick = onClose,
            )
        }
        HorizontalDivider(color = Color(0x1FFFFFFF), modifier = Modifier.padding(horizontal = 16.dp))

        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            when (popover) {
                WinPlayerPopover.SUBTITLES -> {
                    val anySubActive = playbackState.subtitleTracks.any { it.selected } ||
                        playbackState.activeExternalSubId != null
                    item {
                        PopoverOptionRow(
                            primary = strings.playerOff,
                            secondary = null,
                            selected = !anySubActive,
                            onClick = { onSelectEmbeddedSub(null) },
                        )
                    }
                    items(playbackState.subtitleTracks.filter { !it.external }, key = { "emb_${it.id}" }) { sub ->
                        PopoverOptionRow(
                            primary = sub.displayLabel,
                            secondary = strings.playerEmbeddedTag,
                            selected = sub.selected && playbackState.activeExternalSubId == null,
                            onClick = { onSelectEmbeddedSub(sub.id) },
                        )
                    }
                    if (externalSubtitles.isNotEmpty()) {
                        item {
                            PopoverSectionHeader(strings.playerOnlineSubtitlesHeading)
                        }
                        items(externalSubtitles, key = { "ext_${it.id}" }) { ext ->
                            PopoverOptionRow(
                                primary = ext.label.ifBlank { ext.language.uppercase() },
                                secondary = ext.language.uppercase().takeIf { it.isNotBlank() },
                                selected = playbackState.activeExternalSubId == ext.id,
                                onClick = { onSelectExternalSub(ext) },
                            )
                        }
                    }
                    if (playbackState.subtitleTracks.none { !it.external } && externalSubtitles.isEmpty()) {
                        item {
                            Text(
                                text = strings.playerNoSubtitlesAvailable,
                                color = CouchColors.TextMuted,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }

                    item {
                        PopoverOptionRow(
                            primary = if (searchingExternalSubtitles) strings.playerSearchingSubsLabel else "🔍 ${strings.playerSearchExternalSubsBtn}",
                            secondary = null,
                            selected = false,
                            onClick = { if (!searchingExternalSubtitles) onSearchExternalSubtitles() },
                        )
                    }

                    // Subtitle Delay + Stepped Subtitle Size Slider
                    item {
                        HorizontalDivider(color = Color(0x18FFFFFF), modifier = Modifier.padding(vertical = 6.dp))
                        SubtitleDelayControlsRow(
                            currentOffsetMs = playerSettings.subtitleStyle.syncOffsetMs,
                            onChangeOffsetMs = { nextMs ->
                                onUpdateSettings(
                                    playerSettings.copy(
                                        subtitleStyle = playerSettings.subtitleStyle.copy(syncOffsetMs = nextMs),
                                    ),
                                )
                            },
                        )
                        Spacer(Modifier.height(8.dp))
                        val curSp = playerSettings.subtitleStyle.fontSizeSp.coerceIn(12f, 36f)
                        val pct = ((curSp / 18f) * 100f).roundToInt()
                        PopoverSectionHeader(strings.playerSubtitleSizeHeading)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        ) {
                            PopoverSegmentChip(
                                label = "A−",
                                selected = false,
                                onClick = {
                                    val next = (curSp - 2f).coerceIn(12f, 36f)
                                    onUpdateSettings(
                                        playerSettings.copy(
                                            subtitleStyle = playerSettings.subtitleStyle.copy(fontSizeSp = next),
                                        ),
                                    )
                                },
                            )
                            PopoverSegmentChip(
                                label = "$pct%",
                                selected = true,
                                onClick = {
                                    onUpdateSettings(
                                        playerSettings.copy(
                                            subtitleStyle = playerSettings.subtitleStyle.copy(fontSizeSp = 18f),
                                        ),
                                    )
                                },
                            )
                            PopoverSegmentChip(
                                label = "A+",
                                selected = false,
                                onClick = {
                                    val next = (curSp + 2f).coerceIn(12f, 36f)
                                    onUpdateSettings(
                                        playerSettings.copy(
                                            subtitleStyle = playerSettings.subtitleStyle.copy(fontSizeSp = next),
                                        ),
                                    )
                                },
                            )
                        }
                    }
                }

                WinPlayerPopover.AUDIO -> {
                    if (playbackState.audioTracks.isEmpty()) {
                        item {
                            PopoverOptionRow(
                                primary = if (isFrench) "Audio par défaut" else "Default Audio",
                                secondary = null,
                                selected = true,
                                onClick = onClose,
                            )
                        }
                    } else {
                        items(playbackState.audioTracks, key = { it.id }) { track ->
                            PopoverOptionRow(
                                primary = track.displayLabel,
                                secondary = track.lang.uppercase().takeIf { it.isNotBlank() },
                                selected = track.selected,
                                onClick = { onSelectAudio(track.id) },
                            )
                        }
                    }
                }

                WinPlayerPopover.QUALITY -> {
                    val tierOrder = listOf("4K", "1080p", "720p", "480p")
                    val tiersPresent = tierOrder.filter { t -> streams.any { it.qualityTag.equals(t, ignoreCase = true) } }
                    items(tiersPresent, key = { "q_$it" }) { tier ->
                        val matching = streams.filter { it.qualityTag.equals(tier, ignoreCase = true) }
                        val countTxt = if (isFrench) {
                            "${matching.count()} serveur${if (matching.size > 1) "s" else ""}"
                        } else {
                            "${matching.count()} server${if (matching.size > 1) "s" else ""}"
                        }
                        PopoverOptionRow(
                            primary = "$tier · $countTxt",
                            secondary = null,
                            selected = selectedQualityFilter.equals(tier, ignoreCase = true),
                            onClick = {
                                selectedQualityFilter = tier
                                val curMatches = activeStreamObj?.qualityTag.equals(tier, ignoreCase = true)
                                if (!curMatches) {
                                    val best = matching.firstOrNull { it.id !in failedStreamIds } ?: matching.firstOrNull()
                                    if (best != null) onSwitchStream(best)
                                } else {
                                    onClose()
                                }
                            },
                        )
                    }
                    item {
                        PopoverOptionRow(
                            primary = if (isFrench) "Toutes les qualités (${streams.size})" else "All Qualities (${streams.size})",
                            secondary = null,
                            selected = selectedQualityFilter.isBlank() || tiersPresent.isEmpty(),
                            onClick = {
                                selectedQualityFilter = ""
                                onClose()
                            },
                        )
                    }
                }

                WinPlayerPopover.SERVERS -> {
                    val q = selectedQualityFilter.trim()
                    val filteredStreams = if (q.isNotBlank()) {
                        streams.filter { it.qualityTag.equals(q, ignoreCase = true) }.ifEmpty { streams }
                    } else {
                        streams
                    }

                    if (filteredStreams.size > 1) {
                        item {
                            PopoverOptionRow(
                                primary = strings.playerAutoTestNextServer,
                                secondary = null,
                                selected = false,
                                leadingIcon = Icons.Rounded.Bolt,
                                onClick = onAutoTestServers,
                            )
                        }
                    }

                    items(filteredStreams, key = { it.id }) { st ->
                        val isRejectedShort = st.id in durationRejectedStreamIds && st.id != activeStreamId
                        val isFailed = st.id in failedStreamIds && st.id != activeStreamId
                        val name = st.displayServerName.ifBlank { st.title }
                            .replace("\r\n", " · ")
                            .replace("\n", " · ")
                            .trim()
                        val meta = listOfNotNull(
                            (if (isFrench) "En téléchargement" else "Downloading").takeIf { isRejectedShort },
                            (if (isFrench) "Échec" else "Failed").takeIf { isFailed && !isRejectedShort },
                            st.qualityTag.takeIf { it.isNotBlank() },
                            st.hdrTag.takeIf { it.isNotBlank() },
                            st.codecTag.takeIf { it.isNotBlank() },
                            st.audioChannels.takeIf { it.isNotBlank() },
                            st.audioLanguage.takeIf { it.isNotBlank() },
                            st.sizeTag.takeIf { it.isNotBlank() },
                        ).distinct().joinToString(" · ")
                        PopoverOptionRow(
                            primary = when {
                                isRejectedShort -> "⏳ $name"
                                isFailed -> "✗ $name"
                                else -> name
                            },
                            secondary = meta.ifBlank { st.description.take(64) },
                            selected = st.id == activeStreamId,
                            onClick = { onSwitchStream(st) },
                        )
                    }
                }

                WinPlayerPopover.EPISODES -> {
                    items(episodes, key = { "${it.season}_${it.episode}_${it.id}" }) { ep ->
                        val code = if (multiSeason) {
                            "S${ep.season} E${ep.episode.toString().padStart(2, '0')}"
                        } else {
                            "E${ep.episode.toString().padStart(2, '0')}"
                        }
                        PopoverOptionRow(
                            primary = "$code · ${ep.title}",
                            secondary = ep.overview.take(64).takeIf { it.isNotBlank() },
                            selected = ep.season == currentSeason && ep.episode == currentEpisode,
                            onClick = { onPlayEpisode(ep) },
                        )
                    }
                }

                WinPlayerPopover.WATCH_PARTY -> {
                    val wp = watchPartySession
                    if (wp != null) {
                        item {
                            val clipboard = LocalClipboardManager.current
                            var copiedLocal by remember(wp.roomCode) { mutableStateOf(false) }
                            LaunchedEffect(copiedLocal) {
                                if (copiedLocal) {
                                    delay(2_000L)
                                    copiedLocal = false
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0x16FFFFFF))
                                    .border(BorderStroke(0.75.dp, Color(0x28FFFFFF)), RoundedCornerShape(12.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "${strings.wpRoomPrefix} ${wp.roomCode}",
                                    color = Color.White,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Surface(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(wp.roomCode))
                                            copiedLocal = true
                                            onNotifyCopied(wp.roomCode)
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (copiedLocal) Color(0xFF1F9D55) else accent.primary,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                imageVector = if (copiedLocal) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                                contentDescription = null,
                                                tint = if (copiedLocal) Color.White else accent.onPrimary,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Text(
                                                text = if (copiedLocal) strings.wpCopiedFeedback else strings.wpCopyCodeBtn,
                                                color = if (copiedLocal) Color.White else accent.onPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                    Surface(
                                        onClick = onWatchPartyEndOrLeave,
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0x33FF453A),
                                        border = BorderStroke(1.dp, Color(0x66FF453A)),
                                    ) {
                                        Text(
                                            text = if (wp.isHost) strings.wpEndPartyBtn else strings.wpLeavePartyBtn,
                                            color = CouchColors.DangerCoral,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        )
                                    }
                                }
                            }
                        }
                        if (wp.isHost) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = strings.wpAllowGuestControlsLabel,
                                        color = Color.White,
                                        fontSize = 12.5.sp,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                                    )
                                    Switch(
                                        checked = wp.allowGuestControls,
                                        onCheckedChange = onWatchPartyToggleGuestControls,
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = accent.onPrimary,
                                            checkedTrackColor = accent.primary,
                                        ),
                                    )
                                }
                            }
                        }
                        item {
                            PopoverSectionHeader("${strings.wpParticipantsLabel} (${wp.participants.size.coerceAtLeast(1)})")
                        }
                        items(wp.participants, key = { it.id.ifBlank { it.name } }) { p ->
                            val roleTag = buildString {
                                if (p.isHost) append(if (isFrench) "Hôte" else "Host")
                                else if (p.isGuest) append(if (isFrench) "Invité" else "Guest")
                                if (p.isBuffering) {
                                    if (isNotEmpty()) append(" · ")
                                    append(if (isFrench) "Chargement…" else "Buffering…")
                                }
                            }.takeIf { it.isNotBlank() }
                            PopoverOptionRow(
                                primary = p.name,
                                secondary = roleTag,
                                selected = p.isHost,
                                onClick = {},
                            )
                        }
                    }
                }

                WinPlayerPopover.NONE -> Unit
            }
        }
    }
}

@Composable
private fun PopoverSectionHeader(text: String) {
    Text(
        text = text.uppercase(),
        color = Color(0x88FFFFFF),
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.6.sp,
        modifier = Modifier.padding(start = 6.dp, top = 6.dp, bottom = 2.dp),
    )
}

@Composable
private fun PopoverSegmentChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(11.dp),
        color = if (selected) Color.White else Color(0x24FFFFFF),
    ) {
        Text(
            text = label,
            color = if (selected) Color.Black else Color(0xE0FFFFFF),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun PopoverOptionRow(
    primary: String,
    secondary: String?,
    selected: Boolean,
    leadingIcon: ImageVector? = null,
    onClick: () -> Unit,
) {
    var hovered by remember { mutableStateOf(false) }
    val bg = when {
        selected && hovered -> Color(0x47FFFFFF)
        selected -> Color(0x33FFFFFF)
        hovered -> Color(0x24FFFFFF)
        else -> Color.Transparent
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        when (awaitPointerEvent().type) {
                            PointerEventType.Enter -> hovered = true
                            PointerEventType.Exit -> hovered = false
                            else -> Unit
                        }
                    }
                }
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(15.dp),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = primary,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!secondary.isNullOrBlank()) {
                Text(
                    text = secondary,
                    color = Color(0x9EFFFFFF),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun WindowsFloatingAutoPlayCard(
    episode: Episode,
    secondsLeft: Int,
    onPlayNow: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = modifier
            .width(328.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MacGlassPopoverSurface)
            .background(HudGlassSheen)
            .border(BorderStroke(0.75.dp, MacGlassBorder), RoundedCornerShape(18.dp))
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        val accent = LocalAndromedaAccent.current
        Text(
            text = strings.playerNextEpisodeCountdownTemplate.replace("{s}", secondsLeft.toString()).uppercase(),
            color = accent.primary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
        )
        Text(
            text = "S${episode.season} · E${episode.episode.toString().padStart(2, '0')} · ${episode.title}",
            color = Color.White,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(1.5.dp))
                .background(Color(0x29FFFFFF)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth((1f - (secondsLeft.coerceIn(0, 10) / 10f)).coerceIn(0.05f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(accent.primary),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                onClick = onPlayNow,
                shape = RoundedCornerShape(15.dp),
                color = accent.primary,
            ) {
                Box(
                    modifier = Modifier.height(30.dp).padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "▶  ${strings.playerPlayNowBtn}",
                        color = accent.onPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            Surface(
                onClick = onCancel,
                shape = RoundedCornerShape(15.dp),
                color = Color(0x1FFFFFFF),
                border = BorderStroke(0.75.dp, Color(0x2EFFFFFF)),
            ) {
                Box(
                    modifier = Modifier.height(30.dp).padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = strings.cancelBtn,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun WindowsFloatingErrorCard(
    message: String,
    hasMultipleServers: Boolean,
    hasServers: Boolean,
    onAutoTest: () -> Unit,
    onOpenServers: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = modifier
            .widthIn(min = 340.dp, max = 440.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MacGlassPopoverSurface)
            .background(HudGlassSheen)
            .border(BorderStroke(0.75.dp, MacGlassBorder), RoundedCornerShape(20.dp))
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = strings.playerUnableToPlayServer,
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = message,
            color = Color(0xBFFFFFFF),
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val accent = LocalAndromedaAccent.current
            if (hasMultipleServers) {
                Surface(
                    onClick = onAutoTest,
                    shape = RoundedCornerShape(14.dp),
                    color = accent.primary,
                ) {
                    Box(
                        modifier = Modifier.height(30.dp).padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (strings.isFrench) "Tester les serveurs" else "Auto-Test Servers",
                            color = accent.onPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            if (hasServers) {
                Surface(
                    onClick = onOpenServers,
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                ) {
                    Box(
                        modifier = Modifier.height(30.dp).padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (strings.isFrench) "Choisir un serveur" else "Choose Server",
                            color = Color.Black,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            Surface(
                onClick = onBack,
                shape = RoundedCornerShape(14.dp),
                color = Color(0x2EFFFFFF),
            ) {
                Box(
                    modifier = Modifier.height(30.dp).padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = strings.backBtn,
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

private fun formatSpeedLabel(speed: Float): String {
    val clean = if (abs(speed - speed.roundToInt()) < 0.01f) {
        "${speed.roundToInt()}"
    } else {
        "$speed".trimEnd('0').trimEnd('.')
    }
    return "${clean}×"
}

private fun formatWinPlayerTime(ms: Long): String {
    val totalSec = (ms / 1_000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
        "%d:%02d:%02d".format(h, m, s)
    } else {
        "%d:%02d".format(m, s)
    }
}

private fun findWindowsNextEpisode(detail: MediaDetail?, season: Int, episode: Int): Episode? {
    if (detail == null || season <= 0 || episode <= 0) return null
    val curSeason = detail.seasons.firstOrNull { it.number == season } ?: return null
    val sameSeasonNext = curSeason.episodes.firstOrNull { it.episode > episode }
    if (sameSeasonNext != null) return sameSeasonNext
    val nextSeason = detail.seasons.firstOrNull { it.number > season && it.episodes.isNotEmpty() }
    return nextSeason?.episodes?.firstOrNull()
}
