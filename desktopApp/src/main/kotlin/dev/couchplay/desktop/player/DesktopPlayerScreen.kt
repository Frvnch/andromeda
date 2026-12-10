package dev.couchplay.desktop.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.couchplay.shared.data.simkl.SimklCandidate
import dev.couchplay.shared.data.simkl.SimklClient
import dev.couchplay.shared.model.AudioLanguageFilter
import dev.couchplay.shared.model.Episode
import dev.couchplay.shared.model.MediaDetail
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.PlayerSettings
import dev.couchplay.shared.model.SimklProfileConfig
import dev.couchplay.shared.model.StreamSource
import dev.couchplay.shared.model.SubtitleTrackOption
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.WiseBatCubeLoader
import dev.couchplay.shared.ui.theme.CouchColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.awt.Window

/**
 * In-Window Native Mac Cinema Player host:
 * Attaches Andromeda's pure AppKit Video.js-inspired AVPlayerLayer directly onto the
 * existing ComposeWindow — zero separate popup windows!
 */
@Composable
fun DesktopPlayerScreen(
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
    preferredLanguage: String = "en",
    simklConfig: SimklProfileConfig,
    onUpdateSettings: (PlayerSettings) -> Unit,
    onSaveProgress: (positionMs: Long, durationMs: Long, streamUrl: String) -> Unit,
    onSwitchStream: (StreamSource, Long) -> Unit,
    onPlayEpisode: (Episode) -> Unit,
    onResolveSimklCandidate: suspend (MediaItem, Int, Int, String) -> SimklCandidate?,
    onConfirmSimklMark: suspend (SimklCandidate) -> Pair<Boolean, String>,
    onFirstFrameRendered: () -> Unit = {},
    onExit: () -> Unit,
) {
    val scope = rememberCoroutineScope()

    var currentPosMs by remember { mutableLongStateOf(startPositionMs) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var activeStreamUrl by remember(stream.id, stream.url) { mutableStateOf(stream.url) }
    var embedFailedMsg by remember { mutableStateOf<String?>(null) }

    var simklTriggered by remember(stream.id, season, episode) { mutableStateOf(false) }
    var autoWatched90Triggered by remember(item.canonicalKey(), season, episode) { mutableStateOf(false) }
    var simklCandidate by remember(stream.id, season, episode) { mutableStateOf<SimklCandidate?>(null) }
    var simklPillVisible by remember { mutableStateOf(false) }
    var simklCountdownFrac by remember { mutableFloatStateOf(1f) }
    var simklConfirmed by remember { mutableStateOf(false) }
    var simklConfirmedMsg by remember { mutableStateOf("") }

    val nextEpisode = remember(detail, season, episode) { findNextEpisode(detail, season, episode) }
    var autoPlayDismissed by remember(stream.id, season, episode) { mutableStateOf(false) }
    var autoPlayVisible by remember { mutableStateOf(false) }
    var autoPlaySecondsLeft by remember { mutableIntStateOf(playerSettings.autoPlayCountdownSec) }
    var accumulatedPlayMs by remember(stream.id, season, episode) { mutableLongStateOf(0L) }

    val listener = remember(stream.id, season, episode) {
        var tickSaveCounter = 0
        var wasPlaying = true
        object : NativePlayerListener {
            override fun onReady(audioTracks: List<NativeTrackInfo>, subTracks: List<NativeTrackInfo>) {
                onFirstFrameRendered()
            }

            override fun onTick(posMs: Long, durMs: Long, playing: Boolean) {
                currentPosMs = posMs
                durationMs = durMs
                if (playing) {
                    onFirstFrameRendered()
                    accumulatedPlayMs += 1000L
                    tickSaveCounter++
                    if (tickSaveCounter % 10 == 0 && durMs > 0L) {
                        onSaveProgress(posMs, durMs, activeStreamUrl)
                    }
                } else if (wasPlaying && durMs > 0L) {
                    // Persist exact playback timestamp immediately upon pause
                    onSaveProgress(posMs, durMs, activeStreamUrl)
                }
                wasPlaying = playing

                // Auto-mark watched (local + cloud + Simkl) once playback reaches 90% of total duration
                if (!stream.isLive && !autoWatched90Triggered &&
                    durMs >= 30_000L && (posMs.toFloat() / durMs.toFloat()) >= 0.90f
                ) {
                    autoWatched90Triggered = true
                    simklTriggered = true
                    onSaveProgress(posMs, durMs, activeStreamUrl)
                }

                if (simklConfig.enabled && simklConfig.connected && !simklTriggered && !autoWatched90Triggered &&
                    durMs >= 180_000L && !autoPlayVisible &&
                    SimklClient.shouldTriggerCompletionPrompt(posMs, durMs, accumulatedPlayMs, simklConfig.thresholdPct)
                ) {
                    simklTriggered = true
                    scope.launch {
                        val cand = onResolveSimklCandidate(item, season, episode, episodeTitle)
                        if (cand != null) {
                            if (simklConfig.autoMark) {
                                val (ok, msg) = onConfirmSimklMark(cand)
                                simklCandidate = cand
                                simklConfirmed = ok
                                simklConfirmedMsg = msg
                                simklPillVisible = true
                            } else {
                                simklCandidate = cand
                                simklConfirmed = false
                                simklCountdownFrac = 1f
                                simklPillVisible = true
                            }
                        }
                    }
                }

                if (nextEpisode != null && playerSettings.autoPlayNext && !autoPlayDismissed &&
                    !autoPlayVisible && durMs > 120_000L && (durMs - posMs) in 1L..15_000L
                ) {
                    simklPillVisible = false
                    autoPlaySecondsLeft = playerSettings.autoPlayCountdownSec
                    autoPlayVisible = true
                }
            }

            override fun onEnded() {
                if (durationMs > 0L) onSaveProgress(durationMs, durationMs, activeStreamUrl)
                if (nextEpisode != null && playerSettings.autoPlayNext && !autoPlayDismissed) {
                    autoPlaySecondsLeft = playerSettings.autoPlayCountdownSec
                    autoPlayVisible = true
                }
            }

            override fun onClosed() {
                if (durationMs > 0L) onSaveProgress(currentPosMs, durationMs, activeStreamUrl)
                onExit()
            }

            override fun onInfoOrError(message: String, isError: Boolean) {
                if (isError) {
                    onFirstFrameRendered()
                    if (!MacEmbeddedNativeBridge.ensureLoaded()) {
                        embedFailedMsg = message
                    }
                }
            }

            override fun onSubStyleChanged(fontSizeSp: Float, colorArgb: Long, bgOpacity: Float) {
                onUpdateSettings(
                    playerSettings.copy(
                        subtitleStyle = playerSettings.subtitleStyle.copy(
                            fontSizeSp = fontSizeSp,
                            textColorArgb = colorArgb,
                            bgOpacity = bgOpacity,
                        ),
                    ),
                )
            }

            override fun onRequestStreamSwitch(streamId: String, posMs: Long) {
                allStreams.firstOrNull { it.id == streamId }?.let { onSwitchStream(it, posMs) }
            }

            override fun onActiveStreamChanged(streamId: String) {
                allStreams.firstOrNull { it.id == streamId }?.let { activeStreamUrl = it.url }
            }

            override fun onRequestEpisodePlay(season: Int, episode: Int) {
                val ep = detail?.seasons
                    ?.firstOrNull { it.number == season }
                    ?.episodes
                    ?.firstOrNull { it.episode == episode }
                if (ep != null) onPlayEpisode(ep)
            }

            override fun onSimklConfirm() {
                val cand = simklCandidate ?: return
                scope.launch {
                    val (ok, msg) = onConfirmSimklMark(cand)
                    simklConfirmed = ok
                    simklConfirmedMsg = msg
                }
            }

            override fun onAutoPlayCancel() {
                autoPlayDismissed = true
                autoPlayVisible = false
            }
        }
    }

    val session = remember(stream.id, season, episode) { EmbeddedMacPlayerSession(scope, listener) }

    LaunchedEffect(playerSettings.subtitleStyle) {
        session.sendSubtitleStyle(playerSettings.subtitleStyle)
    }

    LaunchedEffect(simklPillVisible, simklConfirmed, simklCountdownFrac, simklCandidate) {
        val cand = simklCandidate
        if (simklPillVisible && cand != null) {
            session.sendShowSimklPill(
                title = cand.title,
                subtitle = cand.subtitleLabel(),
                confirmed = simklConfirmed,
                confirmedMsg = simklConfirmedMsg,
                fraction = simklCountdownFrac,
            )
        } else {
            session.sendHideSimklPill()
        }
    }

    LaunchedEffect(simklPillVisible, simklConfirmed) {
        if (!simklPillVisible) return@LaunchedEffect
        if (simklConfirmed) {
            delay(2600L)
            simklPillVisible = false
        } else {
            val totalMs = simklConfig.autoDismissSec.coerceIn(8, 60) * 1000L
            var rem = totalMs
            while (rem > 0L && simklPillVisible && !simklConfirmed) {
                simklCountdownFrac = rem.toFloat() / totalMs.toFloat()
                delay(100L)
                rem -= 100L
            }
            if (!simklConfirmed) simklPillVisible = false
        }
    }

    LaunchedEffect(autoPlayVisible, autoPlaySecondsLeft, nextEpisode) {
        if (autoPlayVisible && nextEpisode != null) {
            session.sendShowAutoPlayNext(
                episodeId = nextEpisode.id,
                season = nextEpisode.season,
                episode = nextEpisode.episode,
                label = "S${nextEpisode.season} · E${nextEpisode.episode}",
                title = nextEpisode.title,
                secondsLeft = autoPlaySecondsLeft,
                totalSeconds = playerSettings.autoPlayCountdownSec,
            )
        } else {
            session.sendHideAutoPlayNext()
        }
    }

    LaunchedEffect(autoPlayVisible) {
        if (!autoPlayVisible || nextEpisode == null) return@LaunchedEffect
        while (autoPlaySecondsLeft > 0 && autoPlayVisible) {
            delay(1000L)
            autoPlaySecondsLeft--
        }
        if (autoPlayVisible) {
            autoPlayVisible = false
            onPlayEpisode(nextEpisode)
        }
    }

    DisposableEffect(stream.id, stream.url, season, episode) {
        val subtitleLabel = if (season > 0 && episode > 0) {
            "S$season · E${episode.toString().padStart(2, '0')} $episodeTitle"
        } else {
            listOf(stream.providerName, stream.qualityTag).filter { it.isNotBlank() }.joinToString(" · ")
        }
        val allDetailEps = detail?.seasons?.flatMap { it.episodes } ?: emptyList()
        val seasonEps = when {
            allDetailEps.isEmpty() -> emptyList()
            allDetailEps.size <= 60 -> allDetailEps
            else -> detail?.seasons?.firstOrNull { it.number == season }?.episodes
                ?: detail?.seasons?.firstOrNull()?.episodes
                ?: emptyList()
        }

        if (!MacEmbeddedNativeBridge.isMacOs()) {
            val launchedName = launchExternalWindowsOrLinuxPlayer(
                url = stream.url,
                title = item.title,
                startPositionMs = startPositionMs,
                preferredLanguage = preferredLanguage.ifBlank { playerSettings.preferredAudioLang },
            )
            embedFailedMsg = if (launchedName != null) {
                "Playing in $launchedName. Close the player window when finished."
            } else {
                "Install mpv or VLC on Windows for one-click playback, or copy this stream URL."
            }
            onFirstFrameRendered()
            onDispose { }
        } else {
            val attached = session.attach(
                window = hostWindow,
                url = stream.url,
                title = item.title,
                subtitle = subtitleLabel,
                startMs = startPositionMs,
                speed = playerSettings.defaultSpeed,
                streamId = stream.id,
                streamDescription = stream.description,
                providerName = stream.providerName,
                currentSeason = season,
                currentEpisode = episode,
                allStreams = allStreams,
                externalSubtitles = externalSubtitles,
                seasonEpisodes = seasonEps,
                subStyle = playerSettings.subtitleStyle,
                headers = stream.headers,
                isLive = stream.isLive,
                accentColorHex = playerSettings.accentColorHex,
                preferredQuality = playerSettings.preferredQuality,
                preferredAudioLang = preferredLanguage.ifBlank { playerSettings.preferredAudioLang },
                suggestionsWhenPaused = playerSettings.suggestionsWhenPaused,
            )
            if (!attached) {
                embedFailedMsg = "Embedded Mac player library not built (launch via ./scripts/run-mac.sh)."
                onFirstFrameRendered()
            }
            onDispose {
                if (durationMs > 0L) onSaveProgress(currentPosMs, durationMs, stream.url)
                session.detach()
            }
        }
    }

    // Pure black canvas underneath the in-window native AVPlayerLayer subview
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        val err = embedFailedMsg
        if (err != null) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.padding(32.dp),
            ) {
                Text("Player Unavailable", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                Text(err, style = MaterialTheme.typography.bodyLarge, color = CouchColors.TextSecondary)
                TvActionButton(label = "Back to Details", primary = true, onClick = onExit)
            }
        } else {
            WiseBatCubeLoader(size = 44.dp)
        }
    }
}

/**
 * In-Window Mac Trailer Player (embedded WKWebView directly inside ComposeWindow).
 */
@Composable
fun DesktopTrailerScreen(
    hostWindow: Window,
    youtubeId: String,
    title: String,
    onExit: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var failed by remember { mutableStateOf(false) }

    DisposableEffect(youtubeId) {
        val ok = if (MacEmbeddedNativeBridge.ensureLoaded()) {
            MacEmbeddedNativeBridge.nativeAttachTrailer(
                awtWindow = hostWindow,
                youtubeId = youtubeId,
                title = title,
                callback = object : NativeEventCallback {
                    override fun onEvent(json: String) {
                        if (json.contains("closed")) {
                            scope.launch(kotlinx.coroutines.Dispatchers.Main) { onExit() }
                        }
                    }
                },
            )
        } else if (!MacEmbeddedNativeBridge.isMacOs()) {
            runCatching {
                val ytUrl = java.net.URI("https://www.youtube.com/watch?v=$youtubeId")
                if (java.awt.Desktop.isDesktopSupported()) {
                    java.awt.Desktop.getDesktop().browse(ytUrl)
                }
            }
            onExit()
            true
        } else {
            false
        }
        failed = !ok
        onDispose {
            if (MacEmbeddedNativeBridge.ensureLoaded()) {
                MacEmbeddedNativeBridge.nativeDetach()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        if (failed) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Embedded Trailer Player Unavailable", style = MaterialTheme.typography.titleLarge)
                TvActionButton("Back", primary = true, onClick = onExit)
            }
        } else {
            WiseBatCubeLoader(size = 44.dp)
        }
    }
}

private fun launchExternalWindowsOrLinuxPlayer(
    url: String,
    title: String,
    startPositionMs: Long = 0L,
    preferredLanguage: String = "en",
): String? {
    val isWindows = System.getProperty("os.name").orEmpty().lowercase().contains("win")
    val mpvAlang = "--alang=${AudioLanguageFilter.mpvAlangOption(preferredLanguage)}"
    val vlcAlang = if (AudioLanguageFilter.isFrenchPreference(preferredLanguage)) "fr-CA,fr,fre,fra,en" else "en,eng,fr"
    val startSec = (startPositionMs / 1000L).coerceAtLeast(0L)
    val mpvArgs = buildList {
        add("--force-window=yes")
        add("--title=$title")
        add(mpvAlang)
        if (startSec > 5L) add("--start=+$startSec")
        add(url)
    }
    val vlcArgs = buildList {
        add("--meta-title=$title")
        add("--audio-language=$vlcAlang")
        if (startSec > 5L) add("--start-time=$startSec")
        add(url)
    }
    val candidates: List<Pair<String, List<String>>> = if (isWindows) {
        val pf = System.getenv("ProgramFiles") ?: "C:\\Program Files"
        val pf86 = System.getenv("ProgramFiles(x86)") ?: "C:\\Program Files (x86)"
        val localAppData = System.getenv("LOCALAPPDATA") ?: ""
        listOf(
            "mpv" to (listOf("mpv.exe") + mpvArgs),
            "mpv" to (listOf("$localAppData\\Microsoft\\WinGet\\Links\\mpv.exe") + mpvArgs),
            "VLC" to (listOf("$pf\\VideoLAN\\VLC\\vlc.exe") + vlcArgs),
            "VLC" to (listOf("$pf86\\VideoLAN\\VLC\\vlc.exe") + vlcArgs),
            "VLC" to (listOf("vlc.exe") + vlcArgs),
        )
    } else {
        listOf(
            "mpv" to (listOf("mpv") + mpvArgs),
            "VLC" to (listOf("vlc") + vlcArgs),
        )
    }
    for ((name, cmd) in candidates) {
        val exe = cmd.first()
        val isAbsolutePath = exe.contains("\\") || exe.contains("/")
        if (isAbsolutePath && !java.io.File(exe).isFile) continue
        val started = runCatching {
            ProcessBuilder(cmd)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
            true
        }.getOrDefault(false)
        if (started) return name
    }
    if (isWindows) {
        val openedDefault = runCatching {
            ProcessBuilder("cmd", "/c", "start", "", url).start()
            true
        }.getOrDefault(false)
        if (openedDefault) return "Windows Media Player"
    }
    return null
}

private fun findNextEpisode(detail: MediaDetail?, season: Int, episode: Int): Episode? {
    if (detail == null || season <= 0 || episode <= 0) return null
    val curSeason = detail.seasons.firstOrNull { it.number == season } ?: return null
    val sameSeasonNext = curSeason.episodes.firstOrNull { it.episode > episode }
    if (sameSeasonNext != null) return sameSeasonNext
    val nextSeason = detail.seasons.firstOrNull { it.number > season && it.episodes.isNotEmpty() }
    return nextSeason?.episodes?.firstOrNull()
}
