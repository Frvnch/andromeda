package dev.couchplay.desktop.player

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.data.simkl.SimklCandidate
import dev.couchplay.shared.data.simkl.SimklClient
import dev.couchplay.shared.data.sources.TorBoxProvider
import dev.couchplay.shared.model.Episode
import dev.couchplay.shared.model.MediaDetail
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.PlayerSettings
import dev.couchplay.shared.model.SimklProfileConfig
import dev.couchplay.shared.model.StreamSource
import dev.couchplay.shared.model.SubtitleLanguageFilter
import dev.couchplay.shared.model.SubtitleTrackOption
import dev.couchplay.shared.ui.components.LocalFocusTrapRegistry
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.WiseBatCubeLoader
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.awt.Canvas
import java.awt.Color as AwtColor
import java.awt.Frame
import java.awt.Window
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.MouseMotionAdapter
import javax.swing.SwingUtilities
import kotlin.math.roundToLong

private enum class WinPlayerDrawer {
    NONE,
    AUDIO,
    SUBTITLES,
    SERVERS,
    EPISODES,
}

private val PLAYBACK_SPEEDS = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

/**
 * Native In-Window Windows Cinema Player powered by bundled `libmpv-2.dll` (D3D11VA hardware decode).
 *
 * - Plays movies, TV episodes, and live sports directly inside Andromeda's single ComposeWindow
 *   (zero external browser downloads, zero Windows Media Player fallback).
 * - Disjoint Compose layout around [SwingPanel] guarantees custom controls and side drawers
 *   never suffer AWT heavyweight-over-lightweight clipping or multi-window transparency glitches.
 * - Full feature parity with macOS & Android TV: resume progress, 90% auto-watched + Simkl sync,
 *   EN/FR-only audio/subtitle filtering with VFQ priority, server switching, episode picker,
 *   subtitle styling, keyboard shortcuts, and fullscreen toggle.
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
    playerSettings: PlayerSettings,
    preferredLanguage: String,
    simklConfig: SimklProfileConfig,
    onUpdateSettings: (PlayerSettings) -> Unit,
    onSaveProgress: (positionMs: Long, durationMs: Long, streamUrl: String) -> Unit,
    onSwitchStream: (StreamSource, Long) -> Unit,
    onPlayEpisode: (Episode) -> Unit,
    onResolveSimklCandidate: suspend (MediaItem, Int, Int, String) -> SimklCandidate?,
    onConfirmSimklMark: suspend (SimklCandidate) -> Pair<Boolean, String>,
    onFirstFrameRendered: () -> Unit,
    onExit: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val strings = LocalAppStrings.current
    val focusTrapRegistry = LocalFocusTrapRegistry.current
    val effectivePrefLang = remember(preferredLanguage, playerSettings.preferredAudioLang) {
        preferredLanguage.ifBlank { playerSettings.preferredAudioLang }
    }

    var activeDrawer by remember(stream.id, season, episode) { mutableStateOf(WinPlayerDrawer.NONE) }
    var isFullscreen by remember {
        mutableStateOf((hostWindow as? Frame)?.extendedState?.and(Frame.MAXIMIZED_BOTH) != 0)
    }
    var controlsVisible by remember { mutableStateOf(true) }
    var lastInteractionMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    var scrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    var autoWatched90Triggered by remember(item.canonicalKey(), season, episode) { mutableStateOf(false) }
    var simklTriggered by remember(stream.id, season, episode) { mutableStateOf(false) }
    var accumulatedPlayMs by remember(stream.id, season, episode) { mutableLongStateOf(0L) }

    val nextEpisode = remember(detail, season, episode) { findWindowsNextEpisode(detail, season, episode) }
    var autoPlayDismissed by remember(stream.id, season, episode) { mutableStateOf(false) }
    var autoPlayVisible by remember { mutableStateOf(false) }
    var autoPlaySecondsLeft by remember { mutableIntStateOf(playerSettings.autoPlayCountdownSec) }

    val balancedStreams = remember(allStreams, stream.id, effectivePrefLang) {
        TorBoxProvider.selectBalancedStreams(
            streams = allStreams,
            perTierLimit = 6,
            maxTotal = 24,
            pinnedStreamId = stream.id,
            preferredLanguage = effectivePrefLang,
        )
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

    val subtitleLabel = remember(season, episode, episodeTitle, stream.providerName, stream.qualityTag) {
        if (season > 0 && episode > 0) {
            "S$season · E${episode.toString().padStart(2, '0')} $episodeTitle".trim()
        } else {
            listOf(stream.providerName, stream.qualityTag).filter { it.isNotBlank() }.joinToString(" · ")
        }
    }

    val initialIsLive = item.isLiveEvent || stream.isLive

    val engine = remember(stream.id, stream.url, season, episode) {
        var tickSaveCounter = 0
        var wasPlaying = true
        WindowsMpvEngine(
            preferredAudioLang = effectivePrefLang,
            onFirstFrame = {
                scope.launch(Dispatchers.Main) { onFirstFrameRendered() }
            },
            onTick1s = { posMs, durMs, playing ->
                if (initialIsLive) return@WindowsMpvEngine
                scope.launch(Dispatchers.Main) {
                    if (playing) {
                        accumulatedPlayMs += 1_000L
                        tickSaveCounter++
                        if (tickSaveCounter % 10 == 0 && durMs > 0L) {
                            onSaveProgress(posMs, durMs, stream.url)
                        }
                    } else if (wasPlaying && durMs > 0L) {
                        // Persist exact playback timestamp immediately upon pause
                        onSaveProgress(posMs, durMs, stream.url)
                    }
                    wasPlaying = playing

                    // Auto-mark watched (local + cloud + Simkl) once playback reaches 90% of total duration
                    if (!autoWatched90Triggered &&
                        durMs >= 30_000L && (posMs.toFloat() / durMs.toFloat()) >= 0.90f
                    ) {
                        autoWatched90Triggered = true
                        simklTriggered = true
                        onSaveProgress(posMs, durMs, stream.url)
                    }

                    // Secondary Simkl completion check if threshold < 90%
                    if (simklConfig.enabled && simklConfig.connected && !simklTriggered && !autoWatched90Triggered &&
                        durMs >= 180_000L && !autoPlayVisible &&
                        SimklClient.shouldTriggerCompletionPrompt(posMs, durMs, accumulatedPlayMs, simklConfig.thresholdPct)
                    ) {
                        simklTriggered = true
                        scope.launch {
                            val cand = onResolveSimklCandidate(item, season, episode, episodeTitle)
                            if (cand != null && simklConfig.autoMark) {
                                onConfirmSimklMark(cand)
                            }
                        }
                    }

                    if (nextEpisode != null && playerSettings.autoPlayNext && !autoPlayDismissed &&
                        !autoPlayVisible && durMs > 120_000L && (durMs - posMs) in 1L..15_000L
                    ) {
                        autoPlaySecondsLeft = playerSettings.autoPlayCountdownSec
                        autoPlayVisible = true
                    }
                }
            },
            onEnded = { dur ->
                if (initialIsLive) return@WindowsMpvEngine
                scope.launch(Dispatchers.Main) {
                    if (dur > 0L) onSaveProgress(dur, dur, stream.url)
                    if (nextEpisode != null && playerSettings.autoPlayNext && !autoPlayDismissed) {
                        autoPlaySecondsLeft = playerSettings.autoPlayCountdownSec
                        autoPlayVisible = true
                    }
                }
            },
        )
    }

    val playbackState by engine.state.collectAsState()
    val isLiveStream = initialIsLive || playbackState.isLiveStream
    val isBehindLive = isLiveStream && playbackState.behindLiveSec > 15L
    val hasSeekableLiveDvr = isLiveStream && playbackState.liveSeekable && playbackState.liveEdgeMs > 15_000L

    // Ensure EOF saves exact durationMs (VOD only)
    LaunchedEffect(playbackState.durationMs, playbackState.positionMs, isLiveStream) {
        if (!isLiveStream && playbackState.durationMs > 0L &&
            playbackState.positionMs >= playbackState.durationMs - 500L &&
            !autoWatched90Triggered && playbackState.durationMs >= 30_000L
        ) {
            autoWatched90Triggered = true
            onSaveProgress(playbackState.durationMs, playbackState.durationMs, stream.url)
        }
    }

    fun wakeControls() {
        lastInteractionMs = System.currentTimeMillis()
        if (!controlsVisible) controlsVisible = true
    }

    fun toggleFullscreen() {
        val frame = hostWindow as? Frame ?: return
        val currentlyMax = (frame.extendedState and Frame.MAXIMIZED_BOTH) != 0
        if (currentlyMax) {
            frame.extendedState = Frame.NORMAL
            isFullscreen = false
        } else {
            frame.extendedState = Frame.MAXIMIZED_BOTH
            isFullscreen = true
        }
        wakeControls()
    }

    fun saveAndExit() {
        val st = engine.state.value
        if (!initialIsLive && !st.isLiveStream && st.durationMs > 0L) {
            onSaveProgress(st.positionMs, st.durationMs, stream.url)
        }
        onExit()
    }

    // Live subtitle style sync
    LaunchedEffect(playerSettings.subtitleStyle) {
        engine.applySubtitleStyle(playerSettings.subtitleStyle)
    }

    // Auto-hide bars only in fullscreen when playing & no drawer open (avoids jitter in windowed mode)
    LaunchedEffect(isFullscreen, playbackState.playing, activeDrawer, autoPlayVisible, lastInteractionMs) {
        if (!isFullscreen || !playbackState.playing || activeDrawer != WinPlayerDrawer.NONE || autoPlayVisible) {
            controlsVisible = true
            return@LaunchedEffect
        }
        delay(3_500L)
        if (isFullscreen && playbackState.playing && activeDrawer == WinPlayerDrawer.NONE && !autoPlayVisible) {
            controlsVisible = false
        }
    }

    // Auto-play next episode countdown
    LaunchedEffect(autoPlayVisible) {
        if (!autoPlayVisible || nextEpisode == null) return@LaunchedEffect
        while (autoPlaySecondsLeft > 0 && autoPlayVisible) {
            delay(1_000L)
            autoPlaySecondsLeft--
        }
        if (autoPlayVisible) {
            autoPlayVisible = false
            val st = engine.state.value
            if (st.durationMs > 0L) onSaveProgress(st.positionMs, st.durationMs, stream.url)
            onPlayEpisode(nextEpisode)
        }
    }

    // Register Windows hardware headphone / media-key bridge (Bluetooth AVRCP Play/Pause & Stop)
    DisposableEffect(engine) {
        val bridge = WindowsMediaKeyBridge(
            onPlayPause = {
                val st = engine.state.value
                val willPause = st.playing
                engine.togglePlayPause()
                if (!initialIsLive && !st.isLiveStream && willPause && st.durationMs > 0L) {
                    onSaveProgress(st.positionMs, st.durationMs, stream.url)
                }
                wakeControls()
            },
            onStop = {
                engine.setPaused(true)
                val st = engine.state.value
                if (!initialIsLive && !st.isLiveStream && st.durationMs > 0L) {
                    onSaveProgress(st.positionMs, st.durationMs, stream.url)
                }
                wakeControls()
            },
        )
        bridge.start()
        onDispose {
            bridge.dispose()
        }
    }

    // Register Escape / Back priority: close drawer -> exit fullscreen -> save progress & exit player
    DisposableEffect(focusTrapRegistry, engine) {
        focusTrapRegistry.activePlayerBackHandler = {
            when {
                activeDrawer != WinPlayerDrawer.NONE -> {
                    activeDrawer = WinPlayerDrawer.NONE
                    true
                }
                isFullscreen -> {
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
            focusTrapRegistry.activePlayerBackHandler = null
            val st = engine.state.value
            if (!initialIsLive && !st.isLiveStream && st.durationMs > 0L) {
                onSaveProgress(st.positionMs, st.durationMs, stream.url)
            }
            engine.dispose()
        }
    }

    val attachedCanvasFlag = remember(engine) { booleanArrayOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // ── Top Cinema Header Bar ────────────────────────────────────────────
        if (controlsVisible || playbackState.errorMessage != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0A0C12))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PlayerIconPillButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    label = if (strings.isFrench) "Retour" else "Back",
                    active = false,
                    onClick = { saveAndExit() },
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = item.title,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (isLiveStream) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (isBehindLive) Color(0x30FFFFFF) else Color(0xFFE50914))
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = strings.playerLiveBadge,
                                    color = if (isBehindLive) Color(0xFFD6DBE6) else Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                    if (subtitleLabel.isNotBlank()) {
                        Text(
                            text = subtitleLabel,
                            color = CouchColors.TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (seasonEpisodes.isNotEmpty()) {
                    PlayerIconPillButton(
                        icon = Icons.Rounded.VideoLibrary,
                        label = if (strings.isFrench) "Épisodes" else "Episodes",
                        active = activeDrawer == WinPlayerDrawer.EPISODES,
                        onClick = {
                            wakeControls()
                            activeDrawer = if (activeDrawer == WinPlayerDrawer.EPISODES) WinPlayerDrawer.NONE else WinPlayerDrawer.EPISODES
                        },
                    )
                }

                if (balancedStreams.size > 1) {
                    PlayerIconPillButton(
                        icon = Icons.Rounded.Dns,
                        label = if (strings.isFrench) "Serveurs" else "Servers",
                        active = activeDrawer == WinPlayerDrawer.SERVERS,
                        onClick = {
                            wakeControls()
                            activeDrawer = if (activeDrawer == WinPlayerDrawer.SERVERS) WinPlayerDrawer.NONE else WinPlayerDrawer.SERVERS
                        },
                    )
                }

                PlayerIconPillButton(
                    icon = Icons.Rounded.GraphicEq,
                    label = if (strings.isFrench) "Audio" else "Audio",
                    active = activeDrawer == WinPlayerDrawer.AUDIO,
                    onClick = {
                        wakeControls()
                        activeDrawer = if (activeDrawer == WinPlayerDrawer.AUDIO) WinPlayerDrawer.NONE else WinPlayerDrawer.AUDIO
                    },
                )

                PlayerIconPillButton(
                    icon = Icons.Rounded.ClosedCaption,
                    label = if (strings.isFrench) "Sous-titres" else "Subtitles",
                    active = activeDrawer == WinPlayerDrawer.SUBTITLES,
                    onClick = {
                        wakeControls()
                        activeDrawer = if (activeDrawer == WinPlayerDrawer.SUBTITLES) WinPlayerDrawer.NONE else WinPlayerDrawer.SUBTITLES
                    },
                )

                PlayerIconPillButton(
                    icon = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                    label = null,
                    active = isFullscreen,
                    onClick = { toggleFullscreen() },
                )
            }
            HorizontalDivider(color = Color(0x18FFFFFF))
        }

        // ── Main Native Video Surface + Optional Side Drawer (Zero Clipping) ─
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                val errMsg = playbackState.errorMessage
                if (errMsg != null) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.padding(32.dp),
                    ) {
                        Text(
                            text = if (strings.isFrench) "Erreur du lecteur vidéo" else "Video Playback Error",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = errMsg,
                            style = MaterialTheme.typography.bodyLarge,
                            color = CouchColors.TextSecondary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (balancedStreams.size > 1) {
                                TvActionButton(
                                    label = if (strings.isFrench) "Changer de serveur" else "Switch Server",
                                    primary = false,
                                    onClick = { activeDrawer = WinPlayerDrawer.SERVERS },
                                )
                            }
                            TvActionButton(
                                label = if (strings.isFrench) "Retour aux détails" else "Back to Details",
                                primary = true,
                                onClick = { saveAndExit() },
                            )
                        }
                    }
                } else {
                    key(stream.id, stream.url, season, episode) {
                        SwingPanel(
                        background = Color.Black,
                        modifier = Modifier.fillMaxSize(),
                        factory = {
                            val canvas = object : Canvas() {
                                override fun addNotify() {
                                    super.addNotify()
                                    if (!attachedCanvasFlag[0]) {
                                        attachedCanvasFlag[0] = true
                                        SwingUtilities.invokeLater {
                                            if (isDisplayable) {
                                                engine.attachAndPlay(
                                                    canvas = this,
                                                    url = stream.url,
                                                    headers = stream.headers,
                                                    startPositionMs = if (initialIsLive) 0L else startPositionMs,
                                                    defaultSpeed = if (initialIsLive) 1.0f else playerSettings.defaultSpeed,
                                                    subtitleStyle = playerSettings.subtitleStyle,
                                                    isLive = initialIsLive,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            canvas.background = AwtColor.BLACK
                            canvas.isFocusable = true
                            canvas.ignoreRepaint = true

                            canvas.addComponentListener(object : ComponentAdapter() {
                                override fun componentShown(e: ComponentEvent?) {
                                    if (!attachedCanvasFlag[0] && canvas.isDisplayable) {
                                        attachedCanvasFlag[0] = true
                                        engine.attachAndPlay(
                                            canvas = canvas,
                                            url = stream.url,
                                            headers = stream.headers,
                                            startPositionMs = if (initialIsLive) 0L else startPositionMs,
                                            defaultSpeed = if (initialIsLive) 1.0f else playerSettings.defaultSpeed,
                                            subtitleStyle = playerSettings.subtitleStyle,
                                            isLive = initialIsLive,
                                        )
                                    }
                                }
                            })

                            canvas.addMouseListener(object : MouseAdapter() {
                                override fun mouseClicked(e: MouseEvent) {
                                    canvas.requestFocusInWindow()
                                    SwingUtilities.invokeLater {
                                        wakeControls()
                                        if (e.clickCount >= 2) {
                                            toggleFullscreen()
                                        } else {
                                            engine.togglePlayPause()
                                        }
                                    }
                                }
                            })

                            canvas.addMouseMotionListener(object : MouseMotionAdapter() {
                                override fun mouseMoved(e: MouseEvent) {
                                    SwingUtilities.invokeLater { wakeControls() }
                                }
                            })

                            canvas.addKeyListener(object : KeyAdapter() {
                                override fun keyPressed(e: KeyEvent) {
                                    SwingUtilities.invokeLater {
                                        wakeControls()
                                        when (e.keyCode) {
                                            KeyEvent.VK_SPACE,
                                            KeyEvent.VK_K,
                                            WindowsMediaKeyBridge.VK_MEDIA_PLAY_PAUSE,
                                            -> engine.togglePlayPause()
                                            WindowsMediaKeyBridge.VK_MEDIA_STOP -> {
                                                engine.setPaused(true)
                                                val st = engine.state.value
                                                if (!initialIsLive && !st.isLiveStream && st.durationMs > 0L) {
                                                    onSaveProgress(st.positionMs, st.durationMs, stream.url)
                                                }
                                            }
                                            KeyEvent.VK_LEFT -> {
                                                val st = engine.state.value
                                                if (initialIsLive || st.isLiveStream) engine.seekLiveBy(-10.0) else engine.seekBy(-10.0)
                                            }
                                            KeyEvent.VK_RIGHT -> {
                                                val st = engine.state.value
                                                if (initialIsLive || st.isLiveStream) engine.seekLiveBy(10.0) else engine.seekBy(10.0)
                                            }
                                            KeyEvent.VK_UP -> engine.setVolume(engine.state.value.volume + 5)
                                            KeyEvent.VK_DOWN -> engine.setVolume(engine.state.value.volume - 5)
                                            KeyEvent.VK_M -> engine.toggleMute()
                                            KeyEvent.VK_F -> toggleFullscreen()
                                            KeyEvent.VK_ESCAPE -> {
                                                when {
                                                    activeDrawer != WinPlayerDrawer.NONE -> activeDrawer = WinPlayerDrawer.NONE
                                                    isFullscreen -> toggleFullscreen()
                                                    else -> saveAndExit()
                                                }
                                            }
                                        }
                                    }
                                }
                            })

                            canvas
                        },
                        )
                    }
                }
            }

            // ── Slide-In Side Drawer (Audio / Subtitles / Servers / Episodes) ─
            if (activeDrawer != WinPlayerDrawer.NONE) {
                Box(
                    modifier = Modifier
                        .width(340.dp)
                        .fillMaxHeight()
                        .background(Color(0xFF0E1018))
                        .border(BorderStroke(1.dp, Color(0x1EFFFFFF))),
                ) {
                    WindowsPlayerSideDrawer(
                        drawer = activeDrawer,
                        isFrench = strings.isFrench,
                        playbackState = playbackState,
                        externalSubtitles = filteredExternalSubs,
                        streams = balancedStreams,
                        activeStreamId = stream.id,
                        episodes = seasonEpisodes,
                        currentSeason = season,
                        currentEpisode = episode,
                        playerSettings = playerSettings,
                        onClose = { activeDrawer = WinPlayerDrawer.NONE },
                        onSelectAudio = { trackId -> engine.selectAudioTrack(trackId) },
                        onSelectEmbeddedSub = { trackId -> engine.selectEmbeddedSubtitleTrack(trackId) },
                        onSelectExternalSub = { sub -> engine.loadExternalSubtitle(sub) },
                        onUpdateSettings = onUpdateSettings,
                        onSwitchStream = { chosen ->
                            val st = engine.state.value
                            val liveNow = initialIsLive || st.isLiveStream
                            if (!liveNow && st.durationMs > 0L) onSaveProgress(st.positionMs, st.durationMs, stream.url)
                            activeDrawer = WinPlayerDrawer.NONE
                            onSwitchStream(chosen, if (liveNow) 0L else st.positionMs)
                        },
                        onPlayEpisode = { ep ->
                            val st = engine.state.value
                            if (st.durationMs > 0L) onSaveProgress(st.positionMs, st.durationMs, stream.url)
                            activeDrawer = WinPlayerDrawer.NONE
                            onPlayEpisode(ep)
                        },
                    )
                }
            }
        }

        // ── Auto-Play Next Episode Banner ────────────────────────────────────
        if (autoPlayVisible && nextEpisode != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF141826))
                    .border(BorderStroke(1.dp, Color(0x338AB4F8)))
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (strings.isFrench) {
                            "Épisode suivant dans ${autoPlaySecondsLeft}s"
                        } else {
                            "Up Next in ${autoPlaySecondsLeft}s"
                        },
                        color = Color(0xFF93C5FD),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "S${nextEpisode.season} · E${nextEpisode.episode} — ${nextEpisode.title}",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvActionButton(
                        label = strings.cancelBtn,
                        primary = false,
                        compact = true,
                        onClick = {
                            autoPlayDismissed = true
                            autoPlayVisible = false
                        },
                    )
                    TvActionButton(
                        label = if (strings.isFrench) "Lire maintenant" else "Play Now",
                        primary = true,
                        compact = true,
                        onClick = {
                            autoPlayVisible = false
                            val st = engine.state.value
                            if (st.durationMs > 0L) onSaveProgress(st.positionMs, st.durationMs, stream.url)
                            onPlayEpisode(nextEpisode)
                        },
                    )
                }
            }
        }

        // ── Bottom Cinema Control Deck ───────────────────────────────────────
        if (controlsVisible && playbackState.errorMessage == null) {
            HorizontalDivider(color = Color(0x18FFFFFF))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0A0C12))
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (!isLiveStream) {
                    val durMs = playbackState.durationMs.coerceAtLeast(0L)
                    val displayPosMs = if (scrubbing && durMs > 0L) {
                        (scrubFraction.coerceIn(0f, 1f) * durMs.toFloat()).roundToLong()
                    } else {
                        playbackState.positionMs.coerceAtLeast(0L)
                    }
                    val sliderVal = if (scrubbing) {
                        scrubFraction
                    } else if (durMs > 0L) {
                        (playbackState.positionMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = formatWinPlayerTime(displayPosMs),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Slider(
                            value = sliderVal,
                            onValueChange = { frac ->
                                wakeControls()
                                scrubbing = true
                                scrubFraction = frac
                            },
                            onValueChangeFinished = {
                                if (durMs > 0L) {
                                    val target = (scrubFraction.coerceIn(0f, 1f) * durMs.toFloat()).roundToLong()
                                    engine.seekTo(target)
                                }
                                scrubbing = false
                            },
                            enabled = durMs > 0L,
                            modifier = Modifier.weight(1f).height(26.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = Color(0xFFE50914),
                                inactiveTrackColor = Color(0x33FFFFFF),
                            ),
                        )
                        Text(
                            text = formatWinPlayerTime(durMs),
                            color = CouchColors.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                } else if (hasSeekableLiveDvr) {
                    val safeEdgeMs = (playbackState.liveEdgeMs - 9_000L).coerceAtLeast(1L)
                    val liveSliderVal = if (scrubbing) {
                        scrubFraction
                    } else if (!isBehindLive) {
                        1f
                    } else {
                        (playbackState.positionMs.toFloat() / safeEdgeMs.toFloat()).coerceIn(0f, 1f)
                    }
                    val previewLagMs = if (scrubbing) {
                        if (scrubFraction >= 0.97f) 0L
                        else (playbackState.liveEdgeMs - (scrubFraction * safeEdgeMs).roundToLong()).coerceAtLeast(0L)
                    } else {
                        playbackState.behindLiveSec * 1000L
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = if (previewLagMs > 15_000L) "-${formatWinPlayerTime(previewLagMs)}" else strings.playerLiveBadge,
                            color = if (previewLagMs > 15_000L) CouchColors.TextSecondary else Color(0xFFFF4D57),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Slider(
                            value = liveSliderVal,
                            onValueChange = { frac ->
                                wakeControls()
                                scrubbing = true
                                scrubFraction = frac
                            },
                            onValueChangeFinished = {
                                engine.seekLiveToFraction(scrubFraction)
                                scrubbing = false
                            },
                            modifier = Modifier.weight(1f).height(26.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = Color(0xFFE50914),
                                inactiveTrackColor = Color(0x33FFFFFF),
                            ),
                        )
                        Text(
                            text = strings.playerLiveBadge,
                            color = if (isBehindLive) CouchColors.TextSecondary else Color(0xFFFF4D57),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    // Left: Transport controls
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            onClick = {
                                wakeControls()
                                engine.togglePlayPause()
                            },
                            shape = CircleShape,
                            color = Color.White,
                            modifier = Modifier.size(38.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (playbackState.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playbackState.playing) "Pause" else "Play",
                                    tint = Color.Black,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }

                        if (!isLiveStream || hasSeekableLiveDvr) {
                            PlayerIconPillButton(
                                icon = Icons.Rounded.Replay10,
                                label = null,
                                active = false,
                                onClick = {
                                    wakeControls()
                                    if (isLiveStream) engine.seekLiveBy(-10.0) else engine.seekBy(-10.0)
                                },
                            )
                            PlayerIconPillButton(
                                icon = Icons.Rounded.Forward10,
                                label = null,
                                active = false,
                                onClick = {
                                    wakeControls()
                                    if (isLiveStream) engine.seekLiveBy(10.0) else engine.seekBy(10.0)
                                },
                            )
                        }

                        if (isLiveStream) {
                            val livePillLabel = if (isBehindLive) {
                                if (playbackState.behindLiveSec > 0L) {
                                    "${strings.playerLiveBadge} • -${formatWinPlayerTime(playbackState.behindLiveSec * 1000L)}"
                                } else {
                                    strings.playerBackToLive
                                }
                            } else {
                                strings.playerLiveBadge
                            }
                            Surface(
                                onClick = {
                                    wakeControls()
                                    engine.jumpToSafeLiveEdge()
                                },
                                shape = RoundedCornerShape(999.dp),
                                color = if (isBehindLive) Color(0x22FFFFFF) else Color(0xFFE50914),
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isBehindLive) Color(0x66FFFFFF) else Color(0x66FF8A8E),
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(if (isBehindLive) Color(0xFFB4BAC8) else Color.White),
                                    )
                                    Text(
                                        text = livePillLabel,
                                        color = if (isBehindLive) Color(0xFFE0E4EE) else Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }

                        if (playbackState.buffering) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(start = 6.dp),
                            ) {
                                WiseBatCubeLoader(size = 18.dp)
                                Text(
                                    text = if (strings.isFrench) "Mise en mémoire tampon..." else "Buffering...",
                                    color = CouchColors.TextSecondary,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }

                    // Right: Volume & Playback Speed
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (!isLiveStream) {
                            val speedLabel = "${playbackState.speed}x".removeSuffix(".0x").let {
                                if (it.endsWith("x")) it else "${it}x"
                            }
                            Surface(
                                onClick = {
                                    wakeControls()
                                    val idx = PLAYBACK_SPEEDS.indexOfFirst { kotlin.math.abs(it - playbackState.speed) < 0.05f }
                                    val nextSpeed = PLAYBACK_SPEEDS[(idx + 1) % PLAYBACK_SPEEDS.size]
                                    engine.setSpeed(nextSpeed)
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0x18FFFFFF),
                                border = BorderStroke(1.dp, Color(0x26FFFFFF)),
                            ) {
                                Text(
                                    text = speedLabel,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }

                        PlayerIconPillButton(
                            icon = if (playbackState.muted || playbackState.volume == 0) {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeUp
                            },
                            label = null,
                            active = false,
                            onClick = {
                                wakeControls()
                                engine.toggleMute()
                            },
                        )

                        Slider(
                            value = if (playbackState.muted) 0f else (playbackState.volume.coerceIn(0, 100) / 100f),
                            onValueChange = { frac ->
                                wakeControls()
                                engine.setVolume((frac * 100f).toInt())
                            },
                            modifier = Modifier.width(110.dp).height(24.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = Color.White,
                                inactiveTrackColor = Color(0x33FFFFFF),
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerIconPillButton(
    icon: ImageVector,
    label: String?,
    active: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (active) Color(0x388AB4F8) else Color(0x16FFFFFF),
        border = BorderStroke(1.dp, if (active) Color(0x998AB4F8) else Color(0x22FFFFFF)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (label != null) 11.dp else 9.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) Color(0xFFBFDBFE) else Color.White,
                modifier = Modifier.size(18.dp),
            )
            if (label != null) {
                Text(
                    text = label,
                    color = if (active) Color(0xFFBFDBFE) else Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun WindowsPlayerSideDrawer(
    drawer: WinPlayerDrawer,
    isFrench: Boolean,
    playbackState: WindowsMpvPlaybackState,
    externalSubtitles: List<SubtitleTrackOption>,
    streams: List<StreamSource>,
    activeStreamId: String,
    episodes: List<Episode>,
    currentSeason: Int,
    currentEpisode: Int,
    playerSettings: PlayerSettings,
    onClose: () -> Unit,
    onSelectAudio: (Int) -> Unit,
    onSelectEmbeddedSub: (Int?) -> Unit,
    onSelectExternalSub: (SubtitleTrackOption) -> Unit,
    onUpdateSettings: (PlayerSettings) -> Unit,
    onSwitchStream: (StreamSource) -> Unit,
    onPlayEpisode: (Episode) -> Unit,
) {
    val title = when (drawer) {
        WinPlayerDrawer.AUDIO -> if (isFrench) "Pistes audio (EN / FR)" else "Audio Tracks (EN / FR)"
        WinPlayerDrawer.SUBTITLES -> if (isFrench) "Sous-titres (EN / FR)" else "Subtitles (EN / FR)"
        WinPlayerDrawer.SERVERS -> if (isFrench) "Serveurs / Sources" else "Servers / Sources"
        WinPlayerDrawer.EPISODES -> if (isFrench) "Épisodes" else "Episodes"
        WinPlayerDrawer.NONE -> ""
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
            Surface(
                onClick = onClose,
                shape = CircleShape,
                color = Color(0x18FFFFFF),
                modifier = Modifier.size(30.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        HorizontalDivider(color = Color(0x18FFFFFF))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (drawer) {
                WinPlayerDrawer.AUDIO -> {
                    if (playbackState.audioTracks.isEmpty()) {
                        item {
                            Text(
                                text = if (isFrench) "Aucune piste audio détectée." else "No audio tracks detected yet.",
                                color = CouchColors.TextSecondary,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(8.dp),
                            )
                        }
                    } else {
                        items(playbackState.audioTracks, key = { it.id }) { track ->
                            DrawerOptionRow(
                                primary = track.displayLabel,
                                secondary = track.lang.uppercase().takeIf { it.isNotBlank() },
                                selected = track.selected,
                                onClick = { onSelectAudio(track.id) },
                            )
                        }
                    }
                }

                WinPlayerDrawer.SUBTITLES -> {
                    val anySubActive = playbackState.subtitleTracks.any { it.selected } ||
                        playbackState.activeExternalSubId != null
                    item {
                        DrawerOptionRow(
                            primary = if (isFrench) "Désactivés" else "Off",
                            secondary = null,
                            selected = !anySubActive,
                            onClick = { onSelectEmbeddedSub(null) },
                        )
                    }
                    items(playbackState.subtitleTracks.filter { !it.external }, key = { "emb_${it.id}" }) { sub ->
                        DrawerOptionRow(
                            primary = sub.displayLabel,
                            secondary = if (isFrench) "Intégré" else "Embedded",
                            selected = sub.selected && playbackState.activeExternalSubId == null,
                            onClick = { onSelectEmbeddedSub(sub.id) },
                        )
                    }
                    if (externalSubtitles.isNotEmpty()) {
                        item {
                            Text(
                                text = if (isFrench) "SOUS-TITRES EN LIGNE" else "ONLINE SUBTITLES",
                                color = CouchColors.TextMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 4.dp),
                            )
                        }
                        items(externalSubtitles, key = { "ext_${it.id}" }) { ext ->
                            DrawerOptionRow(
                                primary = ext.label.ifBlank { ext.language.uppercase() },
                                secondary = ext.language.uppercase().takeIf { it.isNotBlank() },
                                selected = playbackState.activeExternalSubId == ext.id,
                                onClick = { onSelectExternalSub(ext) },
                            )
                        }
                    }
                    item {
                        HorizontalDivider(color = Color(0x16FFFFFF), modifier = Modifier.padding(vertical = 6.dp))
                        Text(
                            text = if (isFrench) "TAILLE DES SOUS-TITRES" else "SUBTITLE SIZE",
                            color = CouchColors.TextMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 6.dp, start = 4.dp),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("S" to 18f, "M" to 24f, "L" to 30f, "XL" to 36f).forEach { (tag, sp) ->
                                val isCur = kotlin.math.abs(playerSettings.subtitleStyle.fontSizeSp - sp) < 2f
                                Surface(
                                    onClick = {
                                        onUpdateSettings(
                                            playerSettings.copy(
                                                subtitleStyle = playerSettings.subtitleStyle.copy(fontSizeSp = sp),
                                            ),
                                        )
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isCur) Color(0x388AB4F8) else Color(0x14FFFFFF),
                                    border = BorderStroke(1.dp, if (isCur) Color(0x998AB4F8) else Color(0x20FFFFFF)),
                                ) {
                                    Text(
                                        text = tag,
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                WinPlayerDrawer.SERVERS -> {
                    items(streams, key = { it.id }) { st ->
                        val meta = listOf(st.qualityTag, st.sizeTag, st.providerName)
                            .filter { it.isNotBlank() }
                            .joinToString(" · ")
                        DrawerOptionRow(
                            primary = st.displayServerName.ifBlank { st.title },
                            secondary = meta.ifBlank { st.description.take(64) },
                            selected = st.id == activeStreamId,
                            onClick = { onSwitchStream(st) },
                        )
                    }
                }

                WinPlayerDrawer.EPISODES -> {
                    items(episodes, key = { "${it.season}_${it.episode}_${it.id}" }) { ep ->
                        DrawerOptionRow(
                            primary = "S${ep.season} · E${ep.episode} — ${ep.title}",
                            secondary = ep.overview.take(68).takeIf { it.isNotBlank() },
                            selected = ep.season == currentSeason && ep.episode == currentEpisode,
                            onClick = { onPlayEpisode(ep) },
                        )
                    }
                }

                WinPlayerDrawer.NONE -> Unit
            }
        }
    }
}

@Composable
private fun DrawerOptionRow(
    primary: String,
    secondary: String?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color(0x288AB4F8) else Color(0x0DFFFFFF))
            .border(
                1.dp,
                if (selected) Color(0x778AB4F8) else Color(0x16FFFFFF),
                RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = primary,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!secondary.isNullOrBlank()) {
                Text(
                    text = secondary,
                    color = CouchColors.TextSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = Color(0xFF93C5FD),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private fun formatWinPlayerTime(ms: Long): String {
    val totalSec = (ms / 1_000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
        "%d:%02d:%02d".format(h, m, s)
    } else {
        "%02d:%02d".format(m, s)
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
