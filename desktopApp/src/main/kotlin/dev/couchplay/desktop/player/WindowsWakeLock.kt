package dev.couchplay.desktop.player

import com.sun.jna.Native
import com.sun.jna.win32.StdCallLibrary
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities

/**
 * Prevents display sleep and screensaver activation on Windows during active video playback
 * using Win32 `kernel32.dll!SetThreadExecutionState`.
 *
 * `SetThreadExecutionState` is strictly per-thread, so all acquire/release calls are marshaled
 * onto the AWT Event Dispatch Thread (EDT) to guarantee the exact same thread always clears
 * the execution state when playback pauses, ends, errors, or closes.
 */
internal object WindowsWakeLock {
    private val isWindows: Boolean = System.getProperty("os.name").orEmpty().lowercase().contains("win")
    private val held = AtomicBoolean(false)

    private const val ES_CONTINUOUS = 0x80000000.toInt()
    private const val ES_SYSTEM_REQUIRED = 0x00000001
    private const val ES_DISPLAY_REQUIRED = 0x00000002

    private interface Kernel32 : StdCallLibrary {
        fun SetThreadExecutionState(esFlags: Int): Int

        companion object {
            val INSTANCE: Kernel32? by lazy {
                runCatching { Native.load("kernel32", Kernel32::class.java) }.getOrNull()
            }
        }
    }

    fun acquire() {
        if (!isWindows) return
        onEdt {
            if (held.compareAndSet(false, true)) {
                runCatching {
                    Kernel32.INSTANCE?.SetThreadExecutionState(
                        ES_CONTINUOUS or ES_DISPLAY_REQUIRED or ES_SYSTEM_REQUIRED,
                    )
                }.onFailure {
                    held.set(false)
                }
            }
        }
    }

    fun release() {
        if (!isWindows) return
        onEdt {
            if (held.compareAndSet(true, false)) {
                runCatching {
                    Kernel32.INSTANCE?.SetThreadExecutionState(ES_CONTINUOUS)
                }
            }
        }
    }

    fun setActive(active: Boolean) {
        if (active) acquire() else release()
    }

    private inline fun onEdt(crossinline block: () -> Unit) {
        if (SwingUtilities.isEventDispatchThread()) {
            block()
        } else {
            SwingUtilities.invokeLater { block() }
        }
    }
}
