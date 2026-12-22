package dev.couchplay.shared.platform

import androidx.compose.ui.graphics.ImageBitmap
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.roundToInt

// Android's one-step sampling loses fine lettering on small TV wordmarks.
// Average intermediate pixels before the final fit, keeping source assets untouched.
internal actual fun serviceLogoBitmap(source: ImageBitmap, width: Int, height: Int): ImageBitmap {
    val ratio = minOf(width.toFloat() / source.width, height.toFloat() / source.height)
    if (ratio >= 1f) return source
    val w = (source.width * ratio).roundToInt().coerceAtLeast(1)
    val h = (source.height * ratio).roundToInt().coerceAtLeast(1)
    var bitmap = source.asAndroidBitmap()
    while (bitmap.width > w * 2 && bitmap.height > h * 2) {
        bitmap = Bitmap.createScaledBitmap(bitmap, bitmap.width / 2, bitmap.height / 2, true)
    }
    return Bitmap.createScaledBitmap(bitmap, w, h, true).asImageBitmap()
}
