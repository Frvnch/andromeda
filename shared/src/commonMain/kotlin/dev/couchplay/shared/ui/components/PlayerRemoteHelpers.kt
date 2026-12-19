package dev.couchplay.shared.ui.components

import dev.couchplay.shared.platform.currentTimeMillis
import kotlin.math.abs

/**
 * Stable identifiers for every interactive Video Player HUD control so submenu close/select
 * always restores focus to the exact trigger button that opened the submenu.
 */
enum class PlayerHudControlId(val tag: String) {
    SEEKBAR("seekbar"),
    REPLAY_10("replay-10"),
    PLAY_PAUSE("play-pause"),
    FORWARD_10("forward-10"),
    LIVE_JUMP("live-jump"),
    SUBTITLES("subtitles"),
    AUDIO("audio"),
    SPEED("speed"),
    QUALITY("quality"),
    SERVERS("servers"),
    EPISODES("episodes"),
    WATCH_PARTY("watch-party"),
    EXIT("exit"),
}

enum class PlayerHudFocusAction {
    NONE,
    FOCUS_PLAY_PAUSE,
    FOCUS_SEEKBAR,
    RESTORE_SUBMENU_TRIGGER,
    FOCUS_ROOT,
}

/**
 * Deterministic focus transition resolver for the Video Player HUD.
 * Ensures Play/Pause ONLY receives default focus when the HUD transitions from hidden -> visible
 * (or initial mount with no submenu), and NEVER when returning from a submenu or when the stream
 * source / playback state recomposes.
 */
fun resolvePlayerHudFocusAction(
    wasHudVisible: Boolean,
    hudVisible: Boolean,
    wasSubmenuOpen: Boolean,
    submenuOpen: Boolean,
    autoPlayVisible: Boolean,
    focusSeekbarOnHudOpen: Boolean,
    isLiveStream: Boolean,
): PlayerHudFocusAction {
    if (submenuOpen || autoPlayVisible) return PlayerHudFocusAction.NONE
    if (!hudVisible) {
        return if (wasHudVisible || wasSubmenuOpen) {
            PlayerHudFocusAction.FOCUS_ROOT
        } else {
            PlayerHudFocusAction.NONE
        }
    }
    if (wasSubmenuOpen) {
        return PlayerHudFocusAction.RESTORE_SUBMENU_TRIGGER
    }
    if (!wasHudVisible) {
        return if (focusSeekbarOnHudOpen && !isLiveStream) {
            PlayerHudFocusAction.FOCUS_SEEKBAR
        } else {
            PlayerHudFocusAction.FOCUS_PLAY_PAUSE
        }
    }
    return PlayerHudFocusAction.NONE
}

data class AcceleratedSeekStep(
    val stepDeltaMs: Long,
    val cumulativeDeltaMs: Long,
    val badgeLabel: String,
)

/**
 * TV remote accelerated seek calculator for Left/Right taps & held scrub.
 * - Single/double tap: ±10s
 * - Sustained hold (3..5 repeats): ±30s
 * - Fast scrub (6..9 repeats): ±60s
 * - Rapid scrub (10+ repeats): ±120s
 * Resets automatically on direction change or after [resetGapMs] of inactivity.
 */
class PlayerSeekAccelerator(
    private val resetGapMs: Long = 750L,
) {
    private var lastDirection: Int = 0
    private var lastPressMs: Long = 0L
    private var repeatCount: Int = 0
    private var cumulativeDeltaMs: Long = 0L

    fun nextStep(
        direction: Int,
        nowMs: Long = currentTimeMillis(),
    ): AcceleratedSeekStep {
        val dir = if (direction >= 0) 1 else -1
        if (dir != lastDirection || lastPressMs == 0L || (nowMs - lastPressMs) > resetGapMs) {
            lastDirection = dir
            repeatCount = 1
            cumulativeDeltaMs = 0L
        } else {
            repeatCount++
        }
        lastPressMs = nowMs

        val stepMs = when {
            repeatCount <= 2 -> 10_000L
            repeatCount <= 5 -> 30_000L
            repeatCount <= 9 -> 60_000L
            else -> 120_000L
        }
        val signedStep = dir * stepMs
        cumulativeDeltaMs += signedStep
        return AcceleratedSeekStep(
            stepDeltaMs = signedStep,
            cumulativeDeltaMs = cumulativeDeltaMs,
            badgeLabel = formatDeltaLabel(cumulativeDeltaMs),
        )
    }

    fun reset() {
        lastDirection = 0
        lastPressMs = 0L
        repeatCount = 0
        cumulativeDeltaMs = 0L
    }

    companion object {
        fun formatDeltaLabel(deltaMs: Long): String {
            val sign = if (deltaMs >= 0L) "+" else "-"
            val totalSec = abs(deltaMs) / 1000L
            val mins = totalSec / 60L
            val secs = totalSec % 60L
            return when {
                mins == 0L -> "$sign${secs}s"
                secs == 0L -> "$sign${mins}m"
                else -> "$sign${mins}m ${secs}s"
            }
        }
    }
}
