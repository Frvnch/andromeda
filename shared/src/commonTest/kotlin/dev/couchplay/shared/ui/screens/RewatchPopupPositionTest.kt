package dev.couchplay.shared.ui.screens

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.test.Test
import kotlin.test.assertEquals

class RewatchPopupPositionTest {
    private val window = IntSize(1000, 700)

    @Test
    fun movieAndTrailingEpisodeCountersOpenOnTheAvailableSide() {
        val panel = IntSize(146, 92)
        assertEquals(IntOffset(367, 274), rewatchPopupPosition(
            IntRect(300, 300, 360, 340), window, panel, LayoutDirection.Ltr, 7,
        ))
        assertEquals(IntOffset(747, 274), rewatchPopupPosition(
            IntRect(900, 300, 960, 340), window, panel, LayoutDirection.Ltr, 7,
        ))
    }

    @Test
    fun calendarStaysWithinTheLowerWindowEdge() {
        assertEquals(IntOffset(613, 433), rewatchPopupPosition(
            IntRect(900, 650, 960, 690), window, IntSize(280, 260), LayoutDirection.Ltr, 7,
        ))
    }
}
