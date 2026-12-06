package dev.couchplay.shared.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopScrollAxisLockTest {
    @Test
    fun verticalSwipeLocksVerticalAndBlocksInterleavedHorizontalJitter() {
        val lock = DesktopScrollAxisLock(enabled = true)

        // Vertical event establishes VERTICAL lock
        val (axis1, block1) = lock.classifyAndShouldBlock(dx = 0f, dy = 2.4f, nowMs = 1000L)
        assertEquals(LockedScrollAxis.VERTICAL, axis1)
        assertFalse(block1)

        // Separate macOS horizontal jitter event 4ms later MUST be blocked so LazyRow never slides
        val (axis2, block2) = lock.classifyAndShouldBlock(dx = 0.6f, dy = 0f, nowMs = 1004L)
        assertEquals(LockedScrollAxis.VERTICAL, axis2)
        assertTrue(block2)

        // Next vertical event continues flowing freely
        val (axis3, block3) = lock.classifyAndShouldBlock(dx = 0f, dy = 3.1f, nowMs = 1010L)
        assertEquals(LockedScrollAxis.VERTICAL, axis3)
        assertFalse(block3)
    }

    @Test
    fun horizontalSwipeLocksHorizontalAndBlocksInterleavedVerticalJump() {
        val lock = DesktopScrollAxisLock(enabled = true)

        // Horizontal event establishes HORIZONTAL lock
        val (axis1, block1) = lock.classifyAndShouldBlock(dx = 2.5f, dy = 0f, nowMs = 2000L)
        assertEquals(LockedScrollAxis.HORIZONTAL, axis1)
        assertFalse(block1)

        // Stray vertical drift 5ms later MUST be blocked so Shows grid never scrolls up/down
        val (axis2, block2) = lock.classifyAndShouldBlock(dx = 0f, dy = -0.8f, nowMs = 2005L)
        assertEquals(LockedScrollAxis.HORIZONTAL, axis2)
        assertTrue(block2)

        // After 220ms pause, a new vertical gesture unlocks and flows vertically
        val (axis3, block3) = lock.classifyAndShouldBlock(dx = 0f, dy = 2.0f, nowMs = 2225L)
        assertEquals(LockedScrollAxis.VERTICAL, axis3)
        assertFalse(block3)
    }
}
