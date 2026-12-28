package dev.couchplay.shared.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager

@Composable
internal fun Modifier.desktopTvArrowNavigation(enabled: Boolean): Modifier {
    if (!enabled) return this
    val focusManager = LocalFocusManager.current

    // Handle arrows after focused controls have had a chance to use them.
    return onKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown ||
            event.isAltPressed || event.isCtrlPressed || event.isMetaPressed || event.isShiftPressed
        ) {
            return@onKeyEvent false
        }
        val direction = when (event.key) {
            Key.DirectionUp -> FocusDirection.Up
            Key.DirectionDown -> FocusDirection.Down
            Key.DirectionLeft -> FocusDirection.Left
            Key.DirectionRight -> FocusDirection.Right
            else -> return@onKeyEvent false
        }
        focusManager.moveFocus(direction)
    }
}
