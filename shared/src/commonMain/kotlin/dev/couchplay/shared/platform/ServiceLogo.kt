package dev.couchplay.shared.platform

import androidx.compose.ui.graphics.ImageBitmap

internal expect fun serviceLogoBitmap(source: ImageBitmap, width: Int, height: Int): ImageBitmap
