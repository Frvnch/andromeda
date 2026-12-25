package dev.couchplay.shared.platform

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import coil3.request.ImageRequest
import coil3.request.allowRgb565

@Composable
internal actual fun homeBackdropWidthPx(): Int {
    val configuration = LocalConfiguration.current
    val windowWidth = with(LocalDensity.current) { configuration.screenWidthDp.dp.roundToPx() }
    return windowWidth.coerceIn(1280, 1920)
}

internal actual fun configureBackdropColor(builder: ImageRequest.Builder) {
    builder.allowRgb565(false)
}

internal actual fun coil3.BitmapImage.heroBitmap(): androidx.compose.ui.graphics.ImageBitmap {
    // Hardware-backed bitmaps cannot be read via readPixels(); copy to ARGB_8888 software bitmap only when scanning logo bounds.
    val readable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) {
        bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: bitmap
    } else {
        bitmap
    }
    return readable.asImageBitmap()
}
