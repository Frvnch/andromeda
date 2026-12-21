package dev.couchplay.shared.platform

import androidx.compose.runtime.Composable
import coil3.request.ImageRequest

@Composable
internal expect fun homeBackdropWidthPx(): Int

internal expect fun configureBackdropColor(builder: ImageRequest.Builder)
