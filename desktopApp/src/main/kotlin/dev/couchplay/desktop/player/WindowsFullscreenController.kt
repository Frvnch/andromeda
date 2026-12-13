package dev.couchplay.desktop.player

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.win32.StdCallLibrary
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.Window
import javax.swing.SwingUtilities

/**
 * True edge-to-edge borderless fullscreen controller for Windows (Win32 `user32.dll`)
 * with clean multi-monitor support and safe fallback for Linux.
 *
 * Unlike `Frame.MAXIMIZED_BOTH` (which leaves the Windows titlebar and taskbar visible) or
 * Swing `setUndecorated(true)` (which requires disposing/recreating the native peer and
 * destroys embedded libmpv HWNDs), mutating `GWL_STYLE` / `GWL_EXSTYLE` + `SetWindowPos`
 * against the monitor's full `rcMonitor` rect keeps the ComposeWindow AND embedded video
 * `Canvas` HWND continuously alive with zero flicker and zero playback interruption.
 */
internal class WindowsFullscreenController(
    private val window: Window,
) {
    private val isWindows: Boolean = System.getProperty("os.name").orEmpty().lowercase().contains("win")

    @Volatile
    var isFullscreen: Boolean = false
        private set

    private var savedStyle: Int = 0
    private var savedExStyle: Int = 0
    private var savedPlacement: WindowPlacement? = null
    private var savedExtendedState: Int = Frame.NORMAL
    private var usedWin32Fullscreen: Boolean = false

    fun toggle(): Boolean = setFullscreen(!isFullscreen)

    fun setFullscreen(enable: Boolean): Boolean {
        if (enable == isFullscreen) return isFullscreen
        if (isWindows) {
            if (enable) {
                enterWin32Fullscreen()
            } else {
                exitWin32Fullscreen()
            }
        } else {
            setFallbackFullscreen(enable)
        }
        return isFullscreen
    }

    fun restoreIfNeeded() {
        if (isFullscreen) {
            setFullscreen(false)
        }
    }

    private fun enterWin32Fullscreen() {
        val ok = runCatching {
            val hwnd = Native.getComponentPointer(window) ?: return@runCatching false
            val user32 = User32Fs.INSTANCE ?: return@runCatching false

            val placement = WindowPlacement().apply { length = size() }
            if (!user32.GetWindowPlacement(hwnd, placement)) {
                return@runCatching false
            }
            val currentStyle = user32.GetWindowLongW(hwnd, GWL_STYLE)
            val currentExStyle = user32.GetWindowLongW(hwnd, GWL_EXSTYLE)
            val hMonitor = user32.MonitorFromWindow(hwnd, MONITOR_DEFAULTTONEAREST)
                ?: return@runCatching false
            val monitorInfo = MonitorInfo().apply { cbSize = size() }
            if (!user32.GetMonitorInfoW(hMonitor, monitorInfo)) {
                return@runCatching false
            }

            savedStyle = currentStyle
            savedExStyle = currentExStyle
            savedPlacement = placement
            savedExtendedState = (window as? Frame)?.extendedState ?: Frame.NORMAL

            val borderlessStyle = (currentStyle and WS_OVERLAPPEDWINDOW.inv()) or WS_POPUP
            val borderlessExStyle = currentExStyle and WS_EX_WINDOW_BORDERS.inv()

            user32.SetWindowLongW(hwnd, GWL_STYLE, borderlessStyle)
            user32.SetWindowLongW(hwnd, GWL_EXSTYLE, borderlessExStyle)

            val rc = monitorInfo.rcMonitor
            val width = (rc.right - rc.left).coerceAtLeast(320)
            val height = (rc.bottom - rc.top).coerceAtLeast(240)
            user32.SetWindowPos(
                hwnd,
                null, // HWND_TOP = (HWND)0
                rc.left,
                rc.top,
                width,
                height,
                SWP_NOOWNERZORDER or SWP_FRAMECHANGED or SWP_SHOWWINDOW,
            )
            usedWin32Fullscreen = true
            isFullscreen = true
            refreshWindowLayout()
            true
        }.getOrDefault(false)

        if (!ok) {
            setFallbackFullscreen(true)
        }
    }

    private fun exitWin32Fullscreen() {
        if (!usedWin32Fullscreen) {
            setFallbackFullscreen(false)
            return
        }
        val ok = runCatching {
            val hwnd = Native.getComponentPointer(window) ?: return@runCatching false
            val user32 = User32Fs.INSTANCE ?: return@runCatching false

            user32.SetWindowLongW(hwnd, GWL_STYLE, savedStyle)
            user32.SetWindowLongW(hwnd, GWL_EXSTYLE, savedExStyle)
            savedPlacement?.let { placement ->
                user32.SetWindowPlacement(hwnd, placement)
            }
            user32.SetWindowPos(
                hwnd,
                null,
                0,
                0,
                0,
                0,
                SWP_NOMOVE or SWP_NOSIZE or SWP_NOZORDER or SWP_NOOWNERZORDER or SWP_FRAMECHANGED,
            )
            usedWin32Fullscreen = false
            isFullscreen = false
            refreshWindowLayout()
            true
        }.getOrDefault(false)

        if (!ok) {
            usedWin32Fullscreen = false
            setFallbackFullscreen(false)
        }
    }

    private fun setFallbackFullscreen(enable: Boolean) {
        runCatching {
            val gd = window.graphicsConfiguration?.device
                ?: GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice
            if (gd.isFullScreenSupported) {
                gd.fullScreenWindow = if (enable) window else null
                isFullscreen = enable
                refreshWindowLayout()
                return
            }
        }
        val frame = window as? Frame
        if (frame != null) {
            if (enable) {
                savedExtendedState = frame.extendedState
                frame.extendedState = Frame.MAXIMIZED_BOTH
            } else {
                frame.extendedState = savedExtendedState
            }
        }
        isFullscreen = enable
        refreshWindowLayout()
    }

    /**
     * Marks an owned transparent overlay window as a Win32 tool window (`WS_EX_TOOLWINDOW`,
     * without `WS_EX_APPWINDOW`) so it never creates a duplicate taskbar entry or Alt-Tab icon.
     */
    fun configureOverlayToolWindow(overlayWindow: Window) {
        if (!isWindows) return
        runCatching {
            val hwnd = Native.getComponentPointer(overlayWindow) ?: return
            val user32 = User32Fs.INSTANCE ?: return
            val exStyle = user32.GetWindowLongW(hwnd, GWL_EXSTYLE)
            val updated = (exStyle or WS_EX_TOOLWINDOW) and WS_EX_APPWINDOW.inv()
            if (updated != exStyle) {
                user32.SetWindowLongW(hwnd, GWL_EXSTYLE, updated)
                user32.SetWindowPos(
                    hwnd,
                    null,
                    0,
                    0,
                    0,
                    0,
                    SWP_NOMOVE or SWP_NOSIZE or SWP_NOZORDER or SWP_NOOWNERZORDER or SWP_NOACTIVATE or SWP_FRAMECHANGED,
                )
            }
        }
    }

    /**
     * Ensures the owned transparent HUD overlay sits cleanly above the host video window
     * after fullscreen/window-style transitions without stealing activation or flashing.
     */
    fun ensureOverlayAboveHost(overlayWindow: Window) {
        if (!isWindows) {
            SwingUtilities.invokeLater { runCatching { overlayWindow.toFront() } }
            return
        }
        runCatching {
            val hwnd = Native.getComponentPointer(overlayWindow) ?: return
            val user32 = User32Fs.INSTANCE ?: return
            user32.SetWindowPos(
                hwnd,
                null, // HWND_TOP = (HWND)0
                0,
                0,
                0,
                0,
                SWP_NOMOVE or SWP_NOSIZE or SWP_NOOWNERZORDER or SWP_NOACTIVATE,
            )
        }
    }

    private fun refreshWindowLayout() {
        SwingUtilities.invokeLater {
            runCatching {
                window.revalidate()
                window.repaint()
            }
        }
    }

    @Structure.FieldOrder("left", "top", "right", "bottom")
    internal class WinRect : Structure() {
        @JvmField var left: Int = 0
        @JvmField var top: Int = 0
        @JvmField var right: Int = 0
        @JvmField var bottom: Int = 0
    }

    @Structure.FieldOrder("x", "y")
    internal class WinPoint : Structure() {
        @JvmField var x: Int = 0
        @JvmField var y: Int = 0
    }

    @Structure.FieldOrder(
        "length",
        "flags",
        "showCmd",
        "ptMinPosition",
        "ptMaxPosition",
        "rcNormalPosition",
    )
    internal class WindowPlacement : Structure() {
        @JvmField var length: Int = 0
        @JvmField var flags: Int = 0
        @JvmField var showCmd: Int = 0
        @JvmField var ptMinPosition: WinPoint = WinPoint()
        @JvmField var ptMaxPosition: WinPoint = WinPoint()
        @JvmField var rcNormalPosition: WinRect = WinRect()
    }

    @Structure.FieldOrder("cbSize", "rcMonitor", "rcWork", "dwFlags")
    internal class MonitorInfo : Structure() {
        @JvmField var cbSize: Int = 0
        @JvmField var rcMonitor: WinRect = WinRect()
        @JvmField var rcWork: WinRect = WinRect()
        @JvmField var dwFlags: Int = 0
    }

    private interface User32Fs : StdCallLibrary {
        fun GetWindowLongW(hWnd: Pointer, nIndex: Int): Int
        fun SetWindowLongW(hWnd: Pointer, nIndex: Int, dwNewLong: Int): Int
        fun GetWindowPlacement(hWnd: Pointer, lpwndpl: WindowPlacement): Boolean
        fun SetWindowPlacement(hWnd: Pointer, lpwndpl: WindowPlacement): Boolean
        fun MonitorFromWindow(hWnd: Pointer, dwFlags: Int): Pointer?
        fun GetMonitorInfoW(hMonitor: Pointer, lpmi: MonitorInfo): Boolean
        fun SetWindowPos(
            hWnd: Pointer,
            hWndInsertAfter: Pointer?,
            x: Int,
            y: Int,
            cx: Int,
            cy: Int,
            uFlags: Int,
        ): Boolean

        companion object {
            val INSTANCE: User32Fs? by lazy {
                runCatching { Native.load("user32", User32Fs::class.java) }.getOrNull()
            }
        }
    }

    companion object {
        private const val GWL_STYLE = -16
        private const val GWL_EXSTYLE = -20
        private const val WS_OVERLAPPEDWINDOW = 0x00CF0000
        private const val WS_POPUP = 0x80000000.toInt()
        private const val WS_EX_WINDOW_BORDERS = 0x00020301 // DLGMODALFRAME | WINDOWEDGE | CLIENTEDGE | STATICEDGE
        private const val WS_EX_TOOLWINDOW = 0x00000080
        private const val WS_EX_APPWINDOW = 0x00040000
        private const val MONITOR_DEFAULTTONEAREST = 2
        private const val SWP_NOSIZE = 0x0001
        private const val SWP_NOMOVE = 0x0002
        private const val SWP_NOZORDER = 0x0004
        private const val SWP_NOACTIVATE = 0x0010
        private const val SWP_FRAMECHANGED = 0x0020
        private const val SWP_SHOWWINDOW = 0x0040
        private const val SWP_NOOWNERZORDER = 0x0200
    }
}
