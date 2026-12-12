package dev.couchplay.desktop.player

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.win32.StdCallLibrary
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.awt.event.KeyEvent
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.swing.SwingUtilities

/**
 * Windows hardware headphone / Bluetooth AVRCP & media-key bridge for Andromeda's embedded player.
 *
 * Captures media keys reliably across both:
 * 1. Win32 `RegisterHotKey` on a dedicated message-pump thread for `VK_MEDIA_PLAY_PAUSE (0xB3)`
 *    and `VK_MEDIA_STOP (0xB2)` so Bluetooth headphone buttons pause/resume/stop playback even when
 *    focus sits on the native libmpv HWND canvas or briefly outside the window.
 * 2. AWT `KeyboardFocusManager` `KeyEventDispatcher` fallback for focused media keys (`0xB3`, `0xB2`,
 *    `VK_PAUSE`) with a 180ms debounce so a single press can never double-toggle playback.
 *
 * Cleanly unregisters all hotkeys and stops its daemon thread when the video player closes.
 */
internal class WindowsMediaKeyBridge(
    private val onPlayPause: () -> Unit,
    private val onStop: () -> Unit,
) {
    private val disposed = AtomicBoolean(false)
    private val win32ThreadId = AtomicInteger(0)
    private val lastDispatchMs = AtomicLong(0L)
    private var hookThread: Thread? = null
    private var awtDispatcher: KeyEventDispatcher? = null

    private fun dispatchDebounced(action: () -> Unit) {
        val now = System.currentTimeMillis()
        val prev = lastDispatchMs.get()
        if (now - prev < 180L) return
        if (!lastDispatchMs.compareAndSet(prev, now)) return
        SwingUtilities.invokeLater {
            if (!disposed.get()) {
                action()
            }
        }
    }

    fun start() {
        if (disposed.get()) return

        // 1. AWT window-level dispatcher (works on Windows & Linux whenever Andromeda is focused)
        val dispatcher = KeyEventDispatcher { ev ->
            if (ev.id != KeyEvent.KEY_PRESSED) return@KeyEventDispatcher false
            val code = ev.keyCode
            val ext = ev.extendedKeyCode
            when {
                code == VK_MEDIA_PLAY_PAUSE || ext == VK_MEDIA_PLAY_PAUSE || code == KeyEvent.VK_PAUSE -> {
                    dispatchDebounced(onPlayPause)
                    true
                }
                code == VK_MEDIA_STOP || ext == VK_MEDIA_STOP -> {
                    dispatchDebounced(onStop)
                    true
                }
                else -> false
            }
        }
        awtDispatcher = dispatcher
        runCatching { KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(dispatcher) }

        // 2. Native Win32 RegisterHotKey pump on Windows for Bluetooth headphone AVRCP media buttons
        if (!isWindowsOs()) return
        val user32 = User32Media.instance ?: return
        val kernel32 = Kernel32Media.instance ?: return

        val readyLatch = CountDownLatch(1)
        val thread = Thread(
            {
                val tid = kernel32.GetCurrentThreadId()
                win32ThreadId.set(tid)
                val regPlayPause = runCatching {
                    user32.RegisterHotKey(null, HOTKEY_ID_PLAY_PAUSE, MOD_NOREPEAT, VK_MEDIA_PLAY_PAUSE)
                }.getOrDefault(false)
                val regStop = runCatching {
                    user32.RegisterHotKey(null, HOTKEY_ID_STOP, MOD_NOREPEAT, VK_MEDIA_STOP)
                }.getOrDefault(false)
                readyLatch.countDown()

                if (!regPlayPause && !regStop) return@Thread

                try {
                    val msg = WinMsg()
                    while (!disposed.get()) {
                        val rc = user32.GetMessageW(msg, null, 0, 0)
                        if (rc <= 0) break // 0 = WM_QUIT, -1 = error
                        if (msg.message == WM_HOTKEY) {
                            when (Pointer.nativeValue(msg.wParam).toInt()) {
                                HOTKEY_ID_PLAY_PAUSE -> dispatchDebounced(onPlayPause)
                                HOTKEY_ID_STOP -> dispatchDebounced(onStop)
                            }
                        }
                    }
                } catch (_: Throwable) {
                    // Clean shutdown
                } finally {
                    if (regPlayPause) runCatching { user32.UnregisterHotKey(null, HOTKEY_ID_PLAY_PAUSE) }
                    if (regStop) runCatching { user32.UnregisterHotKey(null, HOTKEY_ID_STOP) }
                    win32ThreadId.set(0)
                }
            },
            "AndromedaWinMediaKeys",
        ).apply {
            isDaemon = true
            start()
        }
        hookThread = thread
        runCatching { readyLatch.await(400L, TimeUnit.MILLISECONDS) }
    }

    fun dispose() {
        if (!disposed.compareAndSet(false, true)) return
        awtDispatcher?.let { disp ->
            runCatching { KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(disp) }
        }
        awtDispatcher = null

        val tid = win32ThreadId.get()
        if (tid != 0) {
            runCatching {
                User32Media.instance?.PostThreadMessageW(tid, WM_QUIT, null, null)
            }
        }
        hookThread?.interrupt()
        hookThread = null
    }

    @Structure.FieldOrder("hwnd", "message", "wParam", "lParam", "time", "ptX", "ptY")
    class WinMsg : Structure() {
        @JvmField var hwnd: Pointer? = null
        @JvmField var message: Int = 0
        @JvmField var wParam: Pointer? = null
        @JvmField var lParam: Pointer? = null
        @JvmField var time: Int = 0
        @JvmField var ptX: Int = 0
        @JvmField var ptY: Int = 0
    }

    private interface User32Media : StdCallLibrary {
        fun RegisterHotKey(hWnd: Pointer?, id: Int, fsModifiers: Int, vk: Int): Boolean
        fun UnregisterHotKey(hWnd: Pointer?, id: Int): Boolean
        fun GetMessageW(lpMsg: WinMsg, hWnd: Pointer?, wMsgFilterMin: Int, wMsgFilterMax: Int): Int
        fun PostThreadMessageW(idThread: Int, msg: Int, wParam: Pointer?, lParam: Pointer?): Boolean

        companion object {
            val instance: User32Media? by lazy {
                runCatching { Native.load("user32", User32Media::class.java) }.getOrNull()
            }
        }
    }

    private interface Kernel32Media : StdCallLibrary {
        fun GetCurrentThreadId(): Int

        companion object {
            val instance: Kernel32Media? by lazy {
                runCatching { Native.load("kernel32", Kernel32Media::class.java) }.getOrNull()
            }
        }
    }

    companion object {
        private const val WM_QUIT = 0x0012
        private const val WM_HOTKEY = 0x0312
        private const val MOD_NOREPEAT = 0x4000
        internal const val VK_MEDIA_STOP = 0xB2
        internal const val VK_MEDIA_PLAY_PAUSE = 0xB3
        private const val HOTKEY_ID_PLAY_PAUSE = 0x4101
        private const val HOTKEY_ID_STOP = 0x4102

        private fun isWindowsOs(): Boolean =
            System.getProperty("os.name").orEmpty().lowercase().contains("win")
    }
}
