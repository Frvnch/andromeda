package dev.couchplay.shared.platform

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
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
    val sourceAndroid = source.asAndroidBitmap()
    var bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && sourceAndroid.config == Bitmap.Config.HARDWARE) {
        sourceAndroid.copy(Bitmap.Config.ARGB_8888, false) ?: return source
    } else {
        sourceAndroid
    }
    while (bitmap.width > w * 2 && bitmap.height > h * 2) {
        val next = Bitmap.createScaledBitmap(bitmap, bitmap.width / 2, bitmap.height / 2, true)
        if (bitmap !== sourceAndroid && next !== bitmap) bitmap.recycle()
        bitmap = next
    }
    val finalBmp = Bitmap.createScaledBitmap(bitmap, w, h, true)
    if (bitmap !== sourceAndroid && finalBmp !== bitmap) bitmap.recycle()
    return finalBmp.asImageBitmap()
}
