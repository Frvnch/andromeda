package dev.couchplay.desktop

import dev.couchplay.desktop.player.LiveMpvPlayer
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.model.LiveLibrary
import dev.couchplay.shared.model.UserProfile
import dev.couchplay.shared.ui.theme.AndromedaAccentPreset
import java.awt.Color
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Rectangle
import java.awt.Cursor
import java.awt.BasicStroke
import java.awt.RenderingHints
import javax.swing.JButton
import java.awt.geom.RoundRectangle2D
import java.awt.event.*
import java.awt.image.BufferedImage
import java.awt.image.DataBufferInt
import java.io.*
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.SecureRandom
import javax.swing.JPanel
import javax.swing.SwingUtilities
import kotlin.concurrent.thread

/** The helper owns the existing local Chromium profile. Only its pixels are
 * displayed here, in the same Swing hierarchy as the Compose navigation. */
internal class LiveCreatorsPane private constructor(private val executable: File) : JPanel() {
    var onLibrary: (LiveLibrary) -> Unit = {}
    private val isWindows = System.getProperty("os.name").orEmpty().lowercase().contains("win")
    private var profileKey: String? = null
    private var legacyEligible = false
    private var process: Process? = null
    private var writer: BufferedWriter? = null
    private var ipcServer: ServerSocket? = null
    private var ipcSocket: Socket? = null
    private val sendLock = Any()
    private val pendingMessages = ArrayList<String>()
    private var backgroundFrame: BufferedImage? = null
    private var backgroundWidth = 0
    private var backgroundHeight = 0
    private var video: BufferedImage? = null
    private var nativePlayer: LiveMpvPlayer? = null
    private var viewport = Rectangle()

    private fun stopNative() = synchronized(frames) {
        nativePlayer?.stop()
        nativePlayer = null
        video = null
        viewport = Rectangle()
    }

    private fun showNative(player: LiveMpvPlayer, image: BufferedImage, box: Rectangle) {
        synchronized(frames) {
            if (!active || nativePlayer !== player || viewport != box) return
            left = box.x
            top = box.y
            video = image
        }
        repaint(box.x,box.y,box.width,box.height)
    }

    private fun nativeCommand(id: Int, flags: Int, volume: Int, url: String) = synchronized(frames) {
        if (id == 0) {
            stopNative()
        } else if (url.isNotEmpty()) {
            nativePlayer?.stop()
            nativePlayer = LiveMpvPlayer(id,url,flags,volume,viewport,::showNative) { failedPlayer ->
                if (synchronized(frames) { active && nativePlayer === failedPlayer }) {
                    send("native-failed ${failedPlayer.id}")
                }
            }
            nativePlayer?.start()
        } else {
            nativePlayer?.takeIf { it.id == id }?.let {
                it.flags = flags
                it.volume = volume
            }
        }
    }
    private var left = 0
    private var top = 0
    private var fullscreen: (Boolean) -> Unit = {}
    @Volatile private var active = false
    private var failed = false
    private val frames = Any()

    // The controls stay fixed in the browser layout. Animate their last rendered
    // pixels over the video without resizing the provider or reloading its stream.
    private var bar = Rectangle()
    private var inCinema = false
    private var shown = false
    private var progress = 0.0
    private var startProgress = 0.0
    private var started = 0L
    private val idleShutdownTimer = javax.swing.Timer(10_000) {
        if (!active) close()
    }.apply { isRepeats = false }

    private val slide = javax.swing.Timer(15) {
        val t = ((System.nanoTime() - started) / 190_000_000.0).coerceIn(0.0, 1.0)
        val distance = (if (shown) 1.0 else 0.0) - startProgress
        progress = startProgress + distance * (1 - (1-t)*(1-t)*(1-t))
        repaint(bar.x,bar.y,bar.width,bar.height+20)
        if (t >= 1.0) (it.source as javax.swing.Timer).stop()
    }
    // This is a real Swing control above the stream. Its mouse events never
    // reach the provider, even if the user turns off the video input blocker.
    private val backButton = object : JButton("Back") {
        override fun paintComponent(g: Graphics) {
            val pen = g.create() as Graphics2D
            try {
                pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                pen.color = Color.BLACK
                pen.fillOval(0, 0, width, height)
                pen.color = Color(255, 255, 255, if (model.isRollover) 130 else 48)
                pen.drawOval(0, 0, width - 1, height - 1)
                pen.color = Color.WHITE
                pen.stroke = BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                pen.drawLine(11, 17, 23, 17)
                pen.drawLine(11, 17, 16, 12)
                pen.drawLine(11, 17, 16, 22)
            } finally {
                pen.dispose()
            }
        }
    }.apply {
        isVisible = false
        isFocusable = false
        isOpaque = false
        isBorderPainted = false
        isContentAreaFilled = false
        isRolloverEnabled = true
        cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        addActionListener { exitCinema() }
    }

    private var streamTitle = ""
    private var streamDetail = ""

    private fun paintHeader(g: Graphics, videoWidth: Int) {
        val x = backButton.x + backButton.width + 12
        val available = left + videoWidth - x - 24
        if (!backButton.isVisible ||
            streamTitle.isEmpty() || available < 40 || !g.hitClip(left, 0, videoWidth, 96)) return
        val pen = g.create() as Graphics2D
        try {
            pen.paint = java.awt.GradientPaint(0f, 0f, Color(0,0,0,190), 0f, 96f, Color(0,0,0,0))
            pen.fillRect(left, 0, videoWidth, 96)
            pen.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            fun line(value: String, size: Float, baseline: Int, color: Color) {
                pen.font = font.deriveFont(java.awt.Font.BOLD, size)
                pen.color = color
                val label = javax.swing.plaf.basic.BasicGraphicsUtils.getClippedString(this, pen.fontMetrics, value, available)
                pen.drawString(label, x, baseline)
            }
            line(streamTitle, 16f, 29, Color.WHITE)
            line(streamDetail, 12f, 46, Color(190,190,190))
        } finally {
            pen.dispose()
        }
    }

    private fun updateBackButton() {
        backButton.isVisible = active && inCinema && shown && !failed
    }

    private fun controls(x: Int, y: Int, w: Int, h: Int) {
        bar = Rectangle(x,y,kotlin.math.abs(w),kotlin.math.abs(h))
        if (w == 0) {
            slide.stop()
            shown = false
            progress = 0.0
        } else if (shown != (h > 0)) {
            shown = h > 0
            startProgress = progress
            started = System.nanoTime()
            slide.restart()
        }
        updateBackButton()
        repaint()
    }

    init {
        layout = null
        add(backButton)
        // Movement over the native arrow does not reach the parent pane.
        backButton.addMouseMotionListener(object : MouseMotionAdapter() {
            override fun mouseMoved(e: MouseEvent) = send("activity")
        })
        background = Color(0, 0, 0)
        isFocusable = true
        focusTraversalKeysEnabled = false
        addComponentListener(object : ComponentAdapter() {
            override fun componentResized(e: ComponentEvent) = resizeSurface()
        })
        // Moving between Retina and standard displays can leave the pane size unchanged.
        addPropertyChangeListener("graphicsConfiguration") { resizeSurface() }
        val mouse = object : MouseAdapter() {
            override fun mousePressed(e: MouseEvent) {
                requestFocusInWindow()
                pointer("mouseDown", e)
            }
            override fun mouseReleased(e: MouseEvent) = pointer("mouseUp", e)
            override fun mouseMoved(e: MouseEvent) = pointer("mouseMove", e)
            override fun mouseDragged(e: MouseEvent) = mouseMoved(e)
            override fun mouseWheelMoved(e: MouseWheelEvent) =
                send("wheel ${e.x} ${e.y} ${(-e.preciseWheelRotation * 42).toInt()}")
        }
        addMouseListener(mouse)
        addMouseMotionListener(mouse)
        addMouseWheelListener(mouse)
        addKeyListener(object : KeyAdapter() {
            override fun keyPressed(e: KeyEvent) {
                if ((e.isMetaDown || e.isControlDown) && e.keyCode == KeyEvent.VK_V) {
                    send("paste")
                    return
                }
                val code = when (e.keyCode) {
                    KeyEvent.VK_ENTER -> "Enter"
                    KeyEvent.VK_ESCAPE -> "Escape"
                    KeyEvent.VK_SPACE -> "Space"
                    KeyEvent.VK_TAB -> "Tab"
                    KeyEvent.VK_BACK_SPACE -> "Backspace"
                    KeyEvent.VK_DELETE -> "Delete"
                    KeyEvent.VK_UP -> "Up"
                    KeyEvent.VK_DOWN -> "Down"
                    KeyEvent.VK_LEFT -> "Left"
                    KeyEvent.VK_RIGHT -> "Right"
                    else -> null
                }
                if (code != null) send("key $code ${e.isShiftDown}")
                else if (!e.isControlDown && !e.isMetaDown && e.keyChar != KeyEvent.CHAR_UNDEFINED)
                    send("char ${e.keyChar.code}")
            }
        })
    }

    private fun pointer(type: String, e: MouseEvent) =
        send("$type ${e.x} ${e.y} ${e.clickCount.coerceIn(1,2)}")

    private fun resizeSurface() {
        if (!active || width <= 0 || height <= 0) return
        val scale = graphicsConfiguration?.defaultTransform?.scaleX ?: 1.0
        send("size $width $height $scale")
    }

    private fun send(message: String) {
        synchronized(sendLock) {
            val pipe = writer
            if (pipe == null) {
                if (process?.isAlive == true && pendingMessages.size < 128) {
                    // Keep only the latest state commands while Windows loopback IPC connects.
                    val prefix = message.substringBefore(' ')
                    if (prefix == "prefs" || prefix == "page" || prefix == "size") {
                        pendingMessages.removeAll { it.startsWith("$prefix ") }
                    }
                    pendingMessages.add(message)
                }
                return
            }
            try {
                pipe.write(message)
                pipe.write("\n")
                pipe.flush()
            } catch (_: IOException) {
                close()
            }
        }
    }

    private fun readAsciiLine(input: InputStream): String? {
        val out = ByteArrayOutputStream(96)
        while (out.size() < 256) {
            val b = input.read()
            if (b == -1) return if (out.size() == 0) null else out.toString(Charsets.UTF_8.name())
            if (b == '\n'.code) break
            if (b != '\r'.code) out.write(b)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    fun showPage(settings: Boolean, prefs: UserPreferences, onFullscreen: (Boolean) -> Unit) {
        idleShutdownTimer.stop()
        fullscreen = onFullscreen
        active = true
        if (process?.isAlive != true) {
            failed = false
            val winServer: ServerSocket?
            val winToken: String?
            if (isWindows) {
                winServer = try {
                    ServerSocket(0, 1, InetAddress.getLoopbackAddress()).apply { soTimeout = 12_000 }
                } catch (_: IOException) {
                    failed = true
                    repaint()
                    return
                }
                val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
                winToken = bytes.joinToString("") { "%02x".format(it) }
                synchronized(sendLock) {
                    ipcServer = winServer
                    pendingMessages.clear()
                }
            } else {
                winServer = null
                winToken = null
            }
            val child = try {
                ProcessBuilder(executable.absolutePath).apply {
                    if (System.getenv("ANDROMEDA_TEST_LIVE") != null) command().add("--mute-audio")
                    profileKey?.let { environment()["ANDROMEDA_LIVE_PROFILE"] = it }
                    environment()["ANDROMEDA_LIVE_LEGACY"] = legacyEligible.toString()
                    if (winServer != null && winToken != null) {
                        environment()["ANDROMEDA_LIVE_IPC_PORT"] = winServer.localPort.toString()
                        environment()["ANDROMEDA_LIVE_IPC_TOKEN"] = winToken
                    }
                }.redirectError(ProcessBuilder.Redirect.INHERIT).start()
            } catch (_: IOException) {
                runCatching { winServer?.close() }
                synchronized(sendLock) { ipcServer = null }
                failed = true
                repaint()
                return
            }
            process = child
            if (winServer != null && winToken != null) {
                thread(isDaemon = true, name = "creator-frames") {
                    connectWindowsAndReadFrames(child, winServer, winToken)
                }
            } else {
                synchronized(sendLock) {
                    writer = child.outputStream.bufferedWriter(Charsets.UTF_8)
                }
                thread(isDaemon = true, name = "creator-frames") { readFrames(child, child.inputStream.buffered()) }
            }
        }
        update(prefs)
        send(if (settings) "page settings" else "page library")
        resizeSurface()
    }

    private fun connectWindowsAndReadFrames(child: Process, server: ServerSocket, token: String) {
        var accepted: Socket? = null
        try {
            val sock = server.use { it.accept() }
            accepted = sock
            sock.tcpNoDelay = true
            runCatching { sock.receiveBufferSize = 4 * 1024 * 1024 }
            runCatching { sock.sendBufferSize = 256 * 1024 }
            val rawIn = sock.getInputStream()
            sock.soTimeout = 5_000
            val authLine = readAsciiLine(rawIn)
            if (authLine != "auth $token") {
                runCatching { sock.close() }
                return
            }
            sock.soTimeout = 0
            synchronized(sendLock) {
                if (process != child) {
                    runCatching { sock.close() }
                    return
                }
                ipcSocket = sock
                val w = sock.getOutputStream().bufferedWriter(Charsets.UTF_8)
                writer = w
                for (queued in pendingMessages) {
                    w.write(queued)
                    w.write("\n")
                }
                w.flush()
                pendingMessages.clear()
            }
            readFrames(child, rawIn.buffered())
        } catch (_: IOException) {
            SwingUtilities.invokeLater {
                if (child == process) {
                    failed = true
                    updateBackButton()
                    close()
                    fullscreen(false)
                    repaint()
                }
            }
        } finally {
            runCatching { server.close() }
            runCatching { accepted?.close() }
        }
    }

    fun update(prefs: UserPreferences) {
        val french = prefs.uiLanguage == "fr"
        backButton.text = if (french) "Retour" else "Back"
        backButton.setBounds(82, 14, 34, 34)
        val accent = dev.couchplay.shared.ui.theme.AndromedaAccentPalette.fromHexOrId(prefs.accentColorHex).hex
        val encoded = prefs.liveLibrary?.let {
            val json = kotlinx.serialization.json.Json.encodeToString(LiveLibrary.serializer(), it)
            " " + java.util.Base64.getEncoder().encodeToString(json.toByteArray())
        }.orEmpty()
        send("prefs $accent ${if (french) "fr" else "en"}$encoded")
    }

    fun exitCinema() = send("back")

    fun leave() {
        active = false
        slide.stop()
        stopNative()
        inCinema = false
        controls(0,0,0,0)
        send("page hidden")
        fullscreen(false)
        synchronized(frames) { backgroundFrame = null; video = null }
        if (isWindows && process?.isAlive == true) {
            idleShutdownTimer.restart()
        }
    }

    fun closeIfInactive() {
        if (!active) {
            idleShutdownTimer.stop()
            close()
        }
    }

    fun close() {
        idleShutdownTimer.stop()
        slide.stop()
        stopNative()
        fullscreen = {}
        synchronized(frames) { backgroundFrame = null; video = null }
        val child = process ?: return
        process = null
        synchronized(sendLock) {
            runCatching { writer?.close() }
            writer = null
            runCatching { ipcSocket?.close() }
            ipcSocket = null
            runCatching { ipcServer?.close() }
            ipcServer = null
            pendingMessages.clear()
        }
        child.onExit().orTimeout(3, java.util.concurrent.TimeUnit.SECONDS)
            .exceptionally { child.destroyForcibly() }
    }

    // Width and height are BGRA pixels. The first two fields after layer
    // are logical dimensions for the UI, or the logical origin for video.
    private fun readFrames(child: Process, frameStream: InputStream) {
        try {
            DataInputStream(frameStream).use { input ->
                var spare: BufferedImage? = null
                var bytes = ByteArray(0)
                while (true) {
                    val layer = input.readInt()
                    val x = input.readInt()
                    val y = input.readInt()
                    val w = input.readInt()
                    val h = input.readInt()
                    if (layer == 7) {
                        if (x !in 0..65536 || w !in 0..3 || h !in 0..100) break
                        val url = ByteArray(x).also { input.readFully(it) }.decodeToString()
                        if (process == child && active) nativeCommand(y,w,h,url)
                        continue
                    }
                    if (layer == 8) {
                        if (w !in 0..8192 || h !in 0..8192 || w*h > 20_000_000) break
                        synchronized(frames) {
                            if (process == child && active) {
                                viewport = Rectangle(x,y,w,h)
                                nativePlayer?.bounds = viewport
                                video = null
                            }
                        }
                        repaint()
                        continue
                    }
                    if (layer == 6) {
                        if (x !in 1..524288) break
                        val payload = ByteArray(x).also { input.readFully(it) }
                        val library = runCatching {
                            kotlinx.serialization.json.Json.decodeFromString(LiveLibrary.serializer(), payload.decodeToString())
                        }.getOrNull() ?: continue
                        SwingUtilities.invokeLater { if (process == child) onLibrary(library) }
                        continue
                    }
                    if (layer == 2) {
                        SwingUtilities.invokeLater {
                            if (process == child && active) {
                                inCinema = x == 1
                                updateBackButton()
                                fullscreen(inCinema)
                            }
                        }
                        continue
                    }
                    // Layer 4 is metadata only. Width encodes the pointer lock,
                    // height encodes visibility. Layer 3 patches UI backing pixels.
                    if (layer == 4) {
                        SwingUtilities.invokeLater { if (process == child && active) controls(x,y,w,h) }
                        continue
                    }
                    // Layer 5 carries two UTF-8 byte lengths followed by the stream labels.
                    if (layer == 5) {
                        if (x !in 0..2048 || y !in 0..2048) break
                        fun label(length: Int) = ByteArray(length).also { input.readFully(it) }.toString(Charsets.UTF_8)
                        val title = label(x)
                        val detail = label(y)
                        SwingUtilities.invokeLater {
                            if (process == child && active) {
                                streamTitle = title
                                streamDetail = detail
                                repaint(0, 0, width, 96)
                            }
                        }
                        continue
                    }
                    if (layer !in 0..3 || w !in 0..8192 || h !in 0..8192 || w*h > 20_000_000) break
                    val length = w*h*4
                    if (bytes.size < length) bytes = ByteArray(length)
                    input.readFully(bytes,0,length)
                    if (!active) {
                        spare = null
                        if (bytes.size > 65536) bytes = ByteArray(0)
                        continue
                    }
                    val pixels = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer()
                    if (layer == 3) {
                        synchronized(frames) {
                            val bg = backgroundFrame ?: return@synchronized
                            if (x < 0 || y < 0 || x > bg.width-w || y > bg.height-h) return@synchronized
                            val data = (bg.raster.dataBuffer as DataBufferInt).data
                            for (row in 0 until h) pixels.get(data,(y+row)*bg.width+x,w)
                            val scale = (bg.width/backgroundWidth).coerceAtLeast(1)
                            repaint(x/scale,y/scale,w/scale+2,h/scale+2)
                        }
                    } else if (layer == 1 && length > 0) {
                        // Fill the next frame outside the paint lock, then swap.
                        val image = spare?.takeIf { it.width == w && it.height == h }
                            ?: BufferedImage(w,h,BufferedImage.TYPE_INT_RGB)
                        pixels.get((image.raster.dataBuffer as DataBufferInt).data)
                        val moved = synchronized(frames) {
                            val changed = left != x || top != y || video?.width != w || video?.height != h
                            spare = video
                            video = image
                            left = x
                            top = y
                            changed
                        }
                        if (moved) {
                            repaint()
                        } else repaint(x,y,w,h)
                    } else {
                        synchronized(frames) {
                            if (length == 0) video = null
                            else {
                                val image = backgroundFrame?.takeIf { it.width == w && it.height == h }
                                    ?: BufferedImage(w,h,BufferedImage.TYPE_INT_RGB)
                                pixels.get((image.raster.dataBuffer as DataBufferInt).data)
                                backgroundFrame = image
                                backgroundWidth = if (x > 0) x else w
                                backgroundHeight = if (y > 0) y else h
                            }
                        }
                        repaint()
                    }
                }
            }
        } catch (_: IOException) {
            // Normal on profile switch or app exit.
        } finally {
            SwingUtilities.invokeLater {
                if (child == process) {
                    failed = true
                    updateBackButton()
                    close()
                    fullscreen(false)
                    repaint()
                }
            }
        }
    }

    override fun paintComponent(g: Graphics) {
        if (failed || backgroundFrame == null) super.paintComponent(g)
        if (failed) {
            g.color = Color.WHITE
            g.drawString("LIVE couldn't start. Close any standalone preview and reopen this tab.", 32, (height / 2).coerceAtLeast(110))
            return
        }
        synchronized(frames) {
            val current = video
            val clip = g.clipBounds
            if (current == null || clip == null || clip.x < left || clip.y < top ||
                clip.x + clip.width > left + current.width || clip.y + clip.height > top + current.height) {
                g.drawImage(backgroundFrame, 0, 0, backgroundWidth, backgroundHeight, this)
            }
            if (current != null && g.hitClip(left,top,current.width,current.height)) {
                g.drawImage(current, left, top, this)
                paintHeader(g, current.width)
                if (progress > 0.0 && bar.width > 0 && backgroundWidth > 0) {
                    val bg = backgroundFrame ?: return
                    val scale = bg.width / backgroundWidth
                    val dy = bar.y + ((1-progress)*(bar.height+16)).toInt()
                    val overlay = g.create() as Graphics2D
                    overlay.clipRect(left,top,current.width,current.height)
                    overlay.clip(RoundRectangle2D.Double(bar.x.toDouble(),dy.toDouble(),
                        bar.width.toDouble(),bar.height.toDouble(),32.0,32.0))
                    overlay.drawImage(bg,bar.x,dy,bar.x+bar.width,dy+bar.height,
                        bar.x*scale,bar.y*scale,(bar.x+bar.width)*scale,(bar.y+bar.height)*scale,this)
                    overlay.dispose()
                }
            }
        }
    }

    companion object {
        fun hotReloadExecutable(): File? {
            if (!java.lang.Boolean.getBoolean("compose.reload.isActive")) return null
            return File("../build/live-helper/preview-launcher").takeIf { it.canExecute() }
        }

        fun bundled(profile: UserProfile, hotReloadExecutable: File? = null): LiveCreatorsPane? {
            val appDir = System.getProperty("jpackage.app-path")?.let { File(it).parentFile }
            val file = when {
                appDir == null -> System.getenv("ANDROMEDA_LIVE_EXECUTABLE")?.let { File(it) }
                    ?: hotReloadExecutable ?: return null
                File.separatorChar == '/' -> File(appDir.parentFile,
                    "Helpers/Andromeda Live Creators.app/Contents/MacOS/Andromeda Live Creators")
                else -> File(appDir, "Helpers/Live/Andromeda Live Creators.exe")
            }
            if (!file.canExecute()) return null
            return LiveCreatorsPane(file).apply {
                val key = "${profile.id}:${profile.cloudUserId.orEmpty()}"
                profileKey = java.util.UUID.nameUUIDFromBytes(key.toByteArray()).toString()
                legacyEligible = profile.cloudUserId == null && (profile.isOwner || profile.isAdmin)
            }
        }
    }
}
