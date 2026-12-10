package dev.couchplay.shared.platform

import android.content.Context
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView

@Composable
actual fun rememberPlatformImeController(): PlatformImeController {
    val view = LocalView.current
    val softwareKeyboard = LocalSoftwareKeyboardController.current
    return remember(view, softwareKeyboard) {
        object : PlatformImeController {
            override fun showSoftKeyboard() {
                runCatching {
                    view.isFocusable = true
                    view.isFocusableInTouchMode = true
                    if (!view.hasFocus()) {
                        view.requestFocus()
                    }
                    softwareKeyboard?.show()
                    val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                    if (imm != null) {
                        val shown = imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
                        if (!shown) {
                            view.post {
                                runCatching {
                                    if (!view.hasFocus()) view.requestFocus()
                                    softwareKeyboard?.show()
                                    if (!imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)) {
                                        @Suppress("DEPRECATION")
                                        imm.showSoftInput(view, InputMethodManager.SHOW_FORCED)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            override fun hideSoftKeyboard() {
                runCatching {
                    softwareKeyboard?.hide()
                    val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                    imm?.hideSoftInputFromWindow(view.windowToken, 0)
                }
            }
        }
    }
}
