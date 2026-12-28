package dev.couchplay.tv.live

import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.ui.PlayerView
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import dev.couchplay.shared.ui.components.AlertToastCard
import dev.couchplay.shared.ui.components.inferAlertToastVariant
import dev.couchplay.shared.ui.components.splitAlertToastMessage
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import dev.couchplay.shared.data.live.LiveBroadcastStream
import dev.couchplay.shared.data.live.LiveChannelStatus
import dev.couchplay.shared.data.live.LiveCreatorsModel
import dev.couchplay.shared.model.LiveChannel
import dev.couchplay.shared.model.LiveSource
import dev.couchplay.shared.platform.trimAndroidTvImageMemory
import dev.couchplay.shared.ui.components.AndromedaIcons
import dev.couchplay.shared.ui.components.FocusableSurface
import dev.couchplay.shared.ui.components.LocalFocusTrapRegistry
import dev.couchplay.shared.ui.components.OverlayTrapEntry
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.TvDialogWrapper
import dev.couchplay.shared.ui.components.TvIconCircleButton
import dev.couchplay.shared.ui.components.WiseBatCubeLoader
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors
import dev.couchplay.shared.ui.theme.LocalAndromedaAccent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.FileOutputStream

data class LivePlaybackSession(
    val channel: LiveChannel,
    val status: LiveChannelStatus?,
    val videoPlatform: String,
    val chatPlatform: String,
    val youtubeVideoId: String? = null,
)

internal data class LiveQualityOption(
    val value: String,
    val label: String,
    val selected: Boolean,
)

private enum class LivePlayerPicker {
    NONE,
    QUALITY,
    VIDEO_SOURCE,
    CHAT_SOURCE,
    YOUTUBE_STREAMS,
}

private const val DESKTOP_WEBVIEW_UA =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"

/**
 * Fullscreen Android TV / Chromecast LIVE player for Twitch, Kick, and YouTube.
 * - Uses native HLS when available and provider WebViews for fallback.
 * - Enforces persistent mute across reloads, buffering, and provider video replacements.
 * - Provides a collapsible right-side live chat panel (native Compose Twitch chat with
 *   BetterTTV + 7TV emotes, or narrow-width-fixed Kick/YouTube chat).
 * - D-pad remote-first Cinema HUD matching Andromeda's Pure OLED Black + accent design.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AndroidLivePlayer(
    session: LivePlaybackSession,
    initialSidebarVisible: Boolean,
    onSidebarVisibilityChanged: (Boolean) -> Unit,
    onSwitchVideoPlatform: (String) -> Unit,
    onSwitchChatPlatform: (String) -> Unit,
    onSwitchYoutubeStream: (LiveBroadcastStream) -> Unit,
    onFirstFrameCaptured: () -> Unit = {},
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val strings = LocalAppStrings.current
    val fr = strings.isFrench
    val accent = LocalAndromedaAccent.current
    val scope = rememberCoroutineScope()
    val focusTrapRegistry = LocalFocusTrapRegistry.current

    val kickPlayerScript = remember(context) {
        runCatching {
            context.assets.open("kick-player.js").bufferedReader().use { it.readText() }
        }.getOrDefault("")
    }

    var loading by remember { mutableStateOf(true) }
    var isPaused by remember { mutableStateOf(false) }
    // Persistent mute stays muted across stream reloads, buffering, and video element swaps until explicitly unmuted.
    var isMuted by remember { mutableStateOf(false) }
    // All three chats (Twitch, YouTube, Kick) are lightweight native Compose clients (<2 MB RAM, zero second WebView).
    var sidebarVisible by remember { mutableStateOf(initialSidebarVisible) }
    var hudVisible by remember { mutableStateOf(true) }
    var hudActivityTick by remember { mutableLongStateOf(0L) }
    var pageControlsMode by remember { mutableStateOf(false) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    var activePicker by remember { mutableStateOf(LivePlayerPicker.NONE) }
    var qualityOptions by remember { mutableStateOf<List<LiveQualityOption>>(emptyList()) }
    var qualityLoading by remember { mutableStateOf(false) }
    var statusNotice by remember { mutableStateOf<String?>(null) }
    var qualityRequestSeq by remember { mutableIntStateOf(0) }

    val playButtonFocus = remember { FocusRequester() }
    val rootFocus = remember { FocusRequester() }

    val activeVideoSource = session.channel.sources[session.videoPlatform]
    val activePlatformStatus = session.status?.platforms?.get(session.videoPlatform)
    val youtubeStreams = session.status?.platforms?.get("youtube")?.streams.orEmpty()
    val effectiveYoutubeVideoId = session.youtubeVideoId
        ?: activePlatformStatus?.activeVideoId
        ?: activeVideoSource?.video
        ?: youtubeStreams.firstOrNull()?.videoId

    val playbackUrl = remember(session.videoPlatform, activeVideoSource, effectiveYoutubeVideoId) {
        buildPlaybackUrl(session.videoPlatform, activeVideoSource, effectiveYoutubeVideoId)
    }

    val kickChannel = activeVideoSource?.channel?.takeIf { session.videoPlatform == "kick" && it.isNotBlank() }
    val twitchChannel = activeVideoSource?.channel?.takeIf { session.videoPlatform == "twitch" }
    val twitchManifest = remember(twitchChannel, reloadNonce) {
        twitchChannel?.let { CompletableDeferred<String>() }
    }
    var webViewRef by remember(twitchManifest) { mutableStateOf<WebView?>(null) }
    var twitchUrl by remember(playbackUrl, reloadNonce) { mutableStateOf<String?>(null) }
    var useWeb by remember(playbackUrl, reloadNonce) { mutableStateOf(false) }
    var nativePlayerView by remember(playbackUrl, reloadNonce, useWeb) { mutableStateOf<PlayerView?>(null) }
    LaunchedEffect(twitchManifest, useWeb, pageControlsMode) {
        if (twitchManifest != null && !useWeb && !pageControlsMode) {
            twitchUrl = withTimeoutOrNull(15000) { twitchManifest.await() }
        }
    }
    val native = remember(playbackUrl, reloadNonce, useWeb, twitchUrl) {
        if (useWeb || (kickChannel == null && twitchUrl == null)) null else ExoPlayer.Builder(appContext)
            .setLoadControl(DefaultLoadControl.Builder()
                .setBufferDurationsMs(6000, 15000, 1600, 3500).build())
            .build()
    }

    val availablePlatforms = remember(session.channel) {
        LiveCreatorsModel.availablePlatforms(session.channel)
    }

    // Native chat clients (Twitch IRC, YouTube Live Chat API, Kick Pusher WebSocket — zero second WebView!)
    val providerAuthStore = remember(appContext) { TvProviderAuthStore(appContext) }
    val twitchChatClient = remember(scope) { TwitchChatClient(scope) }
    val youtubeChatClient = remember(scope) { YouTubeChatClient(scope) }
    val kickChatClient = remember(scope) { KickChatClient(scope) }
    val twitchChannelForChat = session.channel.sources["twitch"]?.channel
    val kickChannelForChat = session.channel.sources["kick"]?.channel

    // Give the Kick player first use of the decoder and network. Finish the
    // wait even if the provider requires interaction or the stream is offline.
    var deferChat by remember(playbackUrl, reloadNonce) { mutableStateOf(session.videoPlatform == "kick") }
    LaunchedEffect(playbackUrl, reloadNonce, webViewRef) {
        val view = webViewRef ?: return@LaunchedEffect
        if (!deferChat) return@LaunchedEffect
        withTimeoutOrNull(25000L) {
            while (true) {
                delay(800L)
                val ready = CompletableDeferred<Boolean>()
                view.evaluateJavascript(
                    "location.hostname === 'kick.com' && document.querySelector('video')?.readyState >= 2",
                ) { ready.complete(it == "true") }
                if (ready.await()) break
            }
        }
        deferChat = false
    }

    LaunchedEffect(sidebarVisible, deferChat, session.chatPlatform, twitchChannelForChat, kickChannelForChat, effectiveYoutubeVideoId) {
        if (!sidebarVisible || deferChat) {
            twitchChatClient.disconnect()
            youtubeChatClient.disconnect()
            kickChatClient.disconnect()
            return@LaunchedEffect
        }
        when (session.chatPlatform) {
            "twitch" -> {
                youtubeChatClient.disconnect()
                kickChatClient.disconnect()
                if (!twitchChannelForChat.isNullOrBlank()) {
                    twitchChatClient.connect(
                        channel = twitchChannelForChat,
                        allSources = session.channel.sources,
                        oauthLogin = providerAuthStore.getTwitchLogin(),
                        oauthToken = providerAuthStore.getTwitchAccessToken(),
                    )
                }
            }
            "youtube" -> {
                twitchChatClient.disconnect()
                kickChatClient.disconnect()
                if (!effectiveYoutubeVideoId.isNullOrBlank()) {
                    youtubeChatClient.connect(effectiveYoutubeVideoId)
                }
            }
            "kick" -> {
                twitchChatClient.disconnect()
                youtubeChatClient.disconnect()
                if (!kickChannelForChat.isNullOrBlank()) {
                    kickChatClient.connect(kickChannelForChat)
                }
            }
        }
    }
    DisposableEffect(twitchChatClient, youtubeChatClient, kickChatClient) {
        onDispose {
            twitchChatClient.disconnect()
            youtubeChatClient.disconnect()
            kickChatClient.disconnect()
        }
    }

    // Trim half of Coil's memory cache (keeping disk + warm LIVE thumbnails) before WebView playback
    LaunchedEffect(Unit) {
        trimAndroidTvImageMemory(context, trimAll = false)
    }

    // Properly pause/resume WebView on Activity lifecycle transitions to prevent background ANRs
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(native, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> native?.pause()
                Lifecycle.Event.ON_RESUME -> if (!isPaused) native?.play()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(native, session.channel.id) {
        var firstFrameCaptured = false
        var captureJob: kotlinx.coroutines.Job? = null
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                loading = false
                deferChat = false
                if (!firstFrameCaptured) {
                    firstFrameCaptured = true
                    captureJob?.cancel()
                    captureJob = scope.launch {
                        delay(600L)
                        runCatching {
                            val surfaceView = nativePlayerView?.videoSurfaceView as? SurfaceView ?: return@runCatching
                            if (!surfaceView.holder.surface.isValid) return@runCatching
                            val bmp = Bitmap.createBitmap(480, 270, Bitmap.Config.ARGB_8888)
                            val mainHandler = Handler(Looper.getMainLooper())
                            PixelCopy.request(
                                surfaceView,
                                bmp,
                                { copyResult ->
                                    if (copyResult == PixelCopy.SUCCESS && scope.isActive) {
                                        scope.launch(Dispatchers.IO) {
                                            val saved = try {
                                                runCatching {
                                                    val w = bmp.width
                                                    val h = bmp.height
                                                    val stepX = (w / 16).coerceAtLeast(1)
                                                    val stepY = (h / 9).coerceAtLeast(1)
                                                    var sum = 0L
                                                    var count = 0L
                                                    var y = 0
                                                    while (y < h) {
                                                        var x = 0
                                                        while (x < w) {
                                                            val px = bmp.getPixel(x, y)
                                                            sum += AndroidColor.red(px) + AndroidColor.green(px) + AndroidColor.blue(px)
                                                            count += 3L
                                                            x += stepX
                                                        }
                                                        y += stepY
                                                    }
                                                    if (count > 0 && (sum / count) >= 10L) {
                                                        val dest = liveCapturedThumbFile(appContext, session.channel.id)
                                                        dest.parentFile?.mkdirs()
                                                        FileOutputStream(dest).use { out ->
                                                            bmp.compress(Bitmap.CompressFormat.JPEG, 75, out)
                                                        }
                                                        true
                                                    } else {
                                                        false
                                                    }
                                                }.getOrDefault(false)
                                            } finally {
                                                runCatching { bmp.recycle() }
                                            }
                                            if (saved) {
                                                withContext(Dispatchers.Main.immediate) {
                                                    onFirstFrameCaptured()
                                                }
                                            }
                                        }
                                    } else {
                                        runCatching { bmp.recycle() }
                                    }
                                },
                                mainHandler,
                            )
                        }
                    }
                }
            }
            override fun onPlayerError(error: PlaybackException) { useWeb = true }
        }
        native?.addListener(listener)
        onDispose {
            captureJob?.cancel()
            nativePlayerView?.player = null
            nativePlayerView = null
            native?.removeListener(listener)
            runCatching { native?.clearVideoSurface() }
            runCatching { native?.stop() }
            runCatching { native?.clearMediaItems() }
            native?.release()
        }
    }
    LaunchedEffect(native) {
        if (native == null) return@LaunchedEffect
        loading = true
        if (twitchUrl == null) isPaused = false
        val item = when {
            kickChannel != null -> kickMediaItem(kickChannel)
            else -> twitchUrl?.let(::liveHlsItem)
        }
        if (item == null) {
            useWeb = true
            return@LaunchedEffect
        }
        native.volume = if (isMuted) 0f else 1f
        native.setMediaItem(item)
        native.prepare()
        native.playWhenReady = !isPaused && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        delay(18000)
        if (loading && native.playWhenReady) useWeb = true
    }

    DisposableEffect(lifecycleOwner, webViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            val wv = webViewRef ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    wv.onPause()
                    wv.pauseTimers()
                    runCatching { CookieManager.getInstance().flush() }
                }
                Lifecycle.Event.ON_RESUME -> {
                    wv.resumeTimers()
                    wv.onResume()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { CookieManager.getInstance().flush() }
        }
    }

    // Auto-hide HUD after 4.5s of remote inactivity (matching desktop & TV prototype)
    LaunchedEffect(hudVisible, hudActivityTick, activePicker, pageControlsMode) {
        if (hudVisible && activePicker == LivePlayerPicker.NONE && !pageControlsMode) {
            delay(4500L)
            hudVisible = false
        }
    }

    // Focus Play button whenever HUD opens
    LaunchedEffect(hudVisible, activePicker, pageControlsMode) {
        if (hudVisible && activePicker == LivePlayerPicker.NONE && !pageControlsMode) {
            delay(40L)
            runCatching { playButtonFocus.requestFocus() }
        } else if (!hudVisible && !pageControlsMode && activePicker == LivePlayerPicker.NONE) {
            runCatching { rootFocus.requestFocus() }
        }
    }

    // Transient status toast auto-clear
    LaunchedEffect(statusNotice) {
        if (statusNotice != null) {
            delay(2800L)
            statusNotice = null
        }
    }

    // Register deterministic TV Back handling inside FocusTrapRegistry
    val trapId = remember { focusTrapRegistry.nextOverlayId("tv_live_player") }
    DisposableEffect(focusTrapRegistry, trapId) {
        focusTrapRegistry.pushOverlay(
            OverlayTrapEntry(
                id = trapId,
                dismissible = true,
                blocksAppRoot = false,
                onDismiss = onExit,
                onBackPressed = {
                    when {
                        activePicker != LivePlayerPicker.NONE -> {
                            activePicker = LivePlayerPicker.NONE
                            hudActivityTick++
                            true
                        }
                        pageControlsMode -> {
                            pageControlsMode = false
                            webViewRef?.isFocusable = false
                            webViewRef?.isFocusableInTouchMode = false
                            hudVisible = true
                            hudActivityTick++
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
                },
            ),
        )
        onDispose { focusTrapRegistry.popOverlay(trapId) }
    }

    fun applyPersistentMuteToWebView(wv: WebView?, muted: Boolean) {
        if (wv == null) return
        val flag = if (muted) "true" else "false"
        val js = """
            (() => {
              const targetDoc = () => {
                const f = document.getElementById('yt-frame');
                try { if (f && f.contentDocument) return f.contentDocument; } catch (e) {}
                return document;
              };
              window.__andromedaMuted = $flag;
              const enforce = () => {
                const doc = targetDoc();
                if (!doc) return;
                doc.querySelectorAll('video, audio').forEach(m => {
                  if (window.__andromedaMuted) {
                    if (!m.muted) m.muted = true;
                  } else {
                    if (m.muted) m.muted = false;
                    if (m.volume === 0) m.volume = 1;
                  }
                });
              };
              enforce();
              if (!window.__andromedaMuteGuard) {
                window.__andromedaMuteGuard = setInterval(() => {
                  if (window.__andromedaMuted) enforce();
                }, 400);
              }
            })();
        """.trimIndent()
        wv.evaluateJavascript(js, null)
    }

    fun togglePlayPause() {
        if (native != null) {
            isPaused = !isPaused
            native.playWhenReady = !isPaused
            hudActivityTick++
            return
        }
        val wv = webViewRef ?: return
        val nextPaused = !isPaused
        isPaused = nextPaused
        val action = if (nextPaused) "v.pause()" else "v.play()"
        wv.evaluateJavascript(
            """
            (() => {
              const f = document.getElementById('yt-frame');
              let doc = document;
              try { if (f && f.contentDocument) doc = f.contentDocument; } catch (e) {}
              const v = doc.querySelector('video');
              if (v) { $action; }
            })()
            """.trimIndent(),
            null,
        )
        hudActivityTick++
    }

    fun toggleMute() {
        isMuted = !isMuted
        native?.volume = if (isMuted) 0f else 1f
        applyPersistentMuteToWebView(webViewRef, isMuted)
        hudActivityTick++
    }

    fun requestQualities(choice: String? = null) {
        if (native != null) {
            qualityOptions = native.liveQualities(choice, "Auto")
            qualityLoading = false
            if (choice == null) activePicker = LivePlayerPicker.QUALITY
            hudActivityTick++
            return
        }
        val wv = webViewRef ?: return
        val reqId = ++qualityRequestSeq
        val arg = if (choice == null) "null" else JSONObject.quote(choice)
        if (choice == null) {
            qualityLoading = true
            qualityOptions = emptyList()
            if (session.videoPlatform != "kick") activePicker = LivePlayerPicker.QUALITY
        }
        scope.launch {
            if (session.videoPlatform == "kick") {
                // Kick removes its touch toolbar entirely when idle. Only reveal it
                // if the tap would land on the player, never a button or prompt.
                val needsTap = CompletableDeferred<Boolean>()
                wv.evaluateJavascript(
                    """
                    (() => {
                      if (location.hostname !== 'kick.com' ||
                          document.querySelector('button[aria-label="Settings"],[role="dialog"][aria-modal="true"]')) return false;
                      const x = innerWidth * .32, y = innerHeight * .33;
                      const box = document.querySelector('video')?.getBoundingClientRect();
                      const el = document.elementFromPoint(x, y);
                      // The touch surface can be a sibling of the video.
                      return !!box && x > box.left && x < box.right && y > box.top && y < box.bottom &&
                        !!el && !el.closest('button,a,input,[role="button"],[role="dialog"]');
                    })()
                    """.trimIndent(),
                ) { needsTap.complete(it == "true") }
                if (withTimeoutOrNull(1200L) { needsTap.await() } == true &&
                    reqId == qualityRequestSeq && wv === webViewRef && wv.isAttachedToWindow
                ) {
                    val now = android.os.SystemClock.uptimeMillis()
                    for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                        val event = MotionEvent.obtain(now, android.os.SystemClock.uptimeMillis(), action, wv.width * .32f, wv.height * .33f, 0)
                        event.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
                        try { wv.dispatchTouchEvent(event) } finally { event.recycle() }
                    }
                    delay(350L)
                }
            }
            if (reqId != qualityRequestSeq || wv !== webViewRef) return@launch
            if (choice == null) activePicker = LivePlayerPicker.QUALITY
            wv.evaluateJavascript(
                """
                (() => {
                  const f = document.getElementById('yt-frame');
                  let win = window;
                  try { if (f && f.contentWindow && f.contentWindow.andromedaProviderPlayer) win = f.contentWindow; } catch (e) {}
                  const p = win.andromedaProviderPlayer;
                  if (!p) { window.__andromedaLevels = {id:$reqId, r:[]}; return; }
                  p.quality($arg).then(r => window.__andromedaLevels = {id:$reqId, r}).catch(() => { window.__andromedaLevels = {id:$reqId, r:[]}; });
                })()
                """.trimIndent(),
                null,
            )
            var resolved: List<LiveQualityOption>? = null
            for (attempt in 0 until 32) {
                delay(150L)
                if (reqId != qualityRequestSeq) return@launch
                val result = CompletableDeferred<String?>()
                wv.evaluateJavascript(
                    "window.__andromedaLevels?.id===$reqId ? JSON.stringify(window.__andromedaLevels.r) : null",
                ) { res -> result.complete(res) }
                val rawResult = withTimeoutOrNull(350L) { result.await() }
                val cleaned = rawResult?.takeIf { it != "null" && it.isNotBlank() } ?: continue
                val unquoted = runCatching { JSONObject("{\"v\":$cleaned}").optString("v") }.getOrNull() ?: cleaned
                val arr = runCatching { JSONArray(unquoted) }.getOrNull() ?: continue
                val list = mutableListOf<LiveQualityOption>()
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val v = item.optString("value")
                    val l = item.optString("label", v)
                    if (v.isNotBlank()) {
                        list.add(LiveQualityOption(value = v, label = l, selected = item.optBoolean("selected")))
                    }
                }
                resolved = list
                break
            }
            if (reqId != qualityRequestSeq) return@launch
            qualityLoading = false
            if (choice == null) {
                if (resolved.isNullOrEmpty()) {
                    activePicker = LivePlayerPicker.NONE
                    statusNotice = if (fr) {
                        "Qualités indisponibles — utilisez Contrôles de page si une invite s'affiche."
                    } else {
                        "Quality menu unavailable — use Page Controls if a provider prompt is showing."
                    }
                } else {
                    qualityOptions = resolved
                }
            } else {
                statusNotice = if (resolved?.any { it.value == choice } == true) {
                    if (fr) "Qualité : $choice" else "Quality: $choice"
                } else {
                    if (fr) "Impossible de sélectionner $choice. Réessayez." else "Couldn’t select $choice. Try again."
                }
                if (isMuted) {
                    delay(350L)
                    applyPersistentMuteToWebView(webViewRef, true)
                }
            }
        }
    }

    // Load or reload video URL whenever playbackUrl or reloadNonce changes
    LaunchedEffect(session.videoPlatform, playbackUrl, effectiveYoutubeVideoId, reloadNonce, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        val target = playbackUrl ?: return@LaunchedEffect
        loading = true
        isPaused = false
        if (session.videoPlatform == "youtube") {
            // Native Android Chrome UA (without "; wv") lets YouTube serve Chromecast-friendly H.264/VP9
            // while Referer https://localhost/ avoids YouTube Error 152-4 (self-embed block).
            val cleanAndroidUa = runCatching {
                WebSettings.getDefaultUserAgent(context).replace("; wv)", ")").replace("; wv;", ";")
            }.getOrDefault(DESKTOP_WEBVIEW_UA)
            wv.settings.userAgentString = cleanAndroidUa
        } else {
            wv.settings.userAgentString = DESKTOP_WEBVIEW_UA
        }
        // Web chat emotes, channel art and thumbnails are hidden behind the
        // video. Leave the video, controls and native chat downloads alone.
        wv.settings.blockNetworkImage = session.videoPlatform == "kick" && !pageControlsMode
        val headers = mapOf("Referer" to "https://localhost/")
        wv.loadUrl(target, headers)
    }

    val streamTitle = activePlatformStatus?.title?.takeIf { it.isNotBlank() }
        ?: youtubeStreams.firstOrNull { it.videoId == effectiveYoutubeVideoId }?.title
        ?: session.status?.bestDisplayName
        ?: session.channel.name
    val viewersText = LiveCreatorsModel.formatViewerCount(
        activePlatformStatus?.viewers ?: session.status?.combinedViewers,
    )
    val channelSubline = buildString {
        append(session.status?.bestDisplayName ?: session.channel.name)
        append(" · ")
        append(LiveCreatorsModel.platformDisplayName(session.videoPlatform))
    }
    var focusedControlLabel by remember { mutableStateOf<String?>(null) }
    val isLiveNow = activePlatformStatus?.isLive == true || session.status?.isAnyLive == true

    // Live elapsed broadcast timer (matching Mac/Windows .player-time)
    var elapsedText by remember(activePlatformStatus?.startedAt) { mutableStateOf("") }
    LaunchedEffect(activePlatformStatus?.startedAt, isLiveNow) {
        val startedIso = activePlatformStatus?.startedAt?.takeIf { it.isNotBlank() }
        val startEpochMs = startedIso?.let {
            runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull()
        }
        if (startEpochMs == null || !isLiveNow) {
            elapsedText = ""
            return@LaunchedEffect
        }
        while (true) {
            val sec = ((System.currentTimeMillis() - startEpochMs) / 1000L).coerceAtLeast(0L)
            val h = sec / 3600L
            val m = (sec % 3600L) / 60L
            val s = sec % 60L
            elapsedText = if (h > 0) {
                "%d:%02d:%02d".format(h, m, s)
            } else {
                "%02d:%02d".format(m, s)
            }
            delay(1000L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .focusRequester(rootFocus)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyUp) return@onPreviewKeyEvent false
                when (ev.key) {
                    Key.MediaPlayPause -> {
                        togglePlayPause()
                        true
                    }
                    Key.DirectionUp, Key.DirectionCenter, Key.Enter, Key.Menu -> {
                        if (!hudVisible && !pageControlsMode && activePicker == LivePlayerPicker.NONE) {
                            hudVisible = true
                            hudActivityTick++
                            true
                        } else {
                            hudActivityTick++
                            false
                        }
                    }
                    Key.DirectionLeft, Key.DirectionRight, Key.DirectionDown -> {
                        if (!hudVisible && !pageControlsMode && activePicker == LivePlayerPicker.NONE) {
                            // Keep underlying WebView from capturing stray D-pad presses while viewing
                            true
                        } else {
                            hudActivityTick++
                            false
                        }
                    }
                    else -> false
                }
            },
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            // Left: Official Provider Video WebView (transparent backing so Android 14 SurfaceControl video overlays show through)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(Color.Transparent),
            ) {
                if (native != null) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = false
                                keepScreenOn = true
                                isFocusable = false
                                isFocusableInTouchMode = false
                                forceHasOverlappingRendering(false)
                                nativePlayerView = this
                            }
                        },
                        update = {
                            it.player = native
                            nativePlayerView = it
                        },
                        onRelease = {
                            it.player = null
                            if (nativePlayerView === it) nativePlayerView = null
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else androidx.compose.runtime.key(twitchManifest) {
                    AndroidView(
                        factory = { ctx ->
                            val container = FrameLayout(ctx).apply {
                                setBackgroundColor(AndroidColor.TRANSPARENT)
                                forceHasOverlappingRendering(false)
                            }
                            var customFullscreenView: View? = null
                            var customViewCallback: WebChromeClient.CustomViewCallback? = null
                            val wv = WebView(ctx).apply {
                                setBackgroundColor(AndroidColor.TRANSPARENT)
                                isFocusable = false
                                isFocusableInTouchMode = false
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    mediaPlaybackRequiresUserGesture = false
                                    useWideViewPort = true
                                    loadWithOverviewMode = true
                                    allowFileAccess = false
                                    allowContentAccess = false
                                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                    userAgentString = DESKTOP_WEBVIEW_UA
                                }
                                webChromeClient = object : WebChromeClient() {
                                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                        if (view == null) return
                                        customFullscreenView?.let { container.removeView(it) }
                                        customFullscreenView = view
                                        customViewCallback = callback
                                        container.addView(
                                            view,
                                            FrameLayout.LayoutParams(
                                                ViewGroup.LayoutParams.MATCH_PARENT,
                                                ViewGroup.LayoutParams.MATCH_PARENT,
                                            ),
                                        )
                                    }

                                    override fun onHideCustomView() {
                                        customFullscreenView?.let { container.removeView(it) }
                                        customFullscreenView = null
                                        customViewCallback?.onCustomViewHidden()
                                        customViewCallback = null
                                    }
                                }
                                webViewClient = object : WebViewClient() {
                                    // Let the official embed resolve the channel. Hand its master
                                    // playlist to Media3 once, scoped to this playback session.
                                    override fun shouldInterceptRequest(
                                        view: WebView, request: WebResourceRequest,
                                    ): android.webkit.WebResourceResponse? {
                                        val url = request.url
                                        if (twitchManifest != null && !twitchManifest.isCompleted &&
                                            url.scheme == "https" &&
                                            url.host == "usher.ttvnw.net" &&
                                            url.path?.endsWith("/channel/hls/$twitchChannel.m3u8", ignoreCase = true) == true
                                        ) twitchManifest.complete(url.toString())
                                        return null
                                    }

                                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                        val scheme = request?.url?.scheme?.lowercase()
                                        return scheme != "https" && scheme != "http"
                                    }

                                    override fun onPageCommitVisible(view: WebView?, url: String?) {
                                        super.onPageCommitVisible(view, url)
                                        val host = runCatching { Uri.parse(url.orEmpty()).host.orEmpty() }.getOrDefault("")
                                        if (host == "kick.com" && kickPlayerScript.isNotBlank()) {
                                            view?.evaluateJavascript(kickPlayerScript, null)
                                        }
                                        if (host == "player.twitch.tv" || host == "www.twitch.tv") {
                                            // Seed Twitch's official source-quality preference before player JS boots
                                            view?.evaluateJavascript(
                                                "try{localStorage.setItem('video-quality',JSON.stringify({default:'chunked'}));}catch(e){}",
                                                null,
                                            )
                                        }
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        loading = false
                                        val host = runCatching { Uri.parse(url.orEmpty()).host.orEmpty() }.getOrDefault("")
                                        if (kickPlayerScript.isNotBlank() &&
                                            host in setOf("kick.com", "www.twitch.tv", "player.twitch.tv", "www.youtube.com")
                                        ) {
                                            view?.evaluateJavascript(kickPlayerScript, null)
                                        }
                                        if (host == "www.youtube.com") {
                                            // Nudge autoplay in case WebView loaded the embed paused
                                            view?.evaluateJavascript(
                                                "setTimeout(()=>{const v=document.querySelector('video');if(v&&v.paused){v.play().catch(()=>{});}},600);",
                                                null,
                                            )
                                        }
                                        // Re-enforce persistent mute across reloads & provider swaps
                                        applyPersistentMuteToWebView(view, isMuted)
                                    }
                                }
                            }
                            container.addView(
                                wv,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                ),
                            )
                            webViewRef = wv
                            container
                        },
                        update = { _ ->
                            webViewRef?.settings?.blockNetworkImage = session.videoPlatform == "kick" && !pageControlsMode
                            webViewRef?.isFocusable = pageControlsMode
                            webViewRef?.isFocusableInTouchMode = pageControlsMode
                        },
                        onRelease = { container ->
                            val wv = webViewRef
                            container.removeAllViews()
                            wv?.let { view ->
                                runCatching {
                                    view.evaluateJavascript(
                                        "if(window.__andromedaMuteGuard){clearInterval(window.__andromedaMuteGuard);window.__andromedaMuteGuard=null;}",
                                        null,
                                    )
                                }
                                view.webChromeClient = null
                                view.webViewClient = WebViewClient()
                                view.stopLoading()
                                view.loadUrl("about:blank")
                                view.clearHistory()
                                view.onPause()
                                view.removeAllViews()
                                view.destroy()
                            }
                            webViewRef = null
                            trimAndroidTvImageMemory(appContext, trimAll = false)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                if (loading) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        WiseBatCubeLoader(size = 44.dp)
                    }
                }

                // Top Header Bar (matches Mac & Windows movie-style LIVE header)
                androidx.compose.animation.AnimatedVisibility(
                    visible = hudVisible || pageControlsMode,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color(0xC8000000), Color.Transparent),
                                ),
                            )
                            .padding(start = 48.dp, end = 48.dp, top = 27.dp, bottom = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        FocusableSurface(
                            onClick = onExit,
                            shape = CircleShape,
                            containerColor = Color(0xE6000000),
                            focusedContainerColor = accent.primary,
                            scaleOnFocus = 1.08f,
                            modifier = Modifier
                                .size(36.dp)
                                .border(1.dp, Color(0x38FFFFFF), CircleShape)
                                .onFocusChanged { if (it.isFocused) focusedControlLabel = strings.backBtn },
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = AndromedaIcons.BackArrow,
                                    contentDescription = strings.backBtn,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = streamTitle,
                                color = Color.White,
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = channelSubline,
                                color = Color(0xFFBEBEBE),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (pageControlsMode) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(accent.primary)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = if (fr) "Contrôles de page actifs · Retour pour quitter" else "Page Controls Active · Press Back to Exit",
                                    color = accent.onPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }

                // Transient status notice (AlertToast design)
                statusNotice?.let { notice ->
                    val (title, description) = remember(notice) { splitAlertToastMessage(notice) }
                    val variant = remember(notice) { inferAlertToastVariant(notice) }
                    AlertToastCard(
                        variant = variant,
                        title = title,
                        description = description,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 74.dp, start = 24.dp, end = 24.dp)
                            .widthIn(min = 240.dp, max = 420.dp),
                    )
                }

                // Bottom Full-Width Cinema Control Bar (matches Mac & Windows .cinema-hud)
                androidx.compose.animation.AnimatedVisibility(
                    visible = hudVisible && !pageControlsMode,
                    enter = fadeIn() + slideInVertically { it / 2 },
                    exit = fadeOut() + slideOutVertically { it / 2 },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(start = 48.dp, end = 48.dp, bottom = 27.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        // Subtle floating tooltip label for the currently focused icon button
                        focusedControlLabel?.let { tip ->
                            Box(
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xDC121217))
                                    .border(1.dp, Color(0xFF282830), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = tip,
                                    color = Color(0xFFE4E4EB),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xE0101116))
                                .border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(18.dp))
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            // Left: Primary circular white Play/Pause + clickable crimson LIVE / DIRECT pill + Mute
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(11.dp),
                            ) {
                                HudCircleButton(
                                    icon = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    label = if (isPaused) (if (fr) "Lire" else "Play") else "Pause",
                                    primary = true,
                                    active = false,
                                    onFocused = { focusedControlLabel = it },
                                    modifier = Modifier.focusRequester(playButtonFocus),
                                    onClick = { togglePlayPause() },
                                )
                                if (isLiveNow) {
                                    FocusableSurface(
                                        onClick = {
                                            reloadNonce++
                                            hudActivityTick++
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        containerColor = Color(0xFFE50914),
                                        focusedContainerColor = Color.White,
                                        scaleOnFocus = 1.06f,
                                        modifier = Modifier.onFocusChanged { if (it.isFocused) focusedControlLabel = strings.playerBackToLive },
                                    ) { highlighted ->
                                        Row(
                                            modifier = Modifier.height(25.dp).padding(horizontal = 11.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(if (highlighted) Color(0xFFE50914) else Color.White),
                                            )
                                            Text(
                                                text = strings.playerLiveBadge,
                                                color = if (highlighted) CouchColors.BgVoid else Color.White,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                            )
                                        }
                                    }
                                }
                                HudCircleButton(
                                    icon = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                    label = if (isMuted) (if (fr) "Réactiver le son" else "Unmute") else (if (fr) "Couper le son" else "Mute"),
                                    active = isMuted,
                                    onFocused = { focusedControlLabel = it },
                                    onClick = { toggleMute() },
                                )
                            }

                            // Right: Identical transparent icon-only utility buttons matching the VOD base bar
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (session.videoPlatform == "youtube" && youtubeStreams.size > 1) {
                                    HudCircleButton(
                                        icon = Icons.Rounded.GridView,
                                        label = if (fr) "Changer de flux (${youtubeStreams.size})" else "Switch stream (${youtubeStreams.size})",
                                        active = activePicker == LivePlayerPicker.YOUTUBE_STREAMS,
                                        onFocused = { focusedControlLabel = it },
                                        onClick = {
                                            activePicker = LivePlayerPicker.YOUTUBE_STREAMS
                                            hudActivityTick++
                                        },
                                    )
                                }
                                HudCircleButton(
                                    icon = Icons.Rounded.HighQuality,
                                    label = if (fr) "Qualité" else "Quality",
                                    active = activePicker == LivePlayerPicker.QUALITY,
                                    onFocused = { focusedControlLabel = it },
                                    onClick = { requestQualities(null) },
                                )
                                HudCircleButton(
                                    icon = Icons.Rounded.Dns,
                                    label = "${strings.playerSources}: ${LiveCreatorsModel.platformDisplayName(session.videoPlatform)}",
                                    active = activePicker == LivePlayerPicker.VIDEO_SOURCE,
                                    onFocused = { focusedControlLabel = it },
                                    onClick = {
                                        activePicker = LivePlayerPicker.VIDEO_SOURCE
                                        hudActivityTick++
                                    },
                                )
                                HudCircleButton(
                                    icon = Icons.AutoMirrored.Rounded.Chat,
                                    label = if (sidebarVisible) (if (fr) "Masquer le chat" else "Hide chat") else (if (fr) "Afficher le chat" else "Show chat"),
                                    active = sidebarVisible,
                                    onFocused = { focusedControlLabel = it },
                                    onClick = {
                                        sidebarVisible = !sidebarVisible
                                        onSidebarVisibilityChanged(sidebarVisible)
                                        hudActivityTick++
                                    },
                                )
                                HudCircleButton(
                                    icon = Icons.Rounded.Refresh,
                                    label = if (fr) "Recharger" else "Reload",
                                    active = false,
                                    onFocused = { focusedControlLabel = it },
                                    onClick = {
                                        reloadNonce++
                                        hudActivityTick++
                                    },
                                )
                                HudCircleButton(
                                    icon = Icons.Rounded.TouchApp,
                                    label = if (fr) "Contrôles de page" else "Page controls",
                                    active = pageControlsMode,
                                    onFocused = { focusedControlLabel = it },
                                    onClick = {
                                        useWeb = true
                                        pageControlsMode = true
                                        hudVisible = false
                                        webViewRef?.isFocusable = true
                                        webViewRef?.isFocusableInTouchMode = true
                                        webViewRef?.requestFocus()
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Right: Collapsible Live Chat Sidebar (pure OLED black, native Compose across Twitch/YouTube/Kick)
            if (sidebarVisible) {
                LiveChatSidebar(
                    chatPlatform = session.chatPlatform,
                    availablePlatforms = availablePlatforms,
                    twitchChatClient = twitchChatClient,
                    youtubeChatClient = youtubeChatClient,
                    kickChatClient = kickChatClient,
                    viewersText = viewersText,
                    onOpenChatSourcePicker = {
                        if (availablePlatforms.size > 1) {
                            activePicker = LivePlayerPicker.CHAT_SOURCE
                        }
                    },
                    modifier = Modifier
                        .width(284.dp)
                        .fillMaxHeight(),
                )
            }
        }

        // Picker Modals (Quality / Video Source / Chat Source / Simultaneous YouTube Broadcasts)
        when (activePicker) {
            LivePlayerPicker.QUALITY -> {
                TvDialogWrapper(onDismissRequest = { activePicker = LivePlayerPicker.NONE }) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        modifier = Modifier
                            .widthIn(min = 320.dp, max = 420.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF0E0E10))
                            .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(18.dp))
                            .padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = if (fr) "Qualité vidéo" else "Video Quality",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        if (qualityLoading) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(vertical = 12.dp),
                            ) {
                                WiseBatCubeLoader(size = 24.dp)
                                Text(
                                    text = if (fr) "Lecture des qualités disponibles…" else "Loading available qualities…",
                                    color = CouchColors.TextSecondary,
                                    fontSize = 14.sp,
                                )
                            }
                        } else {
                            qualityOptions.forEach { opt ->
                                PickerOptionRow(
                                    title = opt.label,
                                    selected = opt.selected,
                                    onClick = {
                                        activePicker = LivePlayerPicker.NONE
                                        requestQualities(opt.value)
                                    },
                                )
                            }
                        }
                    }
                    }
                }
            }

            LivePlayerPicker.VIDEO_SOURCE -> {
                TvDialogWrapper(onDismissRequest = { activePicker = LivePlayerPicker.NONE }) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        modifier = Modifier
                            .widthIn(min = 320.dp, max = 420.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF0E0E10))
                            .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(18.dp))
                            .padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = strings.playerSources,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        availablePlatforms.forEach { p ->
                            val isLiveOnP = session.status?.platforms?.get(p)?.isLive == true
                            val suffix = if (isLiveOnP) " · ${strings.playerLiveBadge}" else ""
                            PickerOptionRow(
                                title = LiveCreatorsModel.platformDisplayName(p) + suffix,
                                selected = p == session.videoPlatform,
                                onClick = {
                                    activePicker = LivePlayerPicker.NONE
                                    onSwitchVideoPlatform(p)
                                },
                            )
                        }
                        if (session.videoPlatform == "youtube" && youtubeStreams.size > 1) {
                            Spacer(Modifier.height(4.dp))
                            TvActionButton(
                                label = if (fr) "Changer de flux (${youtubeStreams.size})" else "Switch stream (${youtubeStreams.size})",
                                onClick = { activePicker = LivePlayerPicker.YOUTUBE_STREAMS },
                            )
                        }
                        if (availablePlatforms.size > 1 && sidebarVisible) {
                            Spacer(Modifier.height(4.dp))
                            TvActionButton(
                                label = if (fr) "Changer la source du chat (${LiveCreatorsModel.platformDisplayName(session.chatPlatform)})" else "Switch Chat Source (${LiveCreatorsModel.platformDisplayName(session.chatPlatform)})",
                                onClick = { activePicker = LivePlayerPicker.CHAT_SOURCE },
                            )
                        }
                        if (availablePlatforms.size <= 1) {
                            Spacer(Modifier.height(4.dp))
                            TvActionButton(
                                label = if (fr) "Recharger le flux" else "Reload stream",
                                onClick = {
                                    activePicker = LivePlayerPicker.NONE
                                    reloadNonce++
                                },
                            )
                        }
                    }
                    }
                }
            }

            LivePlayerPicker.CHAT_SOURCE -> {
                TvDialogWrapper(onDismissRequest = { activePicker = LivePlayerPicker.NONE }) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        modifier = Modifier
                            .widthIn(min = 320.dp, max = 420.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF0E0E10))
                            .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(18.dp))
                            .padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = if (fr) "Source du chat" else "Chat Source",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        availablePlatforms.forEach { p ->
                            PickerOptionRow(
                                title = LiveCreatorsModel.platformDisplayName(p),
                                selected = p == session.chatPlatform,
                                onClick = {
                                    activePicker = LivePlayerPicker.NONE
                                    onSwitchChatPlatform(p)
                                },
                            )
                        }
                    }
                    }
                }
            }

            LivePlayerPicker.YOUTUBE_STREAMS -> {
                TvDialogWrapper(onDismissRequest = { activePicker = LivePlayerPicker.NONE }) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        modifier = Modifier
                            .widthIn(min = 380.dp, max = 560.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF0E0E10))
                            .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(18.dp))
                            .padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = if (fr) "Diffusions en direct" else "Live Broadcasts",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        youtubeStreams.forEach { stream ->
                            PickerOptionRow(
                                title = stream.title,
                                selected = stream.videoId == effectiveYoutubeVideoId,
                                onClick = {
                                    activePicker = LivePlayerPicker.NONE
                                    onSwitchYoutubeStream(stream)
                                },
                            )
                        }
                    }
                    }
                }
            }

            LivePlayerPicker.NONE -> Unit
        }
    }
}

@Composable
private fun HudCircleButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    primary: Boolean = false,
    onFocused: (String) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAndromedaAccent.current
    val size = 34.dp
    val bg = when {
        primary -> Color.White
        active -> accent.primary.copy(alpha = 0.16f)
        else -> Color.Transparent
    }
    val focusedBg = when {
        primary -> accent.primary
        else -> Color.White
    }
    FocusableSurface(
        onClick = onClick,
        modifier = modifier
            .size(size)
            .onFocusChanged { if (it.isFocused) onFocused(label) },
        shape = CircleShape,
        containerColor = bg,
        focusedContainerColor = focusedBg,
        scaleOnFocus = 1.08f,
    ) { highlighted ->
        val iconTint = when {
            primary -> if (highlighted && accent.primary != Color.White) Color.White else CouchColors.BgVoid
            highlighted -> CouchColors.BgVoid
            active -> accent.primary
            else -> Color(0xE6FFFFFF)
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(if (primary) 19.dp else 18.dp),
            )
        }
    }
}

@Composable
private fun PickerOptionRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val accent = LocalAndromedaAccent.current
    FocusableSurface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        containerColor = if (selected) accent.primary.copy(alpha = 0.22f) else Color(0xFF1A1A1D),
        focusedContainerColor = accent.primary,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                Spacer(Modifier.width(10.dp))
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun LiveChatSidebar(
    chatPlatform: String,
    availablePlatforms: List<String>,
    twitchChatClient: TwitchChatClient,
    youtubeChatClient: YouTubeChatClient,
    kickChatClient: KickChatClient,
    viewersText: String,
    onOpenChatSourcePicker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val fr = strings.isFrench
    val feed = when (chatPlatform) {
        "youtube" -> youtubeChatClient.messages
        "kick" -> kickChatClient.messages
        else -> twitchChatClient.messages
    }
    // StateFlow retains the latest history while this collector sleeps. Batch
    // redraws without delaying the socket or queueing individual animations.
    var messages by remember(feed) { mutableStateOf(feed.value) }
    LaunchedEffect(feed) {
        feed.collect { history ->
            messages = history
            if (history.isNotEmpty()) delay(750L)
        }
    }
    val connected by when (chatPlatform) {
        "youtube" -> youtubeChatClient.connected.collectAsState()
        "kick" -> kickChatClient.connected.collectAsState()
        else -> twitchChatClient.connected.collectAsState()
    }
    val unavailable by when (chatPlatform) {
        "youtube" -> youtubeChatClient.unavailable.collectAsState()
        "kick" -> kickChatClient.unavailable.collectAsState()
        else -> remember { kotlinx.coroutines.flow.MutableStateFlow(false) }.collectAsState()
    }
    val listState = rememberLazyListState()
    LaunchedEffect(messages.lastOrNull()?.id, feed) {
        if (messages.isNotEmpty()) listState.scrollToItem(messages.lastIndex)
    }

    Column(
        modifier = modifier
            .background(Color(0xFF08080A))
            .border(width = 1.dp, color = Color(0xFF1D1D20)),
    ) {
        // Pure OLED black chat header matching Mac & Windows .chat-head
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF111113))
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Chat · ${LiveCreatorsModel.platformDisplayName(chatPlatform)}",
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (viewersText.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Group,
                            contentDescription = null,
                            tint = Color(0xFFF3B1BF),
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = viewersText,
                            color = Color(0xFFF3B1BF),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
                if (availablePlatforms.size > 1) {
                    FocusableSurface(
                        onClick = onOpenChatSourcePicker,
                        shape = CircleShape,
                        containerColor = Color(0xFF222226),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = if (fr) "Source du chat" else "Switch chat source",
                            tint = Color.White,
                            modifier = Modifier.padding(6.dp).size(14.dp),
                        )
                    }
                }
            }
        }

        if (messages.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                val platformName = LiveCreatorsModel.platformDisplayName(chatPlatform)
                Text(
                    text = when {
                        unavailable -> if (fr) "Chat $platformName indisponible pour ce flux." else "$platformName chat unavailable for this stream."
                        connected -> if (fr) "En attente de messages…" else "Waiting for messages…"
                        else -> if (fr) "Connexion au chat $platformName…" else "Connecting to $platformName chat…"
                    },
                    color = CouchColors.TextMuted,
                    fontSize = 12.5.sp,
                )
            }
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(messages, key = { it.id }) { msg ->
                    TwitchChatMessageRow(msg)
                }
            }
        }
    }
}

@Composable
private fun TwitchChatMessageRow(msg: TwitchChatMessage) {
    val inlineContent = remember(msg.id) {
        val map = LinkedHashMap<String, InlineTextContent>()
        msg.segments.forEachIndexed { idx, seg ->
            if (seg is ChatSegment.Emote) {
                val key = "e_$idx"
                map[key] = InlineTextContent(
                    placeholder = Placeholder(
                        width = 32.sp,
                        height = 28.sp,
                        placeholderVerticalAlign = PlaceholderVerticalAlign.Center,
                    ),
                ) {
                    AsyncImage(
                        model = seg.url,
                        contentDescription = seg.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        map
    }
    val annotated = remember(msg.id) {
        buildAnnotatedString {
            withStyle(SpanStyle(color = msg.authorColor, fontWeight = FontWeight.Bold)) {
                append(msg.author)
            }
            withStyle(SpanStyle(color = Color(0xFF9AA3B5))) {
                append(": ")
            }
            msg.segments.forEachIndexed { idx, seg ->
                when (seg) {
                    is ChatSegment.Text -> withStyle(SpanStyle(color = Color(0xFFECEFF5))) {
                        append(seg.value)
                    }
                    is ChatSegment.Emote -> appendInlineContent("e_$idx", "[${seg.name}]")
                }
            }
        }
    }
    Text(
        text = annotated,
        inlineContent = inlineContent,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
        modifier = Modifier.fillMaxWidth(),
    )
}

private fun buildPlaybackUrl(
    platform: String,
    source: LiveSource?,
    youtubeVideoId: String?,
): String? {
    if (source == null) return null
    return when (platform) {
        "twitch" -> source.channel?.let {
            "https://player.twitch.tv/?channel=${Uri.encode(it)}&parent=localhost&autoplay=true&muted=false"
        }
        "kick" -> source.channel?.let {
            "https://kick.com/${Uri.encode(it)}"
        }
        "youtube" -> {
            val vid = youtubeVideoId ?: source.video
            if (!vid.isNullOrBlank()) {
                "https://www.youtube.com/embed/${Uri.encode(vid)}?autoplay=1&playsinline=1&controls=1&rel=0&modestbranding=1&iv_load_policy=3&fs=0&enablejsapi=1&origin=https%3A%2F%2Flocalhost"
            } else {
                LiveCreatorsModel.sourceUrl(source)
            }
        }
        else -> null
    }
}
