package dev.couchplay.tv.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.media.AudioManager
import android.media.MediaCodecList
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.util.Log
import android.util.TypedValue
import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VideoLibrary
import dev.couchplay.shared.data.sources.StreamMetadataParser
import dev.couchplay.shared.ui.components.AlertToastCard
import dev.couchplay.shared.ui.components.AlertToastVariant
import dev.couchplay.shared.ui.components.parseHexColor
import dev.couchplay.shared.ui.components.splitAlertToastMessage
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLivePlaybackSpeedControl
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import dev.couchplay.shared.data.cloud.WatchPartyRemoteCommand
import dev.couchplay.shared.data.cloud.WatchPartySession
import dev.couchplay.shared.data.simkl.SimklCandidate
import dev.couchplay.shared.data.sources.TorBoxDurationValidator
import dev.couchplay.shared.data.sources.TorBoxProvider
import dev.couchplay.shared.model.AudioLanguageFilter
import dev.couchplay.shared.model.ClassifiedSubtitle
import dev.couchplay.shared.model.Episode
import dev.couchplay.shared.model.MediaDetail
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaSegment
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.PlayerSettings
import dev.couchplay.shared.model.SimklProfileConfig
import dev.couchplay.shared.model.StartupSubtitleMode
import dev.couchplay.shared.model.StreamSource
import dev.couchplay.shared.model.SubtitleLanguageFilter
import dev.couchplay.shared.model.SubtitleStyleConfig
import dev.couchplay.shared.model.SubtitleTrackOption
import dev.couchplay.shared.platform.ResilientDohDns
import dev.couchplay.shared.platform.formatTimeMs
import dev.couchplay.shared.platform.trimAndroidTvImageMemory
import dev.couchplay.shared.ui.components.AndromedaIcons
import dev.couchplay.shared.ui.components.AutoPlayNextOverlay
import dev.couchplay.shared.ui.components.FocusTrappedOverlay
import dev.couchplay.shared.ui.components.FocusableSurface
import dev.couchplay.shared.ui.components.LocalFocusTrapRegistry
import dev.couchplay.shared.ui.components.LocalReduceAnimations
import dev.couchplay.shared.ui.components.PauseXRayCastStrip
import dev.couchplay.shared.ui.components.PlayerHudControlId
import dev.couchplay.shared.ui.components.PlayerHudFocusAction
import dev.couchplay.shared.ui.components.PlayerSeekAccelerator
import dev.couchplay.shared.ui.components.SegmentedPillRow
import dev.couchplay.shared.ui.components.SkipSegmentOverlayPill
import dev.couchplay.shared.ui.components.SubtitleDelayControlsRow
import dev.couchplay.shared.ui.components.SubtitleTextNormalizer
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.TvIconCircleButton
import dev.couchplay.shared.ui.components.TvModalFocusEffect
import dev.couchplay.shared.ui.components.WatchPartyBufferingBadge
import dev.couchplay.shared.ui.components.WatchPartyPlayerHudPill
import dev.couchplay.shared.ui.components.WiseBatCubeLoader
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.text.font.FontFamily
import dev.couchplay.shared.ui.components.activeSkippableSegment
import dev.couchplay.shared.ui.components.blockFocusWhen
import dev.couchplay.shared.ui.components.effectiveCreditsStartMs
import dev.couchplay.shared.ui.components.matteSurface
import dev.couchplay.shared.ui.components.resolvePlayerHudFocusAction
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

private const val PLAYER_LOG_TAG = "AndromedaPlayer"
private const val LIVE_SAFE_OFFSET_MS = 10_000L
private const val LIVE_MIN_OFFSET_MS = 4_000L
private const val LIVE_MAX_OFFSET_MS = 18_000L
private const val LIVE_BEHIND_THRESHOLD_SEC = 18L
private const val LIVE_MIN_PLAYBACK_SPEED = 0.98f
private const val LIVE_MAX_PLAYBACK_SPEED = 1.01f
private const val LIVE_SERVER_CONNECT_TIMEOUT_MS = 7_500L
private const val VOD_SERVER_CONNECT_TIMEOUT_MS = 12_000L
private const val DEFAULT_STREAM_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

private fun deriveOriginFromReferer(referer: String): String? = runCatching {
    val uri = Uri.parse(referer.trim())
    val scheme = uri.scheme?.takeIf { it.equals("http", true) || it.equals("https", true) } ?: return null
    val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
    val port = uri.port
    if (port > 0) "$scheme://$host:$port" else "$scheme://$host"
}.getOrNull()

private fun inferExplicitLiveMimeType(url: String): String? {
    val pathOnly = url.lowercase().substringBefore('?')
    return when {
        pathOnly.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
        pathOnly.endsWith(".mp4") || pathOnly.endsWith(".m4v") ||
            pathOnly.endsWith(".mkv") || pathOnly.endsWith(".webm") -> null
        else -> MimeTypes.APPLICATION_M3U8
    }
}

private fun deviceSupports4KHardwareDecode(): Boolean = runCatching {
    MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { info ->
        if (info.isEncoder) return@any false
        val isHardware = !info.name.startsWith("c2.android.", ignoreCase = true) &&
            !info.name.startsWith("OMX.google.", ignoreCase = true)
        if (!isHardware) return@any false
        info.supportedTypes.any { type ->
            (type.equals("video/hevc", ignoreCase = true) || type.equals("video/avc", ignoreCase = true)) &&
                runCatching { info.getCapabilitiesForType(type).videoCapabilities?.isSizeSupported(3840, 2160) == true }
                    .getOrDefault(false)
        }
    }
}.getOrDefault(false)

private class PlayerFocusRefs {
    var lastHudControlId: PlayerHudControlId? = null
    var lastBottomRowControlId: PlayerHudControlId? = null
    var focusedHudControlId: PlayerHudControlId? = null
    var wasHudVisible: Boolean = false
    var wasSubmenuOpen: Boolean = false
    var consumedBackKeyCode: Int? = null
}

private enum class PlayerSheet {
    NONE,
    SUBTITLES,
    AUDIO,
    SPEED,
    QUALITY,
    STREAMS,
    EPISODES,
    WATCH_PARTY,
}

private data class TrackUiItem(
    val id: String,
    val label: String,
    val selected: Boolean,
    val groupIndex: Int,
    val trackIndex: Int,
)

private data class SeekPreviewState(
    val icon: ImageVector,
    val deltaLabel: String,
    val targetPosMs: Long,
    val durationMs: Long,
)

private val TV_SUB_COLOR_SWATCHES = listOf(
    0xFFFFFFFFL to "White",
    0xFFFFD166L to "Gold",
    0xFF7FA6FFL to "Ice",
    0xFFFFF176L to "Yellow",
)

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AndroidMedia3Player(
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
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val lifecycleOwner = LocalLifecycleOwner.current
    val strings = LocalAppStrings.current
    val reduceAnimations = LocalReduceAnimations.current
    val scope = rememberCoroutineScope()
    val focusTrapRegistry = LocalFocusTrapRegistry.current

    // Strictly explicit live flag: NEVER treat VOD movies/episodes as live due to transient duration/dynamic timeline state.
    val initialIsLive = item.isLiveEvent || stream.isLive
    val isLiveStream = initialIsLive
    var liveWindowDurationMs by remember(stream.id, stream.url) { mutableLongStateOf(0L) }
    var liveWindowSeekable by remember(stream.id, stream.url) { mutableStateOf(false) }
    var behindLiveSec by remember(stream.id, stream.url) { mutableLongStateOf(0L) }
    val hasSeekableTimeline = !isLiveStream
    val isBehindLive = isLiveStream && behindLiveSec > LIVE_BEHIND_THRESHOLD_SEC

    var hudVisible by remember { mutableStateOf(true) }
    var hudInteractionTick by remember { mutableIntStateOf(0) }
    var focusScrubOnHudOpen by remember { mutableStateOf(false) }
    var seekBarHasFocus by remember { mutableStateOf(false) }
    var activeSheet by remember { mutableStateOf(PlayerSheet.NONE) }
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var hasRenderedFirstFrame by remember(stream.id, stream.url) { mutableStateOf(false) }
    var retryAttemptTick by remember(item.id, season, episode) { mutableIntStateOf(0) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var currentPosMs by remember { mutableLongStateOf(if (initialIsLive) 0L else startPositionMs) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var currentSpeed by remember { mutableFloatStateOf(if (initialIsLive) 1.0f else playerSettings.defaultSpeed) }
    var seekPreview by remember { mutableStateOf<SeekPreviewState?>(null) }
    val seekAccelerator = remember { PlayerSeekAccelerator() }

    val activeEpisodeKey = "${item.canonicalKey()}:S${season}E${episode}"
    val latestActiveEpisodeKey by rememberUpdatedState(activeEpisodeKey)
    val loadedEpisodeKeyRef = remember { AtomicReference<String?>(null) }
    val loadedSaveProgressRef = remember { AtomicReference(onSaveProgress) }

    val initialSubsOff = remember(item.canonicalKey(), season, episode, playerSettings.preferredSubLang) {
        SubtitleLanguageFilter.resolveStartupSubtitleMode(playerSettings.preferredSubLang) != StartupSubtitleMode.EXPLICIT_LANGUAGE
    }

    var audioTracks by remember { mutableStateOf<List<TrackUiItem>>(emptyList()) }
    var subtitleTracks by remember { mutableStateOf<List<TrackUiItem>>(emptyList()) }
    var subtitlesDisabled by remember(item.canonicalKey(), season, episode, initialSubsOff) { mutableStateOf(initialSubsOff) }
    var userExplicitlyDisabledSubtitles by remember(item.canonicalKey(), season, episode, initialSubsOff) {
        mutableStateOf(
            SubtitleLanguageFilter.resolveStartupSubtitleMode(playerSettings.preferredSubLang) == StartupSubtitleMode.EXPLICIT_OFF,
        )
    }
    val autoAudioAppliedStreamRef = remember { AtomicReference<String?>(null) }
    val autoSubAppliedStreamRef = remember { AtomicReference<String?>(null) }

    // Automatically mark watched once playback reaches 90% of total duration (guarded per session).
    var autoWatchedTriggeredForSession by remember(item.canonicalKey(), season, episode) { mutableStateOf(false) }

    val nextEpisode = remember(detail, season, episode) {
        findNextEpisode(detail, season, episode)
    }
    var autoPlayDismissed by remember(activeEpisodeKey, stream.id) { mutableStateOf(false) }
    var autoPlayVisible by remember(activeEpisodeKey, stream.id) { mutableStateOf(false) }
    var autoPlaySecondsLeft by remember(activeEpisodeKey, stream.id) { mutableIntStateOf(playerSettings.autoPlayCountdownSec) }
    val rootFocus = remember { FocusRequester() }
    val hudFocusRequesters = remember {
        PlayerHudControlId.entries.associateWith { FocusRequester() }
    }
    val hudPlayFocus = hudFocusRequesters.getValue(PlayerHudControlId.PLAY_PAUSE)
    val scrubBarFocus = hudFocusRequesters.getValue(PlayerHudControlId.SEEKBAR)
    val focusRefs = remember { PlayerFocusRefs() }
    val latestStream by rememberUpdatedState(stream)
    val latestIsLive by rememberUpdatedState(isLiveStream)
    val latestHasSeekableTimeline by rememberUpdatedState(hasSeekableTimeline)

    fun hudControlModifier(controlId: PlayerHudControlId): Modifier =
        Modifier
            .semantics { testTag = "hud-control-${controlId.tag}" }
            .focusRequester(hudFocusRequesters.getValue(controlId))
            .focusProperties {
                if (controlId != PlayerHudControlId.SEEKBAR && latestHasSeekableTimeline) {
                    up = scrubBarFocus
                }
            }
            .onFocusChanged { state ->
                if (state.hasFocus) {
                    focusRefs.focusedHudControlId = controlId
                    if (controlId != PlayerHudControlId.SEEKBAR) {
                        focusRefs.lastBottomRowControlId = controlId
                    }
                    if (controlId == PlayerHudControlId.SEEKBAR) {
                        seekBarHasFocus = true
                    }
                } else {
                    if (focusRefs.focusedHudControlId == controlId) {
                        focusRefs.focusedHudControlId = null
                    }
                    if (controlId == PlayerHudControlId.SEEKBAR) {
                        seekBarHasFocus = false
                    }
                }
            }

    val latestAllStreams by rememberUpdatedState(allStreams)
    val latestStartPositionMs by rememberUpdatedState(startPositionMs)
    val latestOnSaveProgress by rememberUpdatedState(onSaveProgress)
    val latestOnSwitchStream by rememberUpdatedState(onSwitchStream)
    val latestOnIpRelayDirectFallback by rememberUpdatedState(onIpRelayDirectFallback)
    val latestNextEpisode by rememberUpdatedState(nextEpisode)
    val latestPlayerSettings by rememberUpdatedState(playerSettings)
    val latestExpectedRuntimeSec by rememberUpdatedState(expectedRuntimeSec)
    val latestWatchPartySession by rememberUpdatedState(watchPartySession)
    val latestOnWatchPartyMediaReady by rememberUpdatedState(onWatchPartyMediaReady)
    val latestOnWatchPartyUserAction by rememberUpdatedState(onWatchPartyUserAction)
    val latestOnWatchPartyLocalPlaybackState by rememberUpdatedState(onWatchPartyLocalPlaybackState)
    val latestOnWatchPartyCaption by rememberUpdatedState(onWatchPartyCaption)
    val latestOnWatchPartyLocalBuffering by rememberUpdatedState(onWatchPartyLocalBuffering)
    val latestOnWatchPartyToggleGuestControls by rememberUpdatedState(onWatchPartyToggleGuestControls)
    val latestOnWatchPartyEndOrLeave by rememberUpdatedState(onWatchPartyEndOrLeave)
    val isApplyingRemoteSyncRef = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    val wpMediaReadyReportedRef = remember(activeEpisodeKey, stream.id) { java.util.concurrent.atomic.AtomicBoolean(false) }
    val latestPreferredLanguage by rememberUpdatedState(preferredLanguage)
    val latestAutoPlayDismissed by rememberUpdatedState(autoPlayDismissed)
    val latestSegments by rememberUpdatedState(segments)
    var cueDelayJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val latestOnFirstFrameRendered by rememberUpdatedState(onFirstFrameRendered)
    val launchOverlayBlocking = focusTrapRegistry.hasRootBlockingOverlay

    val deviceSupports4K = remember { deviceSupports4KHardwareDecode() }
    val currentHeadersRef = remember { AtomicReference<Map<String, String>>(emptyMap()) }
    currentHeadersRef.set(stream.headers)

    val okHttp = remember {
        OkHttpClient.Builder()
            .dns(ResilientDohDns)
            .connectionPool(ConnectionPool(6, 5, TimeUnit.MINUTES))
            .retryOnConnectionFailure(true)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val b = chain.request().newBuilder()
                val headers = currentHeadersRef.get()
                var hasUa = false
                var hasOrigin = false
                var hasAccept = false
                var refererVal: String? = null
                headers.forEach { (rawK, rawV) ->
                    val k = rawK.trim()
                    val v = rawV.replace("\r", "").replace("\n", "").trim()
                    if (k.isNotEmpty() && v.isNotEmpty()) {
                        b.header(k, v)
                        when {
                            k.equals("User-Agent", ignoreCase = true) -> hasUa = true
                            k.equals("Origin", ignoreCase = true) -> hasOrigin = true
                            k.equals("Accept", ignoreCase = true) -> hasAccept = true
                            k.equals("Referer", ignoreCase = true) || k.equals("Referrer", ignoreCase = true) -> {
                                refererVal = v
                            }
                        }
                    }
                }
                // Never send default "okhttp/4.x" User-Agent to Live Sports CDNs (commonly blocked with 403/hang)
                if (!hasUa) {
                    b.header("User-Agent", DEFAULT_STREAM_USER_AGENT)
                }
                if (!hasOrigin && !refererVal.isNullOrBlank()) {
                    deriveOriginFromReferer(refererVal!!)?.let { origin ->
                        b.header("Origin", origin)
                    }
                }
                if (!hasAccept) {
                    b.header("Accept", "*/*")
                }
                chain.proceed(b.build())
            }
            .build()
    }

    val timelineWindow = remember { Timeline.Window() }
    val liveRecoveryTimestamps = remember(stream.id, stream.url) { mutableListOf<Long>() }

    // Dedicated Live Playback Profile vs VOD Profile:
    // - Live keeps a safe 9s target offset (~3 segments), smooth 0.97x..1.05x catch-up bounds,
    //   2.5s/5.0s rebuffer margins, and a 60s keyframe back-buffer for instant play rewatches.
    // - VOD keeps the exact Chromecast HD-tuned buffer profile intact.
    val exoPlayer = remember(initialIsLive) {
        val dsFactory = OkHttpDataSource.Factory(okHttp)
        val mediaSourceFactory = DefaultMediaSourceFactory(appContext)
            .setDataSourceFactory(dsFactory)
            .setLiveTargetOffsetMs(LIVE_SAFE_OFFSET_MS)
            .setLiveMinOffsetMs(LIVE_MIN_OFFSET_MS)
            .setLiveMaxOffsetMs(LIVE_MAX_OFFSET_MS)
            .setLiveMinSpeed(LIVE_MIN_PLAYBACK_SPEED)
            .setLiveMaxSpeed(LIVE_MAX_PLAYBACK_SPEED)
        // EXTENSION_RENDERER_MODE_ON: uses platform hardware decoders/passthrough first and automatically
        // falls back to bundled FFmpeg audio decoder for AC3, E-AC-3, DTS, DTS-HD, TrueHD, MLP.
        val renderersFactory = DefaultRenderersFactory(appContext)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)
        val loadControl = if (initialIsLive) {
            // Buffer thresholds tuned so short 3-segment live HLS playlists start in ~2s without
            // deadlocking in STATE_BUFFERING, while preserving the 10s buffered live cushion.
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    /* minBufferMs = */ 10_000,
                    /* maxBufferMs = */ 30_000,
                    /* bufferForPlaybackMs = */ 2_000,
                    /* bufferForPlaybackAfterRebufferMs = */ 4_000,
                )
                .setBackBuffer(
                    /* backBufferDurationMs = */ 60_000,
                    /* retainBackBufferFromKeyframe = */ true,
                )
                .setTargetBufferBytes(24 * 1024 * 1024)
                .setPrioritizeTimeOverSizeThresholds(true)
                .build()
        } else {
            // Bounded buffer tuned for Chromecast HD (1.5 GB RAM) to prevent 100MB+ GC spikes on MKVs
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    /* minBufferMs = */ 15_000,
                    /* maxBufferMs = */ 30_000,
                    /* bufferForPlaybackMs = */ 2_000,
                    /* bufferForPlaybackAfterRebufferMs = */ 4_000,
                )
                .setTargetBufferBytes(24 * 1024 * 1024)
                .setPrioritizeTimeOverSizeThresholds(false)
                .build()
        }
        val liveSpeedControl = DefaultLivePlaybackSpeedControl.Builder()
            .setFallbackMinPlaybackSpeed(LIVE_MIN_PLAYBACK_SPEED)
            .setFallbackMaxPlaybackSpeed(LIVE_MAX_PLAYBACK_SPEED)
            .setMaxLiveOffsetErrorMsForUnitSpeed(1_500L)
            .setTargetLiveOffsetIncrementOnRebufferMs(1_500L)
            .build()
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        ExoPlayer.Builder(appContext, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setLivePlaybackSpeedControl(liveSpeedControl)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                val allowedSubLangs = SubtitleLanguageFilter.preferredTextLanguagesFor(playerSettings.preferredSubLang)
                val preferredAudioLangs = AudioLanguageFilter.preferredAudioLanguageCodes(
                    playerSettings.preferredAudioLang.ifBlank { preferredLanguage },
                )
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setPreferredAudioLanguages(*preferredAudioLangs.toTypedArray())
                    .setPreferredTextLanguages(*allowedSubLangs.toTypedArray())
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, initialSubsOff)
                    .build()
                playbackParameters = PlaybackParameters(if (initialIsLive) 1.0f else playerSettings.defaultSpeed)
            }
    }

    fun resolveSafeLiveEdgeMs(): Long {
        val timeline = exoPlayer.currentTimeline
        if (!timeline.isEmpty) {
            val idx = exoPlayer.currentMediaItemIndex.coerceIn(0, timeline.windowCount - 1)
            timeline.getWindow(idx, timelineWindow)
            val winDur = timelineWindow.durationMs
            if (winDur != C.TIME_UNSET && winDur > 0L) {
                // Never seek to raw tail duration (incomplete segment); lock to 10s behind raw tail.
                return (winDur - LIVE_SAFE_OFFSET_MS).coerceAtLeast(0L)
            }
        }
        val dur = exoPlayer.duration
        return if (dur != C.TIME_UNSET && dur > LIVE_SAFE_OFFSET_MS) dur - LIVE_SAFE_OFFSET_MS else 0L
    }

    fun jumpToSafeLiveEdge(reprepare: Boolean = false) {
        val timeline = exoPlayer.currentTimeline
        val hasWindow = !timeline.isEmpty
        if (hasWindow) {
            val idx = exoPlayer.currentMediaItemIndex.coerceIn(0, timeline.windowCount - 1)
            timeline.getWindow(idx, timelineWindow)
            val winDur = timelineWindow.durationMs
            if (!reprepare && winDur != C.TIME_UNSET && winDur > LIVE_SAFE_OFFSET_MS + 3_000L && timelineWindow.isSeekable) {
                val safeTarget = (winDur - LIVE_SAFE_OFFSET_MS).coerceAtLeast(0L)
                exoPlayer.seekTo(safeTarget)
                currentPosMs = safeTarget
            } else {
                exoPlayer.seekToDefaultPosition()
            }
        } else {
            exoPlayer.seekToDefaultPosition()
        }
        if (reprepare || exoPlayer.playbackState == Player.STATE_IDLE || exoPlayer.playbackState == Player.STATE_ENDED) {
            exoPlayer.prepare()
        }
        exoPlayer.playbackParameters = PlaybackParameters(1.0f)
        exoPlayer.playWhenReady = true
        behindLiveSec = 0L
        hudInteractionTick++
    }

    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }
    val failedServerIds = remember(item.canonicalKey(), season, episode) { mutableSetOf<String>() }
    val failedServerUrls = remember(item.canonicalKey(), season, episode) { mutableSetOf<String>() }
    var durationRejectedServerIds by remember(item.canonicalKey(), season, episode) { mutableStateOf<Set<String>>(emptySet()) }
    val manualOverrideStreamIds = remember(item.canonicalKey(), season, episode) { mutableSetOf<String>() }
    var validResumePositionMs by remember(item.canonicalKey(), season, episode) {
        mutableLongStateOf(if (initialIsLive) 0L else startPositionMs.coerceAtLeast(0L))
    }
    var failedServerCount by remember(item.id, season, episode) { mutableIntStateOf(0) }
    val connectedStreamUrlRef = remember { AtomicReference<String?>(null) }
    val rejectedCurrentStreamRef = remember { AtomicBoolean(false) }
    val durationValidatedStreamRef = remember { AtomicReference<String?>(null) }
    var failoverToastText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(failoverToastText) {
        if (failoverToastText != null) {
            delay(3_200L)
            failoverToastText = null
        }
    }

    LaunchedEffect(item.id, season, episode) {
        failedServerIds.clear()
        failedServerUrls.clear()
        durationRejectedServerIds = emptySet()
        manualOverrideStreamIds.clear()
        failedServerCount = 0
        validResumePositionMs = if (initialIsLive) 0L else startPositionMs.coerceAtLeast(0L)
    }

    // For Live Sports on Android TV, immediately dismiss the generic PlaybackLoadingOverlay so
    // the player can display its own macOS-parity "Looking for a working server…" status UI
    // and let the user press Back or switch servers at any time.
    LaunchedEffect(stream.id, initialIsLive) {
        if (initialIsLive) {
            hudVisible = false
            latestOnFirstFrameRendered()
        }
    }

    fun findNextUntriedServer(): StreamSource? {
        val cur = latestStream
        val playable = latestAllStreams.filter { it.isDirectPlayable && it.url.isNotBlank() }
        if (playable.isEmpty()) return null
        val untried = playable.filter {
            it.id != cur.id && it.id !in failedServerIds && it.url !in failedServerUrls
        }
        if (untried.isEmpty()) return null
        // On 1080p-only hardware (e.g., Chromecast HD), try non-4K streams first so fallback
        // never wastes time cycling through multiple unplayable 4K streams.
        if (!deviceSupports4K && !latestIsLive) {
            val compatible = untried.filterNot {
                StreamMetadataParser.normalizeQuality(it.qualityTag).equals("4K", ignoreCase = true)
            }
            if (compatible.isNotEmpty()) {
                val nonDv = compatible.filterNot {
                    val hdr = it.hdrTag.uppercase()
                    (hdr == "DV" || hdr == "DOLBY VISION") && !hdr.contains("HDR")
                }
                return nonDv.firstOrNull() ?: compatible.first()
            }
        }
        val curIdx = playable.indexOfFirst { it.id == cur.id }
        for (offset in 1..playable.size) {
            val cand = playable[(curIdx + offset) % playable.size]
            if (cand.id != cur.id && cand.id !in failedServerIds && cand.url !in failedServerUrls) return cand
        }
        return untried.firstOrNull()
    }

    fun buildAllServersFailedMessage(reason: String): String {
        val total = latestAllStreams.count { it.isDirectPlayable && it.url.isNotBlank() }.coerceAtLeast(1)
        val tested = failedServerIds.size.coerceAtLeast(1).coerceAtMost(total)
        return if (total > 1) {
            if (strings.isFrench) {
                "Aucun serveur fonctionnel trouvé ($tested/$total testés) — $reason"
            } else {
                "No working server found ($tested/$total tested) — $reason"
            }
        } else {
            reason
        }
    }

    fun validateTorBoxDurationIfReady(durMs: Long): Boolean {
        if (latestIsLive || durMs <= 0L) return false
        val checkKey = "${latestStream.id}|${latestStream.url}|$retryAttemptTick"
        if (durationValidatedStreamRef.get() == checkKey) {
            return rejectedCurrentStreamRef.get()
        }
        durationValidatedStreamRef.set(checkKey)
        val isTb = TorBoxProvider.isTorBoxStream(latestStream)
        val check = TorBoxDurationValidator.validate(
            isTorBox = isTb,
            isLive = latestIsLive,
            actualDurationSec = durMs / 1000.0,
            expectedRuntimeSec = latestExpectedRuntimeSec,
        )
        if (check.valid) return false

        rejectedCurrentStreamRef.set(true)
        durationRejectedServerIds = durationRejectedServerIds + latestStream.id
        if (latestStream.id in manualOverrideStreamIds) {
            // Respect explicit manual user choice, but keep watched/progress writes blocked
            failoverToastText = TorBoxDurationValidator.manualShortClipWarning(strings.isFrench, durMs / 1000.0)
            return false
        }

        Log.w(
            PLAYER_LOG_TAG,
            "Rejecting TorBox stream=${latestStream.id} duration=${durMs / 1000}s expected=${latestExpectedRuntimeSec}s reason=${check.reason}",
        )
        loadedEpisodeKeyRef.set(null)
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        failedServerIds.add(latestStream.id)
        failedServerUrls.add(latestStream.url)
        failedServerCount = failedServerIds.size
        val next = findNextUntriedServer()
        if (next != null) {
            failoverToastText = TorBoxDurationValidator.failoverToastMessage(strings.isFrench)
            latestOnSwitchStream(next, validResumePositionMs)
        } else {
            isBuffering = false
            playerError = buildAllServersFailedMessage(
                if (strings.isFrench) {
                    "Les serveurs TorBox sont encore en téléchargement ou invalides."
                } else {
                    "All TorBox servers are still downloading or returned invalid clips."
                },
            )
            latestOnFirstFrameRendered()
        }
        return true
    }

    LaunchedEffect(playerSettings.subtitleStyle, playerViewRef) {
        playerViewRef?.subtitleView?.let { sv -> applySubtitleStyle(sv, playerSettings.subtitleStyle) }
    }

    // Strict per-server connect watchdog: 7.5s for Live Sports, 12s for VOD.
    // Advances automatically to the next untried server, or surfaces a clean D-pad error card
    // when all servers are exhausted (never spins forever).
    LaunchedEffect(stream.id, stream.url, retryAttemptTick) {
        val timeoutMs = if (initialIsLive) LIVE_SERVER_CONNECT_TIMEOUT_MS else VOD_SERVER_CONNECT_TIMEOUT_MS
        delay(timeoutMs)
        val alreadyReady = hasRenderedFirstFrame ||
            connectedStreamUrlRef.get() == stream.url ||
            (exoPlayer.playbackState == Player.STATE_READY && exoPlayer.isPlaying)
        if (!alreadyReady && playerError == null) {
            Log.w(
                PLAYER_LOG_TAG,
                "Watchdog ${timeoutMs}ms timeout stream=${stream.id} state=${exoPlayer.playbackState}; switching to next untried server",
            )
            failedServerIds.add(stream.id)
            failedServerCount = failedServerIds.size
            val next = findNextUntriedServer()
            if (next != null) {
                latestOnSwitchStream(next, if (latestIsLive) 0L else currentPosMs.coerceAtLeast(latestStartPositionMs))
            } else {
                exoPlayer.stop()
                isBuffering = false
                playerError = buildAllServersFailedMessage(
                    if (strings.isFrench) {
                        "Délai de connexion dépassé (${timeoutMs / 1000} s)"
                    } else {
                        "Connection timed out after ${timeoutMs / 1000}s"
                    },
                )
                latestOnFirstFrameRendered()
            }
        }
    }

    LaunchedEffect(stream.id, stream.url, externalSubtitles, retryAttemptTick) {
        connectedStreamUrlRef.set(null)
        autoAudioAppliedStreamRef.set(null)
        autoSubAppliedStreamRef.set(null)
        rejectedCurrentStreamRef.set(false)
        durationValidatedStreamRef.set(null)
        hasRenderedFirstFrame = false
        playerError = null
        isBuffering = true
        currentHeadersRef.set(stream.headers)
        val host = runCatching { Uri.parse(stream.url).host }.getOrNull().orEmpty()
        Log.i(
            PLAYER_LOG_TAG,
            "Preparing stream id=${stream.id} live=$initialIsLive quality=${stream.qualityTag} hdr=${stream.hdrTag} host=$host startPosMs=$startPositionMs supports4K=$deviceSupports4K",
        )
        val filteredExternalSubs = SubtitleLanguageFilter.filterAndSortExternalSubtitles(externalSubtitles)
        val subConfigs = filteredExternalSubs.map { sub ->
            val classified = SubtitleLanguageFilter.classifySubtitleTrack(
                language = sub.language,
                label = sub.label,
            )
            val flags = if (classified?.isForced == true) C.SELECTION_FLAG_FORCED else 0
            Media3Item.SubtitleConfiguration.Builder(Uri.parse(sub.url))
                .setId("ext:${sub.id}")
                .setMimeType(sub.mimeType)
                .setLanguage(sub.language)
                .setLabel(sub.label)
                .setSelectionFlags(flags)
                .build()
        }
        val mediaItemBuilder = Media3Item.Builder()
            .setUri(stream.url)
            .setSubtitleConfigurations(subConfigs)
        if (initialIsLive) {
            // Explicitly set APPLICATION_M3U8 for extensionless / proxied Live Sports URLs so Media3
            // selects HlsMediaSource instead of choking on ProgressiveMediaSource.
            inferExplicitLiveMimeType(stream.url)?.let { mime ->
                mediaItemBuilder.setMimeType(mime)
            }
            mediaItemBuilder.setLiveConfiguration(
                Media3Item.LiveConfiguration.Builder()
                    .setTargetOffsetMs(LIVE_SAFE_OFFSET_MS)
                    .setMinOffsetMs(LIVE_MIN_OFFSET_MS)
                    .setMaxOffsetMs(LIVE_MAX_OFFSET_MS)
                    .setMinPlaybackSpeed(LIVE_MIN_PLAYBACK_SPEED)
                    .setMaxPlaybackSpeed(LIVE_MAX_PLAYBACK_SPEED)
                    .build(),
            )
        }
        val mediaItem = mediaItemBuilder.build()

        exoPlayer.stop()
        val preferredAudioLangs = AudioLanguageFilter.preferredAudioLanguageCodes(
            playerSettings.preferredAudioLang.ifBlank { preferredLanguage },
        )
        // Clear loaded-episode guard BEFORE calling setMediaItem so stopping Episode N
        // can never emit a stale tail timestamp against Episode N+1's save callback.
        loadedEpisodeKeyRef.set(null)
        currentPosMs = if (initialIsLive) 0L else startPositionMs.coerceAtLeast(0L)
        durationMs = 0L
        autoPlayVisible = false
        loadedSaveProgressRef.set(onSaveProgress)
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .setPreferredAudioLanguages(*preferredAudioLangs.toTypedArray())
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, userExplicitlyDisabledSubtitles)
            .build()
        exoPlayer.playbackParameters = PlaybackParameters(if (initialIsLive) 1.0f else currentSpeed)
        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.prepare()
        // Never seek to a VOD resume offset or segment 0 on live streams; join at the configured safe live edge.
        if (!initialIsLive && startPositionMs > 5_000L) exoPlayer.seekTo(startPositionMs)
        exoPlayer.playWhenReady = true
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                if (rejectedCurrentStreamRef.get()) return
                Log.i(PLAYER_LOG_TAG, "First video frame rendered stream=${latestStream.id}")
                loadedEpisodeKeyRef.set(latestActiveEpisodeKey)
                hasRenderedFirstFrame = true
                connectedStreamUrlRef.set(latestStream.url)
                latestOnFirstFrameRendered()
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (latestWatchPartySession != null && !isApplyingRemoteSyncRef.get()) {
                    latestOnWatchPartyLocalPlaybackState(playing, exoPlayer.currentPosition.coerceAtLeast(0L))
                }
                if (playing && exoPlayer.playbackState == Player.STATE_READY) {
                    scope.launch {
                        delay(120L)
                        if (exoPlayer.isPlaying && !rejectedCurrentStreamRef.get()) {
                            hasRenderedFirstFrame = true
                            latestOnFirstFrameRendered()
                        }
                    }
                }
                if (!latestIsLive && !playing && !rejectedCurrentStreamRef.get() && exoPlayer.duration > 0L &&
                    loadedEpisodeKeyRef.get() == latestActiveEpisodeKey
                ) {
                    loadedSaveProgressRef.get()(exoPlayer.currentPosition, exoPlayer.duration, latestStream.url)
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = (state == Player.STATE_BUFFERING)
                if (hasRenderedFirstFrame && latestWatchPartySession != null && !isApplyingRemoteSyncRef.get() &&
                    (state == Player.STATE_BUFFERING || state == Player.STATE_READY)
                ) {
                    latestOnWatchPartyLocalBuffering(state == Player.STATE_BUFFERING)
                }
                if (state == Player.STATE_READY) {
                    val readyDur = exoPlayer.duration
                    if (!latestIsLive && readyDur != C.TIME_UNSET && readyDur > 0L) {
                        if (validateTorBoxDurationIfReady(readyDur)) return
                    }
                    loadedEpisodeKeyRef.set(latestActiveEpisodeKey)
                    connectedStreamUrlRef.set(latestStream.url)
                    if (latestWatchPartySession != null && wpMediaReadyReportedRef.compareAndSet(false, true)) {
                        latestOnWatchPartyMediaReady()
                    }
                    if (latestIsLive) {
                        exoPlayer.playbackParameters = PlaybackParameters(1.0f)
                        currentSpeed = 1.0f
                    }
                    val tracks = exoPlayer.currentTracks
                    val hasVideoGroup = tracks.groups.any { it.type == C.TRACK_TYPE_VIDEO }
                    val videoSelected = tracks.isTypeSelected(C.TRACK_TYPE_VIDEO)
                    val hasAudioGroup = tracks.groups.any { it.type == C.TRACK_TYPE_AUDIO }
                    val audioSelected = tracks.isTypeSelected(C.TRACK_TYPE_AUDIO)
                    Log.i(
                        PLAYER_LOG_TAG,
                        "STATE_READY stream=${latestStream.id} videoSelected=$videoSelected(has=$hasVideoGroup) audioSelected=$audioSelected(has=$hasAudioGroup)",
                    )
                    // Guard against silent black screen (e.g. 4K or Dolby Vision track with no hardware decoder)
                    if (hasVideoGroup && !videoSelected) {
                        Log.w(PLAYER_LOG_TAG, "Video track unsupported on this device for stream=${latestStream.id}; trying next compatible stream")
                        failedServerIds.add(latestStream.id)
                        val next = findNextUntriedServer()
                        if (next != null) {
                            latestOnSwitchStream(next, if (latestIsLive) 0L else currentPosMs.coerceAtLeast(latestStartPositionMs))
                        } else {
                            playerError = "Video format (${latestStream.qualityTag.ifBlank { "4K / Dolby Vision" }}) is not supported on this device. Switch to a 1080p stream."
                            isBuffering = false
                            latestOnFirstFrameRendered()
                        }
                    }
                }
                val nextEp = latestNextEpisode
                if (state == Player.STATE_ENDED) {
                    if (latestIsLive) {
                        // Live HLS discontinuity / temporary playlist stall -> cleanly rejoin safe live edge
                        val now = System.currentTimeMillis()
                        liveRecoveryTimestamps.removeAll { now - it > 20_000L }
                        if (liveRecoveryTimestamps.size < 3) {
                            liveRecoveryTimestamps.add(now)
                            Log.w(PLAYER_LOG_TAG, "Live stream reached STATE_ENDED; rejoining safe live edge (attempt ${liveRecoveryTimestamps.size}/3)")
                            jumpToSafeLiveEdge(reprepare = true)
                            return
                        }
                    } else {
                        if (rejectedCurrentStreamRef.get()) return
                        val dur = exoPlayer.duration.coerceAtLeast(0L)
                        if (dur > 0L && validateTorBoxDurationIfReady(dur)) return
                        if (dur > 0L && !rejectedCurrentStreamRef.get() && loadedEpisodeKeyRef.get() == latestActiveEpisodeKey) {
                            loadedSaveProgressRef.get()(dur, dur, latestStream.url)
                        }
                        if (!rejectedCurrentStreamRef.get() && loadedEpisodeKeyRef.get() == latestActiveEpisodeKey &&
                            nextEp != null && latestPlayerSettings.autoPlayNext && !latestAutoPlayDismissed
                        ) {
                            autoPlaySecondsLeft = latestPlayerSettings.autoPlayCountdownSec
                            autoPlayVisible = true
                        }
                    }
                }
            }

            override fun onCues(cueGroup: CueGroup) {
                if (latestWatchPartySession?.isHost == true) {
                    latestOnWatchPartyCaption(cueGroup.cues.mapNotNull { it.text }.joinToString("\n"))
                }
                val style = latestPlayerSettings.subtitleStyle
                val sv = playerViewRef?.subtitleView ?: return
                if (!style.oneLineSubtitles && style.syncOffsetMs == 0L) return
                val transformed = if (style.oneLineSubtitles) {
                    cueGroup.cues.mapNotNull { cue ->
                        val text = cue.text?.toString().orEmpty()
                        val flat = SubtitleTextNormalizer.flattenToOneLine(text)
                        if (flat.isBlank()) null else cue.buildUpon().setText(flat).build()
                    }
                } else {
                    cueGroup.cues
                }
                cueDelayJob?.cancel()
                if (style.syncOffsetMs > 0L) {
                    cueDelayJob = scope.launch {
                        delay(style.syncOffsetMs.coerceAtMost(15_000L))
                        sv.setCues(transformed)
                    }
                } else {
                    sv.setCues(transformed)
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                val effectivePrefLang = latestPlayerSettings.preferredAudioLang.ifBlank { latestPreferredLanguage }
                audioTracks = extractAudioTracks(tracks, effectivePrefLang)
                subtitleTracks = extractSubtitleTracks(tracks)

                // Automatically pre-select the best matching audio track once per stream load
                // (preferring VFQ / fr-CA first when French is preferred, then standard French; or English).
                val curStreamKey = latestStream.id
                if (autoAudioAppliedStreamRef.get() != curStreamKey) {
                    val rawAudioCandidates = collectRawAudioCandidates(tracks)
                    if (rawAudioCandidates.isNotEmpty()) {
                        autoAudioAppliedStreamRef.set(curStreamKey)
                        val preferredCandidate = AudioLanguageFilter.pickPreferredAudioTrack(
                            tracks = rawAudioCandidates,
                            preferredLanguage = effectivePrefLang,
                            languageOf = { it.language },
                            labelOf = { it.label },
                        )
                        if (preferredCandidate != null && !preferredCandidate.selected) {
                            val group = tracks.groups.getOrNull(preferredCandidate.groupIndex)?.mediaTrackGroup
                            if (group != null) {
                                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                                    .setOverrideForType(TrackSelectionOverride(group, preferredCandidate.trackIndex))
                                    .build()
                            }
                        }
                    }
                }
                // Auto-select matching Forced subtitle track on startup (keeping full subtitles OFF
                // unless a per-show language is explicitly saved, and honoring EXPLICIT_OFF).
                if (autoSubAppliedStreamRef.get() != curStreamKey &&
                    !latestIsLive &&
                    latestWatchPartySession?.isHost != false
                ) {
                    data class RawTextCandidate(
                        val groupIndex: Int,
                        val trackIndex: Int,
                        val language: String?,
                        val label: String?,
                        val isForced: Boolean,
                        val isSdh: Boolean,
                        val isExternal: Boolean,
                        val selected: Boolean,
                    )
                    val textCandidates = ArrayList<RawTextCandidate>()
                    for ((gIdx, group) in tracks.groups.withIndex()) {
                        if (group.type != C.TRACK_TYPE_TEXT) continue
                        for (tIdx in 0 until group.length) {
                            if (!group.isTrackSupported(tIdx)) continue
                            val fmt = group.getTrackFormat(tIdx)
                            textCandidates.add(
                                RawTextCandidate(
                                    groupIndex = gIdx,
                                    trackIndex = tIdx,
                                    language = fmt.language,
                                    label = fmt.label,
                                    isForced = (fmt.selectionFlags and C.SELECTION_FLAG_FORCED) != 0,
                                    isSdh = (fmt.roleFlags and (C.ROLE_FLAG_DESCRIBES_MUSIC_AND_SOUND or C.ROLE_FLAG_CAPTION)) != 0,
                                    isExternal = fmt.id?.startsWith("ext:") == true,
                                    selected = group.isTrackSelected(tIdx),
                                ),
                            )
                        }
                    }
                    if (textCandidates.isNotEmpty()) {
                        autoSubAppliedStreamRef.set(curStreamKey)
                        val pickedSub = SubtitleLanguageFilter.pickStartupSubtitleTrack(
                            tracks = textCandidates,
                            preferredSubLang = latestPlayerSettings.preferredSubLang,
                            preferredAudioOrAppLang = effectivePrefLang,
                            languageOf = { it.language },
                            labelOf = { it.label },
                            isForcedFlagOf = { it.isForced },
                            isSdhFlagOf = { it.isSdh },
                            isExternalOf = { it.isExternal },
                        )
                        if (pickedSub != null) {
                            val group = tracks.groups.getOrNull(pickedSub.groupIndex)?.mediaTrackGroup
                            if (group != null) {
                                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                    .setOverrideForType(TrackSelectionOverride(group, pickedSub.trackIndex))
                                    .build()
                                subtitlesDisabled = false
                            }
                        } else {
                            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                .build()
                            subtitlesDisabled = true
                        }
                    }
                }
                val hasDisallowedSelectedSubtitle = tracks.groups.any { group ->
                    group.type == C.TRACK_TYPE_TEXT && (0 until group.length).any { tIdx ->
                        if (!group.isTrackSelected(tIdx)) return@any false
                        val fmt = group.getTrackFormat(tIdx)
                        !SubtitleLanguageFilter.isAllowedSubtitleLanguage(
                            language = fmt.language,
                            label = fmt.label,
                        )
                    }
                }
                if (hasDisallowedSelectedSubtitle) {
                    // Never allow ExoPlayer auto/forced selection to display a non-EN/FR subtitle track.
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        .build()
                    subtitlesDisabled = true
                } else {
                    subtitlesDisabled = exoPlayer.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
                }
                for (group in tracks.groups) {
                    if (group.type == C.TRACK_TYPE_VIDEO || group.type == C.TRACK_TYPE_AUDIO) {
                        for (i in 0 until group.length) {
                            val fmt = group.getTrackFormat(i)
                            Log.d(
                                PLAYER_LOG_TAG,
                                "Track type=${if (group.type == C.TRACK_TYPE_VIDEO) "VIDEO" else "AUDIO"} " +
                                    "mime=${fmt.sampleMimeType} codecs=${fmt.codecs} " +
                                    "${fmt.width}x${fmt.height} ch=${fmt.channelCount} " +
                                    "supported=${group.isTrackSupported(i)} selected=${group.isTrackSelected(i)}",
                            )
                        }
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e(PLAYER_LOG_TAG, "Playback error stream=${latestStream.id} code=${error.errorCodeName}: ${error.message}", error)
                // Only attempt in-place live recovery AFTER this server has already connected and played;
                // if a live server fails on initial connect, fail over immediately to the next candidate server!
                val alreadyConnectedThisStream = connectedStreamUrlRef.get() == latestStream.url
                if (latestIsLive && alreadyConnectedThisStream) {
                    val isRecoverableLiveError =
                        error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW ||
                            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                            error.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
                            error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
                            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
                            error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED
                    if (isRecoverableLiveError) {
                        val now = System.currentTimeMillis()
                        liveRecoveryTimestamps.removeAll { now - it > 20_000L }
                        if (liveRecoveryTimestamps.size < 3) {
                            liveRecoveryTimestamps.add(now)
                            Log.w(
                                PLAYER_LOG_TAG,
                                "Recovering live stream ${latestStream.id} from ${error.errorCodeName} (attempt ${liveRecoveryTimestamps.size}/3)",
                            )
                            playerError = null
                            isBuffering = true
                            jumpToSafeLiveEdge(reprepare = true)
                            return
                        }
                    }
                }
                val directFallbackUrl = latestStream.directFallbackUrl
                    ?.takeIf { it.isNotBlank() && it != latestStream.url && it !in failedServerUrls }
                val errorReason = "${error.errorCodeName} ${error.localizedMessage.orEmpty()}"
                val canFallbackDirect = !latestIsLive &&
                    directFallbackUrl != null &&
                    !rejectedCurrentStreamRef.get() &&
                    dev.couchplay.shared.data.cloud.IpRelayClient.isLikelyProxyFailureReason(errorReason)
                if (canFallbackDirect && directFallbackUrl != null) {
                    Log.w(PLAYER_LOG_TAG, "IP relay failed for ${latestStream.id}; retrying direct stream URL")
                    failedServerUrls.add(latestStream.url)
                    latestOnIpRelayDirectFallback()
                    latestOnSwitchStream(
                        latestStream.copy(url = directFallbackUrl, directFallbackUrl = null),
                        validResumePositionMs,
                    )
                    return
                }
                failedServerIds.add(latestStream.id)
                failedServerUrls.add(latestStream.url)
                failedServerCount = failedServerIds.size
                val next = findNextUntriedServer()
                if (next != null) {
                    latestOnSwitchStream(next, if (latestIsLive) 0L else validResumePositionMs)
                    return
                }
                playerError = buildAllServersFailedMessage(
                    error.localizedMessage ?: "Playback failed (${error.errorCodeName})",
                )
                isBuffering = false
                latestOnFirstFrameRendered()
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            val pos = exoPlayer.currentPosition
            val dur = exoPlayer.duration
            if (!latestIsLive && !rejectedCurrentStreamRef.get() && dur > 0L && loadedEpisodeKeyRef.get() == latestActiveEpisodeKey) {
                loadedSaveProgressRef.get()(pos, dur, latestStream.url)
            }
            loadedEpisodeKeyRef.set(null)
            cueDelayJob?.cancel()
            cueDelayJob = null
            currentHeadersRef.set(emptyMap())
            playerViewRef?.player = null
            playerViewRef = null
            exoPlayer.removeListener(listener)
            runCatching { exoPlayer.clearVideoSurface() }
            runCatching { exoPlayer.stop() }
            runCatching { exoPlayer.clearMediaItems() }
            exoPlayer.release()
            runCatching { okHttp.dispatcher.cancelAll() }
            runCatching { okHttp.connectionPool.evictAll() }
            runCatching { okHttp.dispatcher.executorService.shutdown() }
            trimAndroidTvImageMemory(appContext, trimAll = false)
        }
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                val pos = exoPlayer.currentPosition
                val dur = exoPlayer.duration
                if (!latestIsLive && !rejectedCurrentStreamRef.get() && dur > 0L && loadedEpisodeKeyRef.get() == latestActiveEpisodeKey) {
                    loadedSaveProgressRef.get()(pos, dur, latestStream.url)
                }
                exoPlayer.pause()
                isPlaying = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(watchPartyRemoteCommands, exoPlayer) {
        val flow = watchPartyRemoteCommands ?: return@LaunchedEffect
        flow.collect { cmd ->
            when (cmd) {
                is WatchPartyRemoteCommand.ApplySync -> {
                    isApplyingRemoteSyncRef.set(true)
                    if (cmd.forceSeek) {
                        val targetMs = (cmd.positionSec * 1000.0).toLong().coerceAtLeast(0L)
                        exoPlayer.seekTo(targetMs)
                        currentPosMs = targetMs
                    }
                    exoPlayer.playWhenReady = cmd.isPlaying
                    if (cmd.isPlaying) {
                        exoPlayer.play()
                    } else {
                        exoPlayer.pause()
                    }
                    isPlaying = cmd.isPlaying
                    scope.launch {
                        delay(550L)
                        isApplyingRemoteSyncRef.set(false)
                    }
                }
                is WatchPartyRemoteCommand.RoomEnded -> Unit
            }
        }
    }

    LaunchedEffect(exoPlayer, stream.url, season, episode) {
        var tickCount = 0
        while (true) {
            delay(1000L)
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val rawDur = exoPlayer.duration
            val dur = if (rawDur != C.TIME_UNSET && rawDur > 0L) rawDur else 0L

            if (latestIsLive) {
                val timeline = exoPlayer.currentTimeline
                var winDur = dur
                var seekable = false
                if (!timeline.isEmpty) {
                    val idx = exoPlayer.currentMediaItemIndex.coerceIn(0, timeline.windowCount - 1)
                    timeline.getWindow(idx, timelineWindow)
                    if (timelineWindow.durationMs != C.TIME_UNSET && timelineWindow.durationMs > 0L) {
                        winDur = timelineWindow.durationMs
                    }
                    seekable = timelineWindow.isSeekable
                }
                if (liveWindowDurationMs != winDur) liveWindowDurationMs = winDur
                if (liveWindowSeekable != seekable) liveWindowSeekable = seekable

                val liveOffsetMs = exoPlayer.currentLiveOffset
                val lagMs = when {
                    liveOffsetMs != C.TIME_UNSET && liveOffsetMs >= 0L -> liveOffsetMs
                    winDur > 0L -> (winDur - pos).coerceAtLeast(0L)
                    else -> 0L
                }
                val nextBehindSec = (lagMs / 1000L).coerceAtLeast(0L)
                if (behindLiveSec != nextBehindSec) behindLiveSec = nextBehindSec
                if (currentPosMs != pos) currentPosMs = pos
                if (durationMs != winDur) durationMs = winDur
                // Zero VOD overhead on live streams: never save progress, never trigger 90% watched,
                // never trigger Simkl or AutoPlay Next.
                continue
            }

            // Never emit progress, 90% completion, or AutoPlay Next while transitioning between episodes
            if (dur > 0L && validateTorBoxDurationIfReady(dur)) continue
            if (loadedEpisodeKeyRef.get() != activeEpisodeKey) continue

            if (currentPosMs != pos) currentPosMs = pos
            if (durationMs != dur) durationMs = dur
            if (rejectedCurrentStreamRef.get()) continue
            if (pos > 0L) validResumePositionMs = pos
            if (latestWatchPartySession != null && !isApplyingRemoteSyncRef.get()) {
                latestOnWatchPartyLocalPlaybackState(exoPlayer.isPlaying, pos)
            }
            if (exoPlayer.isPlaying) {
                tickCount++
                if (tickCount % 10 == 0 && dur > 0L) loadedSaveProgressRef.get()(pos, dur, latestStream.url)
            }

            // Auto-mark watched (local + cloud + Simkl) once playback reaches 90% of total duration
            if (!autoWatchedTriggeredForSession &&
                dur >= 30_000L && (pos.toFloat() / dur.toFloat()) >= 0.90f
            ) {
                autoWatchedTriggeredForSession = true
                loadedSaveProgressRef.get()(pos, dur, latestStream.url)
            }

            val creditsStart = effectiveCreditsStartMs(latestSegments, dur)
            if (autoPlayVisible && creditsStart != null && pos < creditsStart - 3_000L) {
                autoPlayVisible = false
            }
            if (nextEpisode != null && playerSettings.autoPlayNext && !autoPlayDismissed &&
                !autoPlayVisible && creditsStart != null && pos >= creditsStart && pos < dur
            ) {
                hudVisible = false
                activeSheet = PlayerSheet.NONE
                autoPlaySecondsLeft = playerSettings.autoPlayCountdownSec
                autoPlayVisible = true
            }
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

    fun performAcceleratedSeek(direction: Int) {
        if (latestIsLive) {
            val safeEdge = resolveSafeLiveEdgeMs()
            if (!liveWindowSeekable || safeEdge <= 5_000L) {
                if (direction > 0) jumpToSafeLiveEdge()
                return
            }
            val step = seekAccelerator.nextStep(direction)
            val rawTarget = (exoPlayer.currentPosition + step.stepDeltaMs).coerceAtLeast(0L)
            if (direction > 0 && rawTarget >= safeEdge - 3_000L) {
                // Scrubbing all the way to the right end smoothly returns to the safe live sync edge
                jumpToSafeLiveEdge()
                seekPreview = SeekPreviewState(
                    icon = Icons.Rounded.Forward10,
                    deltaLabel = strings.playerLiveBadge,
                    targetPosMs = safeEdge,
                    durationMs = liveWindowDurationMs,
                )
                return
            }
            val clampedTarget = rawTarget.coerceIn(0L, safeEdge)
            exoPlayer.seekTo(clampedTarget)
            currentPosMs = clampedTarget
            val remSec = ((liveWindowDurationMs - clampedTarget).coerceAtLeast(0L)) / 1000L
            behindLiveSec = remSec
            seekPreview = SeekPreviewState(
                icon = if (direction < 0) Icons.Rounded.Replay10 else Icons.Rounded.Forward10,
                deltaLabel = step.badgeLabel,
                targetPosMs = clampedTarget,
                durationMs = liveWindowDurationMs,
            )
            return
        }
        val wp = latestWatchPartySession
        if (wp != null && !wp.canControlPlayback) {
            return
        }
        val step = seekAccelerator.nextStep(direction)
        val dur = exoPlayer.duration.coerceAtLeast(0L)
        val rawTarget = (exoPlayer.currentPosition + step.stepDeltaMs).coerceAtLeast(0L)
        val clampedTarget = if (dur > 0L) rawTarget.coerceAtMost(dur) else rawTarget
        exoPlayer.seekTo(clampedTarget)
        currentPosMs = clampedTarget
        if (wp != null && !isApplyingRemoteSyncRef.get()) {
            latestOnWatchPartyUserAction(exoPlayer.isPlaying, clampedTarget, true)
        }
        if (dur > 0L && !rejectedCurrentStreamRef.get() && loadedEpisodeKeyRef.get() == latestActiveEpisodeKey) {
            loadedSaveProgressRef.get()(clampedTarget, dur, latestStream.url)
        }
        seekPreview = SeekPreviewState(
            icon = if (direction < 0) Icons.Rounded.Replay10 else Icons.Rounded.Forward10,
            deltaLabel = step.badgeLabel,
            targetPosMs = clampedTarget,
            durationMs = dur,
        )
    }

    fun controlIdForSheet(sheet: PlayerSheet): PlayerHudControlId = when (sheet) {
        PlayerSheet.SUBTITLES -> PlayerHudControlId.SUBTITLES
        PlayerSheet.AUDIO -> PlayerHudControlId.AUDIO
        PlayerSheet.SPEED -> PlayerHudControlId.SPEED
        PlayerSheet.QUALITY -> PlayerHudControlId.QUALITY
        PlayerSheet.STREAMS -> PlayerHudControlId.SERVERS
        PlayerSheet.EPISODES -> PlayerHudControlId.EPISODES
        PlayerSheet.WATCH_PARTY -> PlayerHudControlId.WATCH_PARTY
        PlayerSheet.NONE -> PlayerHudControlId.PLAY_PAUSE
    }

    fun openPlayerSheet(sheet: PlayerSheet) {
        focusRefs.lastHudControlId = controlIdForSheet(sheet)
        hudVisible = true
        activeSheet = sheet
        hudInteractionTick++
    }

    fun closePlayerSheet() {
        // Keep focusRefs.lastHudControlId intact (plain ref, NOT a LaunchedEffect key) so closing
        // via Back/Escape/Backspace OR selecting an option never cancels the restoration frame.
        hudVisible = true
        activeSheet = PlayerSheet.NONE
        hudInteractionTick++
    }

    // Hardware Bluetooth / wired headphone controls:
    // 1. Activate an Android MediaSession while the video player is active so Bluetooth AVRCP
    //    headphone presses route directly to Andromeda instead of waking a background music app.
    // 2. Listen for AudioManager.ACTION_AUDIO_BECOMING_NOISY so disconnecting headphones pauses
    //    playback immediately instead of blasting audio through TV speakers.
    val mediaSessionRef = remember { mutableStateOf<MediaSession?>(null) }

    fun updateAndroidMediaSessionState(
        session: MediaSession?,
        playing: Boolean,
        bufferingNow: Boolean,
        posMs: Long,
        speed: Float,
    ) {
        if (session == null) return
        val actions = PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_STOP or
            PlaybackState.ACTION_SEEK_TO or
            PlaybackState.ACTION_FAST_FORWARD or
            PlaybackState.ACTION_REWIND
        val pbState = when {
            bufferingNow -> PlaybackState.STATE_BUFFERING
            playing -> PlaybackState.STATE_PLAYING
            else -> PlaybackState.STATE_PAUSED
        }
        val stateObj = PlaybackState.Builder()
            .setActions(actions)
            .setState(pbState, posMs.coerceAtLeast(0L), if (playing) speed else 0f)
            .build()
        runCatching { session.setPlaybackState(stateObj) }
    }

    fun userTogglePlayPauseTv() {
        val wp = latestWatchPartySession
        if (wp != null && !wp.canControlPlayback) {
            hudVisible = true
            hudInteractionTick++
            return
        }
        val nextPlaying = !exoPlayer.isPlaying
        if (nextPlaying) exoPlayer.play() else exoPlayer.pause()
        if (wp != null && !isApplyingRemoteSyncRef.get()) {
            latestOnWatchPartyUserAction(nextPlaying, exoPlayer.currentPosition.coerceAtLeast(0L), false)
        }
    }

    fun pauseAndPersistFromHardwareControl() {
        val wp = latestWatchPartySession
        if (wp != null && !wp.canControlPlayback) return
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        }
        if (wp != null && !isApplyingRemoteSyncRef.get()) {
            latestOnWatchPartyUserAction(false, exoPlayer.currentPosition.coerceAtLeast(0L), false)
        }
        val dur = exoPlayer.duration.coerceAtLeast(0L)
        if (!latestIsLive && dur > 0L && loadedEpisodeKeyRef.get() == latestActiveEpisodeKey) {
            loadedSaveProgressRef.get()(exoPlayer.currentPosition.coerceAtLeast(0L), dur, latestStream.url)
        }
        hudVisible = true
        hudInteractionTick++
        updateAndroidMediaSessionState(
            session = mediaSessionRef.value,
            playing = false,
            bufferingNow = isBuffering,
            posMs = exoPlayer.currentPosition.coerceAtLeast(0L),
            speed = currentSpeed,
        )
    }

    DisposableEffect(appContext, exoPlayer) {
        val session = runCatching {
            MediaSession(appContext, "AndromedaTvPlayer").apply {
                setCallback(
                    object : MediaSession.Callback() {
                        override fun onPlay() {
                            exoPlayer.play()
                            hudVisible = true
                            hudInteractionTick++
                            updateAndroidMediaSessionState(
                                session = this@apply,
                                playing = true,
                                bufferingNow = isBuffering,
                                posMs = exoPlayer.currentPosition.coerceAtLeast(0L),
                                speed = currentSpeed,
                            )
                        }

                        override fun onPause() {
                            pauseAndPersistFromHardwareControl()
                        }

                        override fun onStop() {
                            pauseAndPersistFromHardwareControl()
                        }

                        override fun onSeekTo(pos: Long) {
                            if (!latestIsLive) {
                                exoPlayer.seekTo(pos.coerceAtLeast(0L))
                                currentPosMs = pos.coerceAtLeast(0L)
                            }
                        }

                        override fun onFastForward() {
                            performAcceleratedSeek(+1)
                        }

                        override fun onRewind() {
                            performAcceleratedSeek(-1)
                        }

                        override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
                            val ev = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                mediaButtonIntent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
                            } else {
                                @Suppress("DEPRECATION")
                                mediaButtonIntent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)
                            } ?: return super.onMediaButtonEvent(mediaButtonIntent)

                            if (ev.action != KeyEvent.ACTION_DOWN || ev.repeatCount > 0) {
                                return when (ev.keyCode) {
                                    KeyEvent.KEYCODE_HEADSETHOOK,
                                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                                    KeyEvent.KEYCODE_MEDIA_PAUSE,
                                    KeyEvent.KEYCODE_MEDIA_PLAY,
                                    KeyEvent.KEYCODE_MEDIA_STOP,
                                    -> true
                                    else -> super.onMediaButtonEvent(mediaButtonIntent)
                                }
                            }
                            return when (ev.keyCode) {
                                KeyEvent.KEYCODE_HEADSETHOOK,
                                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                                -> {
                                    if (exoPlayer.isPlaying) {
                                        pauseAndPersistFromHardwareControl()
                                    } else {
                                        onPlay()
                                    }
                                    true
                                }
                                KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                                    pauseAndPersistFromHardwareControl()
                                    true
                                }
                                KeyEvent.KEYCODE_MEDIA_PLAY -> {
                                    onPlay()
                                    true
                                }
                                KeyEvent.KEYCODE_MEDIA_STOP -> {
                                    pauseAndPersistFromHardwareControl()
                                    true
                                }
                                else -> super.onMediaButtonEvent(mediaButtonIntent)
                            }
                        }
                    },
                )
                isActive = true
            }
        }.getOrNull()
        mediaSessionRef.value = session
        updateAndroidMediaSessionState(
            session = session,
            playing = exoPlayer.isPlaying,
            bufferingNow = isBuffering,
            posMs = exoPlayer.currentPosition.coerceAtLeast(0L),
            speed = currentSpeed,
        )

        val noisyReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                    Log.i(PLAYER_LOG_TAG, "Audio becoming noisy (headphones disconnected) — pausing playback")
                    pauseAndPersistFromHardwareControl()
                }
            }
        }
        val noisyFilter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        val noisyRegistered = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(noisyReceiver, noisyFilter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                appContext.registerReceiver(noisyReceiver, noisyFilter)
            }
            true
        }.getOrDefault(false)

        onDispose {
            if (noisyRegistered) {
                runCatching { appContext.unregisterReceiver(noisyReceiver) }
            }
            mediaSessionRef.value = null
            session?.let { s ->
                runCatching {
                    s.setPlaybackState(
                        PlaybackState.Builder()
                            .setState(PlaybackState.STATE_STOPPED, 0L, 0f)
                            .build(),
                    )
                    s.isActive = false
                    s.setCallback(null)
                    s.release()
                }
            }
        }
    }

    LaunchedEffect(mediaSessionRef.value, item.title, season, episode, episodeTitle, durationMs) {
        val session = mediaSessionRef.value ?: return@LaunchedEffect
        val subtitle = if (season > 0 && episode > 0) {
            "S$season E$episode${if (episodeTitle.isNotBlank()) " · $episodeTitle" else ""}"
        } else {
            item.year?.toString().orEmpty()
        }
        val meta = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, item.title)
            .putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, subtitle)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs.coerceAtLeast(0L))
            .build()
        runCatching { session.setMetadata(meta) }
    }

    LaunchedEffect(mediaSessionRef.value, isPlaying, isBuffering, currentSpeed, durationMs) {
        updateAndroidMediaSessionState(
            session = mediaSessionRef.value,
            playing = isPlaying,
            bufferingNow = isBuffering,
            posMs = currentPosMs,
            speed = currentSpeed,
        )
    }

    // Unified Back priority inside Video Player (submenu -> AutoPlay -> live search / error -> HUD -> Details)
    DisposableEffect(focusTrapRegistry, activeSheet, autoPlayVisible, hudVisible, playerError, hasRenderedFirstFrame) {
        val handler: () -> Boolean = {
            when {
                activeSheet != PlayerSheet.NONE -> {
                    closePlayerSheet()
                    true
                }
                autoPlayVisible -> {
                    autoPlayDismissed = true
                    autoPlayVisible = false
                    true
                }
                playerError != null || (initialIsLive && !hasRenderedFirstFrame) -> {
                    onExit()
                    true
                }
                hudVisible -> {
                    hudVisible = false
                    true
                }
                else -> {
                    onExit()
                    true
                }
            }
        }
        focusTrapRegistry.activePlayerBackHandler = handler
        onDispose {
            if (focusTrapRegistry.activePlayerBackHandler === handler) {
                focusTrapRegistry.activePlayerBackHandler = null
            }
        }
    }

    // Auto-hide HUD cleanly after 4.5s of inactivity (stays open while any menu is open, paused, or loading overlay is active)
    LaunchedEffect(hudVisible, activeSheet, isPlaying, autoPlayVisible, hudInteractionTick, launchOverlayBlocking) {
        if (hudVisible && activeSheet == PlayerSheet.NONE && !autoPlayVisible && !launchOverlayBlocking && isPlaying) {
            delay(4500L)
            hudVisible = false
        }
    }

    LaunchedEffect(seekPreview) {
        if (seekPreview != null) {
            delay(950L)
            seekPreview = null
            seekAccelerator.reset()
        }
    }

    // Deterministic focus handoff using non-cancelling refs:
    // - Waits while the full-screen PlaybackLoadingOverlay is covering the player (`launchOverlayBlocking`),
    //   then cleanly lands initial focus on Play/Pause the instant the first frame dismisses the overlay.
    // - Play/Pause ONLY receives default focus when the HUD transitions from hidden -> visible.
    // - Returning from any submenu (via Back/Escape/Backspace OR selecting a quality/audio/speed/server/episode)
    //   ALWAYS restores focus by stable PlayerHudControlId to the exact trigger button that opened it
    //   (never jumping back to Play/Pause and never self-cancelling mid-frame).
    // - Stream switches, buffering updates, and HUD recompositions NEVER overwrite focus.
    LaunchedEffect(hudVisible, activeSheet, autoPlayVisible, launchOverlayBlocking, playerError) {
        if (launchOverlayBlocking || playerError != null) return@LaunchedEffect
        val submenuOpen = activeSheet != PlayerSheet.NONE
        val action = resolvePlayerHudFocusAction(
            wasHudVisible = focusRefs.wasHudVisible,
            hudVisible = hudVisible,
            wasSubmenuOpen = focusRefs.wasSubmenuOpen,
            submenuOpen = submenuOpen,
            autoPlayVisible = autoPlayVisible,
            focusSeekbarOnHudOpen = focusScrubOnHudOpen,
            isLiveStream = !latestHasSeekableTimeline,
        )
        focusRefs.wasHudVisible = hudVisible && !autoPlayVisible
        focusRefs.wasSubmenuOpen = submenuOpen

        when (action) {
            PlayerHudFocusAction.NONE -> Unit

            PlayerHudFocusAction.FOCUS_ROOT -> {
                focusRefs.focusedHudControlId = null
                runCatching { rootFocus.requestFocus() }
            }

            PlayerHudFocusAction.FOCUS_SEEKBAR -> {
                focusScrubOnHudOpen = false
                withFrameNanos { }
                val granted = runCatching { scrubBarFocus.requestFocus(); true }.getOrDefault(false)
                if (!granted && focusRefs.focusedHudControlId == null) {
                    delay(45L)
                    if (focusRefs.focusedHudControlId == null) {
                        runCatching { scrubBarFocus.requestFocus() }
                    }
                }
            }

            PlayerHudFocusAction.FOCUS_PLAY_PAUSE -> {
                focusScrubOnHudOpen = false
                withFrameNanos { }
                val granted = runCatching { hudPlayFocus.requestFocus(); true }.getOrDefault(false)
                if (!granted && focusRefs.focusedHudControlId == null) {
                    delay(45L)
                    if (focusRefs.focusedHudControlId == null) {
                        runCatching { hudPlayFocus.requestFocus() }
                    }
                }
            }

            PlayerHudFocusAction.RESTORE_SUBMENU_TRIGGER -> {
                val targetId = focusRefs.lastHudControlId ?: PlayerHudControlId.PLAY_PAUSE
                val targetRequester = hudFocusRequesters.getValue(targetId)
                // Wait one composition frame so blockFocusWhen(false) is committed on the HUD tree
                withFrameNanos { }
                val granted = runCatching { targetRequester.requestFocus(); true }.getOrDefault(false)
                if (!granted || focusRefs.focusedHudControlId != targetId) {
                    delay(45L)
                    // Retry only if focus hasn't already landed on any HUD control (respect immediate Left/Right)
                    if (focusRefs.focusedHudControlId == null) {
                        val retryOk = runCatching { targetRequester.requestFocus(); true }.getOrDefault(false)
                        if (!retryOk) {
                            runCatching { hudPlayFocus.requestFocus() }
                        }
                    }
                }
            }
        }
    }

    val overlayBlocksBackground = activeSheet != PlayerSheet.NONE || autoPlayVisible || playerError != null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                val code = keyEvent.nativeKeyEvent.keyCode
                val isBackKey = code == KeyEvent.KEYCODE_BACK ||
                    code == KeyEvent.KEYCODE_ESCAPE ||
                    code == KeyEvent.KEYCODE_DEL

                // Consume matching KeyUp for any Back/Escape/Backspace we handled on KeyDown so
                // Android's BackHandler cannot double-process the same press and hide the HUD.
                if (keyEvent.type == KeyEventType.KeyUp) {
                    if (isBackKey && focusRefs.consumedBackKeyCode == code) {
                        focusRefs.consumedBackKeyCode = null
                        return@onPreviewKeyEvent true
                    }
                    return@onPreviewKeyEvent false
                }
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false

                // Reset HUD auto-hide inactivity timer on every remote key while HUD is open
                if (hudVisible && activeSheet == PlayerSheet.NONE) {
                    hudInteractionTick++
                }

                if (isBackKey) {
                    focusRefs.consumedBackKeyCode = code
                    when {
                        activeSheet != PlayerSheet.NONE -> {
                            closePlayerSheet()
                            true
                        }
                        autoPlayVisible -> {
                            autoPlayDismissed = true
                            autoPlayVisible = false
                            true
                        }
                        playerError != null || (initialIsLive && !hasRenderedFirstFrame) -> {
                            onExit()
                            true
                        }
                        hudVisible -> {
                            hudVisible = false
                            true
                        }
                        else -> {
                            onExit()
                            true
                        }
                    }
                } else if (code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || code == KeyEvent.KEYCODE_HEADSETHOOK) {
                    if (exoPlayer.isPlaying) {
                        pauseAndPersistFromHardwareControl()
                    } else if (latestWatchPartySession == null || latestWatchPartySession?.canControlPlayback == true) {
                        exoPlayer.play()
                        if (latestWatchPartySession != null && !isApplyingRemoteSyncRef.get()) {
                            latestOnWatchPartyUserAction(true, exoPlayer.currentPosition.coerceAtLeast(0L), false)
                        }
                        hudVisible = true
                        hudInteractionTick++
                    }
                    true
                } else if (code == KeyEvent.KEYCODE_MEDIA_PAUSE || code == KeyEvent.KEYCODE_MEDIA_STOP) {
                    pauseAndPersistFromHardwareControl()
                    true
                } else if (code == KeyEvent.KEYCODE_MEDIA_PLAY) {
                    if (latestWatchPartySession == null || latestWatchPartySession?.canControlPlayback == true) {
                        exoPlayer.play()
                        if (latestWatchPartySession != null && !isApplyingRemoteSyncRef.get()) {
                            latestOnWatchPartyUserAction(true, exoPlayer.currentPosition.coerceAtLeast(0L), false)
                        }
                        hudVisible = true
                        hudInteractionTick++
                    }
                    true
                } else if (code == KeyEvent.KEYCODE_MEDIA_REWIND && activeSheet == PlayerSheet.NONE) {
                    performAcceleratedSeek(-1)
                    true
                } else if (code == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD && activeSheet == PlayerSheet.NONE) {
                    performAcceleratedSeek(+1)
                    true
                } else if (activeSheet == PlayerSheet.NONE && !autoPlayVisible && !hudVisible) {
                    when (code) {
                        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                            val skipSeg = if (!isLiveStream) activeSkippableSegment(latestSegments, currentPosMs) else null
                            if (skipSeg != null) {
                                if (latestWatchPartySession == null || latestWatchPartySession?.canControlPlayback == true) {
                                    exoPlayer.seekTo(skipSeg.endMs)
                                    if (latestWatchPartySession != null && !isApplyingRemoteSyncRef.get()) {
                                        latestOnWatchPartyUserAction(exoPlayer.isPlaying, skipSeg.endMs, true)
                                    }
                                }
                                true
                            } else {
                                userTogglePlayPauseTv()
                                hudVisible = true
                                hudInteractionTick++
                                true
                            }
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT -> {
                            performAcceleratedSeek(-1)
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            performAcceleratedSeek(+1)
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_UP -> {
                            // Pressing Up while HUD is hidden reveals the HUD directly on Play/Pause
                            // (never jumping straight onto the timeline/seek bar).
                            focusScrubOnHudOpen = false
                            hudVisible = true
                            hudInteractionTick++
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            focusScrubOnHudOpen = false
                            hudVisible = true
                            hudInteractionTick++
                            true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            },
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    keepScreenOn = true
                    isFocusable = false
                    isFocusableInTouchMode = false
                    forceHasOverlappingRendering(false)
                    subtitleView?.let { applySubtitleStyle(it, playerSettings.subtitleStyle) }
                    playerViewRef = this
                }
            },
            update = { pv ->
                if (pv.player !== exoPlayer) pv.player = exoPlayer
                pv.keepScreenOn = true
                pv.subtitleView?.visibility = if (watchPartySession?.isHost == false)
                    android.view.View.INVISIBLE else android.view.View.VISIBLE
                pv.subtitleView?.let { applySubtitleStyle(it, playerSettings.subtitleStyle) }
            },
            onRelease = { pv ->
                pv.player = null
                pv.keepScreenOn = false
                if (playerViewRef === pv) playerViewRef = null
            },
            modifier = Modifier.fillMaxSize(),
        )

        val showLiveServerSearch = initialIsLive && !hasRenderedFirstFrame && playerError == null && !launchOverlayBlocking && activeSheet == PlayerSheet.NONE
        if (showLiveServerSearch) {
            val playableLiveServers = remember(allStreams) {
                allStreams.filter { it.isDirectPlayable && it.url.isNotBlank() }
            }
            val totalServers = playableLiveServers.size.coerceAtLeast(1)
            val attemptNum = (failedServerCount + 1).coerceIn(1, totalServers)
            val serverLabel = stream.displayServerName.ifBlank { stream.title }
                .replace("\r\n", " · ")
                .replace("\n", " · ")
                .trim()
                .take(30)
            val headline = if (strings.isFrench) {
                "Recherche d'un serveur fonctionnel…"
            } else {
                "Looking for a working server…"
            }
            val subDetail = if (totalServers > 1) {
                if (strings.isFrench) {
                    "Essai du serveur $attemptNum sur $totalServers" +
                        if (serverLabel.isNotBlank()) " · $serverLabel" else ""
                } else {
                    "Trying Server $attemptNum of $totalServers" +
                        if (serverLabel.isNotBlank()) " · $serverLabel" else ""
                }
            } else {
                if (strings.isFrench) {
                    if (serverLabel.isNotBlank()) "Connexion à $serverLabel…" else "Connexion au serveur…"
                } else {
                    if (serverLabel.isNotBlank()) "Connecting to $serverLabel…" else "Connecting to server…"
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(460.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xEB09090B))
                    .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(20.dp))
                    .padding(horizontal = 26.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                WiseBatCubeLoader(size = 42.dp)
                Text(
                    text = headline,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subDetail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFBFDBFE),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else if (isBuffering && playerError == null && !launchOverlayBlocking) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(72.dp)
                    .matteSurface(CircleShape, CouchColors.GlassDark),
                contentAlignment = Alignment.Center,
            ) {
                WiseBatCubeLoader(size = 42.dp)
            }
        } else if (!isPlaying && !hudVisible && playerError == null && activeSheet == PlayerSheet.NONE && !autoPlayVisible) {
            // Optional Android TV Pause X-Ray Cast Strip (gated by Player Settings, default OFF, zero blur)
            if (!isLiveStream && playerSettings.showPauseCastStripOnTv && detail?.castMembers?.isNotEmpty() == true) {
                PauseXRayCastStrip(
                    castMembers = detail.castMembers,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 48.dp, bottom = 36.dp),
                )
            }
            // Video.js iconic centered Big Play Button when paused
            FocusableSurface(
                onClick = { userTogglePlayPauseTv() },
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(74.dp),
                shape = CircleShape,
                containerColor = CouchColors.GlassDark,
                focusedContainerColor = Color.White,
                scaleOnFocus = 1.08f,
                contentAlignment = Alignment.Center,
            ) { highlighted ->
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = strings.playerPlay,
                    tint = if (highlighted) CouchColors.BgVoid else Color.White,
                    modifier = Modifier.size(36.dp),
                )
            }
        }

        // Floating Skip Intro / Skip Recap pill (1-press OK on Chromecast when HUD is hidden)
        val activeSkipSegment = remember(segments, currentPosMs, isLiveStream) {
            if (isLiveStream) null else activeSkippableSegment(segments, currentPosMs)
        }
        if (activeSkipSegment != null && activeSheet == PlayerSheet.NONE && !autoPlayVisible && playerError == null) {
            SkipSegmentOverlayPill(
                segment = activeSkipSegment,
                isTv = true,
                onSkip = {
                    if (latestWatchPartySession == null || latestWatchPartySession?.canControlPlayback == true) {
                        exoPlayer.seekTo(activeSkipSegment.endMs)
                        if (latestWatchPartySession != null && !isApplyingRemoteSyncRef.get()) {
                            latestOnWatchPartyUserAction(exoPlayer.isPlaying, activeSkipSegment.endMs, true)
                        }
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 36.dp, bottom = if (hudVisible) 168.dp else 44.dp),
            )
        }

        if (playerError != null && activeSheet == PlayerSheet.NONE) {
            val errorRetryFocus = remember { FocusRequester() }
            TvModalFocusEffect(errorRetryFocus, key = playerError)
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(540.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xF210131C))
                    .border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(22.dp))
                    .padding(26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(strings.playerUnableToPlayServer, style = MaterialTheme.typography.titleLarge, color = Color.White)
                Text(
                    text = playerError ?: "",
                    style = MaterialTheme.typography.bodyLarge,
                    color = CouchColors.TextSecondary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TvActionButton(
                        label = strings.retryBtn,
                        primary = true,
                        compact = true,
                        modifier = Modifier.focusRequester(errorRetryFocus),
                        onClick = {
                            failedServerIds.clear()
                            failedServerUrls.clear()
                            durationRejectedServerIds = emptySet()
                            manualOverrideStreamIds.clear()
                            failedServerCount = 0
                            playerError = null
                            isBuffering = true
                            val firstPlayable = allStreams.firstOrNull { it.isDirectPlayable && it.url.isNotBlank() }
                            if (firstPlayable != null && firstPlayable.id != stream.id) {
                                latestOnSwitchStream(firstPlayable, if (latestIsLive) 0L else validResumePositionMs)
                            } else {
                                retryAttemptTick++
                            }
                        },
                    )
                    if (allStreams.isNotEmpty()) {
                        TvActionButton(
                            label = if (strings.isFrench) "Choisir un serveur" else "Choose Server",
                            primary = false,
                            compact = true,
                            onClick = { openPlayerSheet(PlayerSheet.STREAMS) },
                        )
                    }
                    TvActionButton(
                        label = strings.backBtn,
                        primary = false,
                        compact = true,
                        onClick = onExit,
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = failoverToastText != null,
            enter = if (reduceAnimations) EnterTransition.None else fadeIn(),
            exit = if (reduceAnimations) ExitTransition.None else fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 28.dp),
        ) {
            failoverToastText?.let { msg ->
                val (title, description) = remember(msg) { splitAlertToastMessage(msg) }
                AlertToastCard(
                    variant = AlertToastVariant.WARNING,
                    title = title,
                    description = description,
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .widthIn(min = 260.dp, max = 460.dp),
                )
            }
        }

        AnimatedVisibility(
            visible = seekPreview != null && !(hudVisible && seekBarHasFocus),
            enter = if (reduceAnimations) EnterTransition.None else fadeIn(),
            exit = if (reduceAnimations) ExitTransition.None else fadeOut(),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 120.dp),
        ) {
            seekPreview?.let { sp ->
                val accent = remember(playerSettings.accentColorHex) { parseHexColor(playerSettings.accentColorHex) }
                val frac = if (sp.durationMs > 0L) {
                    (sp.targetPosMs.toFloat() / sp.durationMs.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                Column(
                    modifier = Modifier
                        .width(248.dp)
                        .matteSurface(RoundedCornerShape(20.dp), Color(0xE611131B))
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(sp.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Text(
                            text = sp.deltaLabel,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                    }
                    if (sp.durationMs > 0L) {
                        Text(
                            text = "${formatTimeMs(sp.targetPosMs)} / ${formatTimeMs(sp.durationMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = CouchColors.TextSecondary,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color.White.copy(alpha = 0.22f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(frac)
                                    .fillMaxHeight()
                                    .background(accent),
                            )
                        }
                    }
                }
            }
        }

        AutoPlayNextOverlay(
            visible = autoPlayVisible,
            nextEpisode = nextEpisode,
            secondsRemaining = autoPlaySecondsLeft,
            totalSeconds = playerSettings.autoPlayCountdownSec,
            onPlayNow = {
                autoPlayVisible = false
                nextEpisode?.let(onPlayEpisode)
            },
            onCancel = {
                autoPlayDismissed = true
                autoPlayVisible = false
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Watch Party buffering badge visible even when HUD is auto-hidden on TV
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

        watchPartySession?.bufferingBy?.takeIf { it.isNotBlank() && !hudVisible }?.let { bufName ->
            WatchPartyBufferingBadge(
                name = bufName,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 26.dp, end = 42.dp),
            )
        }

        // Mount HUD with Watch Party Room Code pill (D-pad accessible) inside the top bar
        // trigger button's FocusRequester stays attached for instant exact-button focus restoration.
        AnimatedVisibility(
            visible = hudVisible && !autoPlayVisible && playerError == null,
            enter = if (reduceAnimations) EnterTransition.None else fadeIn(),
            exit = if (reduceAnimations) ExitTransition.None else fadeOut(),
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (activeSheet != PlayerSheet.NONE) 0.28f else 1f }
                .blockFocusWhen(overlayBlocksBackground),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top gradient title block + Watch Party Room Code HUD pill
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color(0xB8090A0E),
                                1.0f to Color.Transparent,
                            ),
                        )
                        .padding(horizontal = 48.dp, vertical = 28.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier.weight(1f, fill = false),
                    ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(0x99101116))
                                .border(1.dp, Color(0x33FFFFFF), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = AndromedaIcons.BackArrow,
                                contentDescription = strings.backBtn,
                                tint = Color.White,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                        if (isLiveStream) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isBehindLive) Color(0xCC242429) else Color(0xFFE50914))
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = "● ${strings.playerLiveBadge}",
                                    color = if (isBehindLive) Color(0xFFD0D5E0) else Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        }
                        Text(item.title, style = MaterialTheme.typography.headlineMedium)
                    }
                    val subtitleInfo = buildString {
                        if (item.type == MediaType.SERIES && season > 0 && episode > 0) {
                            append("S$season · E${episode.toString().padStart(2, '0')}")
                            if (episodeTitle.isNotBlank()) append(" · $episodeTitle")
                            append("  ·  ")
                        }
                        append(stream.displayServerName.ifBlank { stream.providerName })
                        if (stream.qualityTag.isNotBlank()) append(" · ${stream.qualityTag}")
                        if (stream.forcedSubtitlesLabel.isNotBlank()) append(" · ${stream.forcedSubtitlesLabel}")
                    }
                    Text(subtitleInfo, style = MaterialTheme.typography.bodyLarge, color = CouchColors.TextSecondary)

                    // Suggestions when paused overlay (SPEC §12.4)
                    if (!isPlaying && playerSettings.suggestionsWhenPaused && !isLiveStream && !isBuffering) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (item.overview.isNotBlank()) {
                                Text(
                                    text = item.overview,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = CouchColors.TextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                            }
                            if (nextEpisode != null) {
                                TvActionButton(
                                    label = "${strings.playerNextEpisodePrefix} S${nextEpisode.season}E${nextEpisode.episode}",
                                    compact = true,
                                    onClick = { onPlayEpisode(nextEpisode) },
                                )
                            }
                        }
                    }
                    }

                    watchPartySession?.let { wp ->
                        WatchPartyPlayerHudPill(
                            session = wp,
                            onEndOrLeave = { latestOnWatchPartyEndOrLeave() },
                            onOpenDrawer = { openPlayerSheet(PlayerSheet.WATCH_PARTY) },
                            showBufferingNotice = true,
                            downFocusRequester = if (hasSeekableTimeline) scrubBarFocus else hudPlayFocus,
                            modifier = Modifier.padding(start = 16.dp),
                        )
                    }
                }

                // Bottom Floating macOS-standard Control Bar (zero blur, crisp TV focus)
                // Background layer is separated via matchParentSize() so the floating timestamp
                // badge above the focused timeline bar never clips at the top rim.
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 48.dp, vertical = 28.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xE01B1B1F))
                            .border(BorderStroke(0.75.dp, Color(0x33FFFFFF)), RoundedCornerShape(18.dp)),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val accentColor = remember(playerSettings.accentColorHex) {
                            parseHexColor(playerSettings.accentColorHex)
                        }
                        val frac = if (isLiveStream) {
                            val safeEdge = (liveWindowDurationMs - LIVE_SAFE_OFFSET_MS).coerceAtLeast(1L)
                            if (liveWindowDurationMs > 15_000L) {
                                if (!isBehindLive) 1f else (currentPosMs.toFloat() / safeEdge.toFloat()).coerceIn(0f, 1f)
                            } else {
                                1f
                            }
                        } else if (durationMs > 0L) {
                            (currentPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        val remainingMs = (durationMs - currentPosMs).coerceAtLeast(0L)

                        if (hasSeekableTimeline) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Text(
                                    text = if (isLiveStream) {
                                        if (isBehindLive) "-${formatTimeMs(behindLiveSec * 1000L)}" else strings.playerLiveBadge
                                    } else {
                                        formatTimeMs(currentPosMs)
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (seekBarHasFocus || (isLiveStream && !isBehindLive)) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = when {
                                        isLiveStream && !isBehindLive -> Color(0xFFFF4D57)
                                        seekBarHasFocus -> Color.White
                                        else -> CouchColors.TextSecondary
                                    },
                                )
                                DpadScrubBar(
                                    fraction = frac,
                                    currentPosMs = currentPosMs,
                                    durationMs = if (isLiveStream) liveWindowDurationMs else durationMs,
                                    seekDeltaLabel = seekPreview?.deltaLabel,
                                    customBadgeText = if (isLiveStream) {
                                        if (isBehindLive) "-${formatTimeMs(behindLiveSec * 1000L)}" else strings.playerLiveBadge
                                    } else {
                                        null
                                    },
                                    accentColor = if (isLiveStream) Color(0xFFE50914) else Color.White,
                                    onSeekBackward = { performAcceleratedSeek(-1) },
                                    onSeekForward = { performAcceleratedSeek(+1) },
                                    onTogglePlayPause = { userTogglePlayPauseTv() },
                                    modifier = Modifier
                                        .weight(1f)
                                        .then(hudControlModifier(PlayerHudControlId.SEEKBAR))
                                        .focusProperties {
                                            up = FocusRequester.Cancel
                                            down = hudFocusRequesters[focusRefs.lastBottomRowControlId ?: PlayerHudControlId.PLAY_PAUSE]
                                                ?: hudPlayFocus
                                        },
                                )
                                Text(
                                    text = if (isLiveStream) {
                                        strings.playerLiveBadge
                                    } else if (durationMs > 0L) {
                                        "-${formatTimeMs(remainingMs)}"
                                    } else {
                                        "0:00"
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isLiveStream) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = when {
                                        isLiveStream -> if (isBehindLive) CouchColors.TextSecondary else Color(0xFFFF4D57)
                                        seekBarHasFocus -> Color.White.copy(alpha = 0.9f)
                                        else -> CouchColors.TextSecondary
                                    },
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusProperties {
                                    if (hasSeekableTimeline) up = scrubBarFocus
                                }
                                .focusGroup(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (hasSeekableTimeline) {
                                HudIconCircle(
                                    icon = Icons.Rounded.Replay10,
                                    contentDescription = strings.playerBack10s,
                                    onClick = { performAcceleratedSeek(-1) },
                                    modifier = hudControlModifier(PlayerHudControlId.REPLAY_10),
                                )
                            }
                            HudPrimaryPlayButton(
                                isPlaying = isPlaying,
                                accentColor = accentColor,
                                onClick = { userTogglePlayPauseTv() },
                                modifier = hudControlModifier(PlayerHudControlId.PLAY_PAUSE),
                            )
                            if (hasSeekableTimeline) {
                                HudIconCircle(
                                    icon = Icons.Rounded.Forward10,
                                    contentDescription = strings.playerForward10s,
                                    onClick = { performAcceleratedSeek(+1) },
                                    modifier = hudControlModifier(PlayerHudControlId.FORWARD_10),
                                )
                            }
                            if (isLiveStream) {
                                HudLivePillButton(
                                    liveLabel = strings.playerLiveBadge,
                                    backToLiveLabel = strings.playerBackToLive,
                                    isBehindLive = isBehindLive,
                                    behindLiveSec = behindLiveSec,
                                    onClick = { jumpToSafeLiveEdge() },
                                    modifier = hudControlModifier(PlayerHudControlId.LIVE_JUMP),
                                )
                            }
                        }

                        Spacer(Modifier.weight(1f))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (!isLiveStream) {
                                HudIconCircle(
                                    icon = AndromedaIcons.PlayerSubtitles,
                                    contentDescription = strings.playerSubtitles,
                                    onClick = {
                                        if (watchPartySession?.isHost == false) {
                                            android.widget.Toast.makeText(context, strings.wpHostSubtitles, android.widget.Toast.LENGTH_SHORT).show()
                                        } else openPlayerSheet(PlayerSheet.SUBTITLES)
                                    },
                                    modifier = hudControlModifier(PlayerHudControlId.SUBTITLES),
                                )
                            }
                            HudIconCircle(
                                icon = AndromedaIcons.PlayerAudio,
                                contentDescription = strings.playerAudio,
                                onClick = { openPlayerSheet(PlayerSheet.AUDIO) },
                                modifier = hudControlModifier(PlayerHudControlId.AUDIO),
                            )
                            if (allStreams.isNotEmpty() && !isLiveStream) {
                                HudIconCircle(
                                    icon = AndromedaIcons.PlayerQuality,
                                    contentDescription = strings.playerQuality,
                                    onClick = { openPlayerSheet(PlayerSheet.QUALITY) },
                                    modifier = hudControlModifier(PlayerHudControlId.QUALITY),
                                )
                            }
                            if (isLiveStream || allStreams.isNotEmpty()) {
                                HudIconCircle(
                                    icon = AndromedaIcons.PlayerServers,
                                    contentDescription = if (isLiveStream) strings.playerSources else strings.playerServers,
                                    onClick = { openPlayerSheet(PlayerSheet.STREAMS) },
                                    modifier = hudControlModifier(PlayerHudControlId.SERVERS),
                                )
                            }
                            if (detail != null && detail.seasons.isNotEmpty() && !isLiveStream) {
                                HudIconCircle(
                                    icon = AndromedaIcons.PlayerEpisodes,
                                    contentDescription = strings.playerEpisodes,
                                    onClick = { openPlayerSheet(PlayerSheet.EPISODES) },
                                    modifier = hudControlModifier(PlayerHudControlId.EPISODES),
                                )
                            }
                            if (watchPartySession != null) {
                                HudIconCircle(
                                    icon = AndromedaIcons.PlayerWatchParty,
                                    contentDescription = strings.wpDrawerTitle,
                                    onClick = { openPlayerSheet(PlayerSheet.WATCH_PARTY) },
                                    modifier = hudControlModifier(PlayerHudControlId.WATCH_PARTY),
                                )
                            }
                            HudIconCircle(
                                icon = AndromedaIcons.PlayerClose,
                                contentDescription = strings.playerExit,
                                onClick = onExit,
                                modifier = hudControlModifier(PlayerHudControlId.EXIT),
                            )
                        }
                    }
                    }
                }
            }
        }

        // Mount PlayerSideSheet directly (zero exit-animation delay) so its FocusTrappedOverlay pops
        // synchronously and hands focus straight back to the exact trigger button on the next frame.
        if (activeSheet != PlayerSheet.NONE) {
            PlayerSideSheet(
                sheet = activeSheet,
                isLiveStream = isLiveStream,
                audioTracks = audioTracks,
                subtitleTracks = subtitleTracks,
                subtitlesDisabled = subtitlesDisabled,
                subtitleStyle = playerSettings.subtitleStyle,
                currentSpeed = currentSpeed,
                allStreams = allStreams,
                currentStream = stream,
                durationRejectedServerIds = durationRejectedServerIds,
                preferredLanguage = preferredLanguage,
                detail = detail,
                currentSeason = season,
                currentEpisode = episode,
                searchingExternalSubtitles = searchingExternalSubtitles,
                watchPartySession = watchPartySession,
                onWatchPartyToggleGuestControls = { allow -> latestOnWatchPartyToggleGuestControls(allow) },
                onWatchPartyEndOrLeave = { latestOnWatchPartyEndOrLeave() },
                onSearchExternalSubtitles = onSearchExternalSubtitles,
                onSelectAudioTrack = { t ->
                    val group = exoPlayer.currentTracks.groups.getOrNull(t.groupIndex)?.mediaTrackGroup
                    if (group != null) {
                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                            .setOverrideForType(TrackSelectionOverride(group, t.trackIndex))
                            .build()
                        val fmtLang = group.getFormat(t.trackIndex).language
                        onRememberAudioTrack(fmtLang ?: t.label, t.label)
                    }
                    closePlayerSheet()
                },
                onDisableSubtitles = {
                    userExplicitlyDisabledSubtitles = true
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        .build()
                    subtitlesDisabled = true
                    onRememberSubtitleTrack(null, true)
                },
                onSelectSubtitleTrack = { t ->
                    val group = exoPlayer.currentTracks.groups.getOrNull(t.groupIndex)?.mediaTrackGroup
                    if (group != null) {
                        userExplicitlyDisabledSubtitles = false
                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .setOverrideForType(TrackSelectionOverride(group, t.trackIndex))
                            .build()
                        subtitlesDisabled = false
                        val fmtLang = group.getFormat(t.trackIndex).language
                        onRememberSubtitleTrack(fmtLang ?: t.label, false)
                    }
                },
                onUpdateSubtitleStyle = { nextStyle ->
                    onUpdateSettings(playerSettings.copy(subtitleStyle = nextStyle))
                },
                onSelectSpeed = { spd ->
                    currentSpeed = spd
                    exoPlayer.playbackParameters = PlaybackParameters(spd)
                    closePlayerSheet()
                },
                onSelectStream = { s ->
                    manualOverrideStreamIds.add(s.id)
                    failedServerIds.remove(s.id)
                    failedServerUrls.remove(s.url)
                    playerError = null
                    onRememberStream(s)
                    closePlayerSheet()
                    onSwitchStream(s, if (isLiveStream) 0L else validResumePositionMs)
                },
                onSelectEpisode = { ep ->
                    closePlayerSheet()
                    onPlayEpisode(ep)
                },
                onClose = { closePlayerSheet() },
                returnFocusRequester = null,
            )
        }
    }
}

@Composable
private fun HudLivePillButton(
    liveLabel: String,
    backToLiveLabel: String,
    isBehindLive: Boolean,
    behindLiveSec: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pillText = if (isBehindLive) {
        if (behindLiveSec > 0L) "$liveLabel • -${formatTimeMs(behindLiveSec * 1000L)}" else backToLiveLabel
    } else {
        liveLabel
    }
    FocusableSurface(
        onClick = onClick,
        modifier = modifier.height(38.dp),
        shape = RoundedCornerShape(999.dp),
        containerColor = if (isBehindLive) Color(0x30FFFFFF) else Color(0xFFE50914),
        focusedContainerColor = Color.White,
        scaleOnFocus = 1.07f,
        contentAlignment = Alignment.Center,
    ) { highlighted ->
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            highlighted -> Color(0xFFE50914)
                            isBehindLive -> Color(0xFFB4BAC8)
                            else -> Color.White
                        },
                    ),
            )
            Text(
                text = pillText,
                color = when {
                    highlighted -> CouchColors.BgVoid
                    isBehindLive -> Color(0xFFE0E4EE)
                    else -> Color.White
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DpadScrubBar(
    fraction: Float,
    currentPosMs: Long,
    durationMs: Long,
    seekDeltaLabel: String?,
    customBadgeText: String? = null,
    accentColor: Color = Color.White,
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val clampedFrac = fraction.coerceIn(0f, 1f)
    val density = LocalDensity.current
    var badgeWidthPx by remember { mutableIntStateOf(0) }

    BoxWithConstraints(
        modifier = modifier
            .height(34.dp)
            .onFocusChanged { state -> focused = state.isFocused }
            .focusable(interactionSource = interactionSource)
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (ev.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        onSeekBackward()
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        onSeekForward()
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        onTogglePlayPause()
                        true
                    }
                    else -> false
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val totalWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val innerPadPx = with(density) { 12.dp.toPx() }
        val trackWidthPx = (totalWidthPx - innerPadPx * 2f).coerceAtLeast(1f)
        val thumbCenterX = innerPadPx + trackWidthPx * clampedFrac

        // Floating live timestamp pill anchored directly above the active scrubber handle
        if (focused && durationMs > 0L) {
            val baseBadge = customBadgeText ?: formatTimeMs(currentPosMs)
            val badgeText = if (!seekDeltaLabel.isNullOrBlank()) {
                "$baseBadge  $seekDeltaLabel"
            } else {
                baseBadge
            }
            val halfBadge = badgeWidthPx / 2f
            val clampedLeft = (thumbCenterX - halfBadge)
                .coerceIn(0f, (totalWidthPx - badgeWidthPx).coerceAtLeast(0f))
            val badgeLiftPx = with(density) { 40.dp.toPx().toInt() }
            val caretOffsetPx = (thumbCenterX - clampedLeft).coerceIn(
                with(density) { 10.dp.toPx() },
                (badgeWidthPx - with(density) { 10.dp.toPx() }).coerceAtLeast(with(density) { 10.dp.toPx() }),
            )

            Column(
                modifier = Modifier
                    .zIndex(4f)
                    .align(Alignment.TopStart)
                    .offset { IntOffset(x = clampedLeft.toInt(), y = -badgeLiftPx) },
            ) {
                Box(
                    modifier = Modifier
                        .onSizeChanged { sz -> if (sz.width > 0) badgeWidthPx = sz.width }
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xF50B0D14))
                        .border(1.5.dp, Color.White, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = badgeText,
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
                Canvas(
                    modifier = Modifier
                        .width(with(density) { badgeWidthPx.coerceAtLeast(20).toDp() })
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

        // High-contrast GPU-lightweight Timeline Track + Active Focus Frame + Bold Scrubber Thumb
        Canvas(modifier = Modifier.fillMaxSize()) {
            val midY = size.height * 0.5f
            val padX = innerPadPx
            val trackW = (size.width - padX * 2f).coerceAtLeast(1f)

            if (focused) {
                // Active Focus Frame: padded high-contrast pill container with crisp 2dp white border
                val frameCorner = size.height * 0.5f
                drawRoundRect(
                    color = Color(0xE6181D2B),
                    topLeft = Offset.Zero,
                    size = size,
                    cornerRadius = CornerRadius(frameCorner, frameCorner),
                )
                val borderW = 2.dp.toPx()
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(borderW * 0.5f, borderW * 0.5f),
                    size = Size(size.width - borderW, size.height - borderW),
                    cornerRadius = CornerRadius(frameCorner, frameCorner),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = borderW),
                )
            }

            // Track background: clearly thinner & dimmer unfocused vs taller & brighter focused
            val trackH = if (focused) 8.dp.toPx() else 4.dp.toPx()
            val trackR = trackH * 0.5f
            val trackTop = midY - trackH * 0.5f
            drawRoundRect(
                color = if (focused) Color.White.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.20f),
                topLeft = Offset(padX, trackTop),
                size = Size(trackW, trackH),
                cornerRadius = CornerRadius(trackR, trackR),
            )

            // Progress fill: bright pure white when focused vs subdued accent when unfocused
            val fillW = (trackW * clampedFrac).coerceAtLeast(if (clampedFrac > 0f) trackH else 0f)
            if (fillW > 0f) {
                drawRoundRect(
                    color = if (focused) Color.White else accentColor.copy(alpha = 0.72f),
                    topLeft = Offset(padX, trackTop),
                    size = Size(fillW.coerceAtMost(trackW), trackH),
                    cornerRadius = CornerRadius(trackR, trackR),
                )
            }

            // Bold 20dp circular pure-white scrubber handle with crisp dark ring when focused
            if (focused) {
                val thumbX = padX + trackW * clampedFrac
                val outerRingRadius = 11.5.dp.toPx()
                val thumbRadius = 9.5.dp.toPx()
                drawCircle(
                    color = Color(0xFF090A0E),
                    radius = outerRingRadius,
                    center = Offset(thumbX, midY),
                )
                drawCircle(
                    color = Color.White,
                    radius = thumbRadius,
                    center = Offset(thumbX, midY),
                )
            }
        }
    }
}

@Composable
private fun HudPrimaryPlayButton(
    isPlaying: Boolean,
    accentColor: Color = Color(0xFFF5C417),
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val _unusedAccent = accentColor
    val macActiveYellow = Color(0xFFF5C417)
    FocusableSurface(
        onClick = onClick,
        modifier = modifier.size(34.dp),
        shape = CircleShape,
        containerColor = Color.White,
        focusedContainerColor = macActiveYellow,
        scaleOnFocus = 1.08f,
    ) { _ ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val playStrings = LocalAppStrings.current
            Icon(
                imageVector = if (isPlaying) AndromedaIcons.PlayerPause else AndromedaIcons.PlayerPlay,
                contentDescription = if (isPlaying) playStrings.playerPause else playStrings.playerPlay,
                tint = Color.Black,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
private fun HudIconCircle(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FocusableSurface(
        onClick = onClick,
        modifier = modifier.size(34.dp),
        shape = CircleShape,
        containerColor = Color.Transparent,
        focusedContainerColor = Color.White,
        scaleOnFocus = 1.08f,
        contentAlignment = Alignment.Center,
    ) { focused ->
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (focused) CouchColors.BgVoid else Color(0xE6FFFFFF),
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun PlayerSideSheet(
    sheet: PlayerSheet,
    isLiveStream: Boolean = false,
    audioTracks: List<TrackUiItem>,
    subtitleTracks: List<TrackUiItem>,
    subtitlesDisabled: Boolean,
    subtitleStyle: SubtitleStyleConfig,
    currentSpeed: Float,
    allStreams: List<StreamSource>,
    currentStream: StreamSource,
    durationRejectedServerIds: Set<String> = emptySet(),
    preferredLanguage: String = "en",
    detail: MediaDetail?,
    currentSeason: Int,
    currentEpisode: Int,
    searchingExternalSubtitles: Boolean = false,
    watchPartySession: WatchPartySession? = null,
    onWatchPartyToggleGuestControls: (Boolean) -> Unit = {},
    onWatchPartyEndOrLeave: () -> Unit = {},
    onSearchExternalSubtitles: () -> Unit = {},
    onSelectAudioTrack: (TrackUiItem) -> Unit,
    onDisableSubtitles: () -> Unit,
    onSelectSubtitleTrack: (TrackUiItem) -> Unit,
    onUpdateSubtitleStyle: (SubtitleStyleConfig) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectStream: (StreamSource) -> Unit,
    onSelectEpisode: (Episode) -> Unit,
    onClose: () -> Unit,
    returnFocusRequester: FocusRequester? = null,
) {
    val strings = LocalAppStrings.current
    val closeFocus = remember { FocusRequester() }
    val activeItemFocus = remember { FocusRequester() }
    val sheetListState = rememberLazyListState()

    val playableStreams = remember(allStreams) { allStreams.filter { it.isDirectPlayable } }
    var selectedQualityFilter by remember(currentStream.id) {
        mutableStateOf(currentStream.qualityTag.trim())
    }
    val serverGroups = remember(playableStreams, preferredLanguage) {
        StreamMetadataParser.groupStreamsByServer(playableStreams, preferredLanguage = preferredLanguage)
    }
    val qualityVariants = remember(playableStreams, currentStream.id) {
        StreamMetadataParser.buildQualityTierOptions(playableStreams, currentStream)
    }
    val speeds = remember { listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f) }
    val seasonEps = remember(detail, currentSeason) {
        detail?.seasons?.firstOrNull { it.number == currentSeason }?.episodes ?: emptyList()
    }

    val hasActiveItem = when (sheet) {
        PlayerSheet.SUBTITLES -> true
        PlayerSheet.AUDIO -> audioTracks.isNotEmpty()
        PlayerSheet.SPEED -> true
        PlayerSheet.QUALITY -> playableStreams.isNotEmpty()
        PlayerSheet.STREAMS -> playableStreams.isNotEmpty()
        PlayerSheet.EPISODES -> seasonEps.isNotEmpty()
        PlayerSheet.WATCH_PARTY -> watchPartySession != null
        PlayerSheet.NONE -> false
    }

    val activeScrollIndex = when (sheet) {
        PlayerSheet.SUBTITLES -> {
            val activeIdx = subtitleTracks.indexOfFirst { it.selected }
            if (subtitlesDisabled || activeIdx < 0) 0 else activeIdx + 1
        }
        PlayerSheet.AUDIO -> audioTracks.indexOfFirst { it.selected }.coerceAtLeast(0)
        PlayerSheet.SPEED -> speeds.indexOfFirst { kotlin.math.abs(currentSpeed - it) < 0.01f }.coerceAtLeast(0)
        PlayerSheet.QUALITY -> qualityVariants.indexOfFirst { it.id == currentStream.id }.coerceAtLeast(0)
        PlayerSheet.STREAMS -> {
            val offset = if (playableStreams.size > 1) 1 else 0
            val idx = serverGroups.indexOfFirst { g -> g.variants.any { it.id == currentStream.id } }
            if (idx >= 0) idx + offset else 0
        }
        PlayerSheet.EPISODES -> seasonEps.indexOfFirst { it.episode == currentEpisode }.coerceAtLeast(0)
        PlayerSheet.WATCH_PARTY -> 0
        PlayerSheet.NONE -> 0
    }

    LaunchedEffect(sheet, activeScrollIndex) {
        if (sheet != PlayerSheet.NONE && activeScrollIndex > 0) {
            runCatching { sheetListState.scrollToItem(activeScrollIndex) }
        }
    }

    FocusTrappedOverlay(
        overlayId = "player_sheet_${sheet.name}",
        onDismissRequest = onClose,
        dismissible = true,
        dismissOnClickOutside = false,
        returnFocusRequester = returnFocusRequester,
        useNativeTvDialog = false,
        blocksAppRoot = false,
    ) {
        TvModalFocusEffect(
            focusRequester = if (hasActiveItem) activeItemFocus else closeFocus,
            key = "${sheet.name}_$activeScrollIndex",
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f)),
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(18.dp)
                    .width(380.dp)
                    .fillMaxHeight()
                    .matteSurface(
                        shape = RoundedCornerShape(18.dp),
                        tint = Color(0xF01B1B1F),
                    )
                    .border(BorderStroke(0.75.dp, Color(0x33FFFFFF)), RoundedCornerShape(18.dp))
                    .padding(22.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = when (sheet) {
                            PlayerSheet.SUBTITLES -> strings.playerSubtitles
                            PlayerSheet.AUDIO -> strings.playerAudioTracks
                            PlayerSheet.SPEED -> strings.playerPlaybackSpeed
                            PlayerSheet.QUALITY -> strings.playerQuality
                            PlayerSheet.STREAMS -> {
                                if (isLiveStream) {
                                    strings.playerSources
                                } else {
                                    val q = selectedQualityFilter.trim()
                                    if (q.isNotBlank() && playableStreams.any { it.qualityTag.equals(q, ignoreCase = true) }) {
                                        "${strings.playerServers} · $q"
                                    } else {
                                        strings.playerServers
                                    }
                                }
                            }
                            PlayerSheet.EPISODES -> "${strings.seasonLabel} $currentSeason"
                            PlayerSheet.WATCH_PARTY -> strings.wpDrawerTitle
                            PlayerSheet.NONE -> ""
                        },
                        style = MaterialTheme.typography.titleLarge,
                    )
                    TvIconCircleButton(
                        icon = AndromedaIcons.PlayerClose,
                        contentDescription = strings.closeBtn,
                        sizeDp = 34,
                        onClick = onClose,
                        modifier = Modifier.focusRequester(closeFocus),
                    )
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = Color(0x14FFFFFF))
                Spacer(Modifier.height(14.dp))

                LazyColumn(
                    state = sheetListState,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when (sheet) {
                        PlayerSheet.SUBTITLES -> {
                            val activeSubId = subtitleTracks.firstOrNull { it.selected }?.id
                            val isOffSelected = subtitlesDisabled || activeSubId == null
                            item {
                                SheetChoiceRow(
                                    label = strings.playerOff,
                                    selected = isOffSelected,
                                    modifier = if (isOffSelected) Modifier.focusRequester(activeItemFocus) else Modifier,
                                    onClick = onDisableSubtitles,
                                )
                            }
                            if (subtitleTracks.isEmpty()) {
                                item {
                                    Text(
                                        text = strings.playerNoSubtitlesAvailable,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = CouchColors.TextMuted,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    )
                                }
                            } else {
                                items(subtitleTracks, key = { it.id }) { tr ->
                                    val isActive = !subtitlesDisabled && tr.selected
                                    SheetChoiceRow(
                                        label = tr.label,
                                        selected = isActive,
                                        modifier = if (isActive) Modifier.focusRequester(activeItemFocus) else Modifier,
                                    ) {
                                        onSelectSubtitleTrack(tr)
                                    }
                                }
                            }
                        item {
                            SheetChoiceRow(
                                label = if (searchingExternalSubtitles) strings.playerSearchingSubsLabel else "🔍 ${strings.playerSearchExternalSubsBtn}",
                                selected = false,
                                onClick = { if (!searchingExternalSubtitles) onSearchExternalSubtitles() },
                            )
                        }
                        item {
                            Spacer(Modifier.height(4.dp))
                            HorizontalDivider(color = Color(0x14FFFFFF))
                            Spacer(Modifier.height(6.dp))
                            SubtitleDelayControlsRow(
                                currentOffsetMs = subtitleStyle.syncOffsetMs,
                                onChangeOffsetMs = { nextMs ->
                                    onUpdateSubtitleStyle(subtitleStyle.copy(syncOffsetMs = nextMs))
                                },
                            )
                        }
                        item {
                            val curSp = subtitleStyle.fontSizeSp.coerceIn(12f, 36f)
                            val pct = ((curSp / 18f) * 100f).toInt()
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = strings.playerSubtitleSizeHeading,
                                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.8.sp),
                                    color = CouchColors.TextMuted,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    TvActionButton(
                                        label = "A−",
                                        compact = true,
                                        onClick = {
                                            val next = (curSp - 2f).coerceIn(12f, 36f)
                                            onUpdateSubtitleStyle(subtitleStyle.copy(fontSizeSp = next))
                                        },
                                    )
                                    TvActionButton(
                                        label = "$pct%",
                                        primary = true,
                                        compact = true,
                                        onClick = {
                                            onUpdateSubtitleStyle(subtitleStyle.copy(fontSizeSp = 18f))
                                        },
                                    )
                                    TvActionButton(
                                        label = "A+",
                                        compact = true,
                                        onClick = {
                                            val next = (curSp + 2f).coerceIn(12f, 36f)
                                            onUpdateSubtitleStyle(subtitleStyle.copy(fontSizeSp = next))
                                        },
                                    )
                                }
                            }
                        }
                    }

                    PlayerSheet.AUDIO -> {
                        if (audioTracks.isEmpty()) {
                            item { Text(strings.playerDefaultAudioOnly, style = MaterialTheme.typography.bodyLarge) }
                        } else {
                            val activeAudioId = audioTracks.firstOrNull { it.selected }?.id ?: audioTracks.first().id
                            items(audioTracks, key = { it.id }) { tr ->
                                SheetChoiceRow(
                                    label = tr.label,
                                    selected = tr.selected,
                                    modifier = if (tr.id == activeAudioId) Modifier.focusRequester(activeItemFocus) else Modifier,
                                ) { onSelectAudioTrack(tr) }
                            }
                        }
                    }

                    PlayerSheet.SPEED -> {
                        val activeSpeed = speeds.minByOrNull { kotlin.math.abs(currentSpeed - it) } ?: 1.0f
                        items(speeds) { spd ->
                            val isSel = kotlin.math.abs(currentSpeed - spd) < 0.01f
                            SheetChoiceRow(
                                label = if (spd == 1.0f) strings.playerSpeedNormal else "${spd}×",
                                selected = isSel,
                                modifier = if (spd == activeSpeed) Modifier.focusRequester(activeItemFocus) else Modifier,
                            ) { onSelectSpeed(spd) }
                        }
                    }

                    PlayerSheet.QUALITY -> {
                        val tierOrder = listOf("4K", "1080p", "720p", "480p")
                        val tiersPresent = tierOrder.filter { t -> playableStreams.any { it.qualityTag.equals(t, ignoreCase = true) } }
                        items(tiersPresent, key = { "q_$it" }) { tier ->
                            val matching = playableStreams.filter { it.qualityTag.equals(tier, ignoreCase = true) }
                            val countTxt = if (strings.isFrench) {
                                "${matching.size} serveur${if (matching.size > 1) "s" else ""}"
                            } else {
                                "${matching.size} server${if (matching.size > 1) "s" else ""}"
                            }
                            val isSel = selectedQualityFilter.equals(tier, ignoreCase = true)
                            SheetChoiceRow(
                                label = "$tier · $countTxt",
                                selected = isSel,
                                modifier = if (isSel) Modifier.focusRequester(activeItemFocus) else Modifier,
                            ) {
                                selectedQualityFilter = tier
                                val curMatches = currentStream.qualityTag.equals(tier, ignoreCase = true)
                                if (!curMatches) {
                                    matching.firstOrNull()?.let { onSelectStream(it) }
                                } else {
                                    onClose()
                                }
                            }
                        }
                        item {
                            val allSelected = selectedQualityFilter.isBlank() || tiersPresent.isEmpty()
                            SheetChoiceRow(
                                label = if (strings.isFrench) "Toutes les qualités (${playableStreams.size})" else "All Qualities (${playableStreams.size})",
                                selected = allSelected,
                            ) {
                                selectedQualityFilter = ""
                                onClose()
                            }
                        }
                    }

                    PlayerSheet.STREAMS -> {
                        val qFilter = selectedQualityFilter.trim()
                        val filteredStreams = if (qFilter.isNotBlank()) {
                            playableStreams.filter { it.qualityTag.equals(qFilter, ignoreCase = true) }.ifEmpty { playableStreams }
                        } else {
                            playableStreams
                        }
                        if (filteredStreams.size > 1) {
                            item {
                                SheetChoiceRow(
                                    label = strings.playerAutoTestNextServer,
                                    selected = false,
                                ) {
                                    val next = filteredStreams.firstOrNull { it.id != currentStream.id } ?: filteredStreams.first()
                                    onSelectStream(next)
                                }
                            }
                        }
                        items(filteredStreams, key = { it.id }) { st ->
                            val name = st.displayServerName.ifBlank { st.title }
                                .replace("\r\n", " · ")
                                .replace("\n", " · ")
                                .trim()
                            val isRejectedShort = st.id in durationRejectedServerIds && st.id != currentStream.id
                            val tags = listOfNotNull(
                                (if (strings.isFrench) "⏳ En téléchargement" else "⏳ Downloading").takeIf { isRejectedShort },
                                strings.streamInstantTag.takeIf { st.isCached && !isRejectedShort },
                                st.qualityTag.takeIf { it.isNotBlank() },
                                st.hdrTag.takeIf { it.isNotBlank() },
                                st.codecTag.takeIf { it.isNotBlank() },
                                st.audioChannels.takeIf { it.isNotBlank() },
                                st.audioLanguage.takeIf { it.isNotBlank() },
                                st.sizeTag.takeIf { it.isNotBlank() },
                                st.forcedSubtitlesLabel.takeIf { it.isNotBlank() },
                            ).distinct().joinToString(" · ")
                            val isSel = st.id == currentStream.id
                            SheetChoiceRow(
                                label = if (tags.isNotBlank()) "$name · $tags" else name,
                                selected = isSel,
                                modifier = if (isSel) Modifier.focusRequester(activeItemFocus) else Modifier,
                            ) { onSelectStream(st) }
                        }
                    }

                    PlayerSheet.EPISODES -> {
                        val activeEpId = seasonEps.firstOrNull { it.episode == currentEpisode }?.id
                            ?: seasonEps.firstOrNull()?.id
                        items(seasonEps, key = { it.id }) { ep ->
                            SheetChoiceRow(
                                label = "E${ep.episode.toString().padStart(2, '0')} · ${ep.title}",
                                selected = ep.episode == currentEpisode,
                                modifier = if (ep.id == activeEpId) Modifier.focusRequester(activeItemFocus) else Modifier,
                            ) { onSelectEpisode(ep) }
                        }
                    }

                    PlayerSheet.WATCH_PARTY -> {
                        val wp = watchPartySession
                        if (wp != null) {
                            item {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0x18FFFFFF))
                                        .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(14.dp))
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = "${strings.wpRoomPrefix} ${wp.roomCode}",
                                        color = Color.White,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    TvActionButton(
                                        label = if (wp.isHost) strings.wpEndPartyBtn else strings.wpLeavePartyBtn,
                                        compact = true,
                                        modifier = Modifier.focusRequester(activeItemFocus),
                                        onClick = {
                                            onClose()
                                            onWatchPartyEndOrLeave()
                                        },
                                    )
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
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f).padding(end = 10.dp),
                                        )
                                        Switch(
                                            checked = wp.allowGuestControls,
                                            onCheckedChange = onWatchPartyToggleGuestControls,
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = CouchColors.BgVoid,
                                                checkedTrackColor = Color.White,
                                            ),
                                        )
                                    }
                                }
                            }
                            item {
                                Text(
                                    text = "${strings.wpParticipantsLabel} (${wp.participants.size.coerceAtLeast(1)})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = CouchColors.TextSecondary,
                                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                                )
                            }
                            items(wp.participants, key = { it.id.ifBlank { it.name } }) { p ->
                                val role = when {
                                    p.isHost -> if (strings.isFrench) "Hôte" else "Host"
                                    p.isGuest -> if (strings.isFrench) "Invité" else "Guest"
                                    else -> ""
                                }
                                val label = if (role.isNotBlank()) "${p.name} · $role" else p.name
                                SheetChoiceRow(
                                    label = label,
                                    selected = p.isHost,
                                    onClick = {},
                                )
                            }
                        }
                    }

                    PlayerSheet.NONE -> Unit
                }
            }
        }
        }
    }
}

@Composable
private fun SheetChoiceRow(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    FocusableSurface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        containerColor = if (selected) Color(0x22FFFFFF) else CouchColors.SurfaceDark,
        focusedContainerColor = CouchColors.FocusWhite,
        scaleOnFocus = 1.02f,
    ) { highlighted ->
        val fg = if (highlighted) CouchColors.BgVoid else Color.White
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = fg,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@OptIn(UnstableApi::class)
private fun applySubtitleStyle(sv: androidx.media3.ui.SubtitleView, style: SubtitleStyleConfig) {
    sv.setApplyEmbeddedStyles(false)
    sv.setApplyEmbeddedFontSizes(false)
    val bgAlpha = (style.bgOpacity.coerceIn(0f, 1f) * 255).toInt()
    val bgColor = AndroidColor.argb(bgAlpha, 0, 0, 0)
    val edge = when (style.edgeType) {
        1 -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
        2 -> CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
        else -> CaptionStyleCompat.EDGE_TYPE_NONE
    }
    sv.setStyle(
        CaptionStyleCompat(
            style.textColorArgb.toInt(),
            bgColor,
            AndroidColor.TRANSPARENT,
            edge,
            AndroidColor.BLACK,
            Typeface.DEFAULT_BOLD,
        ),
    )
    sv.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, style.fontSizeSp)
    sv.setBottomPaddingFraction(style.bottomMarginPct.coerceIn(0.02f, 0.25f))
}

@OptIn(UnstableApi::class)
private fun extractSubtitleTracks(tracks: Tracks): List<TrackUiItem> {
    data class SubCandidate(
        val groupIndex: Int,
        val trackIndex: Int,
        val selected: Boolean,
        val classified: ClassifiedSubtitle,
        val isExternal: Boolean,
        val order: Int,
    )

    val candidates = ArrayList<SubCandidate>()
    var order = 0
    for ((gIdx, group) in tracks.groups.withIndex()) {
        if (group.type != C.TRACK_TYPE_TEXT) continue
        for (tIdx in 0 until group.length) {
            if (!group.isTrackSupported(tIdx)) continue
            val fmt = group.getTrackFormat(tIdx)
            val isForcedFlag = (fmt.selectionFlags and C.SELECTION_FLAG_FORCED) != 0
            val isSdhFlag = (fmt.roleFlags and (C.ROLE_FLAG_DESCRIBES_MUSIC_AND_SOUND or C.ROLE_FLAG_CAPTION)) != 0
            val classified = SubtitleLanguageFilter.classifySubtitleTrack(
                language = fmt.language,
                label = fmt.label,
                isForcedFlag = isForcedFlag,
                isSdhFlag = isSdhFlag,
            ) ?: continue
            val isExternal = fmt.id?.startsWith("ext:") == true
            candidates.add(
                SubCandidate(
                    groupIndex = gIdx,
                    trackIndex = tIdx,
                    selected = group.isTrackSelected(tIdx),
                    classified = classified,
                    isExternal = isExternal,
                    order = order++,
                ),
            )
        }
    }

    val sorted = candidates.sortedWith(
        compareBy<SubCandidate>(
            { it.classified.language.sortRank },
            { it.classified.variantSortRank },
            { it.classified.subSortRank },
            { if (it.isExternal) 1 else 0 },
            { it.order },
        ),
    )

    val labels = SubtitleLanguageFilter.formatDisambiguatedLabels(
        sorted.map { it.classified to it.isExternal },
    )
    return sorted.mapIndexed { idx, c ->
        TrackUiItem(
            id = "${C.TRACK_TYPE_TEXT}_${c.groupIndex}_${c.trackIndex}",
            label = labels[idx],
            selected = c.selected,
            groupIndex = c.groupIndex,
            trackIndex = c.trackIndex,
        )
    }
}

private data class RawExoAudioCandidate(
    val groupIndex: Int,
    val trackIndex: Int,
    val language: String?,
    val label: String?,
    val channelCount: Int,
    val codecs: String?,
    val selected: Boolean,
)

@OptIn(UnstableApi::class)
private fun collectRawAudioCandidates(tracks: Tracks): List<RawExoAudioCandidate> {
    val out = ArrayList<RawExoAudioCandidate>()
    for ((gIdx, group) in tracks.groups.withIndex()) {
        if (group.type != C.TRACK_TYPE_AUDIO) continue
        for (tIdx in 0 until group.length) {
            if (!group.isTrackSupported(tIdx)) continue
            val fmt = group.getTrackFormat(tIdx)
            val hasAuxRole = (fmt.roleFlags and (
                C.ROLE_FLAG_DESCRIBES_VIDEO or
                    C.ROLE_FLAG_COMMENTARY or
                    C.ROLE_FLAG_DESCRIBES_MUSIC_AND_SOUND
                )) != 0
            val effectiveLabel = if (hasAuxRole) {
                listOfNotNull(fmt.label, "Audio Description Commentary").joinToString(" ")
            } else {
                fmt.label
            }
            out.add(
                RawExoAudioCandidate(
                    groupIndex = gIdx,
                    trackIndex = tIdx,
                    language = fmt.language,
                    label = effectiveLabel,
                    channelCount = fmt.channelCount,
                    codecs = fmt.codecs,
                    selected = group.isTrackSelected(tIdx),
                ),
            )
        }
    }
    return out
}

@OptIn(UnstableApi::class)
private fun extractAudioTracks(tracks: Tracks, preferredLanguage: String): List<TrackUiItem> {
    val raw = collectRawAudioCandidates(tracks)
    val filtered = AudioLanguageFilter.filterAndSortAudioTracks(
        tracks = raw,
        preferredLanguage = preferredLanguage,
        languageOf = { it.language },
        labelOf = { it.label },
        isSelected = { it.selected },
    )
    return filtered.map { cand ->
        val classified = AudioLanguageFilter.classifyAudioTrack(
            language = cand.language,
            label = cand.label,
        )
        val baseLabel = when {
            !cand.label.isNullOrBlank() -> {
                val clsName = classified?.cleanLanguageLabel
                if (clsName != null && !cand.label.contains(clsName, ignoreCase = true) &&
                    !cand.label.contains("French", ignoreCase = true) &&
                    !cand.label.contains("Français", ignoreCase = true) &&
                    !cand.label.contains("English", ignoreCase = true)
                ) {
                    "$clsName · ${cand.label}"
                } else {
                    cand.label
                }
            }
            classified != null -> classified.cleanLanguageLabel
            !cand.language.isNullOrBlank() -> cand.language.uppercase()
            else -> "Default Audio"
        }
        val extra = buildList {
            if (cand.channelCount > 0) {
                add(
                    when {
                        cand.channelCount >= 8 -> "7.1"
                        cand.channelCount >= 6 -> "5.1"
                        cand.channelCount == 2 -> "2.0"
                        else -> "${cand.channelCount}ch"
                    },
                )
            }
            cand.codecs?.takeIf { it.isNotBlank() }?.let { add(it) }
        }.joinToString(" · ")
        val fullLabel = if (extra.isNotBlank()) "$baseLabel ($extra)" else baseLabel
        TrackUiItem(
            id = "${C.TRACK_TYPE_AUDIO}_${cand.groupIndex}_${cand.trackIndex}",
            label = fullLabel,
            selected = cand.selected,
            groupIndex = cand.groupIndex,
            trackIndex = cand.trackIndex,
        )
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
