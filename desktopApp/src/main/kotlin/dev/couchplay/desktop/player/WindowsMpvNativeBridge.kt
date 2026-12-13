package dev.couchplay.desktop.player

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import dev.couchplay.shared.model.AudioLanguageFilter
import dev.couchplay.shared.model.SubtitleLanguageFilter
import dev.couchplay.shared.model.SubtitleStyleConfig
import dev.couchplay.shared.model.SubtitleTrackOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.awt.Canvas
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.math.roundToInt

/**
 * Minimal JNA bindings for `libmpv-2.dll` (Windows) / `libmpv.so.2` (Linux).
 * Allows hardware-accelerated (D3D11VA) in-window video playback directly inside
 * Andromeda's ComposeWindow with zero external browser or WMP fallback.
 */
internal interface LibMpv : Library {
    fun mpv_create(): Pointer?
    fun mpv_initialize(ctx: Pointer): Int
    fun mpv_terminate_destroy(ctx: Pointer)
    fun mpv_set_option_string(ctx: Pointer, name: String, data: String): Int
    fun mpv_set_property_string(ctx: Pointer, name: String, data: String): Int
    fun mpv_get_property_string(ctx: Pointer, name: String): Pointer?
    fun mpv_free(data: Pointer)
    fun mpv_command(ctx: Pointer, args: Array<String?>): Int
    fun mpv_wait_event(ctx: Pointer, timeout: Double): Pointer?
}

data class WindowsMpvAudioTrack(
    val id: Int,
    val lang: String,
    val title: String,
    val codec: String,
    val displayLabel: String,
    val selected: Boolean,
)

data class WindowsMpvSubTrack(
    val id: Int,
    val lang: String,
    val title: String,
    val displayLabel: String,
    val selected: Boolean,
    val external: Boolean,
)

data class WindowsMpvPlaybackState(
    val initialized: Boolean = false,
    val firstFrameReady: Boolean = false,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val buffering: Boolean = true,
    val playing: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isLiveStream: Boolean = false,
    val liveSeekable: Boolean = false,
    val liveEdgeMs: Long = 0L,
    val behindLiveSec: Long = 0L,
    val volume: Int = 100,
    val muted: Boolean = false,
    val speed: Float = 1.0f,
    val audioTracks: List<WindowsMpvAudioTrack> = emptyList(),
    val subtitleTracks: List<WindowsMpvSubTrack> = emptyList(),
    val activeExternalSubId: String? = null,
    val loadGeneration: Int = 0,
    val failedGeneration: Int = 0,
    val loadFailedReason: String? = null,
    val errorMessage: String? = null,
)

object WindowsMpvLibraryLoader {
    @Volatile
    private var cachedLib: LibMpv? = null
    @Volatile
    private var loadAttempted: Boolean = false
    @Volatile
    private var lastError: String? = null

    fun lastLoadError(): String? = lastError

    @Synchronized
    internal fun ensureLoaded(): LibMpv? {
        cachedLib?.let { return it }
        if (loadAttempted) return null
        loadAttempted = true

        val isWindows = System.getProperty("os.name").orEmpty().lowercase().contains("win")
        val dll = locateLibraryFile(isWindows)
        if (dll != null) {
            try {
                // Ensure companion DLLs in the same directory are resolvable by JNA / LoadLibrary
                val parent = dll.parentFile?.absolutePath
                if (!parent.isNullOrBlank()) {
                    val prev = System.getProperty("jna.library.path").orEmpty()
                    if (!prev.contains(parent)) {
                        val sep = File.pathSeparator
                        System.setProperty("jna.library.path", if (prev.isBlank()) parent else "$parent$sep$prev")
                    }
                }
                val loaded = Native.load(dll.absolutePath, LibMpv::class.java)
                cachedLib = loaded
                lastError = null
                return loaded
            } catch (t: Throwable) {
                lastError = "Failed to load ${dll.name}: ${t.message}"
                System.err.println("Andromeda Windows player: $lastError")
            }
        }

        // Fallback to OS library search path (e.g., system-installed libmpv-2.dll / libmpv.so.2)
        val systemNames = if (isWindows) listOf("libmpv-2", "mpv-2", "libmpv") else listOf("mpv", "libmpv.so.2")
        for (libName in systemNames) {
            try {
                val loaded = Native.load(libName, LibMpv::class.java)
                cachedLib = loaded
                lastError = null
                return loaded
            } catch (_: Throwable) {
                // try next candidate
            }
        }

        if (lastError == null) {
            lastError = if (isWindows) {
                "Bundled libmpv-2.dll was not found in the Andromeda installation folder. Reinstall the latest Andromeda Windows Setup."
            } else {
                "libmpv shared library was not found on this system."
            }
        }
        return null
    }

    fun locateLibraryFile(isWindows: Boolean): File? {
        val fileNames = if (isWindows) {
            listOf("libmpv-2.dll", "mpv-2.dll", "libmpv.dll")
        } else {
            listOf("libmpv.so.2", "libmpv.so")
        }

        val explicit = System.getProperty("andromeda.windows.libmpv")?.takeIf { it.isNotBlank() }?.let { File(it) }
        if (explicit != null && explicit.isFile) return explicit

        val searchDirs = mutableListOf<File>()

        System.getProperty("compose.application.resources.dir")?.takeIf { it.isNotBlank() }?.let {
            val d = File(it)
            searchDirs += d
            d.parentFile?.let { p -> searchDirs += p }
        }

        // Packaged Windows app image: <installDir>\Andromeda.exe, <installDir>\libmpv-2.dll, <installDir>\app\libmpv-2.dll
        System.getProperty("java.home")?.takeIf { it.isNotBlank() }?.let { jh ->
            var cursor: File? = File(jh)
            repeat(5) {
                val c = cursor ?: return@repeat
                searchDirs += c
                searchDirs += File(c, "app")
                searchDirs += File(c, "bin")
                cursor = c.parentFile
            }
        }

        runCatching {
            File(WindowsMpvLibraryLoader::class.java.protectionDomain.codeSource.location.toURI()).parentFile
        }.getOrNull()?.let { codeDir ->
            var cursor: File? = codeDir
            repeat(4) {
                val c = cursor ?: return@repeat
                searchDirs += c
                searchDirs += File(c, "app")
                cursor = c.parentFile
            }
        }

        val cwd = File(System.getProperty("user.dir"))
        searchDirs += listOf(
            cwd,
            File(cwd, "desktopApp/windows"),
            File(cwd, "../desktopApp/windows"),
            File(cwd, "windows-player"),
            File(cwd, "app"),
        )

        for (dir in searchDirs.distinctBy { it.absolutePath }) {
            for (name in fileNames) {
                val candidate = File(dir, name)
                if (candidate.isFile && candidate.length() > 0L) {
                    return candidate
                }
            }
        }
        return null
    }
}

/**
 * Self-contained libmpv playback engine bound to an embedded AWT [Canvas] HWND
 * inside Andromeda's single ComposeWindow on Windows (and Linux).
 */
internal class WindowsMpvEngine(
    private val preferredAudioLang: String,
    private val onFirstFrame: () -> Unit,
    private val onTick1s: (posMs: Long, durMs: Long, playing: Boolean) -> Unit,
    private val onEnded: (durMs: Long) -> Unit,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()
    private val disposed = AtomicBoolean(false)
    private val loadGenCounter = AtomicInteger(0)

    private val cmdExecutor: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "andromeda-win-mpv-cmd").apply { isDaemon = true }
    }

    @Volatile
    private var lib: LibMpv? = null
    @Volatile
    private var handle: Pointer? = null
    private var pollThread: Thread? = null

    private var firstFrameNotified = false
    private var eofNotified = false
    private var autoSelectedAudioForCurrentFile = false
    private var isLiveProfile = false
    private var detectedLiveStream = false
    private var currentUrl = ""
    private var activeLoadGen = 0
    private var loadStartedAtMs = 0L
    private var maxObservedLiveEdgeMs = 0L
    private val liveRecoveryTimestamps = mutableListOf<Long>()
    private var lastTrackListJson: String = ""
    private var lastLoadedExternalSubId: String? = null

    private val _state = MutableStateFlow(WindowsMpvPlaybackState())
    val state: StateFlow<WindowsMpvPlaybackState> = _state.asStateFlow()

    private fun runOffUiThread(action: () -> Unit) {
        if (disposed.get()) return
        runCatching {
            cmdExecutor.execute {
                if (!disposed.get()) {
                    runCatching(action)
                }
            }
        }
    }

    /**
     * Reads the native AWT Canvas HWND quickly on the caller thread, then initializes
     * libmpv and loads the stream completely off the UI thread so the AWT EDT never blocks.
     */
    fun attachAndPlay(
        canvas: Canvas,
        url: String,
        headers: Map<String, String>,
        startPositionMs: Long,
        defaultSpeed: Float,
        subtitleStyle: SubtitleStyleConfig,
        isLive: Boolean,
    ): Boolean {
        if (disposed.get()) return false
        val hwndPtr = runCatching { Native.getComponentPointer(canvas) }.getOrNull()
        val hwnd = hwndPtr?.let { Pointer.nativeValue(it) } ?: 0L
        if (hwnd == 0L) {
            _state.value = _state.value.copy(
                initialized = false,
                firstFrameReady = false,
                buffering = false,
                errorMessage = "Could not acquire native video surface handle.",
            )
            onFirstFrame()
            return false
        }

        val gen = loadGenCounter.incrementAndGet()
        _state.value = _state.value.copy(
            initialized = false,
            firstFrameReady = false,
            videoWidth = 0,
            videoHeight = 0,
            buffering = true,
            playing = false,
            positionMs = if (isLive) 0L else startPositionMs.coerceAtLeast(0L),
            durationMs = 0L,
            isLiveStream = isLive,
            liveSeekable = false,
            liveEdgeMs = 0L,
            behindLiveSec = 0L,
            speed = if (isLive) 1.0f else defaultSpeed.coerceIn(0.5f, 2.5f),
            loadGeneration = gen,
            failedGeneration = 0,
            loadFailedReason = null,
            errorMessage = null,
        )

        runOffUiThread {
            attachAndPlayBackground(
                hwnd = hwnd,
                url = url,
                headers = headers,
                startPositionMs = startPositionMs,
                defaultSpeed = defaultSpeed,
                subtitleStyle = subtitleStyle,
                isLive = isLive,
                gen = gen,
            )
        }
        return true
    }

    private fun attachAndPlayBackground(
        hwnd: Long,
        url: String,
        headers: Map<String, String>,
        startPositionMs: Long,
        defaultSpeed: Float,
        subtitleStyle: SubtitleStyleConfig,
        isLive: Boolean,
        gen: Int,
    ) {
        if (disposed.get()) return
        val mpv = WindowsMpvLibraryLoader.ensureLoaded()
        if (mpv == null) {
            _state.value = _state.value.copy(
                initialized = false,
                firstFrameReady = false,
                buffering = false,
                errorMessage = WindowsMpvLibraryLoader.lastLoadError()
                    ?: "Built-in video engine (libmpv-2.dll) could not be loaded.",
            )
            onFirstFrame()
            return
        }

        synchronized(lock) {
            if (disposed.get()) return
            destroyHandleLocked()

            val ctx = mpv.mpv_create()
            if (ctx == null) {
                _state.value = _state.value.copy(
                    initialized = false,
                    firstFrameReady = false,
                    buffering = false,
                    errorMessage = "Failed to create libmpv playback context.",
                )
                onFirstFrame()
                return
            }

            // Embed video directly inside Andromeda's AWT Canvas HWND (hardware D3D11 + automatic fallback)
            mpv.mpv_set_option_string(ctx, "wid", hwnd.toString())
            mpv.mpv_set_option_string(ctx, "vo", "gpu,direct3d")
            mpv.mpv_set_option_string(ctx, "gpu-api", "d3d11")
            mpv.mpv_set_option_string(ctx, "hwdec", "auto-safe")
            mpv.mpv_set_option_string(ctx, "force-window", "no")
            mpv.mpv_set_option_string(ctx, "background", "#000000")
            mpv.mpv_set_option_string(ctx, "osc", "no")
            mpv.mpv_set_option_string(ctx, "osd-level", "0")
            mpv.mpv_set_option_string(ctx, "input-default-bindings", "no")
            mpv.mpv_set_option_string(ctx, "input-vo-keyboard", "no")
            mpv.mpv_set_option_string(ctx, "cursor-autohide", "no")
            mpv.mpv_set_option_string(ctx, "cache", "yes")
            mpv.mpv_set_option_string(ctx, "network-timeout", if (isLive) "10" else "20")
            mpv.mpv_set_option_string(ctx, "alang", AudioLanguageFilter.mpvAlangOption(preferredAudioLang))
            mpv.mpv_set_option_string(ctx, "slang", "en,eng,fr,fre,fra")
            mpv.mpv_set_option_string(ctx, "sub-auto", "no")
            mpv.mpv_set_option_string(ctx, "sub-visibility", "yes")
            mpv.mpv_set_option_string(ctx, "sub-border-size", "2.2")

            if (isLive) {
                // Dedicated Live Playback Profile (10s buffered live cushion):
                // - Joins ~3 segments behind live edge (live_start_index=-3) with a 10s readahead cushion.
                // - Uses cache-secs=20, demuxer-max-bytes=64MiB, cache-pause-wait=4 so LIVE jumps fill cleanly
                //   before resuming instead of starving ~15s later. Keeps speed locked at 1.00.
                mpv.mpv_set_option_string(ctx, "keep-open", "no")
                mpv.mpv_set_option_string(ctx, "video-sync", "audio")
                mpv.mpv_set_option_string(ctx, "cache-secs", "20")
                mpv.mpv_set_option_string(ctx, "cache-pause", "yes")
                mpv.mpv_set_option_string(ctx, "cache-pause-initial", "yes")
                mpv.mpv_set_option_string(ctx, "cache-pause-wait", "4")
                mpv.mpv_set_option_string(ctx, "demuxer-readahead-secs", "10")
                mpv.mpv_set_option_string(ctx, "demuxer-max-bytes", "64MiB")
                mpv.mpv_set_option_string(ctx, "demuxer-max-back-bytes", "64MiB")
                mpv.mpv_set_option_string(ctx, "speed", "1.00")
                mpv.mpv_set_option_string(ctx, "stream-lavf-o", "reconnect=1,reconnect_streamed=1,reconnect_delay_max=2")
                mpv.mpv_set_option_string(
                    ctx,
                    "demuxer-lavf-o",
                    "live_start_index=-3,http_persistent=1,http_multiple=1,fflags=+discardcorrupt+genpts",
                )
                mpv.mpv_set_option_string(ctx, "hr-seek", "no")
                mpv.mpv_set_option_string(ctx, "hls-bitrate", "max")
                mpv.mpv_set_option_string(ctx, "initial-audio-sync", "yes")
            } else {
                // VOD Movies & TV Shows Profile (intact)
                mpv.mpv_set_option_string(ctx, "keep-open", "yes")
                mpv.mpv_set_option_string(ctx, "demuxer-max-bytes", "150MiB")
                mpv.mpv_set_option_string(ctx, "demuxer-max-back-bytes", "50MiB")
                mpv.mpv_set_option_string(ctx, "stream-lavf-o", "reconnect=1,reconnect_streamed=1,reconnect_delay_max=4")
                mpv.mpv_set_option_string(ctx, "speed", defaultSpeed.coerceIn(0.5f, 2.5f).toString())
            }

            applyHttpHeadersLocked(mpv, ctx, headers, useProperty = false)
            applySubtitleStyleOptionsLocked(mpv, ctx, subtitleStyle, useProperty = false)

            val initRc = mpv.mpv_initialize(ctx)
            if (initRc < 0) {
                mpv.mpv_terminate_destroy(ctx)
                _state.value = _state.value.copy(
                    initialized = false,
                    firstFrameReady = false,
                    buffering = false,
                    errorMessage = "Built-in video engine initialization failed (error $initRc).",
                )
                onFirstFrame()
                return
            }

            lib = mpv
            handle = ctx
            firstFrameNotified = false
            eofNotified = false
            autoSelectedAudioForCurrentFile = false
            isLiveProfile = isLive
            detectedLiveStream = false
            currentUrl = url
            activeLoadGen = gen
            loadStartedAtMs = System.currentTimeMillis()
            maxObservedLiveEdgeMs = 0L
            liveRecoveryTimestamps.clear()
            lastTrackListJson = ""
            lastLoadedExternalSubId = null

            val startSec = (startPositionMs / 1000.0).coerceAtLeast(0.0)
            if (!isLive && startSec > 5.0) {
                mpv.mpv_set_property_string(ctx, "start", "+$startSec")
            } else {
                mpv.mpv_set_property_string(ctx, "start", "none")
            }

            mpv.mpv_command(ctx, arrayOf("loadfile", url, "replace", null))

            _state.value = _state.value.copy(
                initialized = true,
                firstFrameReady = false,
                videoWidth = 0,
                videoHeight = 0,
                buffering = true,
                playing = false,
                positionMs = if (isLive) 0L else startPositionMs.coerceAtLeast(0L),
                durationMs = 0L,
                isLiveStream = isLive,
                liveSeekable = false,
                liveEdgeMs = 0L,
                behindLiveSec = 0L,
                speed = if (isLive) 1.0f else defaultSpeed.coerceIn(0.5f, 2.5f),
                loadGeneration = gen,
                failedGeneration = 0,
                loadFailedReason = null,
                errorMessage = null,
            )
        }

        startPollingThread()
    }

    /**
     * Switches stream URL & HTTP headers in-place on the existing libmpv HWND off the UI thread.
     * Avoids tearing down the SwingPanel or flashing the surface during Live Sports auto-failover.
     */
    fun loadNewServer(
        url: String,
        headers: Map<String, String>,
        startPositionMs: Long,
        defaultSpeed: Float,
        isLive: Boolean,
    ): Int {
        val gen = loadGenCounter.incrementAndGet()
        _state.value = _state.value.copy(
            firstFrameReady = false,
            videoWidth = 0,
            videoHeight = 0,
            buffering = true,
            playing = false,
            positionMs = if (isLive) 0L else startPositionMs.coerceAtLeast(0L),
            durationMs = 0L,
            isLiveStream = isLive,
            liveSeekable = false,
            liveEdgeMs = 0L,
            behindLiveSec = 0L,
            loadGeneration = gen,
            failedGeneration = 0,
            loadFailedReason = null,
            errorMessage = null,
        )

        runOffUiThread {
            synchronized(lock) {
                val mpv = lib ?: return@synchronized
                val ctx = handle ?: return@synchronized
                if (disposed.get()) return@synchronized

                firstFrameNotified = false
                eofNotified = false
                autoSelectedAudioForCurrentFile = false
                isLiveProfile = isLive
                detectedLiveStream = false
                currentUrl = url
                activeLoadGen = gen
                loadStartedAtMs = System.currentTimeMillis()
                maxObservedLiveEdgeMs = 0L
                liveRecoveryTimestamps.clear()
                lastTrackListJson = ""
                lastLoadedExternalSubId = null

                // Clear stale headers from previous server before applying new server headers
                mpv.mpv_set_property_string(ctx, "referrer", "")
                mpv.mpv_set_property_string(ctx, "http-header-fields", "")
                applyHttpHeadersLocked(mpv, ctx, headers, useProperty = true)

                val startSec = (startPositionMs / 1000.0).coerceAtLeast(0.0)
                if (!isLive && startSec > 5.0) {
                    mpv.mpv_set_property_string(ctx, "start", "+$startSec")
                } else {
                    mpv.mpv_set_property_string(ctx, "start", "none")
                }
                mpv.mpv_set_property_string(
                    ctx,
                    "speed",
                    if (isLive) "1.00" else defaultSpeed.coerceIn(0.5f, 2.5f).toString(),
                )
                mpv.mpv_set_property_string(ctx, "pause", "no")
                mpv.mpv_command(ctx, arrayOf("loadfile", url, "replace", null))
            }
        }
        return gen
    }

    fun applySubtitleStyle(style: SubtitleStyleConfig) {
        runOffUiThread {
            synchronized(lock) {
                val mpv = lib ?: return@synchronized
                val ctx = handle ?: return@synchronized
                applySubtitleStyleOptionsLocked(mpv, ctx, style, useProperty = true)
            }
        }
    }

    fun togglePlayPause() {
        runOffUiThread {
            synchronized(lock) {
                val mpv = lib ?: return@synchronized
                val ctx = handle ?: return@synchronized
                val currentlyPaused = getPropLocked(mpv, ctx, "pause") == "yes"
                mpv.mpv_set_property_string(ctx, "pause", if (currentlyPaused) "no" else "yes")
            }
        }
    }

    fun setPaused(paused: Boolean) {
        runOffUiThread {
            synchronized(lock) {
                val mpv = lib ?: return@synchronized
                val ctx = handle ?: return@synchronized
                mpv.mpv_set_property_string(ctx, "pause", if (paused) "yes" else "no")
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val sec = (positionMs.coerceAtLeast(0L) / 1000.0).toString()
        runOffUiThread {
            synchronized(lock) {
                val mpv = lib ?: return@synchronized
                val ctx = handle ?: return@synchronized
                mpv.mpv_command(ctx, arrayOf("seek", sec, "absolute", null))
            }
        }
    }

    fun seekBy(deltaSeconds: Double) {
        val deltaStr = deltaSeconds.toString()
        runOffUiThread {
            synchronized(lock) {
                val mpv = lib ?: return@synchronized
                val ctx = handle ?: return@synchronized
                mpv.mpv_command(ctx, arrayOf("seek", deltaStr, "relative", null))
            }
        }
    }

    /**
     * Smoothly jumps back to the safe live sync edge (~10s behind raw tail,
     * NEVER raw duration or an incomplete tail segment). Reloads cleanly if non-seekable.
     */
    fun jumpToSafeLiveEdge() {
        runOffUiThread {
            synchronized(lock) {
                val mpv = lib ?: return@synchronized
                val ctx = handle ?: return@synchronized
                val seekable = getPropLocked(mpv, ctx, "seekable") == "yes"
                val cacheSec = getPropLocked(mpv, ctx, "demuxer-cache-time")?.toDoubleOrNull() ?: 0.0
                val durSec = getPropLocked(mpv, ctx, "duration")?.toDoubleOrNull() ?: 0.0
                val posSec = getPropLocked(mpv, ctx, "time-pos")?.toDoubleOrNull() ?: 0.0
                val liveHeadSec = maxOf(cacheSec, durSec, posSec, maxObservedLiveEdgeMs / 1000.0)
                mpv.mpv_set_property_string(ctx, "speed", "1.00")
                if (seekable && liveHeadSec > 13.0) {
                    val safeTarget = (liveHeadSec - LIVE_SAFE_OFFSET_SEC).coerceAtLeast(0.0)
                    mpv.mpv_command(ctx, arrayOf("seek", safeTarget.toString(), "absolute+keyframes", null))
                    mpv.mpv_set_property_string(ctx, "pause", "no")
                    _state.value = _state.value.copy(
                        positionMs = (safeTarget * 1000.0).toLong(),
                        behindLiveSec = 0L,
                        playing = true,
                    )
                } else if (currentUrl.isNotBlank()) {
                    mpv.mpv_set_property_string(ctx, "start", "none")
                    mpv.mpv_command(ctx, arrayOf("loadfile", currentUrl, "replace", null))
                    mpv.mpv_set_property_string(ctx, "pause", "no")
                    _state.value = _state.value.copy(behindLiveSec = 0L, buffering = true)
                }
            }
        }
    }

    fun seekLiveBy(deltaSeconds: Double) {
        val st = _state.value
        val safeEdgeSec = ((st.liveEdgeMs - LIVE_SAFE_OFFSET_MS).coerceAtLeast(0L)) / 1000.0
        val currentSec = st.positionMs / 1000.0
        if (deltaSeconds > 0.0 && (!st.liveSeekable || st.liveEdgeMs <= 15_000L || currentSec + deltaSeconds >= safeEdgeSec - 3.0)) {
            jumpToSafeLiveEdge()
            return
        }
        if (!st.liveSeekable || safeEdgeSec <= 5.0) return
        val targetSec = (currentSec + deltaSeconds).coerceIn(0.0, safeEdgeSec)
        val targetMs = (targetSec * 1000.0).toLong()
        _state.value = _state.value.copy(
            positionMs = targetMs,
            behindLiveSec = ((st.liveEdgeMs - targetMs).coerceAtLeast(0L)) / 1000L,
        )
        runOffUiThread {
            synchronized(lock) {
                val mpv = lib ?: return@synchronized
                val ctx = handle ?: return@synchronized
                mpv.mpv_command(ctx, arrayOf("seek", targetSec.toString(), "absolute+keyframes", null))
            }
        }
    }

    fun seekLiveToFraction(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        if (clamped >= 0.97f) {
            jumpToSafeLiveEdge()
            return
        }
        val st = _state.value
        val safeEdgeSec = ((st.liveEdgeMs - LIVE_SAFE_OFFSET_MS).coerceAtLeast(0L)) / 1000.0
        if (!st.liveSeekable || safeEdgeSec <= 5.0) return
        val targetSec = (clamped * safeEdgeSec).coerceIn(0.0, safeEdgeSec)
        val targetMs = (targetSec * 1000.0).toLong()
        _state.value = _state.value.copy(
            positionMs = targetMs,
            behindLiveSec = ((st.liveEdgeMs - targetMs).coerceAtLeast(0L)) / 1000L,
        )
        runOffUiThread {
            synchronized(lock) {
                val mpv = lib ?: return@synchronized
                val ctx = handle ?: return@synchronized
                mpv.mpv_command(ctx, arrayOf("seek", targetSec.toString(), "absolute+keyframes", null))
            }
        }
    }

    fun setVolume(volumePct: Int) {
        val clamped = volumePct.coerceIn(0, 150)
        _state.value = _state.value.copy(volume = clamped, muted = clamped == 0)
        runOffUiThread {
            synchronized(lock) {
                val mpv = lib ?: return@synchronized
                val ctx = handle ?: return@synchronized
                mpv.mpv_set_property_string(ctx, "volume", clamped.toString())
                if (clamped > 0) {
                    mpv.mpv_set_property_string(ctx, "mute", "no")
                }
            }
        }
    }

    fun toggleMute() {
        val nextMuted = !_state.value.muted
        _state.value = _state.value.copy(muted = nextMuted)
        runOffUiThread {
            synchronized(lock) {
                val mpv = lib ?: return@synchronized
                val ctx = handle ?: return@synchronized
                mpv.mpv_set_property_string(ctx, "mute", if (nextMuted) "yes" else "no")
            }
        }
    }

    fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.5f)
        _state.value = _state.value.copy(speed = clamped)
        runOffUiThread {
            synchronized(lock) {
                val mpv = lib ?: return@synchronized
                val ctx = handle ?: return@synchronized
                mpv.mpv_set_property_string(ctx, "speed", clamped.toString())
            }
        }
    }

    fun selectAudioTrack(trackId: Int) {
        runOffUiThread {
            synchronized(lock) {
                val mpv = lib ?: return@synchronized
                val ctx = handle ?: return@synchronized
                mpv.mpv_set_property_string(ctx, "aid", trackId.toString())
                lastTrackListJson = "" // force track list refresh on next poll
            }
        }
    }

    fun selectEmbeddedSubtitleTrack(trackId: Int?) {
        _state.value = _state.value.copy(activeExternalSubId = null)
        runOffUiThread {
            synchronized(lock) {
                val mpv = lib ?: return@synchronized
                val ctx = handle ?: return@synchronized
                lastLoadedExternalSubId = null
                if (trackId == null) {
                    mpv.mpv_set_property_string(ctx, "sid", "no")
                } else {
                    mpv.mpv_set_property_string(ctx, "sid", trackId.toString())
                    mpv.mpv_set_property_string(ctx, "sub-visibility", "yes")
                }
                lastTrackListJson = ""
            }
        }
    }

    fun loadExternalSubtitle(option: SubtitleTrackOption) {
        _state.value = _state.value.copy(activeExternalSubId = option.id)
        runOffUiThread {
            synchronized(lock) {
                val mpv = lib ?: return@synchronized
                val ctx = handle ?: return@synchronized
                val cleanTitle = option.label.ifBlank { option.language.uppercase() }
                val cleanLang = option.language.ifBlank { "en" }
                mpv.mpv_command(ctx, arrayOf("sub-add", option.url, "select", cleanTitle, cleanLang, null))
                mpv.mpv_set_property_string(ctx, "sub-visibility", "yes")
                lastLoadedExternalSubId = option.id
                lastTrackListJson = ""
            }
        }
    }

    /**
     * Guaranteed non-blocking teardown: immediately marks disposed, interrupts polling,
     * and destroys the libmpv handle on a background daemon thread so Back / Esc NEVER
     * freezes the Windows UI thread even if an upstream live stream socket is hanging.
     */
    fun dispose() {
        if (!disposed.compareAndSet(false, true)) return
        pollThread?.interrupt()
        pollThread = null
        runCatching { cmdExecutor.shutdownNow() }

        thread(isDaemon = true, name = "andromeda-win-mpv-dispose") {
            // Proactively signal mpv to abort any in-flight network connect before waiting on lock
            val quickLib = lib
            val quickCtx = handle
            if (quickLib != null && quickCtx != null) {
                runCatching { quickLib.mpv_command(quickCtx, arrayOf("quit", null)) }
            }
            synchronized(lock) {
                destroyHandleLocked()
            }
        }
    }

    private fun destroyHandleLocked() {
        val mpv = lib
        val ctx = handle
        handle = null
        isLiveProfile = false
        detectedLiveStream = false
        maxObservedLiveEdgeMs = 0L
        _state.value = _state.value.copy(
            isLiveStream = false,
            firstFrameReady = false,
            liveEdgeMs = 0L,
            behindLiveSec = 0L,
            liveSeekable = false,
        )
        if (mpv != null && ctx != null) {
            runCatching { mpv.mpv_terminate_destroy(ctx) }
        }
    }

    private fun applyHttpHeadersLocked(
        mpv: LibMpv,
        ctx: Pointer,
        headers: Map<String, String>,
        useProperty: Boolean,
    ) {
        if (headers.isEmpty()) return
        val extraFields = mutableListOf<String>()
        for ((rawKey, rawVal) in headers) {
            val k = rawKey.trim()
            val v = rawVal.replace("\r", "").replace("\n", "").trim()
            if (k.isEmpty() || v.isEmpty()) continue
            when (k.lowercase()) {
                "user-agent" -> if (useProperty) {
                    mpv.mpv_set_property_string(ctx, "user-agent", v)
                } else {
                    mpv.mpv_set_option_string(ctx, "user-agent", v)
                }
                "referer", "referrer" -> if (useProperty) {
                    mpv.mpv_set_property_string(ctx, "referrer", v)
                } else {
                    mpv.mpv_set_option_string(ctx, "referrer", v)
                }
                else -> extraFields += "$k: $v"
            }
        }
        if (extraFields.isNotEmpty()) {
            val joined = extraFields.joinToString(",")
            if (useProperty) {
                mpv.mpv_set_property_string(ctx, "http-header-fields", joined)
            } else {
                mpv.mpv_set_option_string(ctx, "http-header-fields", joined)
            }
        }
    }

    private fun applySubtitleStyleOptionsLocked(
        mpv: LibMpv,
        ctx: Pointer,
        style: SubtitleStyleConfig,
        useProperty: Boolean,
    ) {
        val fontSize = (style.fontSizeSp * 1.9f).roundToInt().coerceIn(24, 96).toString()
        val colorHex = String.format("#%06X", (style.textColorArgb and 0xFFFFFFL))
        val bgAlpha = (style.bgOpacity.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        val bgColorHex = String.format("#%02X000000", bgAlpha)
        if (useProperty) {
            mpv.mpv_set_property_string(ctx, "sub-font-size", fontSize)
            mpv.mpv_set_property_string(ctx, "sub-color", colorHex)
            mpv.mpv_set_property_string(ctx, "sub-back-color", bgColorHex)
        } else {
            mpv.mpv_set_option_string(ctx, "sub-font-size", fontSize)
            mpv.mpv_set_option_string(ctx, "sub-color", colorHex)
            mpv.mpv_set_option_string(ctx, "sub-back-color", bgColorHex)
        }
    }

    private fun getPropLocked(mpv: LibMpv, ctx: Pointer, name: String): String? {
        val ptr = mpv.mpv_get_property_string(ctx, name) ?: return null
        return try {
            ptr.getString(0, "UTF-8")
        } finally {
            mpv.mpv_free(ptr)
        }
    }

    private fun startPollingThread() {
        pollThread?.interrupt()
        pollThread = thread(isDaemon = true, name = "andromeda-win-mpv-poll") {
            var last1sEmitMs = 0L
            while (!disposed.get() && !Thread.currentThread().isInterrupted) {
                try {
                    pollOnce(nowMs = System.currentTimeMillis(), last1sEmitMs = last1sEmitMs) { updatedEmit ->
                        last1sEmitMs = updatedEmit
                    }
                    Thread.sleep(250L)
                } catch (_: InterruptedException) {
                    break
                } catch (_: Throwable) {
                    // Keep polling resilient across transient libmpv property reads during seeks/loads
                }
            }
        }
    }

    private fun pollOnce(
        nowMs: Long,
        last1sEmitMs: Long,
        onUpdated1sEmit: (Long) -> Unit,
    ) {
        var emitFirstFrame = false
        var emitEndedDurMs = 0L
        var tickPosMs = 0L
        var tickDurMs = 0L
        var tickPlaying = false
        var shouldEmitTick = false

        synchronized(lock) {
            val mpv = lib ?: return
            val ctx = handle ?: return

            var sawEndFile = false
            // Drain libmpv event queue so internal ring buffer never overflows
            var drainGuard = 0
            while (drainGuard++ < 32) {
                val evPtr = mpv.mpv_wait_event(ctx, 0.0) ?: break
                val eventId = evPtr.getInt(0)
                if (eventId == MPV_EVENT_NONE) break
                if (eventId == MPV_EVENT_FILE_LOADED) {
                    lastTrackListJson = ""
                } else if (eventId == MPV_EVENT_END_FILE) {
                    sawEndFile = true
                } else if (eventId == MPV_EVENT_SHUTDOWN) {
                    return
                }
            }

            val posSec = getPropLocked(mpv, ctx, "time-pos")?.toDoubleOrNull()
            val durSec = getPropLocked(mpv, ctx, "duration")?.toDoubleOrNull()
            val cacheTimeSec = getPropLocked(mpv, ctx, "demuxer-cache-time")?.toDoubleOrNull()
            val seekable = getPropLocked(mpv, ctx, "seekable") == "yes"
            val paused = getPropLocked(mpv, ctx, "pause") == "yes"
            val pausedForCache = getPropLocked(mpv, ctx, "paused-for-cache") == "yes"
            val coreIdle = getPropLocked(mpv, ctx, "core-idle") == "yes"
            val idleActive = getPropLocked(mpv, ctx, "idle-active") == "yes"
            val eofReached = getPropLocked(mpv, ctx, "eof-reached") == "yes"
            val vidW = getPropLocked(mpv, ctx, "dwidth")?.toIntOrNull()
                ?: getPropLocked(mpv, ctx, "video-params/w")?.toIntOrNull()
                ?: _state.value.videoWidth
            val vidH = getPropLocked(mpv, ctx, "dheight")?.toIntOrNull()
                ?: getPropLocked(mpv, ctx, "video-params/h")?.toIntOrNull()
                ?: _state.value.videoHeight
            val vol = getPropLocked(mpv, ctx, "volume")?.toDoubleOrNull()?.roundToInt() ?: _state.value.volume
            val muted = getPropLocked(mpv, ctx, "mute") == "yes"
            val speed = getPropLocked(mpv, ctx, "speed")?.toFloatOrNull() ?: _state.value.speed

            val posMs = if (posSec != null && posSec >= 0.0) (posSec * 1000.0).toLong() else _state.value.positionMs
            val durMs = if (durSec != null && durSec >= 0.0) (durSec * 1000.0).toLong() else _state.value.durationMs
            val cacheTimeMs = if (cacheTimeSec != null && cacheTimeSec > 0.0) (cacheTimeSec * 1000.0).toLong() else 0L
            // Strictly explicit live flag: never infer live mode from transient 0/unset VOD duration
            val effectiveLive = isLiveProfile

            val liveEdgeMs = if (effectiveLive) {
                val head = maxOf(cacheTimeMs, durMs, posMs, maxObservedLiveEdgeMs)
                maxObservedLiveEdgeMs = head
                head
            } else {
                0L
            }
            val behindLiveSec = if (effectiveLive && liveEdgeMs > 0L) {
                ((liveEdgeMs - posMs).coerceAtLeast(0L)) / 1000L
            } else {
                0L
            }

            // Detect immediate server open failure before first video frame (for auto-failover!)
            val loadElapsedMs = nowMs - loadStartedAtMs
            val failedBeforeFirstFrame = !firstFrameNotified && loadElapsedMs >= 400L && (
                sawEndFile || (idleActive && !paused && !pausedForCache)
                )
            if (failedBeforeFirstFrame && _state.value.failedGeneration != activeLoadGen) {
                _state.value = _state.value.copy(
                    initialized = true,
                    firstFrameReady = false,
                    buffering = false,
                    playing = false,
                    loadGeneration = activeLoadGen,
                    failedGeneration = activeLoadGen,
                    loadFailedReason = "Server did not return a playable video stream.",
                )
                return
            }

            // Auto-recover live streams cleanly across HLS discontinuities / transient upstream drops
            if (effectiveLive && firstFrameNotified && (eofReached || sawEndFile) && currentUrl.isNotBlank()) {
                liveRecoveryTimestamps.removeAll { nowMs - it > 20_000L }
                if (liveRecoveryTimestamps.size < 3) {
                    liveRecoveryTimestamps.add(nowMs)
                    mpv.mpv_set_property_string(ctx, "start", "none")
                    mpv.mpv_command(ctx, arrayOf("loadfile", currentUrl, "replace", null))
                    mpv.mpv_set_property_string(ctx, "pause", "no")
                    _state.value = _state.value.copy(buffering = true, behindLiveSec = 0L)
                    return
                } else if (_state.value.failedGeneration != activeLoadGen) {
                    _state.value = _state.value.copy(
                        buffering = false,
                        playing = false,
                        loadGeneration = activeLoadGen,
                        failedGeneration = activeLoadGen,
                        loadFailedReason = "Live stream dropped repeatedly.",
                    )
                    return
                }
            }

            val playing = !paused && !coreIdle && !eofReached
            val buffering = pausedForCache || (!firstFrameNotified && coreIdle && !eofReached)

            val hasVideoDimensions = vidW > 16 && vidH > 16
            if (!firstFrameNotified && (hasVideoDimensions || posMs > 0L || (!coreIdle && !pausedForCache && durMs > 0L))) {
                firstFrameNotified = true
                emitFirstFrame = true
            }

            // Refresh EN/FR audio & subtitle track lists whenever track-list JSON changes
            val trackListRaw = getPropLocked(mpv, ctx, "track-list").orEmpty()
            var audioTracks = _state.value.audioTracks
            var subTracks = _state.value.subtitleTracks
            if (trackListRaw.isNotBlank() && trackListRaw != lastTrackListJson) {
                lastTrackListJson = trackListRaw
                val parsed = parseTrackList(trackListRaw)
                audioTracks = parsed.first
                subTracks = parsed.second

                // Automatically pre-select preferred VFQ / FR / EN track once tracks load
                if (!autoSelectedAudioForCurrentFile && audioTracks.isNotEmpty()) {
                    autoSelectedAudioForCurrentFile = true
                    val desired = AudioLanguageFilter.pickPreferredAudioTrack(
                        tracks = audioTracks,
                        preferredLanguage = preferredAudioLang,
                        languageOf = { it.lang },
                        labelOf = { it.displayLabel },
                        titleOf = { it.title },
                    )
                    if (desired != null && !desired.selected) {
                        mpv.mpv_set_property_string(ctx, "aid", desired.id.toString())
                        lastTrackListJson = ""
                    }
                }
            }

            _state.value = _state.value.copy(
                initialized = true,
                firstFrameReady = firstFrameNotified,
                videoWidth = vidW,
                videoHeight = vidH,
                buffering = buffering,
                playing = playing,
                positionMs = posMs,
                durationMs = durMs,
                isLiveStream = effectiveLive,
                liveSeekable = seekable,
                liveEdgeMs = liveEdgeMs,
                behindLiveSec = behindLiveSec,
                volume = vol.coerceIn(0, 150),
                muted = muted,
                speed = speed,
                audioTracks = audioTracks,
                subtitleTracks = subTracks,
                activeExternalSubId = lastLoadedExternalSubId,
                loadGeneration = activeLoadGen,
            )

            // Zero VOD polling overhead during live streams
            if (!effectiveLive && nowMs - last1sEmitMs >= 1_000L) {
                shouldEmitTick = true
                tickPosMs = posMs
                tickDurMs = durMs
                tickPlaying = playing
                onUpdated1sEmit(nowMs)
            }

            if (!effectiveLive && eofReached && !eofNotified && durMs > 0L) {
                eofNotified = true
                emitEndedDurMs = durMs
            }
        }

        if (emitFirstFrame) onFirstFrame()
        if (shouldEmitTick) onTick1s(tickPosMs, tickDurMs, tickPlaying)
        if (emitEndedDurMs > 0L) onEnded(emitEndedDurMs)
    }

    private fun parseTrackList(rawJson: String): Pair<List<WindowsMpvAudioTrack>, List<WindowsMpvSubTrack>> {
        val arr = runCatching { json.parseToJsonElement(rawJson).jsonArray }.getOrNull()
            ?: return emptyList<WindowsMpvAudioTrack>() to emptyList()

        val rawAudio = mutableListOf<WindowsMpvAudioTrack>()
        val rawSubs = mutableListOf<WindowsMpvSubTrack>()

        for (el in arr) {
            val obj = runCatching { el.jsonObject }.getOrNull() ?: continue
            val type = obj["type"]?.jsonPrimitive?.contentOrNull ?: continue
            val id = obj["id"]?.jsonPrimitive?.intOrNull ?: continue
            val lang = obj["lang"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
            val title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
            val codec = obj["codec"]?.jsonPrimitive?.contentOrNull.orEmpty().trim().uppercase()
            val selected = obj["selected"]?.jsonPrimitive?.booleanOrNull ?: false
            val external = obj["external"]?.jsonPrimitive?.booleanOrNull ?: false
            val forced = obj["forced"]?.jsonPrimitive?.booleanOrNull ?: false
            val sdh = obj["hearing-impaired"]?.jsonPrimitive?.booleanOrNull ?: false

            when (type) {
                "audio" -> {
                    val classified = AudioLanguageFilter.classifyAudioTrack(
                        language = lang,
                        label = title,
                        title = title,
                    )
                    val baseLabel = classified?.cleanLanguageLabel
                        ?: title.ifBlank { lang.uppercase().ifBlank { "Track $id" } }
                    val extra = buildList {
                        if (title.isNotBlank() && !title.equals(baseLabel, ignoreCase = true) &&
                            !baseLabel.contains(title, ignoreCase = true)
                        ) {
                            add(title)
                        }
                        if (codec.isNotBlank()) add(codec)
                    }.joinToString(" · ")
                    val display = if (extra.isNotBlank()) "$baseLabel ($extra)" else baseLabel
                    rawAudio += WindowsMpvAudioTrack(
                        id = id,
                        lang = lang,
                        title = title,
                        codec = codec,
                        displayLabel = display,
                        selected = selected,
                    )
                }

                "sub" -> {
                    val classified = SubtitleLanguageFilter.classifySubtitleTrack(
                        language = lang,
                        label = title,
                        title = title,
                        isForcedFlag = forced,
                        isSdhFlag = sdh,
                    )
                    if (classified != null || external) {
                        val display = classified?.cleanLabel
                            ?: title.ifBlank { lang.uppercase().ifBlank { "Subtitle $id" } }
                        rawSubs += WindowsMpvSubTrack(
                            id = id,
                            lang = lang,
                            title = title,
                            displayLabel = display,
                            selected = selected,
                            external = external,
                        )
                    }
                }
            }
        }

        // Strict EN/FR audio filtering with graceful fallback to default track when zero EN/FR tracks exist
        val filteredAudio = AudioLanguageFilter.filterAndSortAudioTracks(
            tracks = rawAudio,
            preferredLanguage = preferredAudioLang,
            languageOf = { it.lang },
            labelOf = { it.displayLabel },
            titleOf = { it.title },
            isSelected = { it.selected },
        )

        return filteredAudio to rawSubs
    }

    companion object {
        private const val MPV_EVENT_NONE = 0
        private const val MPV_EVENT_SHUTDOWN = 1
        private const val MPV_EVENT_END_FILE = 7
        private const val MPV_EVENT_FILE_LOADED = 8
        private const val LIVE_SAFE_OFFSET_SEC = 10.0
        private const val LIVE_SAFE_OFFSET_MS = 10_000L
    }
}
