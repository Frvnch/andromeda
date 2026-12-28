package dev.couchplay.shared.ui

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import dev.couchplay.shared.ui.components.rememberTvGridColumnNavigator
import dev.couchplay.shared.ui.components.rememberTvGridItemFocusRequester
import dev.couchplay.shared.ui.components.tvGridColumnVerticalNav
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.scene.CanvasLayersComposeScene
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class DesktopTvArrowNavigationTest {
    @Test
    fun plainArrowsMoveFocusBetweenHeroActionsAndTheShelfOnlyInTvPreview() {
        val heroFocus = FocusRequester()
        var focused = ""
        var enabled = true
        CanvasLayersComposeScene(size = IntSize(400, 300)).use { scene ->
            fun showContent() {
                scene.setContent {
                    fun Modifier.trackFocus(label: String) = onFocusChanged {
                        if (it.isFocused) focused = label
                    }
                    LazyColumn(Modifier.fillMaxSize().desktopTvArrowNavigation(enabled)) {
                        item {
                            Row(Modifier.height(300.dp), verticalAlignment = Alignment.Bottom) {
                                Box(Modifier.size(100.dp).focusRequester(heroFocus).trackFocus("Play").focusable())
                                Box(Modifier.size(100.dp).trackFocus("Details").focusable())
                            }
                        }
                        item {
                            Row {
                                Box(Modifier.size(100.dp).trackFocus("First card").focusable())
                                Box(Modifier.size(100.dp).trackFocus("Second card").focusable())
                            }
                        }
                    }
                }
                scene.render(Canvas(ImageBitmap(400, 300)), 0L)
                assertTrue(heroFocus.requestFocus())
                assertEquals("Play", focused)
            }

            showContent()
            assertFalse(scene.sendKeyEvent(KeyEvent(Key.DirectionRight, KeyEventType.KeyUp)))
            assertFalse(scene.sendKeyEvent(KeyEvent(Key.DirectionRight, KeyEventType.KeyDown, isMetaPressed = true)))
            assertEquals("Play", focused)
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.DirectionRight, KeyEventType.KeyDown)))
            assertEquals("Details", focused)
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.DirectionDown, KeyEventType.KeyDown)))
            assertEquals("Second card", focused)
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.DirectionLeft, KeyEventType.KeyDown)))
            assertEquals("First card", focused)
            assertTrue(scene.sendKeyEvent(KeyEvent(Key.DirectionUp, KeyEventType.KeyDown)))
            assertEquals("Play", focused)

            enabled = false
            showContent()
            assertFalse(scene.sendKeyEvent(KeyEvent(Key.DirectionRight, KeyEventType.KeyDown)))
            assertEquals("Play", focused)
        }
    }

    @Test
    fun downAndUpFromThirdColumnInOffscreenLazyVerticalGridPreservesColumn() {
        val startFocus = FocusRequester()
        var focused = ""
        CanvasLayersComposeScene(size = IntSize(800, 200)).use { scene ->
            scene.setContent {
                val gridState = rememberLazyGridState()
                val gridNav = rememberTvGridColumnNavigator(gridState)
                fun Modifier.trackFocus(label: String) = onFocusChanged {
                    if (it.isFocused) focused = label
                }
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(5),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize().desktopTvArrowNavigation(true),
                ) {
                    items(20) { index ->
                        val row = index / 5
                        val col = index % 5
                        val req = rememberTvGridItemFocusRequester(
                            navigator = gridNav,
                            gridIndex = index,
                            externalRequester = if (row == 0 && col == 2) startFocus else null,
                        )
                        Box(
                            Modifier
                                .size(140.dp, 200.dp)
                                .tvGridColumnVerticalNav(
                                    enabled = true,
                                    navigator = gridNav,
                                    gridIndex = index,
                                    firstCardGridIndex = 0,
                                    cardCount = 20,
                                )
                                .focusRequester(req)
                                .trackFocus("g_r${row}_c${col}")
                                .focusable(),
                        )
                    }
                }
            }
            val canvas = Canvas(ImageBitmap(800, 200))
            scene.render(canvas, 0L)
            assertTrue(startFocus.requestFocus())
            assertEquals("g_r0_c2", focused)

            assertTrue(scene.sendKeyEvent(KeyEvent(Key.DirectionDown, KeyEventType.KeyDown)))
            scene.render(canvas, 16_000_000L)
            scene.render(canvas, 32_000_000L)
            assertEquals("g_r1_c2", focused)

            assertTrue(scene.sendKeyEvent(KeyEvent(Key.DirectionDown, KeyEventType.KeyDown)))
            scene.render(canvas, 48_000_000L)
            scene.render(canvas, 64_000_000L)
            assertEquals("g_r2_c2", focused)

            assertTrue(scene.sendKeyEvent(KeyEvent(Key.DirectionUp, KeyEventType.KeyDown)))
            scene.render(canvas, 80_000_000L)
            scene.render(canvas, 96_000_000L)
            assertEquals("g_r1_c2", focused)
        }
    }
}
