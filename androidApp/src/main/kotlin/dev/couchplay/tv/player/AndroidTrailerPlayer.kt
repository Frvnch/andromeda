package dev.couchplay.tv.player

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.couchplay.shared.platform.trimAndroidTvImageMemory
import dev.couchplay.shared.ui.components.AndromedaIcons
import dev.couchplay.shared.ui.components.LocalFocusTrapRegistry
import dev.couchplay.shared.ui.components.OverlayTrapEntry
import dev.couchplay.shared.ui.components.TvIconCircleButton
import dev.couchplay.shared.ui.components.WiseBatCubeLoader
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import kotlinx.coroutines.delay

/**
 * In-App Trailer Player for Chromecast / Android TV.
 * Uses the exact same YouTube embed WebView pipeline proven working in [AndroidLivePlayer]
 * (native Android Chrome UA without `; wv`, `Referer: https://localhost/`, transparent
 * backing for Android 14 SurfaceControl overlays, lifecycle handling, and D-pad Play/Pause).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AndroidTrailerPlayer(
    youtubeId: String,
    @Suppress("UNUSED_PARAMETER") title: String,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val focusTrapRegistry = LocalFocusTrapRegistry.current

    var loading by remember(youtubeId) { mutableStateOf(true) }
    var isPaused by remember(youtubeId) { mutableStateOf(false) }
    var feedbackVisible by remember(youtubeId) { mutableStateOf(false) }
    var webViewRef by remember(youtubeId) { mutableStateOf<WebView?>(null) }
    val rootFocus = remember { FocusRequester() }
    val backFocus = remember { FocusRequester() }

    val safeId = remember(youtubeId) {
        youtubeId.filter { it.isLetterOrDigit() || it == '_' || it == '-' }
    }
    val embedUrl = remember(safeId) {
        "https://www.youtube.com/embed/${Uri.encode(safeId)}?autoplay=1&playsinline=1&controls=1&rel=0&modestbranding=1&iv_load_policy=3&fs=0&enablejsapi=1&origin=https%3A%2F%2Flocalhost"
    }

    val cleanAndroidUa = remember(context) {
        runCatching {
            WebSettings.getDefaultUserAgent(context)
                .replace("; wv)", ")")
                .replace("; wv;", ";")
        }.getOrDefault(
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36",
        )
    }

    fun togglePlayPause() {
        val wv = webViewRef ?: return
        val nextPaused = !isPaused
        isPaused = nextPaused
        feedbackVisible = true
        val jsAction = if (nextPaused) "v.pause()" else "v.play().catch(()=>{})"
        val postCmd = if (nextPaused) "pauseVideo" else "playVideo"
        wv.evaluateJavascript(
            """
            (() => {
              const v = document.querySelector('video');
              if (v) { $jsAction; }
              else { window.postMessage(JSON.stringify({event:'command',func:'$postCmd',args:[]}),'*'); }
            })()
            """.trimIndent(),
            null,
        )
    }

    LaunchedEffect(feedbackVisible) {
        if (feedbackVisible && !isPaused) {
            delay(950L)
            feedbackVisible = false
        }
    }

    LaunchedEffect(Unit) {
        delay(60L)
        runCatching { rootFocus.requestFocus() }
    }

    LaunchedEffect(embedUrl, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        loading = true
        isPaused = false
        wv.settings.userAgentString = cleanAndroidUa
        wv.loadUrl(embedUrl, mapOf("Referer" to "https://localhost/"))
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

    val trapId = remember { focusTrapRegistry.nextOverlayId("tv_trailer_player") }
    DisposableEffect(focusTrapRegistry, trapId) {
        focusTrapRegistry.pushOverlay(
            OverlayTrapEntry(
                id = trapId,
                dismissible = true,
                blocksAppRoot = false,
                onDismiss = onExit,
                onBackPressed = {
                    onExit()
                    true
                },
            ),
        )
        onDispose { focusTrapRegistry.popOverlay(trapId) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .focusRequester(rootFocus)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (ev.key) {
                    Key.DirectionCenter, Key.Enter, Key.MediaPlayPause -> {
                        if (ev.nativeKeyEvent.repeatCount == 0) {
                            togglePlayPause()
                        }
                        true
                    }
                    Key.MediaPause -> {
                        if (!isPaused) togglePlayPause()
                        true
                    }
                    Key.MediaPlay -> {
                        if (isPaused) togglePlayPause()
                        true
                    }
                    Key.DirectionUp, Key.DirectionLeft -> {
                        runCatching { backFocus.requestFocus() }
                        true
                    }
                    Key.DirectionDown, Key.DirectionRight -> {
                        runCatching { rootFocus.requestFocus() }
                        true
                    }
                    Key.Back, Key.Escape -> {
                        onExit()
                        true
                    }
                    else -> false
                }
            },
    ) {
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
                        userAgentString = cleanAndroidUa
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
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val scheme = request?.url?.scheme?.lowercase()
                            return scheme != "https" && scheme != "http"
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            loading = false
                            view?.evaluateJavascript(
                                "setTimeout(()=>{const v=document.querySelector('video');if(v&&v.paused){v.play().catch(()=>{});}},600);",
                                null,
                            )
                        }
                    }
                }
                container.tag = {
                    customViewCallback?.onCustomViewHidden()
                    customFullscreenView = null
                    customViewCallback = null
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
            onRelease = { container ->
                @Suppress("UNCHECKED_CAST")
                (container.tag as? () -> Unit)?.invoke()
                container.tag = null
                val wv = webViewRef
                container.removeAllViews()
                wv?.let { view ->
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
                trimAndroidTvImageMemory(context.applicationContext, trimAll = false)
            },
            modifier = Modifier.fillMaxSize(),
        )

        if (loading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                WiseBatCubeLoader(size = 46.dp)
            }
        }

        AnimatedVisibility(
            visible = feedbackVisible || isPaused,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Color(0xD9101116))
                    .border(1.dp, Color(0x38FFFFFF), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isPaused) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPaused) strings.playerPause else strings.playerPlay,
                    tint = Color.White,
                    modifier = Modifier.size(34.dp),
                )
            }
        }

        // Standard standalone rounded-cap Back button (no title pill)
        TvIconCircleButton(
            icon = AndromedaIcons.BackArrow,
            contentDescription = strings.backBtn,
            sizeDp = 38,
            onClick = onExit,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 48.dp, top = 27.dp)
                .focusRequester(backFocus),
        )
    }
}
