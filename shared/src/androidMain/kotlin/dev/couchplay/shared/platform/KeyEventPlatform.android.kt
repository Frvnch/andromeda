package dev.couchplay.shared.platform

import androidx.compose.ui.input.key.KeyEvent

actual fun KeyEvent.isRepeatedKeyDown(): Boolean = nativeKeyEvent.repeatCount > 0
