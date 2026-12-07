package dev.couchplay.shared.platform

import androidx.compose.ui.input.key.KeyEvent

/**
 * Returns true when a key event is an OS-generated auto-repeat of a key still being held down
 * (e.g., Android `KeyEvent.repeatCount > 0` while holding OK / DPAD_CENTER on a TV remote).
 */
expect fun KeyEvent.isRepeatedKeyDown(): Boolean
