package dev.couchplay.shared.platform

import androidx.compose.runtime.Composable
import coil3.request.ImageRequest
import androidx.compose.ui.graphics.asComposeImageBitmap

@Composable
internal actual fun homeBackdropWidthPx(): Int = 1920

internal actual fun configureBackdropColor(builder: ImageRequest.Builder) = Unit

internal actual fun coil3.BitmapImage.heroBitmap(): androidx.compose.ui.graphics.ImageBitmap = bitmap.asComposeImageBitmap()
