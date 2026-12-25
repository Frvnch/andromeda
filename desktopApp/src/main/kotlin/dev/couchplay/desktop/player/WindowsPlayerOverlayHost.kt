package dev.couchplay.desktop.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.awt.ComposeDialog
import androidx.compose.ui.input.key.KeyEvent as ComposeKeyEvent
import java.awt.Canvas
import java.awt.Component
import java.awt.Cursor
import java.awt.Dialog
import java.awt.Frame
import java.awt.Window
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.awt.event.WindowStateListener
import javax.swing.RootPaneContainer
import javax.swing.SwingUtilities
import javax.swing.WindowConstants

/**
 * Owned, undecorated, per-pixel transparent floating HUD window for Windows (and Linux) that
 * floats directly over the heavyweight `libmpv` `Canvas` HWND without ever resizing, shifting,
 * or squeezing the video surface.
 *
 * Architecture:
 * - Uses `ComposeDialog(owner = hostWindow, ModalityType.MODELESS)` with `isUndecorated = true`
 *   and `isTransparent = true` (Skiko Direct3D12 DirectComposition per-pixel alpha on Windows,
 *   with automatic `WindowsSoftwareRedrawer` layered-window fallback).
 * - Synced strictly to the video `Canvas` screen bounds (`locationOnScreen` + `size`) so it never
 *   covers the native Windows titlebar or resize borders in windowed mode, and snaps cleanly to
 *   `100% x 100%` of the monitor in borderless fullscreen.
 * - Marked `WS_EX_TOOLWINDOW` so it never creates a second Taskbar or Alt+Tab entry.
 * - Hidden (`isVisible = false`) whenever the HUD has fully faded out and no loader/popover/error
 *   is showing, allowing Windows DWM to engage zero-overhead Independent Flip / MPO directly on
 *   `libmpv`'s D3D11 swapchain during steady-state playback.
 */
@OptIn(ExperimentalComposeUiApi::class)
internal class WindowsPlayerOverlayHost(
    private val hostWindow: Window,
    private val fullscreenController: WindowsFullscreenController,
    compositionLocalContext: CompositionLocalContext,
    anchorProvider: () -> Component?,
    onPreviewKeyEvent: (ComposeKeyEvent) -> Boolean,
    content: @Composable () -> Unit,
) {
    private var anchorProviderRef: (() -> Component?)? = anchorProvider
    private var dialog: ComposeDialog? = null
    private var attachedCanvas: Canvas? = null
    private var canvasListener: ComponentAdapter? = null

    @Volatile
    private var disposed: Boolean = false
    private var desiredVisible: Boolean = true
    private var hostIconified: Boolean = ((hostWindow as? Frame)?.extendedState ?: 0) and Frame.ICONIFIED != 0
    private var toolWindowStyled: Boolean = false

    private val hostComponentListener = object : ComponentAdapter() {
        override fun componentMoved(e: ComponentEvent?) {
            syncBounds(bringToFront = false)
        }

        override fun componentResized(e: ComponentEvent?) {
            syncBounds(bringToFront = false)
        }

        override fun componentShown(e: ComponentEvent?) {
            if (desiredVisible && !hostIconified) {
                syncBounds(bringToFront = true)
                showDialogInternal()
            }
        }

        override fun componentHidden(e: ComponentEvent?) {
            hideDialogInternal()
        }
    }

    private val hostWindowListener = object : WindowAdapter() {
        override fun windowIconified(e: WindowEvent?) {
            hostIconified = true
            hideDialogInternal()
        }

        override fun windowDeiconified(e: WindowEvent?) {
            hostIconified = false
            if (desiredVisible) {
                SwingUtilities.invokeLater {
                    if (!disposed && desiredVisible && !hostIconified) {
                        syncBounds(bringToFront = true)
                        showDialogInternal()
                    }
                }
            }
        }

        override fun windowActivated(e: WindowEvent?) {
            if (desiredVisible && !hostIconified) {
                syncBounds(bringToFront = true)
            }
        }

        override fun windowClosing(e: WindowEvent?) {
            hideDialogInternal()
        }
    }

    private val hostWindowStateListener = WindowStateListener { ev ->
        val nowIconified = (ev.newState and Frame.ICONIFIED) != 0
        hostIconified = nowIconified
        if (nowIconified) {
            hideDialogInternal()
        } else {
            SwingUtilities.invokeLater {
                if (!disposed && desiredVisible && !hostIconified) {
                    syncBounds(bringToFront = true)
                    showDialogInternal()
                }
            }
        }
    }

    init {
        onEdt {
            if (disposed) return@onEdt
            val overlay = ComposeDialog(
                owner = hostWindow,
                modalityType = Dialog.ModalityType.MODELESS,
                graphicsConfiguration = hostWindow.graphicsConfiguration,
            ).apply {
                isUndecorated = true
                isResizable = false
                defaultCloseOperation = WindowConstants.DO_NOTHING_ON_CLOSE
                isAutoRequestFocus = false
                runCatching { isTransparent = true }
                this.compositionLocalContext = compositionLocalContext
                setContent(
                    onPreviewKeyEvent = onPreviewKeyEvent,
                    content = { content() },
                )
            }
            dialog = overlay

            hostWindow.addComponentListener(hostComponentListener)
            hostWindow.addWindowListener(hostWindowListener)
            hostWindow.addWindowStateListener(hostWindowStateListener)

            syncBounds(bringToFront = false)
            if (desiredVisible && !hostIconified && hostWindow.isShowing) {
                showDialogInternal()
            }
        }
    }

    fun attachCanvas(canvas: Canvas) {
        onEdt {
            if (disposed) return@onEdt
            if (attachedCanvas === canvas) {
                syncBounds(bringToFront = false)
                return@onEdt
            }
            detachCanvasListenerLocked()
            val listener = object : ComponentAdapter() {
                override fun componentMoved(e: ComponentEvent?) {
                    syncBounds(bringToFront = false)
                }

                override fun componentResized(e: ComponentEvent?) {
                    syncBounds(bringToFront = false)
                }

                override fun componentShown(e: ComponentEvent?) {
                    syncBounds(bringToFront = true)
                }
            }
            attachedCanvas = canvas
            canvasListener = listener
            canvas.addComponentListener(listener)
            syncBounds(bringToFront = true)
        }
    }

    fun setOverlayVisible(visible: Boolean) {
        onEdt {
            if (disposed) return@onEdt
            desiredVisible = visible
            if (visible && !hostIconified && hostWindow.isShowing) {
                syncBounds(bringToFront = true)
                showDialogInternal()
            } else {
                hideDialogInternal()
            }
        }
    }

    fun syncBounds(bringToFront: Boolean = false) {
        onEdt {
            if (disposed) return@onEdt
            val overlay = dialog ?: return@onEdt
            val anchor = resolveAnchorComponent() ?: return@onEdt
            val loc = runCatching { anchor.locationOnScreen }.getOrNull() ?: return@onEdt
            val w = anchor.width.coerceAtLeast(1)
            val h = anchor.height.coerceAtLeast(1)
            if (overlay.x != loc.x || overlay.y != loc.y || overlay.width != w || overlay.height != h) {
                overlay.setBounds(loc.x, loc.y, w, h)
            }
            if (bringToFront && overlay.isVisible) {
                fullscreenController.ensureOverlayAboveHost(overlay)
            }
        }
    }

    fun setCursor(cursor: Cursor) {
        onEdt {
            if (disposed) return@onEdt
            runCatching { dialog?.cursor = cursor }
        }
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        anchorProviderRef = null
        onEdt {
            runCatching { hostWindow.removeComponentListener(hostComponentListener) }
            runCatching { hostWindow.removeWindowListener(hostWindowListener) }
            runCatching { hostWindow.removeWindowStateListener(hostWindowStateListener) }
            detachCanvasListenerLocked()
            val overlay = dialog
            dialog = null
            if (overlay != null) {
                runCatching { overlay.cursor = Cursor.getDefaultCursor() }
                runCatching { overlay.isVisible = false }
                runCatching { overlay.setContent {} }
                runCatching { overlay.dispose() }
            }
        }
    }

    private fun detachCanvasListenerLocked() {
        val c = attachedCanvas
        val l = canvasListener
        if (c != null && l != null) {
            runCatching { c.removeComponentListener(l) }
        }
        attachedCanvas = null
        canvasListener = null
    }

    private fun resolveAnchorComponent(): Component? {
        val provided = anchorProviderRef?.invoke()
        if (provided != null && provided.isShowing && provided.width > 0 && provided.height > 0) {
            return provided
        }
        val contentPane = (hostWindow as? RootPaneContainer)?.contentPane
        if (contentPane != null && contentPane.isShowing && contentPane.width > 0 && contentPane.height > 0) {
            return contentPane
        }
        return hostWindow.takeIf { it.isShowing && it.width > 0 && it.height > 0 }
    }

    private fun showDialogInternal() {
        val overlay = dialog ?: return
        if (!overlay.isVisible) {
            overlay.isVisible = true
        }
        if (!toolWindowStyled && overlay.isDisplayable) {
            toolWindowStyled = true
            fullscreenController.configureOverlayToolWindow(overlay)
        }
        fullscreenController.ensureOverlayAboveHost(overlay)
    }

    private fun hideDialogInternal() {
        val overlay = dialog ?: return
        if (overlay.isVisible) {
            overlay.isVisible = false
        }
    }

    private inline fun onEdt(crossinline block: () -> Unit) {
        if (SwingUtilities.isEventDispatchThread()) {
            block()
        } else {
            SwingUtilities.invokeLater { block() }
        }
    }
}
