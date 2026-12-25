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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.couchplay.shared.data.cloud.WatchPartyRemoteCommand
import dev.couchplay.shared.data.cloud.WatchPartySession
import dev.couchplay.shared.data.simkl.SimklCandidate
import dev.couchplay.shared.data.simkl.SimklClient
import dev.couchplay.shared.data.sources.TorBoxDurationValidator
import dev.couchplay.shared.data.sources.TorBoxProvider
import dev.couchplay.shared.model.Episode
import dev.couchplay.shared.model.MediaDetail
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaSegment
import dev.couchplay.shared.model.MediaSegmentType
import dev.couchplay.shared.model.PlayerSettings
import dev.couchplay.shared.model.SimklProfileConfig
import dev.couchplay.shared.model.StreamSource
import dev.couchplay.shared.model.SubtitleTrackOption
import dev.couchplay.shared.ui.components.activeSkippableSegment
import dev.couchplay.shared.ui.components.effectiveCreditsStartMs
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.WiseBatCubeLoader
import dev.couchplay.shared.ui.i18n.LocalAppStrings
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
    expectedRuntimeSec: Int? = null,
    playerSettings: PlayerSettings,
    preferredLanguage: String = "en",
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
    onFirstFrameRendered: () -> Unit = {},
    onExit: () -> Unit,
) {
    // Windows & Linux use Andromeda's embedded in-window libmpv player directly (zero external browser / WMP fallback)
    if (!MacEmbeddedNativeBridge.isMacOs()) {
        WindowsEmbeddedPlayerScreen(
            hostWindow = hostWindow,
            item = item,
            detail = detail,
            stream = stream,
            allStreams = allStreams,
            externalSubtitles = externalSubtitles,
            season = season,
            episode = episode,
            episodeTitle = episodeTitle,
            startPositionMs = startPositionMs,
            expectedRuntimeSec = expectedRuntimeSec,
            playerSettings = playerSettings,
            preferredLanguage = preferredLanguage,
            simklConfig = simklConfig,
            segments = segments,
            searchingExternalSubtitles = searchingExternalSubtitles,
            watchPartySession = watchPartySession,
            watchPartyRemoteCommands = watchPartyRemoteCommands,
            onWatchPartyMediaReady = onWatchPartyMediaReady,
            onWatchPartyUserAction = onWatchPartyUserAction,
            onWatchPartyLocalPlaybackState = onWatchPartyLocalPlaybackState,
            onWatchPartyCaption = onWatchPartyCaption,
            onWatchPartyLocalBuffering = onWatchPartyLocalBuffering,
            onWatchPartyToggleGuestControls = onWatchPartyToggleGuestControls,
            onWatchPartyEndOrLeave = onWatchPartyEndOrLeave,
            onSearchExternalSubtitles = onSearchExternalSubtitles,
            onRememberAudioTrack = onRememberAudioTrack,
            onRememberSubtitleTrack = onRememberSubtitleTrack,
            onRememberStream = onRememberStream,
            onUpdateSettings = onUpdateSettings,
            onSaveProgress = onSaveProgress,
            onSwitchStream = onSwitchStream,
            onIpRelayDirectFallback = onIpRelayDirectFallback,
            onPlayEpisode = onPlayEpisode,
            onResolveSimklCandidate = onResolveSimklCandidate,
            onConfirmSimklMark = onConfirmSimklMark,
            onFirstFrameRendered = onFirstFrameRendered,
            onExit = onExit,
        )
        return
    }

    val scope = rememberCoroutineScope()
    val strings = LocalAppStrings.current
    val isLiveStream = item.isLiveEvent || stream.isLive

    val activeEpisodeKey = "${item.canonicalKey()}:S${season}E${episode}"
    // Bind progress saves strictly to the episode that started this session (never mutable next-episode callbacks).
    val episodeSaveProgress = remember(activeEpisodeKey, stream.id) { onSaveProgress }
    val latestDetail by rememberUpdatedState(detail)
    val latestOnPlayEpisode by rememberUpdatedState(onPlayEpisode)
    val latestWatchPartySession by rememberUpdatedState(watchPartySession)
    val latestOnWatchPartyMediaReady by rememberUpdatedState(onWatchPartyMediaReady)
    val latestOnWatchPartyUserAction by rememberUpdatedState(onWatchPartyUserAction)
    val latestOnWatchPartyLocalPlaybackState by rememberUpdatedState(onWatchPartyLocalPlaybackState)
    val latestOnWatchPartyCaption by rememberUpdatedState(onWatchPartyCaption)
    val latestOnWatchPartyLocalBuffering by rememberUpdatedState(onWatchPartyLocalBuffering)
    val latestOnWatchPartyToggleGuestControls by rememberUpdatedState(onWatchPartyToggleGuestControls)
    val latestOnWatchPartyEndOrLeave by rememberUpdatedState(onWatchPartyEndOrLeave)

    var currentPosMs by remember(activeEpisodeKey, stream.id) { mutableLongStateOf(if (isLiveStream) 0L else startPositionMs) }
    var durationMs by remember(activeEpisodeKey, stream.id) { mutableLongStateOf(0L) }
    var mediaReadyForEpisode by remember(activeEpisodeKey, stream.id) { mutableStateOf(false) }
    var episodeSwitchInProgress by remember(activeEpisodeKey, stream.id) { mutableStateOf(false) }
    var exitProgressSaved by remember(activeEpisodeKey, stream.id) { mutableStateOf(false) }
    var activeStreamUrl by remember(stream.id, stream.url) { mutableStateOf(stream.url) }
    var activeStream by remember(stream.id, stream.url) { mutableStateOf(stream) }
    val triedDirectFallbackIds = remember(activeEpisodeKey) { mutableSetOf<String>() }
    var embedFailedMsg by remember { mutableStateOf<String?>(null) }

    fun isCurrentDurationValid(durMs: Long): Boolean {
        if (isLiveStream || durMs <= 0L) return true
        return TorBoxDurationValidator.validate(
            isTorBox = TorBoxProvider.isTorBoxStream(activeStream),
            isLive = isLiveStream,
            actualDurationSec = durMs / 1000.0,
            expectedRuntimeSec = expectedRuntimeSec,
        ).valid
    }

    var simklTriggered by remember(stream.id, season, episode) { mutableStateOf(false) }
    var autoWatched90Triggered by remember(item.canonicalKey(), season, episode) { mutableStateOf(false) }
    var simklCandidate by remember(stream.id, season, episode) { mutableStateOf<SimklCandidate?>(null) }
    var simklPillVisible by remember(activeEpisodeKey, stream.id) { mutableStateOf(false) }
    var simklCountdownFrac by remember(activeEpisodeKey, stream.id) { mutableFloatStateOf(1f) }
    var simklConfirmed by remember(activeEpisodeKey, stream.id) { mutableStateOf(false) }
    var simklConfirmedMsg by remember(activeEpisodeKey, stream.id) { mutableStateOf("") }

    val nextEpisode = remember(detail, season, episode) { findNextEpisode(detail, season, episode) }
    val latestNextEpisode by rememberUpdatedState(nextEpisode)
    val latestSegments by rememberUpdatedState(segments)
    var activeSkipSegment by remember(stream.id, season, episode) { mutableStateOf<MediaSegment?>(null) }
    var autoPlayDismissed by remember(activeEpisodeKey, stream.id) { mutableStateOf(false) }
    var autoPlayVisible by remember(activeEpisodeKey, stream.id) { mutableStateOf(false) }
    var autoPlaySecondsLeft by remember(activeEpisodeKey, stream.id) { mutableIntStateOf(playerSettings.autoPlayCountdownSec) }
    var accumulatedPlayMs by remember(stream.id, season, episode) { mutableLongStateOf(0L) }

    var sessionRef by remember(activeEpisodeKey, stream.id) { mutableStateOf<EmbeddedMacPlayerSession?>(null) }

    fun triggerEpisodeSwitch(ep: Episode) {
        if (episodeSwitchInProgress) return
        episodeSwitchInProgress = true
        autoPlayVisible = false
        autoPlayDismissed = true
        simklPillVisible = false
        if (!exitProgressSaved && !isLiveStream && mediaReadyForEpisode && durationMs > 0L && isCurrentDurationValid(durationMs)) {
            exitProgressSaved = true
            episodeSaveProgress(currentPosMs, durationMs, activeStreamUrl)
        }
        currentPosMs = 0L
        durationMs = 0L
        sessionRef?.sendHideAutoPlayNext()
        sessionRef?.detach()
        latestOnPlayEpisode(ep)
    }

    val listener = remember(activeEpisodeKey, stream.id) {
        var tickSaveCounter = 0
        var wasPlaying = true
        object : NativePlayerListener {
            override fun onReady(audioTracks: List<NativeTrackInfo>, subTracks: List<NativeTrackInfo>) {
                if (episodeSwitchInProgress) return
                mediaReadyForEpisode = true
                onFirstFrameRendered()
                if (latestWatchPartySession != null) {
                    latestOnWatchPartyMediaReady()
                }
            }

            override fun onTick(posMs: Long, durMs: Long, playing: Boolean) {
                if (episodeSwitchInProgress) return
                currentPosMs = posMs
                durationMs = durMs
                if (durMs > 0L && (playing || posMs > 0L)) {
                    mediaReadyForEpisode = true
                }
                if (playing) {
                    onFirstFrameRendered()
                }
                if (latestWatchPartySession != null) {
                    latestOnWatchPartyLocalPlaybackState(playing, posMs)
                }
                // Live streams completely bypass VOD progress saves, 90% auto-watched, Simkl, and AutoPlay Next.
                if (isLiveStream || !mediaReadyForEpisode || durMs <= 0L) return
                // Rejected TorBox placeholder clips never save progress, trigger 90% watched, Simkl, or AutoPlay Next.
                if (!isCurrentDurationValid(durMs)) return

                if (playing) {
                    accumulatedPlayMs += 1000L
                    tickSaveCounter++
                    if (tickSaveCounter % 10 == 0 && durMs > 0L) {
                        episodeSaveProgress(posMs, durMs, activeStreamUrl)
                    }
                } else if (wasPlaying && durMs > 0L) {
                    // Persist exact playback timestamp immediately upon pause
                    episodeSaveProgress(posMs, durMs, activeStreamUrl)
                }
                wasPlaying = playing

                // Auto-mark watched (local + cloud + Simkl) once playback reaches 90% of total duration
                if (!autoWatched90Triggered &&
                    durMs >= 30_000L && (posMs.toFloat() / durMs.toFloat()) >= 0.90f
                ) {
                    autoWatched90Triggered = true
                    simklTriggered = true
                    episodeSaveProgress(posMs, durMs, activeStreamUrl)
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

                val nextSkip = activeSkippableSegment(latestSegments, posMs)
                if (activeSkipSegment != nextSkip) {
                    activeSkipSegment = nextSkip
                }
                val creditsStart = effectiveCreditsStartMs(latestSegments, durMs)
                if (autoPlayVisible && creditsStart != null && posMs < creditsStart - 3_000L) {
                    autoPlayVisible = false
                }
                val upNext = latestNextEpisode
                if (upNext != null && playerSettings.autoPlayNext && !autoPlayDismissed &&
                    !autoPlayVisible && creditsStart != null && posMs >= creditsStart && posMs < durMs
                ) {
                    simklPillVisible = false
                    autoPlaySecondsLeft = playerSettings.autoPlayCountdownSec
                    autoPlayVisible = true
                }
            }

            override fun onEnded() {
                if (episodeSwitchInProgress) return
                val validDuration = isCurrentDurationValid(durationMs)
                if (!isLiveStream && mediaReadyForEpisode && durationMs > 0L && validDuration) {
                    autoWatched90Triggered = true
                    episodeSaveProgress(durationMs, durationMs, activeStreamUrl)
                }
                val upNext = latestNextEpisode
                if (!isLiveStream && mediaReadyForEpisode && validDuration && upNext != null && playerSettings.autoPlayNext && !autoPlayDismissed) {
                    autoPlaySecondsLeft = playerSettings.autoPlayCountdownSec
                    autoPlayVisible = true
                }
            }

            override fun onClosed() {
                if (!exitProgressSaved && !isLiveStream && mediaReadyForEpisode && durationMs > 0L && isCurrentDurationValid(durationMs)) {
                    exitProgressSaved = true
                    episodeSaveProgress(currentPosMs, durationMs, activeStreamUrl)
                }
                onExit()
            }

            override fun onInfoOrError(message: String, isError: Boolean) {
                if (isError) {
                    val directFallbackUrl = activeStream.directFallbackUrl
                        ?.takeIf { it.isNotBlank() && it != activeStream.url }
                    if (!isLiveStream && directFallbackUrl != null && triedDirectFallbackIds.add(activeStream.id)) {
                        onIpRelayDirectFallback()
                        onSwitchStream(
                            activeStream.copy(url = directFallbackUrl, directFallbackUrl = null),
                            currentPosMs,
                        )
                        return
                    }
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

            override fun onSubExtrasChanged(oneLineSubtitles: Boolean, syncOffsetMs: Long) {
                onUpdateSettings(
                    playerSettings.copy(
                        subtitleStyle = playerSettings.subtitleStyle.copy(
                            oneLineSubtitles = oneLineSubtitles,
                            syncOffsetMs = syncOffsetMs,
                        ),
                    ),
                )
            }

            override fun onAudioTrackRemembered(lang: String?, label: String?) {
                onRememberAudioTrack(lang, label)
            }

            override fun onSubtitleTrackRemembered(lang: String?, subtitlesOff: Boolean) {
                onRememberSubtitleTrack(lang, subtitlesOff)
            }

            override fun onSearchExternalSubtitles() {
                onSearchExternalSubtitles()
            }

            override fun onRequestStreamSwitch(streamId: String, posMs: Long) {
                allStreams.firstOrNull { it.id == streamId }?.let { onSwitchStream(it, posMs) }
            }

            override fun onActiveStreamChanged(streamId: String) {
                allStreams.firstOrNull { it.id == streamId }?.let {
                    activeStream = it
                    activeStreamUrl = it.url
                    onRememberStream(it)
                }
            }

            override fun onRequestEpisodePlay(season: Int, episode: Int) {
                val ep = latestDetail?.seasons
                    ?.firstOrNull { it.number == season }
                    ?.episodes
                    ?.firstOrNull { it.episode == episode }
                    ?: latestNextEpisode?.takeIf { it.season == season && it.episode == episode }
                    ?: latestNextEpisode
                if (ep != null) triggerEpisodeSwitch(ep)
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

            override fun onWatchPartyUserAction(isPlaying: Boolean, posMs: Long, isSeek: Boolean) {
                latestOnWatchPartyUserAction(isPlaying, posMs, isSeek)
            }

            override fun onWatchPartyCaption(text: String) = latestOnWatchPartyCaption(text)

            override fun onWatchPartyBuffering(isBuffering: Boolean) {
                latestOnWatchPartyLocalBuffering(isBuffering)
            }

            override fun onWatchPartyEndOrLeave() {
                latestOnWatchPartyEndOrLeave()
            }

            override fun onWatchPartyToggleGuestControls(allow: Boolean) {
                latestOnWatchPartyToggleGuestControls(allow)
            }
        }
    }

    val session = remember(activeEpisodeKey, stream.id) {
        EmbeddedMacPlayerSession(scope, listener).also { sessionRef = it }
    }

    LaunchedEffect(watchPartySession, session) {
        session.sendWatchPartyState(watchPartySession)
    }

    LaunchedEffect(watchPartyRemoteCommands, session) {
        val flow = watchPartyRemoteCommands ?: return@LaunchedEffect
        flow.collect { cmd ->
            when (cmd) {
                is WatchPartyRemoteCommand.ApplySync -> {
                    session.sendWatchPartyApplySync(
                        isPlaying = cmd.isPlaying,
                        positionSec = cmd.positionSec,
                        forceSeek = cmd.forceSeek,
                        actorName = cmd.actorName,
                    )
                }
                is WatchPartyRemoteCommand.RoomEnded -> Unit
            }
        }
    }

    LaunchedEffect(playerSettings.subtitleStyle) {
        session.sendSubtitleStyle(playerSettings.subtitleStyle)
    }

    LaunchedEffect(activeSkipSegment, isLiveStream) {
        val seg = if (isLiveStream) null else activeSkipSegment
        val typeStr = when (seg?.type) {
            MediaSegmentType.RECAP -> "recap"
            MediaSegmentType.INTRO -> "intro"
            else -> null
        }
        session.sendSkipSegment(typeStr, seg?.endMs ?: 0L)
    }

    LaunchedEffect(detail?.castMembers, isLiveStream, stream.id) {
        if (!isLiveStream && !detail?.castMembers.isNullOrEmpty()) {
            delay(350L)
            session.sendCastStrip(detail!!.castMembers)
        }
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
                thumbnailUrl = nextEpisode.thumbnailUrl ?: "",
                secondsLeft = autoPlaySecondsLeft,
                totalSeconds = playerSettings.autoPlayCountdownSec,
            )
        } else {
            session.sendHideAutoPlayNext()
        }
    }

    LaunchedEffect(autoPlayVisible, activeEpisodeKey, stream.id) {
        val target = nextEpisode
        if (!autoPlayVisible || target == null || episodeSwitchInProgress) return@LaunchedEffect
        while (autoPlaySecondsLeft > 0 && autoPlayVisible && !episodeSwitchInProgress) {
            delay(1000L)
            autoPlaySecondsLeft--
        }
        if (autoPlayVisible && !episodeSwitchInProgress) {
            triggerEpisodeSwitch(target)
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
            isLive = isLiveStream,
            isTorBox = !isLiveStream && TorBoxProvider.isTorBoxStream(stream),
            expectedRuntimeSec = expectedRuntimeSec,
            isFrench = strings.isFrench,
            accentColorHex = playerSettings.accentColorHex,
            preferredQuality = playerSettings.preferredQuality,
            preferredAudioLang = playerSettings.preferredAudioLang.ifBlank { preferredLanguage },
            preferredSubLang = playerSettings.preferredSubLang,
            suggestionsWhenPaused = playerSettings.suggestionsWhenPaused,
            castMembers = if (isLiveStream) emptyList() else detail?.castMembers.orEmpty(),
        )
        if (!attached) {
            embedFailedMsg = "Embedded Mac player library not built (launch via ./scripts/run-mac.sh)."
            onFirstFrameRendered()
        }
        onDispose {
            if (!exitProgressSaved && !isLiveStream && mediaReadyForEpisode && durationMs > 0L && isCurrentDurationValid(durationMs)) {
                exitProgressSaved = true
                episodeSaveProgress(currentPosMs, durationMs, activeStreamUrl)
            }
            if (!episodeSwitchInProgress) {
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
                Text(strings.playerUnavailable, style = MaterialTheme.typography.headlineMedium, color = Color.White)
                Text(err, style = MaterialTheme.typography.bodyLarge, color = CouchColors.TextSecondary)
                TvActionButton(label = strings.playerBackToDetails, primary = true, onClick = onExit)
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
    val strings = LocalAppStrings.current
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
                Text(strings.playerTrailerUnavailable, style = MaterialTheme.typography.titleLarge)
                TvActionButton(strings.backBtn, primary = true, onClick = onExit)
            }
        } else {
            WiseBatCubeLoader(size = 44.dp)
        }
    }
}

private fun findNextEpisode(detail: MediaDetail?, season: Int, episode: Int): Episode? {
    if (detail == null || season <= 0 || episode <= 0) return null
    val curSeason = detail.seasons.firstOrNull { it.number == season } ?: return null
    val sameSeasonNext = curSeason.episodes.firstOrNull { it.episode > episode }
    if (sameSeasonNext != null) return sameSeasonNext
    val nextSeason = detail.seasons.firstOrNull { it.number > season && it.episodes.isNotEmpty() }
    return nextSeason?.episodes?.firstOrNull()
}
