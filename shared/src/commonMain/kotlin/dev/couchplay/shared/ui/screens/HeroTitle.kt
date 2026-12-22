package dev.couchplay.shared.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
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
import coil3.BitmapImage
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.platform.heroBitmap
import dev.couchplay.shared.ui.components.LocalIsTvDevice
import dev.couchplay.shared.ui.components.buildOptimizedImageRequest
import kotlinx.coroutines.Dispatchers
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

private data class TitleArt(val bitmap: ImageBitmap, val bounds: IntRect)

@Composable
internal fun HeroTitle(item: MediaItem) {
    val context = LocalPlatformContext.current
    val isTv = LocalIsTvDevice.current
    val url = item.logoUrl
    var artwork by remember(url) { mutableStateOf<TitleArt?>(null) }
    LaunchedEffect(url, isTv, context) {
        if (url.isNullOrBlank()) return@LaunchedEffect
        val request = buildOptimizedImageRequest(context, url, 1200, 400, isTv)
        val image = SingletonImageLoader.get(context).execute(request).image as? BitmapImage
            ?: return@LaunchedEffect
        artwork = withContext(Dispatchers.Default) {
            val bitmap = image.heroBitmap()
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.readPixels(pixels)
            visibleLogoBounds(pixels, bitmap.width, bitmap.height)?.let { TitleArt(bitmap, it) }
        }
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
