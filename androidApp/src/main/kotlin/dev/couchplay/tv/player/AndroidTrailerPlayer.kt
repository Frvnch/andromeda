package dev.couchplay.tv.player

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.couchplay.shared.ui.components.TvIconCircleButton
import dev.couchplay.shared.ui.components.WiseBatCubeLoader
import dev.couchplay.shared.ui.components.liquidGlassSurface

/**
 * In-App Trailer Player for Chromecast / Android TV (plays inline with zero external browser launch).
 * Uses the 3D WiseBatCubeLoader strictly while loading the video viewer.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AndroidTrailerPlayer(
    youtubeId: String,
    title: String,
    onExit: () -> Unit,
) {
    var loading by remember(youtubeId) { mutableStateOf(true) }
    val safeId = youtubeId.filter { it.isLetterOrDigit() || it == '_' || it == '-' }
    val html = """
        <!doctype html>
        <html>
        <head><meta name="viewport" content="width=device-width,initial-scale=1">
        <style>html,body{margin:0;padding:0;width:100%;height:100%;background:#000;overflow:hidden}
        iframe{width:100%;height:100%;border:0}</style></head>
        <body>
        <iframe src="https://www.youtube-nocookie.com/embed/$safeId?autoplay=1&rel=0&modestbranding=1&playsinline=1"
          allow="autoplay; encrypted-media; fullscreen" allowfullscreen></iframe>
        </body></html>
    """.trimIndent()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    setBackgroundColor(AndroidColor.BLACK)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            loading = false
                        }
                    }
                    webChromeClient = WebChromeClient()
                    loadDataWithBaseURL("https://www.youtube-nocookie.com", html, "text/html", "utf-8", null)
                }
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

        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 28.dp, top = 20.dp)
                .liquidGlassSurface(RoundedCornerShape(22.dp), Color(0xCC11131B))
                .padding(start = 6.dp, end = 16.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val trailerStrings = dev.couchplay.shared.ui.i18n.LocalAppStrings.current
            TvIconCircleButton(
                icon = Icons.Rounded.ArrowBackIosNew,
                contentDescription = trailerStrings.backBtn,
                sizeDp = 34,
                onClick = onExit,
            )
            Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
        }
    }
}
