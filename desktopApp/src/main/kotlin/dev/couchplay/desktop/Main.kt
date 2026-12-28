package dev.couchplay.desktop

import androidx.compose.ui.awt.SwingPanel
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toPainter
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import dev.couchplay.desktop.player.DesktopPlayerScreen
import dev.couchplay.desktop.player.DesktopTrailerScreen
import dev.couchplay.desktop.player.MacEmbeddedNativeBridge
import java.awt.BorderLayout
import javax.swing.JDialog
import javax.swing.JPanel
import dev.couchplay.desktop.player.WindowsWakeLock
import dev.couchplay.desktop.updater.DesktopAppUpdater
import dev.couchplay.shared.data.simkl.SimklMarkStatus
import dev.couchplay.shared.data.sources.TorBoxProvider
import dev.couchplay.shared.platform.DesktopFileStore
import dev.couchplay.shared.platform.DesktopSecureStore
import dev.couchplay.shared.platform.clearDesktopImageMemoryCache
import dev.couchplay.shared.platform.configureDesktopImageLoader
import dev.couchplay.shared.ui.AppDestination
import dev.couchplay.shared.ui.CouchPlayApp
import dev.couchplay.shared.ui.CouchPlayController
import dev.couchplay.shared.ui.NavTab
import dev.couchplay.shared.ui.components.AppPlatform
import dev.couchplay.shared.ui.components.FocusTrapRegistry
import dev.couchplay.shared.ui.components.PlatformConfig
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image as SkiaImage
import java.awt.Color as AwtColor
import java.awt.Window as AwtWindow
import java.io.File
import javax.imageio.ImageIO
import kotlin.concurrent.thread
import kotlin.system.exitProcess

private interface Dwmapi : Library {
    fun DwmSetWindowAttribute(
        hwnd: Pointer,
        dwAttribute: Int,
        pvAttribute: IntByReference,
        cbAttribute: Int,
    ): Int
}

private interface Kernel32Mem : com.sun.jna.win32.StdCallLibrary {
    fun GetCurrentProcess(): Pointer?
    fun SetProcessWorkingSetSize(
        hProcess: Pointer?,
        dwMinimumWorkingSetSize: Pointer?,
        dwMaximumWorkingSetSize: Pointer?,
    ): Boolean
}

private object WindowsMemoryTrim {
    private val kernel32: Kernel32Mem? by lazy {
        runCatching { Native.load("kernel32", Kernel32Mem::class.java) }.getOrNull()
    }

    fun trimWorkingSet() {
        runCatching {
            val k32 = kernel32 ?: return
            val proc = k32.GetCurrentProcess() ?: return
            val minusOne = Pointer.createConstant(-1L)
            k32.SetProcessWorkingSetSize(proc, minusOne, minusOne)
        }
    }
}

private fun applyWindowsDarkTitleBar(window: AwtWindow) {
    runCatching {
        val hwnd = Native.getComponentPointer(window) ?: return
        val dwmapi = Native.load("dwmapi", Dwmapi::class.java)
        val enableDark = IntByReference(1)
        // Windows 11 / Windows 10 20H1+ (DWMWA_USE_IMMERSIVE_DARK_MODE = 20)
        val hr = dwmapi.DwmSetWindowAttribute(hwnd, 20, enableDark, 4)
        if (hr != 0) {
            // Older Windows 10 1903/1909 fallback (attribute 19)
            dwmapi.DwmSetWindowAttribute(hwnd, 19, enableDark, 4)
        }
        // Windows 11 pure OLED black caption bar (DWMWA_CAPTION_COLOR = 35, COLORREF = 0x00BBGGRR for #000000)
        dwmapi.DwmSetWindowAttribute(hwnd, 35, IntByReference(0x00000000), 4)
    }
}

fun main(args: Array<String>) {
    val osName = System.getProperty("os.name").orEmpty().lowercase()
    val isMac = MacEmbeddedNativeBridge.isMacOs()
    val isWindows = osName.contains("win")
    if (isMac) {
        System.setProperty("apple.awt.application.appearance", "NSAppearanceNameDarkAqua")
        System.setProperty("apple.awt.application.name", "Andromeda")
    }

    val initialPlatformConfig = PlatformConfig.resolveDesktopPlatform(
        args = args,
        modeProperty = System.getProperty("andromeda.mode"),
        modeEnv = System.getenv("ANDROMEDA_MODE"),
    )

    application {
        val dataDir = DesktopSecureStore.defaultDataDir()
        remember {
            configureDesktopImageLoader(dataDir.resolve("cache"), isMacOs = isMac)
            true
        }
        val controllerHolder = remember { arrayOfNulls<CouchPlayController>(1) }
        val desktopUpdater = remember {
            DesktopAppUpdater(
                onRequestAppShutdownForRelaunch = {
                    javax.swing.SwingUtilities.invokeLater {
                        WindowsWakeLock.release()
                        if (MacEmbeddedNativeBridge.ensureLoaded()) {
                            runCatching { MacEmbeddedNativeBridge.unregisterLifecycleObserver() }
                            MacEmbeddedNativeBridge.nativeDetach()
                        }
                        controllerHolder[0]?.dispose()
                        exitApplication()
                    }
                    // Guarantee JVM exits cleanly even if OkHttp/coroutine keep-alive threads linger
                    thread(isDaemon = true, name = "andromeda-update-exit") {
                        runCatching { Thread.sleep(1_500L) }
                        exitProcess(0)
                    }
                },
            )
        }
        val extraLocalSports = remember {
            val raw = System.getenv("ANDROMEDA_EXTRA_SPORTS_ADDON_URL")?.trim().orEmpty()
            if (raw.isBlank()) {
                emptyList()
            } else {
                raw.split(',').mapNotNull { entry ->
                    val url = entry.trim()
                    if (url.startsWith("http")) {
                        dev.couchplay.shared.data.cloud.SportsAddonDto(
                            id = "local_sport_${url.hashCode().toUInt()}",
                            manifestUrl = url,
                            name = System.getenv("ANDROMEDA_EXTRA_SPORTS_ADDON_NAME")?.trim().orEmpty(),
                            enabled = true,
                        )
                    } else null
                }
            }
        }
        val isMacOs = remember { System.getProperty("os.name").orEmpty().lowercase().contains("mac") }
        val controller = remember {
            CouchPlayController(
                stateFileStore = DesktopFileStore(dataDir.resolve("couchplay_state.json")),
                secretStore = DesktopSecureStore(dataDir.resolve("secrets.json")),
                simklCacheStore = DesktopFileStore(dataDir.resolve("simkl_watching_cache.json")),
                simklPendingStore = DesktopFileStore(dataDir.resolve("simkl_pending_history.json")),
                espnTeamsCacheStore = DesktopFileStore(dataDir.resolve("espn_teams_cache.json")),
                // macOS embedded vo=libmpv (OpenGL) cannot decode Dolby Vision Profile 5 (IPTPQc2);
                // Windows uses vo=gpu-next (libplacebo) which tone-maps Profile 5 cleanly.
                deviceSupportsDolbyVision = !isMacOs,
                platformUpdater = desktopUpdater,
                extraLocalSportsAddons = extraLocalSports,
            ).also { controllerHolder[0] = it }
        }
        val focusTrapRegistry = remember { FocusTrapRegistry() }
        var platformConfig by remember { mutableStateOf(initialPlatformConfig) }

        val windowIcon = remember {
            runCatching {
                val stream = Thread.currentThread().contextClassLoader.getResourceAsStream("andromeda_icon.png")
                stream?.use { ImageIO.read(it)?.toPainter() }
            }.getOrNull()
        }

        val captureDir: File? = remember {
            val raw = System.getenv("ANDROMEDA_CAPTURE_DIR")?.trim().orEmpty()
            if (raw.isEmpty()) {
                null
            } else {
                val candidate = File(raw)
                if (candidate.isAbsolute) {
                    candidate
                } else {
                    val cwd = File(System.getProperty("user.dir") ?: ".")
                    val base = if (cwd.name == "desktopApp" && File(cwd.parentFile, "settings.gradle.kts").isFile) {
                        cwd.parentFile
                    } else {
                        cwd
                    }
                    File(base, raw).canonicalFile
                }
            }
        }

        val mainState = rememberWindowState(
            placement = if (captureDir != null) WindowPlacement.Floating else if (isWindows) WindowPlacement.Fullscreen else WindowPlacement.Floating,
            width = if (captureDir != null) 1440.dp else 1360.dp,
            height = if (captureDir != null) 900.dp else 820.dp,
        )
        var creatorsFullscreen by remember { mutableStateOf(false) }
        var previousPlacement by remember { mutableStateOf(WindowPlacement.Floating) }
        var isAppWindowActive by remember { mutableStateOf(true) }
        val creatorsRef = remember { arrayOfNulls<LiveCreatorsPane>(1) }
        Window(
            onCloseRequest = {
                WindowsWakeLock.release()
                if (MacEmbeddedNativeBridge.ensureLoaded()) {
                    runCatching { MacEmbeddedNativeBridge.unregisterLifecycleObserver() }
                    MacEmbeddedNativeBridge.nativeDetach()
                }
                controller.dispose()
                desktopUpdater.applyStagedSilentUpdateOnExit()
                exitApplication()
            },
            title = if (platformConfig.isSimulatedTvOnDesktop) "Andromeda (TV Mode)" else "Andromeda",
            icon = windowIcon,
            state = mainState,
            onPreviewKeyEvent = { ev ->
                if (ev.type == KeyEventType.KeyDown) {
                    // Dev toggle for TV remote navigation on Desktop: Cmd+Shift+T (or Ctrl+Shift+T)
                    if (ev.key == Key.T && ev.isShiftPressed && (ev.isMetaPressed || ev.isCtrlPressed)) {
                        platformConfig = if (platformConfig.isTV) {
                            PlatformConfig(platform = AppPlatform.DESKTOP, isSimulatedTvOnDesktop = false)
                        } else {
                            PlatformConfig(platform = AppPlatform.TV, isSimulatedTvOnDesktop = true)
                        }
                        return@Window true
                    }
                    if (ev.key == Key.Escape || ev.key == Key.Back) {
                        return@Window focusTrapRegistry.dispatchBack(
                            destination = controller.destination.value,
                            isOnboardingActive = controller.onboardingUi.value.active,
                            fallbackNavigateBack = { controller.navigateBack() },
                        )
                    }
                }
                false
            },
        ) {
            LaunchedEffect(isMac, isWindows) {
                val oledVoid = AwtColor(0, 0, 0)
                window.background = oledVoid
                window.rootPane.background = oledVoid
                if (isMac) {
                    window.rootPane.putClientProperty("apple.awt.fullWindowContent", true)
                    window.rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
                    window.rootPane.putClientProperty("apple.awt.windowTitleVisible", false)
                } else if (isWindows) {
                    applyWindowsDarkTitleBar(window)
                }
            }

            if (isMac || isWindows) {
                DisposableEffect(window, controller) {
                    var windowMinimized = (window.extendedState and java.awt.Frame.ICONIFIED) != 0
                    var windowFocused = window.isActive
                    var windowVisible = window.isShowing
                    var nativeVisible = true
                    val minimizeTrimTimer: javax.swing.Timer? = if (isWindows) {
                        javax.swing.Timer(350) {
                            if (windowMinimized || !windowVisible) {
                                thread(isDaemon = true, name = "andromeda-win-mem-trim") {
                                    runCatching { System.gc() }
                                    WindowsMemoryTrim.trimWorkingSet()
                                }
                            }
                        }.apply { isRepeats = false }
                    } else {
                        null
                    }
                    fun syncWindowActiveState() {
                        val active = !windowMinimized && windowFocused && windowVisible && nativeVisible
                        isAppWindowActive = active
                        if (active) {
                            minimizeTrimTimer?.stop()
                        } else if (isWindows && (windowMinimized || !windowVisible)) {
                            clearDesktopImageMemoryCache(trimOnly = false)
                            controller.trimReloadableCachesOnMemoryPressure()
                            creatorsRef[0]?.closeIfInactive()
                            minimizeTrimTimer?.restart()
                        } else {
                            clearDesktopImageMemoryCache(trimOnly = true)
                        }
                    }
                    val adapter = object : java.awt.event.WindowAdapter() {
                        override fun windowIconified(e: java.awt.event.WindowEvent) {
                            windowMinimized = true
                            syncWindowActiveState()
                        }
                        override fun windowDeiconified(e: java.awt.event.WindowEvent) {
                            windowMinimized = false
                            syncWindowActiveState()
                        }
                        override fun windowActivated(e: java.awt.event.WindowEvent) {
                            windowFocused = true
                            syncWindowActiveState()
                        }
                        override fun windowDeactivated(e: java.awt.event.WindowEvent) {
                            windowFocused = false
                            syncWindowActiveState()
                        }
                    }
                    val stateListener = java.awt.event.WindowStateListener { e ->
                        windowMinimized = (e.newState and java.awt.Frame.ICONIFIED) != 0
                        syncWindowActiveState()
                    }
                    val componentListener = object : java.awt.event.ComponentAdapter() {
                        override fun componentHidden(e: java.awt.event.ComponentEvent) {
                            windowVisible = false
                            syncWindowActiveState()
                        }
                        override fun componentShown(e: java.awt.event.ComponentEvent) {
                            windowVisible = true
                            syncWindowActiveState()
                        }
                    }
                    window.addWindowListener(adapter)
                    window.addWindowStateListener(stateListener)
                    window.addComponentListener(componentListener)
                    if (isMac) {
                        runCatching {
                            MacEmbeddedNativeBridge.registerLifecycleObserver(window) { json ->
                                javax.swing.SwingUtilities.invokeLater {
                                    when {
                                        json.contains("\"memoryPressure\"") -> {
                                            clearDesktopImageMemoryCache(trimOnly = false)
                                            controller.trimReloadableCachesOnMemoryPressure()
                                        }
                                        json.contains("\"windowActive\"") -> {
                                            nativeVisible = json.contains("\"active\":true")
                                            syncWindowActiveState()
                                        }
                                    }
                                }
                            }
                        }
                    }
                    onDispose {
                        minimizeTrimTimer?.stop()
                        window.removeWindowListener(adapter)
                        window.removeWindowStateListener(stateListener)
                        window.removeComponentListener(componentListener)
                        if (isMac) {
                            runCatching { MacEmbeddedNativeBridge.unregisterLifecycleObserver() }
                        }
                    }
                }
            }

            LaunchedEffect(Unit) {
                if (System.getenv("ANDROMEDA_PREVIEW_UPDATE") != null) {
                    kotlinx.coroutines.delay(4000)
                    controller.previewUpdateAvailableModal()
                }
            }
            val profileState by controller.activeProfileState.collectAsState()

            val profile = profileState.profile
            val livePreviewExecutable = LiveCreatorsPane.hotReloadExecutable()
            val creators = remember(profile.id, profile.cloudUserId, isMac, livePreviewExecutable) {
                if (isMac || isWindows) LiveCreatorsPane.bundled(profile, livePreviewExecutable)?.apply {
                    onLibrary = { controller.updateLiveLibrary(profile.id, profile.cloudUserId, it) }
                } else null
            }
            DisposableEffect(creators) {
                creatorsRef[0] = creators
                onDispose {
                    if (creatorsRef[0] === creators) creatorsRef[0] = null
                    creators?.close()
                }
            }
            LaunchedEffect(creators, profileState.preferences.accentColorHex, profileState.preferences.uiLanguage, profileState.preferences.liveLibrary) {
                creators?.update(profileState.preferences)
            }
            val captureGraphicsLayer = if (captureDir != null) rememberGraphicsLayer() else null
            if (captureDir != null && captureGraphicsLayer != null) {
                LaunchedEffect(captureDir) {
                    captureDir.mkdirs()
                    suspend fun snap(fileName: String, settleMs: Long = 2_800L, ready: () -> Boolean = { true }) {
                        val deadline = System.currentTimeMillis() + 10_000L
                        while (!ready() && System.currentTimeMillis() < deadline) {
                            kotlinx.coroutines.delay(200L)
                        }
                        kotlinx.coroutines.delay(settleMs)
                        withFrameNanos { }
                        withFrameNanos { }
                        val skiaBitmap = captureGraphicsLayer.toImageBitmap().asSkiaBitmap()
                        val pngBytes = SkiaImage.makeFromBitmap(skiaBitmap)
                            .encodeToData(EncodedImageFormat.PNG)
                            ?.bytes
                        if (pngBytes != null && pngBytes.isNotEmpty()) {
                            val outFile = File(captureDir, fileName)
                            outFile.writeBytes(pngBytes)
                            println("[ANDROMEDA_CAPTURE] Saved ${outFile.absolutePath} (${pngBytes.size} bytes)")
                        } else {
                            println("[ANDROMEDA_CAPTURE] Failed to encode $fileName")
                        }
                    }

                    // 1) Desktop Pass (1440x900)
                    platformConfig = PlatformConfig(platform = AppPlatform.DESKTOP, isSimulatedTvOnDesktop = false)
                    mainState.size = DpSize(1440.dp, 900.dp)
                    controller.selectTab(NavTab.HOME)
                    snap("desktop-01-home.png", settleMs = 3_000L) {
                        !controller.homeLoading.value && controller.homeRows.value.any { it.items.isNotEmpty() }
                    }

                    var sampleItem = controller.homeRows.value
                        .asSequence()
                        .flatMap { it.items.asSequence() }
                        .firstOrNull { !it.isLiveEvent && !it.posterUrl.isNullOrBlank() }
                        ?: controller.homeRows.value.firstOrNull { it.items.isNotEmpty() }?.items?.firstOrNull()

                    controller.selectTab(NavTab.DISCOVER)
                    snap("desktop-02-discover.png", settleMs = 2_800L) {
                        !controller.catalogLoading.value && controller.catalogItems.value.isNotEmpty()
                    }
                    if (sampleItem == null) {
                        sampleItem = controller.catalogItems.value.firstOrNull { !it.isLiveEvent }
                            ?: controller.catalogItems.value.firstOrNull()
                    }

                    if (sampleItem != null) {
                        controller.openDetail(sampleItem)
                        snap("desktop-03-details.png", settleMs = 3_000L) {
                            !controller.detailLoading.value && controller.detailState.value != null
                        }
                        if (controller.destination.value !is AppDestination.Browse) {
                            controller.navigateBack()
                        }
                    }

                    controller.selectTab(NavTab.SIMKL)
                    snap("desktop-04-library.png", settleMs = 2_800L)

                    controller.selectTab(NavTab.LIVE_SPORTS)
                    snap("desktop-05-live-sports.png", settleMs = 2_800L)

                    controller.selectTab(NavTab.SETTINGS)
                    snap("desktop-06-settings.png", settleMs = 2_500L)

                    // 2) TV Mode Pass (1920x1080)
                    platformConfig = PlatformConfig(platform = AppPlatform.TV, isSimulatedTvOnDesktop = true)
                    mainState.size = DpSize(1920.dp, 1080.dp)
                    controller.selectTab(NavTab.HOME)
                    snap("tv-01-home.png", settleMs = 3_000L)

                    if (sampleItem != null) {
                        controller.openDetail(sampleItem)
                        snap("tv-02-details.png", settleMs = 3_000L) {
                            !controller.detailLoading.value && controller.detailState.value != null
                        }
                        if (controller.destination.value !is AppDestination.Browse) {
                            controller.navigateBack()
                        }
                    }

                    controller.selectTab(NavTab.SIMKL)
                    snap("tv-03-library.png", settleMs = 2_800L)

                    println("[ANDROMEDA_CAPTURE] Tour complete -> ${captureDir.absolutePath}")
                    WindowsWakeLock.release()
                    if (MacEmbeddedNativeBridge.ensureLoaded()) {
                        runCatching { MacEmbeddedNativeBridge.unregisterLifecycleObserver() }
                        MacEmbeddedNativeBridge.nativeDetach()
                    }
                    controller.dispose()
                    exitApplication()
                    thread(isDaemon = true, name = "andromeda-capture-exit") {
                        runCatching { Thread.sleep(500L) }
                        exitProcess(0)
                    }
                }
            }
            val rootModifier = if (captureGraphicsLayer != null) {
                androidx.compose.ui.Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        captureGraphicsLayer.record { this@drawWithContent.drawContent() }
                        drawLayer(captureGraphicsLayer)
                    }
            } else {
                androidx.compose.ui.Modifier.fillMaxSize()
            }
            androidx.compose.foundation.layout.Box(rootModifier) {
            CouchPlayApp(
                creatorsFullscreen = creatorsFullscreen,
                liveCreatorsContent = if (creators != null) { settings ->
                    androidx.compose.runtime.key(creators) {
                        val cinema = remember(window, creators) {
                            if (isWindows) WindowsLiveCinema(window, creators) else null
                        }
                        SwingPanel(
                            background = androidx.compose.ui.graphics.Color.Black,
                            factory = { cinema?.embedded ?: creators },
                            modifier = androidx.compose.ui.Modifier.fillMaxSize()
                        )
                        DisposableEffect(creators, settings, profileState.profile.id) {
                            creators.showPage(settings, profileState.preferences) { enabled ->
                                if (cinema != null) {
                                    cinema.setFullscreen(enabled)
                                } else if (enabled != creatorsFullscreen) {
                                    if (enabled) previousPlacement = mainState.placement
                                    mainState.placement = if (enabled) WindowPlacement.Fullscreen else previousPlacement
                                    creatorsFullscreen = enabled
                                }
                            }
                            onDispose {
                                creators.leave()
                                cinema?.dispose()
                            }
                        }
                    }
                } else null,
                controller = controller,
                isMacDesktop = isMac,
                platformConfig = platformConfig,
                focusTrapRegistry = focusTrapRegistry,
                isWindowActive = isAppWindowActive,
                trailerContent = { dest ->
                    DesktopTrailerScreen(
                        hostWindow = window,
                        youtubeId = dest.youtubeId,
                        title = dest.title,
                        onExit = { controller.navigateBack() },
                    )
                },
                playerContent = { dest ->
                    val playerSegments by controller.playerSegments.collectAsState()
                    val searchingExternalSubs by controller.searchingExternalSubs.collectAsState()
                    val watchPartySession by controller.watchPartySession.collectAsState()
                    val effectivePlayerSettings = remember(profileState.playerSettings, dest.item) {
                        controller.effectivePlayerSettingsFor(dest.item)
                    }
                    DesktopPlayerScreen(
                        hostWindow = window,
                        item = dest.item,
                        detail = dest.detail,
                        stream = dest.stream,
                        allStreams = dest.allStreams,
                        externalSubtitles = dest.externalSubtitles,
                        season = dest.season,
                        episode = dest.episode,
                        episodeTitle = dest.episodeTitle,
                        startPositionMs = dest.startPositionMs,
                        expectedRuntimeSec = dest.expectedRuntimeSec,
                        playerSettings = if (watchPartySession?.isHost == false) effectivePlayerSettings.copy(preferredSubLang = "explicit_off") else effectivePlayerSettings,
                        preferredLanguage = profileState.preferences.contentLanguage,
                        simklConfig = profileState.simkl,
                        segments = playerSegments,
                        searchingExternalSubtitles = searchingExternalSubs,
                        watchPartySession = watchPartySession,
                        watchPartyRemoteCommands = controller.watchPartyRemoteCommands,
                        onWatchPartyMediaReady = { controller.onWatchPartyMediaReady() },
                        onWatchPartyUserAction = { playing, posMs, isSeek ->
                            controller.onWatchPartyUserAction(playing, posMs, isSeek)
                        },
                        onWatchPartyLocalPlaybackState = { playing, posMs ->
                            controller.onWatchPartyLocalPlaybackState(playing, posMs)
                        },
                        onWatchPartyCaption = controller::onWatchPartyCaption,
                        onWatchPartyLocalBuffering = { buf -> controller.onWatchPartyLocalBuffering(buf) },
                        onWatchPartyToggleGuestControls = { allow -> controller.toggleWatchPartyGuestControls(allow) },
                        onWatchPartyEndOrLeave = { controller.endOrLeaveWatchParty() },
                        onSearchExternalSubtitles = { controller.searchExternalSubtitlesForActivePlayer() },
                        onRememberAudioTrack = { lang, label -> controller.rememberShowAudioPreference(dest.item, lang, label) },
                        onRememberSubtitleTrack = { lang, isOff -> controller.rememberShowSubtitlePreference(dest.item, lang, isOff) },
                        onRememberStream = { st -> controller.rememberShowStreamPreference(dest.item, st) },
                        onUpdateSettings = { controller.updatePlayerSettings(it) },
                        onSaveProgress = { pos, dur, url ->
                            if (!dest.item.isLiveEvent && !dest.stream.isLive) {
                                val matchedStream = dest.allStreams.firstOrNull { it.url == url } ?: dest.stream
                                controller.saveWatchProgress(
                                    item = dest.item,
                                    season = dest.season,
                                    episode = dest.episode,
                                    episodeTitle = dest.episodeTitle,
                                    positionMs = pos,
                                    durationMs = dur,
                                    streamUrl = url,
                                    isTorBoxStream = TorBoxProvider.isTorBoxStream(matchedStream),
                                    expectedRuntimeSec = dest.expectedRuntimeSec,
                                )
                            }
                        },
                        onSwitchStream = { newStream, pos ->
                            controller.startPlaybackWithStream(
                                item = dest.item,
                                detail = dest.detail,
                                stream = newStream,
                                allStreams = dest.allStreams,
                                season = dest.season,
                                episode = dest.episode,
                                episodeTitle = dest.episodeTitle,
                                startPositionMs = pos,
                                rememberStream = false,
                            )
                        },
                        onPlayEpisode = { ep ->
                            dest.detail?.let { controller.playEpisode(it, ep) }
                        },
                        onResolveSimklCandidate = { mItem, s, e, epTitle ->
                            if (mItem.isLiveEvent || dest.stream.isLive) null
                            else controller.resolveSimklForPrompt(mItem, s, e, epTitle)
                        },
                        onConfirmSimklMark = { cand ->
                            val res = controller.markSimklWatched(cand)
                            (res.status == SimklMarkStatus.OK) to res.message
                        },
                        onFirstFrameRendered = { controller.onPlaybackFirstFrameRendered() },
                        onExit = { controller.navigateBack() },
                    )
                },
            )
            if (isWindows) {
                WindowsTopControls(
                    onMinimize = { window.isMinimized = true },
                    onToggleFullscreen = {
                        mainState.placement = if (mainState.placement == WindowPlacement.Fullscreen) WindowPlacement.Floating else WindowPlacement.Fullscreen
                    },
                    onClose = { window.dispatchEvent(java.awt.event.WindowEvent(window, java.awt.event.WindowEvent.WINDOW_CLOSING)) },
                    isFullscreen = mainState.placement == WindowPlacement.Fullscreen,
                )
            }
            }
        }
    }
}

// A full-window SwingPanel can turn white over the Windows Compose surface.
// Keep its host mounted and move the same playing pane into an owned Swing
// window so playback, input and the profile session survive both transitions.
private class WindowsLiveCinema(private val owner: AwtWindow, private val pane: LiveCreatorsPane) {
    val embedded = JPanel(BorderLayout()).apply {
        background = AwtColor.BLACK
        add(pane)
    }
    private var dialog: JDialog? = null

    fun setFullscreen(enabled: Boolean) {
        if (enabled == (dialog != null)) return
        if (enabled) {
            dialog = JDialog(owner).apply {
                isUndecorated = true
                background = AwtColor.BLACK
                contentPane.background = AwtColor.BLACK
                defaultCloseOperation = JDialog.DO_NOTHING_ON_CLOSE
                addWindowListener(object : java.awt.event.WindowAdapter() {
                    override fun windowClosing(e: java.awt.event.WindowEvent) {
                        pane.exitCinema()
                    }
                })
                bounds = owner.graphicsConfiguration.bounds
                contentPane.add(pane)
                isVisible = true
            }
        } else {
            embedded.add(pane)
            dialog?.dispose()
            dialog = null
            embedded.revalidate()
            embedded.repaint()
        }
        pane.requestFocusInWindow()
    }

    fun dispose() {
        val dlg = dialog ?: return
        dialog = null
        if (pane.parent !== embedded) {
            embedded.add(pane)
            embedded.revalidate()
            embedded.repaint()
        }
        runCatching { dlg.dispose() }
    }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@androidx.compose.runtime.Composable
private fun BoxScope.WindowsTopControls(
    onMinimize: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onClose: () -> Unit,
    isFullscreen: Boolean,
) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(shown) {
        if (shown) { kotlinx.coroutines.delay(3500); shown = false }
    }
    val ptr = androidx.compose.ui.input.pointer.PointerEventType
    androidx.compose.foundation.layout.Box(
        androidx.compose.ui.Modifier
            .align(androidx.compose.ui.Alignment.TopCenter)
            .fillMaxWidth()
            .height(if (shown) 56.dp else 6.dp)
            .onPointerEvent(ptr.Move) { shown = true }
            .onPointerEvent(ptr.Enter) { shown = true },
    ) {
        androidx.compose.animation.AnimatedVisibility(
            visible = shown,
            modifier = androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.TopEnd),
        ) {
            androidx.compose.foundation.layout.Row(
                androidx.compose.ui.Modifier
                    .padding(10.dp)
                    .background(androidx.compose.ui.graphics.Color(0xD41B1B1F), androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp),
            ) {
                listOf(
                    "\u2013" to onMinimize,
                    (if (isFullscreen) "\u2750" else "\u26F6") to onToggleFullscreen,
                    "\u2715" to onClose,
                ).forEach { (glyph, action) ->
                    androidx.compose.foundation.layout.Box(
                        androidx.compose.ui.Modifier
                            .size(40.dp, 32.dp)
                            .clickable(onClick = action),
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                    ) {
                        androidx.compose.material3.Text(glyph, color = androidx.compose.ui.graphics.Color.White, fontSize = 15.sp)
                    }
                }
            }
        }
    }
}
