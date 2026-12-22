package dev.couchplay.shared.platform

import androidx.compose.runtime.Composable
import coil3.request.ImageRequest
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import coil3.request.allowRgb565

@Composable
internal actual fun homeBackdropWidthPx(): Int {
    val configuration = LocalConfiguration.current
    val windowWidth = with(LocalDensity.current) { configuration.screenWidthDp.dp.roundToPx() }
    return windowWidth.coerceIn(1920, 3840)
}

internal actual fun configureBackdropColor(builder: ImageRequest.Builder) {
    builder.allowRgb565(false)
}

internal actual fun coil3.BitmapImage.heroBitmap(): androidx.compose.ui.graphics.ImageBitmap = bitmap.asImageBitmap()
