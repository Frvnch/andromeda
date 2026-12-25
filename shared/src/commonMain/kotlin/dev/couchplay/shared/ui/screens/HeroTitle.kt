package dev.couchplay.shared.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.PlatformContext
import coil3.BitmapImage
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.platform.heroBitmap
import dev.couchplay.shared.ui.components.LocalIsTvDevice
import dev.couchplay.shared.ui.components.buildOptimizedImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// Providers use different amounts of transparent padding. Keep the original
// pixels and aspect ratio and draw only the visible part of the cached bitmap.
internal fun visibleLogoBounds(pixels: IntArray, width: Int, height: Int): IntRect? {
    var left = width
    var top = height
    var right = -1
    var bottom = -1
    for (i in pixels.indices) {
        if (pixels[i] ushr 24 < 12) continue
        val x = i % width
        val y = i / width
        left = minOf(left, x)
        top = minOf(top, y)
        right = maxOf(right, x)
        bottom = maxOf(bottom, y)
    }
    if (right < left) return null
    return IntRect(left, top, right + 1, bottom + 1)
}

internal data class TitleArt(val bitmap: ImageBitmap, val bounds: IntRect)

// Accessed on the Compose UI thread. Only the pixel scan runs on a worker.
// Keep the visible, incoming and recently opened logos warm on low-memory TVs.
private val preparedTitles = LinkedHashMap<String, TitleArt>()
private val titleLoads = mutableMapOf<String, Mutex>()

internal suspend fun prepareHeroTitle(context: PlatformContext, url: String?, isTv: Boolean): TitleArt? {
    if (url.isNullOrBlank()) return null
    preparedTitles[url]?.let { return it }
    // The backdrop and the title can request the first slide simultaneously.
    val lock = titleLoads.getOrPut(url) { Mutex() }
    return try {
        lock.withLock { preparedTitles[url] ?: decodeTitle(context, url, isTv) }
    } finally {
        if (!lock.isLocked && titleLoads[url] === lock) titleLoads.remove(url)
    }
}

internal fun clearPreparedHeroTitles() {
    preparedTitles.clear()
}

private suspend fun decodeTitle(context: PlatformContext, url: String, isTv: Boolean): TitleArt? {
    val targetW = 800
    val targetH = 260
    val request = buildOptimizedImageRequest(context, url, targetW, targetH, isTv)
        .newBuilder().size(targetW, targetH).build()
    val image = SingletonImageLoader.get(context).execute(request).image as? BitmapImage ?: return null
    val art = withContext(Dispatchers.Default) {
        val bitmap = image.heroBitmap()
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.readPixels(pixels)
        visibleLogoBounds(pixels, bitmap.width, bitmap.height)?.let { TitleArt(bitmap, it) }
    } ?: return null
    preparedTitles[url] = art
    while (preparedTitles.size > (if (isTv) 3 else 4)) preparedTitles.remove(preparedTitles.keys.first())
    return art
}

@Composable
internal fun HeroTitle(item: MediaItem, loadingMetadata: Boolean = false) {
    val context = LocalPlatformContext.current
    val isTv = LocalIsTvDevice.current
    val url = item.logoUrl
    var artwork by remember(url) { mutableStateOf(url?.let { preparedTitles[it] }) }
    var pending by remember(item.id, url) { mutableStateOf(artwork == null) }
    LaunchedEffect(item.id, url, isTv, context, loadingMetadata) {
        if (url.isNullOrBlank()) {
            if (loadingMetadata) kotlinx.coroutines.delay(1800L)
        } else if (artwork == null) {
            artwork = kotlinx.coroutines.withTimeoutOrNull(4500L) { prepareHeroTitle(context, url, isTv) }
        }
        pending = false
    }
    BoxWithConstraints {
        val art = artwork
        // Reserve space for the complete synopsis and playback controls on short screens.
        val heightLimit = minOf(214.dp, maxHeight * 0.49f)
        if (art != null) {
            val bounds = art.bounds
            val ratio = bounds.width.toFloat() / bounds.height
            // Equalize visible area for typical wordmarks. Very wide or tall
            // marks stop at the available edge without stretching or cropping.
            val height = minOf(heightLimit, maxWidth / ratio, kotlin.math.sqrt(90000f / ratio).dp)
            val painter = remember(art) {
                BitmapPainter(art.bitmap, IntOffset(bounds.left, bounds.top), IntSize(bounds.width, bounds.height))
            }
            Image(painter, item.title, Modifier.size(height * ratio, height))
        } else if (pending && (loadingMetadata || !url.isNullOrBlank())) {
            Spacer(Modifier.height(minOf(heightLimit, 140.dp)))
        } else {
            val measurer = rememberTextMeasurer()
            val limitPx = with(androidx.compose.ui.platform.LocalDensity.current) { heightLimit.roundToPx() }
            val base = MaterialTheme.typography.displaySmall
            val style = remember(item.title, constraints, base, measurer) {
                (74 downTo 22 step 2).map { base.copy(fontSize = it.sp, lineHeight = (it * 1.1f).sp) }
                    .firstOrNull { style ->
                        measurer.measure(item.title, style, constraints = constraints).size.height <= limitPx
                    } ?: base.copy(fontSize = 22.sp, lineHeight = 25.sp)
            }
            Text(item.title, style = style)
        }
    }
}
