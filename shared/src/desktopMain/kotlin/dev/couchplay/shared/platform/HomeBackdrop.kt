package dev.couchplay.shared.platform

import androidx.compose.runtime.Composable
import coil3.request.ImageRequest
import androidx.compose.ui.graphics.asComposeImageBitmap

private val IS_MAC_OS: Boolean by lazy {
    System.getProperty("os.name").orEmpty().contains("Mac", ignoreCase = true)
}

@Composable
internal actual fun homeBackdropWidthPx(): Int = if (IS_MAC_OS) 2560 else 1920

internal actual fun configureBackdropColor(builder: ImageRequest.Builder) = Unit

internal actual fun coil3.BitmapImage.heroBitmap(): androidx.compose.ui.graphics.ImageBitmap = bitmap.asComposeImageBitmap()
