package dev.couchplay.shared.platform

import androidx.compose.runtime.Composable
import coil3.request.ImageRequest

@Composable
internal actual fun homeBackdropWidthPx(): Int = 1920

internal actual fun configureBackdropColor(builder: ImageRequest.Builder) = Unit
