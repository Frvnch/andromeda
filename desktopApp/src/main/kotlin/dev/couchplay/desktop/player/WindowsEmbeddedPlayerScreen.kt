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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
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
import java.awt.BorderLayout
import java.awt.Canvas
import java.awt.Color as AwtColor
import java.awt.Cursor
import java.awt.Graphics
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
import javax.swing.JPanel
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

private const val LIVE_SERVER_WATCHDOG_MS = 10_000L
private const val VOD_SERVER_WATCHDOG_MS = 14_000L
private const val HUD_AUTO_HIDE_MS = 3_000L

/**
 * Native In-Window Windows Cinema Player powered by bundled `libmpv-2.dll` (D3D11VA hardware decode).
 *
 * - Unified macOS / Chromecast-parity HUD: minimal auto-hiding top bar (Back + Title only)
 *   and single unified bottom control bar (scrub rail, play/pause, seek, LIVE/DIRECT pill,
 *   volume, subtitles, audio, speed, servers, episodes, fullscreen toggle).
 * - True edge-to-edge borderless fullscreen via [WindowsFullscreenController] (Win32 `user32.dll`),
 *   hiding titlebar and taskbar without destroying the embedded `libmpv` HWND.
 * - Non-blocking off-UI-thread `libmpv` init/commands/teardown + async Live Sports server
 *   probing/failover with `"Looking for a working server…"` feedback and guaranteed instant Back/Esc.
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

    val initialIsLive = item.isLiveEvent || stream.isLive

    // Immediately clear CouchPlayApp's lightweight PlaybackLoadingOverlay so the heavyweight
    // Win32 SwingPanel HWND can NEVER punch a white rectangle over a stuck Compose loading dialog.
    // WindowsEmbeddedPlayerScreen renders its own dark connecting / server-probing status strip.
    LaunchedEffect(stream.id, season, episode) {
        onFirstFrameRendered()
    }

    val fullscreenController = remember(hostWindow) { WindowsFullscreenController(hostWindow) }
    var isFullscreen by remember { mutableStateOf(fullscreenController.isFullscreen) }
    var activeDrawer by remember(item.canonicalKey(), season, episode) { mutableStateOf(WinPlayerDrawer.NONE) }
    var controlsVisible by remember { mutableStateOf(true) }
    var hoveringControls by remember { mutableStateOf(false) }
    var lastInteractionMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    var scrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    var autoWatched90Triggered by remember(item.canonicalKey(), season, episode) { mutableStateOf(false) }
    var simklTriggered by remember(item.canonicalKey(), season, episode) { mutableStateOf(false) }
    var accumulatedPlayMs by remember(item.canonicalKey(), season, episode) { mutableLongStateOf(0L) }

    val nextEpisode = remember(detail, season, episode) { findWindowsNextEpisode(detail, season, episode) }
    var autoPlayDismissed by remember(item.canonicalKey(), season, episode) { mutableStateOf(false) }
    var autoPlayVisible by remember { mutableStateOf(false) }
    var autoPlaySecondsLeft by remember { mutableIntStateOf(playerSettings.autoPlayCountdownSec) }

    val balancedStreams = remember(allStreams, stream.id, effectivePrefLang, initialIsLive) {
        val base = if (initialIsLive) {
            // Live Sports: keep all direct-playable servers in order with the clicked server pinned first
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

    // Active stream managed in-place so server failover never destroys/recreates the SwingPanel HWND
    var activeStream by remember(item.canonicalKey(), season, episode, stream.id) { mutableStateOf(stream) }
    var failedStreamIds by remember(item.canonicalKey(), season, episode, stream.id) {
        mutableStateOf<Set<String>>(emptySet())
    }
    var autoFailoverEnabled by remember(item.canonicalKey(), season, episode, stream.id) {
        mutableStateOf(true)
    }
    var serverAttemptGen by remember(item.canonicalKey(), season, episode, stream.id) {
        mutableIntStateOf(1)
    }
    var allServersFailedError by remember(item.canonicalKey(), season, episode, stream.id) {
        mutableStateOf<String?>(null)
    }
    var activeLoadGen by remember(item.canonicalKey(), season, episode, stream.id) {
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
            "S$season · E${episode.toString().padStart(2, '0')} $episodeTitle".trim()
        } else {
            listOf(activeStream.providerName, activeStream.qualityTag)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
        }
    }

    val latestActiveStream by rememberUpdatedState(activeStream)

    // Single libmpv engine per media item / episode — server switches reuse the same HWND cleanly
    val engine = remember(item.canonicalKey(), season, episode, stream.id) {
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
                    val urlForSave = latestActiveStream.url
                    if (playing) {
                        accumulatedPlayMs += 1_000L
                        tickSaveCounter++
                        if (tickSaveCounter % 10 == 0 && durMs > 0L) {
                            onSaveProgress(posMs, durMs, urlForSave)
                        }
                    } else if (wasPlaying && durMs > 0L) {
                        onSaveProgress(posMs, durMs, urlForSave)
                    }
                    wasPlaying = playing

                    // Auto-mark watched (local + cloud + Simkl) once playback reaches 90% of total duration
                    if (!autoWatched90Triggered &&
                        durMs >= 30_000L && (posMs.toFloat() / durMs.toFloat()) >= 0.90f
                    ) {
                        autoWatched90Triggered = true
                        simklTriggered = true
                        onSaveProgress(posMs, durMs, urlForSave)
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
                    if (dur > 0L) onSaveProgress(dur, dur, latestActiveStream.url)
                    if (nextEpisode != null && playerSettings.autoPlayNext && !autoPlayDismissed) {
                        autoPlaySecondsLeft = playerSettings.autoPlayCountdownSec
                        autoPlayVisible = true
                    }
                }
            },
        )
    }

    val playbackState by engine.state.collectAsState()
    val isLiveStream = initialIsLive
    val isBehindLive = isLiveStream && playbackState.behindLiveSec > 18L
    val hasSeekableLiveDvr = isLiveStream && playbackState.liveSeekable && playbackState.liveEdgeMs > 15_000L
    val fatalErrorMessage = playbackState.errorMessage ?: allServersFailedError

    val canvasRef = remember(engine) { arrayOfNulls<Canvas>(1) }
    val hiddenCursor = remember {
        runCatching {
            val blank = BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB)
            Toolkit.getDefaultToolkit().createCustomCursor(blank, Point(0, 0), "andromeda-blank")
        }.getOrNull()
    }

    // Keep AWT Canvas cursor synced with HUD visibility (auto-hide cursor when HUD hides)
    LaunchedEffect(controlsVisible, playbackState.firstFrameReady, fatalErrorMessage) {
        val c = canvasRef[0] ?: return@LaunchedEffect
        val shouldHide = !controlsVisible && playbackState.firstFrameReady && fatalErrorMessage == null
        SwingUtilities.invokeLater {
            runCatching {
                c.cursor = if (shouldHide && hiddenCursor != null) hiddenCursor else Cursor.getDefaultCursor()
            }
        }
    }

    // Ensure EOF saves exact durationMs (VOD only)
    LaunchedEffect(playbackState.durationMs, playbackState.positionMs, isLiveStream) {
        if (!isLiveStream && playbackState.durationMs > 0L &&
            playbackState.positionMs >= playbackState.durationMs - 500L &&
            !autoWatched90Triggered && playbackState.durationMs >= 30_000L
        ) {
            autoWatched90Triggered = true
            onSaveProgress(playbackState.durationMs, playbackState.durationMs, activeStream.url)
        }
    }

    fun wakeControls() {
        lastInteractionMs = System.currentTimeMillis()
        if (!controlsVisible) controlsVisible = true
    }

    fun toggleFullscreen() {
        isFullscreen = fullscreenController.toggle()
        wakeControls()
    }

    fun saveAndExit() {
        val st = engine.state.value
        if (!initialIsLive && !st.isLiveStream && st.durationMs > 0L) {
            onSaveProgress(st.positionMs, st.durationMs, activeStream.url)
        }
        fullscreenController.restoreIfNeeded()
        isFullscreen = false
        onExit()
    }

    fun findNextUntriedServer(currentId: String, failed: Set<String>): StreamSource? {
        if (balancedStreams.isEmpty()) return null
        val startIdx = (balancedStreams.indexOfFirst { it.id == currentId } + 1).coerceAtLeast(0)
        for (offset in balancedStreams.indices) {
            val candidate = balancedStreams[(startIdx + offset) % balancedStreams.size]
            if (candidate.id !in failed && candidate.url.isNotBlank()) {
                return candidate
            }
        }
        return null
    }

    fun switchServerInPlace(chosen: StreamSource, manual: Boolean) {
        allServersFailedError = null
        activeStream = chosen
        if (manual) {
            autoFailoverEnabled = true
        }
        val st = engine.state.value
        val resumeMs = if (isLiveStream) {
            0L
        } else if (st.positionMs > 1_000L) {
            st.positionMs
        } else {
            startPositionMs
        }
        val gen = engine.loadNewServer(
            url = chosen.url,
            headers = chosen.headers,
            startPositionMs = resumeMs,
            defaultSpeed = if (isLiveStream) 1.0f else playerSettings.defaultSpeed,
            isLive = isLiveStream,
        )
        activeLoadGen = gen
        serverAttemptGen++
        wakeControls()
    }

    fun handleServerAttemptFailure(reason: String) {
        val failedNow = failedStreamIds + activeStream.id
        failedStreamIds = failedNow
        val next = if (autoFailoverEnabled) findNextUntriedServer(activeStream.id, failedNow) else null
        if (next != null) {
            switchServerInPlace(next, manual = false)
            return
        }
        val total = balancedStreams.size.coerceAtLeast(1)
        allServersFailedError = if (total > 1) {
            if (strings.isFrench) {
                "Aucun serveur fonctionnel trouvé (${failedNow.size}/$total testés) — $reason"
            } else {
                "No working server found (${failedNow.size}/$total tested) — $reason"
            }
        } else {
            reason
        }
        controlsVisible = true
    }

    fun restartAutoServerSearch() {
        val next = findNextUntriedServer(activeStream.id, failedStreamIds)
            ?: balancedStreams.firstOrNull().also { failedStreamIds = emptySet() }
            ?: return
        autoFailoverEnabled = true
        if (playbackState.errorMessage != null) {
            // Engine itself failed to initialize; hand off to controller to rebuild cleanly
            onSwitchStream(next, if (isLiveStream) 0L else playbackState.positionMs)
        } else {
            switchServerInPlace(next, manual = true)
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

    // Async per-server timeout watchdog (matches macOS PlayerViewModel.swift):
    // If a live or VOD server doesn't produce a video frame within the timeout, auto-advance!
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

    // Auto-hide HUD & cursor after inactivity in BOTH windowed and fullscreen modes
    LaunchedEffect(
        playbackState.playing,
        playbackState.firstFrameReady,
        activeDrawer,
        autoPlayVisible,
        scrubbing,
        hoveringControls,
        fatalErrorMessage,
        lastInteractionMs,
    ) {
        if (!playbackState.playing ||
            !playbackState.firstFrameReady ||
            activeDrawer != WinPlayerDrawer.NONE ||
            autoPlayVisible ||
            scrubbing ||
            hoveringControls ||
            fatalErrorMessage != null
        ) {
            controlsVisible = true
            return@LaunchedEffect
        }
        delay(HUD_AUTO_HIDE_MS)
        if (playbackState.playing &&
            playbackState.firstFrameReady &&
            activeDrawer == WinPlayerDrawer.NONE &&
            !autoPlayVisible &&
            !scrubbing &&
            !hoveringControls &&
            fatalErrorMessage == null
        ) {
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
            if (st.durationMs > 0L) onSaveProgress(st.positionMs, st.durationMs, activeStream.url)
            fullscreenController.restoreIfNeeded()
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
                    onSaveProgress(st.positionMs, st.durationMs, activeStream.url)
                }
                wakeControls()
            },
            onStop = {
                engine.setPaused(true)
                val st = engine.state.value
                if (!initialIsLive && !st.isLiveStream && st.durationMs > 0L) {
                    onSaveProgress(st.positionMs, st.durationMs, activeStream.url)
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
    DisposableEffect(focusTrapRegistry, engine, fullscreenController) {
        focusTrapRegistry.activePlayerBackHandler = {
            when {
                activeDrawer != WinPlayerDrawer.NONE -> {
                    activeDrawer = WinPlayerDrawer.NONE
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
            focusTrapRegistry.activePlayerBackHandler = null
            fullscreenController.restoreIfNeeded()
            val st = engine.state.value
            if (!initialIsLive && !st.isLiveStream && st.durationMs > 0L) {
                onSaveProgress(st.positionMs, st.durationMs, activeStream.url)
            }
            engine.dispose()
        }
    }

    val attachedCanvasFlag = remember(engine) { booleanArrayOf(false) }

    val serverSearchStatusText = remember(
        playbackState.firstFrameReady,
        fatalErrorMessage,
        activeStream.id,
        balancedStreams,
        strings.isFrench,
    ) {
        if (playbackState.firstFrameReady || fatalErrorMessage != null) {
            null
        } else {
            val total = balancedStreams.size.coerceAtLeast(1)
            val idx = balancedStreams.indexOfFirst { it.id == activeStream.id }.coerceAtLeast(0) + 1
            val shortName = activeStream.displayServerName.ifBlank { activeStream.title }
                .replace("\r\n", " · ")
                .replace("\n", " · ")
                .trim()
                .take(28)
            if (total > 1) {
                val base = if (strings.isFrench) {
                    "Recherche d'un serveur fonctionnel… ($idx/$total)"
                } else {
                    "Looking for a working server… ($idx/$total)"
                }
                if (shortName.isNotBlank()) "$base · $shortName" else base
            } else {
                if (strings.isFrench) "Connexion au serveur…" else "Connecting to server…"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent()
                        if (ev.type == PointerEventType.Move || ev.type == PointerEventType.Press) {
                            wakeControls()
                        }
                    }
                }
            }
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                wakeControls()
                when (ev.key) {
                    Key.Spacebar, Key.K -> {
                        engine.togglePlayPause()
                        true
                    }
                    Key.F -> {
                        toggleFullscreen()
                        true
                    }
                    Key.M -> {
                        engine.toggleMute()
                        true
                    }
                    Key.DirectionLeft -> {
                        if (isLiveStream) engine.seekLiveBy(-10.0) else engine.seekBy(-10.0)
                        true
                    }
                    Key.DirectionRight -> {
                        if (isLiveStream) engine.seekLiveBy(10.0) else engine.seekBy(10.0)
                        true
                    }
                    Key.DirectionUp -> {
                        engine.setVolume(engine.state.value.volume + 5)
                        true
                    }
                    Key.DirectionDown -> {
                        engine.setVolume(engine.state.value.volume - 5)
                        true
                    }
                    else -> false
                }
            },
    ) {
        // ── Minimal Auto-Hiding Top Bar (Back + Title Only — macOS / Chromecast Parity) ──
        if (controlsVisible || fatalErrorMessage != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0A0C12))
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val ev = awaitPointerEvent()
                                when (ev.type) {
                                    PointerEventType.Enter, PointerEventType.Move -> {
                                        hoveringControls = true
                                        wakeControls()
                                    }
                                    PointerEventType.Exit -> hoveringControls = false
                                    else -> Unit
                                }
                            }
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PlayerIconPillButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    label = strings.backBtn,
                    active = false,
                    onClick = { saveAndExit() },
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = item.title,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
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
            }
            HorizontalDivider(color = Color(0x18FFFFFF))
        }

        // ── Connecting / Live Server Search Status Strip (Disjoint from Heavyweight HWND) ──
        if (serverSearchStatusText != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0E111A))
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                WiseBatCubeLoader(size = 18.dp)
                Text(
                    text = serverSearchStatusText,
                    color = Color(0xFFDBEAFE),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            HorizontalDivider(color = Color(0x18FFFFFF))
        }

        // ── Main Native Video Surface + Optional Side Drawer ────────────────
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
                if (fatalErrorMessage != null) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.padding(32.dp),
                    ) {
                        Text(
                            text = strings.playerVideoPlaybackError,
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = fatalErrorMessage,
                            style = MaterialTheme.typography.bodyLarge,
                            color = CouchColors.TextSecondary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (balancedStreams.size > 1) {
                                TvActionButton(
                                    label = strings.playerAutoTestNextServer,
                                    primary = false,
                                    onClick = { restartAutoServerSearch() },
                                )
                                TvActionButton(
                                    label = strings.playerSwitchServer,
                                    primary = false,
                                    onClick = { activeDrawer = WinPlayerDrawer.SERVERS },
                                )
                            }
                            TvActionButton(
                                label = strings.playerBackToDetails,
                                primary = true,
                                onClick = { saveAndExit() },
                            )
                        }
                    }
                } else {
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
                                    // Always paint solid black before libmpv renders so Windows
                                    // never flashes a default white AWT rectangle!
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
                                                    defaultSpeed = if (initialIsLive) 1.0f else playerSettings.defaultSpeed,
                                                    subtitleStyle = playerSettings.subtitleStyle,
                                                    isLive = initialIsLive,
                                                )
                                                activeLoadGen = engine.state.value.loadGeneration
                                            }
                                        }
                                    }
                                }
                            }
                            canvas.background = AwtColor.BLACK
                            canvas.isFocusable = true
                            canvasRef[0] = canvas

                            canvas.addComponentListener(object : ComponentAdapter() {
                                override fun componentShown(e: ComponentEvent?) {
                                    if (!attachedCanvasFlag[0] && canvas.isDisplayable) {
                                        attachedCanvasFlag[0] = true
                                        val initialStream = latestActiveStream
                                        engine.attachAndPlay(
                                            canvas = canvas,
                                            url = initialStream.url,
                                            headers = initialStream.headers,
                                            startPositionMs = if (initialIsLive) 0L else startPositionMs,
                                            defaultSpeed = if (initialIsLive) 1.0f else playerSettings.defaultSpeed,
                                            subtitleStyle = playerSettings.subtitleStyle,
                                            isLive = initialIsLive,
                                        )
                                        activeLoadGen = engine.state.value.loadGeneration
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
                                                    onSaveProgress(st.positionMs, st.durationMs, latestActiveStream.url)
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
                                                    fullscreenController.isFullscreen -> toggleFullscreen()
                                                    else -> saveAndExit()
                                                }
                                            }
                                        }
                                    }
                                }
                            })

                            container.add(canvas, BorderLayout.CENTER)
                            container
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
                        activeStreamId = activeStream.id,
                        failedStreamIds = failedStreamIds,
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
                            if (!liveNow && st.durationMs > 0L) {
                                onSaveProgress(st.positionMs, st.durationMs, activeStream.url)
                            }
                            activeDrawer = WinPlayerDrawer.NONE
                            if (playbackState.errorMessage != null) {
                                onSwitchStream(chosen, if (liveNow) 0L else st.positionMs)
                            } else {
                                switchServerInPlace(chosen, manual = true)
                            }
                        },
                        onPlayEpisode = { ep ->
                            val st = engine.state.value
                            if (st.durationMs > 0L) onSaveProgress(st.positionMs, st.durationMs, activeStream.url)
                            activeDrawer = WinPlayerDrawer.NONE
                            fullscreenController.restoreIfNeeded()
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
                        text = strings.playerNextEpisodeCountdownTemplate.replace("{s}", autoPlaySecondsLeft.toString()),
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
                        label = strings.playerPlayNowBtn,
                        primary = true,
                        compact = true,
                        onClick = {
                            autoPlayVisible = false
                            val st = engine.state.value
                            if (st.durationMs > 0L) onSaveProgress(st.positionMs, st.durationMs, activeStream.url)
                            fullscreenController.restoreIfNeeded()
                            onPlayEpisode(nextEpisode)
                        },
                    )
                }
            }
        }

        // ── Unified Bottom Cinema Control Bar (macOS / Chromecast Parity) ────
        if (controlsVisible && fatalErrorMessage == null) {
            HorizontalDivider(color = Color(0x18FFFFFF))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0A0C12))
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val ev = awaitPointerEvent()
                                when (ev.type) {
                                    PointerEventType.Enter, PointerEventType.Move -> {
                                        hoveringControls = true
                                        wakeControls()
                                    }
                                    PointerEventType.Exit -> hoveringControls = false
                                    else -> Unit
                                }
                            }
                        }
                    }
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Row 1: Scrub / Progress Rail
                if (!isLiveStream) {
                    val durMs = playbackState.durationMs.coerceAtLeast(0L)
                    val displayPosMs = if (scrubbing && durMs > 0L) {
                        (scrubFraction.coerceIn(0f, 1f) * durMs.toFloat()).roundToLong()
                    } else {
                        playbackState.positionMs.coerceAtLeast(0L)
                    }
                    val remainingMs = (durMs - displayPosMs).coerceAtLeast(0L)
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
                            modifier = Modifier.weight(1f).height(24.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = Color(0xFFE50914),
                                inactiveTrackColor = Color(0x33FFFFFF),
                            ),
                        )
                        Text(
                            text = if (durMs > 0L) "-${formatWinPlayerTime(remainingMs)}" else "00:00",
                            color = CouchColors.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                } else if (hasSeekableLiveDvr) {
                    val safeEdgeMs = (playbackState.liveEdgeMs - 10_000L).coerceAtLeast(1L)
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
                            text = if (previewLagMs > 18_000L) "-${formatWinPlayerTime(previewLagMs)}" else strings.playerLiveBadge,
                            color = if (previewLagMs > 18_000L) CouchColors.TextSecondary else Color(0xFFFF4D57),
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
                            modifier = Modifier.weight(1f).height(24.dp),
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

                // Row 2: Unified Left (Transport + Live + Volume) & Right (CC + Audio + Speed + Servers + Episodes + Fullscreen)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    // Left cluster: Play/Pause, Seek ±10s, LIVE/DIRECT pill, Mute + Volume, Buffering
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        Surface(
                            onClick = {
                                wakeControls()
                                engine.togglePlayPause()
                            },
                            shape = CircleShape,
                            color = Color.White,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (playbackState.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playbackState.playing) strings.playerPause else strings.playerPlay,
                                    tint = Color.Black,
                                    modifier = Modifier.size(21.dp),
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
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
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
                            modifier = Modifier.width(92.dp).height(24.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = Color.White,
                                inactiveTrackColor = Color(0x33FFFFFF),
                            ),
                        )

                        if (playbackState.buffering && playbackState.firstFrameReady) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                modifier = Modifier.padding(start = 4.dp),
                            ) {
                                WiseBatCubeLoader(size = 16.dp)
                                Text(
                                    text = strings.playerBuffering,
                                    color = CouchColors.TextSecondary,
                                    fontSize = 11.5.sp,
                                )
                            }
                        }
                    }

                    // Right cluster: Subtitles, Audio, Speed (VOD), Servers, Episodes, Fullscreen
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PlayerIconPillButton(
                            icon = Icons.Rounded.ClosedCaption,
                            label = strings.playerSubtitles,
                            active = activeDrawer == WinPlayerDrawer.SUBTITLES,
                            onClick = {
                                wakeControls()
                                activeDrawer = if (activeDrawer == WinPlayerDrawer.SUBTITLES) WinPlayerDrawer.NONE else WinPlayerDrawer.SUBTITLES
                            },
                        )

                        PlayerIconPillButton(
                            icon = Icons.Rounded.GraphicEq,
                            label = strings.playerAudio,
                            active = activeDrawer == WinPlayerDrawer.AUDIO,
                            onClick = {
                                wakeControls()
                                activeDrawer = if (activeDrawer == WinPlayerDrawer.AUDIO) WinPlayerDrawer.NONE else WinPlayerDrawer.AUDIO
                            },
                        )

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
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0x16FFFFFF),
                                border = BorderStroke(1.dp, Color(0x22FFFFFF)),
                            ) {
                                Text(
                                    text = speedLabel,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                )
                            }
                        }

                        if (balancedStreams.size > 1) {
                            PlayerIconPillButton(
                                icon = Icons.Rounded.Dns,
                                label = strings.playerServers,
                                active = activeDrawer == WinPlayerDrawer.SERVERS,
                                onClick = {
                                    wakeControls()
                                    activeDrawer = if (activeDrawer == WinPlayerDrawer.SERVERS) WinPlayerDrawer.NONE else WinPlayerDrawer.SERVERS
                                },
                            )
                        }

                        if (seasonEpisodes.isNotEmpty()) {
                            PlayerIconPillButton(
                                icon = Icons.Rounded.VideoLibrary,
                                label = strings.playerEpisodes,
                                active = activeDrawer == WinPlayerDrawer.EPISODES,
                                onClick = {
                                    wakeControls()
                                    activeDrawer = if (activeDrawer == WinPlayerDrawer.EPISODES) WinPlayerDrawer.NONE else WinPlayerDrawer.EPISODES
                                },
                            )
                        }

                        PlayerIconPillButton(
                            icon = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                            label = null,
                            active = isFullscreen,
                            onClick = { toggleFullscreen() },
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
            modifier = Modifier.padding(horizontal = if (label != null) 10.dp else 9.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) Color(0xFFBFDBFE) else Color.White,
                modifier = Modifier.size(17.dp),
            )
            if (label != null) {
                Text(
                    text = label,
                    color = if (active) Color(0xFFBFDBFE) else Color.White,
                    fontSize = 12.sp,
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
    failedStreamIds: Set<String>,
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
    val strings = LocalAppStrings.current
    val title = when (drawer) {
        WinPlayerDrawer.AUDIO -> strings.playerAudioTracksEnFr
        WinPlayerDrawer.SUBTITLES -> strings.playerSubtitlesEnFr
        WinPlayerDrawer.SERVERS -> strings.playerServersAndSources
        WinPlayerDrawer.EPISODES -> strings.playerEpisodes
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
                        contentDescription = strings.closeBtn,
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
                                text = strings.playerNoAudioDetected,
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
                            primary = strings.playerOff,
                            secondary = null,
                            selected = !anySubActive,
                            onClick = { onSelectEmbeddedSub(null) },
                        )
                    }
                    items(playbackState.subtitleTracks.filter { !it.external }, key = { "emb_${it.id}" }) { sub ->
                        DrawerOptionRow(
                            primary = sub.displayLabel,
                            secondary = strings.playerEmbeddedTag,
                            selected = sub.selected && playbackState.activeExternalSubId == null,
                            onClick = { onSelectEmbeddedSub(sub.id) },
                        )
                    }
                    if (externalSubtitles.isNotEmpty()) {
                        item {
                            Text(
                                text = strings.playerOnlineSubtitlesHeading,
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
                            text = strings.playerSubtitleSizeHeading,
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
                        val failedTag = if (st.id in failedStreamIds) {
                            if (isFrench) "Échec" else "Failed"
                        } else {
                            null
                        }
                        val meta = listOfNotNull(
                            failedTag,
                            st.qualityTag.takeIf { it.isNotBlank() },
                            st.sizeTag.takeIf { it.isNotBlank() },
                            st.providerName.takeIf { it.isNotBlank() },
                        ).joinToString(" · ")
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
