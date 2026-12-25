package dev.couchplay.desktop.player

import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.PointerByReference
import java.awt.Rectangle
import java.awt.image.BufferedImage
import java.awt.image.DataBufferInt
import java.io.File
import java.net.URI
import kotlin.concurrent.thread

// Render into the same Swing pixel layer as the web fallback. A separate
// native window would cover the chat, fullscreen toolbar and quality dialog.
private interface LiveMpv : LibMpv {
    fun mpv_render_context_create(out: PointerByReference, handle: Pointer, params: Pointer): Int
    fun mpv_render_context_update(render: Pointer): Long
    fun mpv_render_context_render(render: Pointer, params: Pointer): Int
    fun mpv_render_context_free(render: Pointer)
}

private val liveMpv by lazy {
    val path = if (File.separatorChar == '\\') {
        WindowsMpvLibraryLoader.locateLibraryFile(true)?.absolutePath ?: "libmpv-2"
    } else {
        listOfNotNull(
            System.getProperty("compose.application.resources.dir")?.let { "$it/libmpv.2.dylib" },
            "/opt/homebrew/lib/libmpv.2.dylib", "/usr/local/lib/libmpv.2.dylib",
        ).firstOrNull { File(it).isFile } ?: "mpv"
    }
    Native.load(path, LiveMpv::class.java)
}

// mpv_render_param is an int and a pointer with native alignment, terminated
// by a zero pair. Keep all pointed-to storage alive through the native call.
private class Params(vararg entries: Pair<Int, Memory>) : AutoCloseable {
    private val buffers = entries.map { it.second }
    val data = Memory((entries.size+1)*16L).apply {
        clear()
        entries.forEachIndexed { i, (key, value) ->
            setInt(i*16L, key)
            setPointer(i*16L+8, value)
        }
    }
    override fun close() {
        data.close()
        buffers.forEach { it.close() }
    }
}

internal class LiveMpvPlayer(
    val id: Int,
    private val url: String,
    @Volatile var flags: Int,
    @Volatile var volume: Int,
    @Volatile var bounds: Rectangle,
    private val frame: (LiveMpvPlayer, BufferedImage, Rectangle) -> Unit,
    private val fallback: (LiveMpvPlayer) -> Unit,
) {
    @Volatile private var stopped = false
    fun stop() { stopped = true }

    fun start() = thread(isDaemon = true, name = "LIVE-mpv") {
        try {
            val uri = URI(url)
            require(uri.scheme == "https" && uri.userInfo == null && uri.host != null)
            require(Native.POINTER_SIZE == 8)
            val mpv = liveMpv
            val ctx = checkNotNull(mpv.mpv_create())
            try {
                for ((key,value) in mapOf(
                    "vo" to "libmpv", "config" to "no", "ytdl" to "no", "terminal" to "no",
                    "hwdec" to "no", "vd-lavc-threads" to "0",
                    "sws-scaler" to "fast-bilinear", "sws-fast" to "yes",
                    "framedrop" to "vo", "video-sync" to "audio",
                    "network-timeout" to "10", "cache" to "yes",
                    "cache-secs" to "6", "demuxer-readahead-secs" to "4",
                    "demuxer-max-bytes" to "32MiB", "demuxer-max-back-bytes" to "8MiB",
                    "stream-lavf-o" to "reconnect=1,reconnect_streamed=1,reconnect_delay_max=2",
                    "idle" to "yes",
                    "mute" to if (flags and 2 != 0) "yes" else "no",
                    "pause" to if (flags and 1 != 0) "yes" else "no",
                    "volume" to volume.toString(),
                )) mpv.mpv_set_option_string(ctx,key,value)
                if (System.getenv("ANDROMEDA_TEST_LIVE") != null) {
                    check(mpv.mpv_set_option_string(ctx,"aid","no") >= 0)
                    check(mpv.mpv_set_option_string(ctx,"ao","null") >= 0)
                }
                check(mpv.mpv_initialize(ctx) >= 0)
                val out = PointerByReference()
                Params(1 to Memory(3).apply { setString(0,"sw") }).use {
                    check(mpv.mpv_render_context_create(out,ctx,it.data) >= 0)
                }
                val render = out.value
                try {
                    if (!stopped) {
                        check(mpv.mpv_command(ctx,arrayOf("loadfile",url,null)) >= 0)
                        play(mpv,ctx,render)
                    }
                } finally {
                    mpv.mpv_render_context_free(render)
                }
            } finally {
                mpv.mpv_terminate_destroy(ctx)
            }
        } catch (e: Throwable) {
            // Never print signed stream URLs or provider credentials.
            if (!stopped) {
                System.err.println("LIVE native playback unavailable (${e.javaClass.simpleName})")
                fallback(this)
            }
        }
    }

    private fun play(mpv: LiveMpv, ctx: Pointer, render: Pointer) {
        var controls = -1
        var lastFrame = System.nanoTime()
        var previous = Rectangle()
        var target: Params? = null
        var pixels: Memory? = null
        var images = emptyList<BufferedImage>()
        var index = 0
        var ready = false
        try {
            while (!stopped) {
                val state = flags
                val level = volume
                if (controls != state + level*4) {
                    mpv.mpv_set_property_string(ctx,"mute",if (state and 2 != 0) "yes" else "no")
                    mpv.mpv_set_property_string(ctx,"pause",if (state and 1 != 0) "yes" else "no")
                    mpv.mpv_set_property_string(ctx,"volume",level.toString())
                    controls = state + level*4
                }
                // Drain all queued mpv events every iteration so 60fps streams never stall waiting on event lag.
                while (true) {
                    val event = mpv.mpv_wait_event(ctx,0.0)?.getInt(0) ?: 0
                    if (event == 0) break
                    if (event == 8) ready = true // MPV_EVENT_FILE_LOADED
                    check(event != 7 && event != 1) // END_FILE or SHUTDOWN
                }
                val box = bounds
                val now = System.nanoTime()
                if (state and 1 != 0 || box.isEmpty) lastFrame = now
                check(now-lastFrame < 18_000_000_000L)
                val changed = mpv.mpv_render_context_update(render) and 1L != 0L
                if (box.isEmpty) {
                    // The quality/source dialog covers video. Drain the decoder
                    // even while hidden and redraw on return, including pause.
                    if (changed) Params(13 to Memory(4).apply { setInt(0,1) }).use {
                        mpv.mpv_render_context_render(render,it.data)
                    }
                    previous = Rectangle()
                    Thread.sleep(12)
                    continue
                }
                if (!changed && previous == box) {
                    java.util.concurrent.locks.LockSupport.parkNanos(1_500_000L)
                    continue
                }
                val w = box.width
                val h = box.height
                require(w in 1..8192 && h in 1..8192 && w*h <= 20_000_000)
                if (previous.width != w || previous.height != h) {
                    target?.close()
                    val stride = (w*4L+63) and -64L
                    val buffer = Memory(stride*h+64)
                    pixels = buffer.align(64)
                    target = Params(
                        17 to Memory(8).apply { setInt(0,w); setInt(4,h) },
                        18 to Memory(5).apply { setString(0,"bgr0") },
                        19 to Memory(8).apply { setLong(0,stride) },
                        20 to buffer,
                    )
                    target.data.setPointer(56,pixels)
                    // Triple-buffer so Swing EDT paintComponent never reads a buffer being overwritten.
                    images = List(3) { BufferedImage(w,h,BufferedImage.TYPE_INT_RGB) }
                }
                previous = box
                check(mpv.mpv_render_context_render(render,checkNotNull(target).data) >= 0)
                if (!ready) continue
                lastFrame = now
                val image = images[index]
                index = (index + 1) % images.size
                val dest = (image.raster.dataBuffer as DataBufferInt).data
                val stride = (w*4L+63) and -64L
                val ptr = checkNotNull(pixels)
                if (stride == w*4L) ptr.read(0,dest,0,w*h)
                else for (row in 0 until h) ptr.read(row*stride,dest,row*w,w)
                if (!stopped) frame(this,image,box)
            }
        } finally {
            target?.close()
            images = emptyList()
            pixels = null
        }
    }
}
