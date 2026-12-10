package dev.couchplay.shared.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalSoftwareKeyboardController

@Composable
actual fun rememberPlatformImeController(): PlatformImeController {
    val softwareKeyboard = LocalSoftwareKeyboardController.current
    return remember(softwareKeyboard) {
        object : PlatformImeController {
            override fun showSoftKeyboard() {
                softwareKeyboard?.show()
            }

            override fun hideSoftKeyboard() {
                softwareKeyboard?.hide()
            }
        }
    }
}
