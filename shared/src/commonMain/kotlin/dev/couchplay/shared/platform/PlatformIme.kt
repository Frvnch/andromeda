package dev.couchplay.shared.platform

import androidx.compose.runtime.Composable

interface PlatformImeController {
    fun showSoftKeyboard()
    fun hideSoftKeyboard()
}

@Composable
expect fun rememberPlatformImeController(): PlatformImeController
