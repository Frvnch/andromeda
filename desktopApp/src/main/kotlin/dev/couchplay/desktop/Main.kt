package dev.couchplay.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import dev.couchplay.desktop.player.DesktopPlayerScreen
import dev.couchplay.desktop.player.DesktopTrailerScreen
import dev.couchplay.desktop.player.MacEmbeddedNativeBridge
import dev.couchplay.desktop.updater.MacAppUpdater
import dev.couchplay.shared.data.simkl.SimklMarkStatus
import dev.couchplay.shared.platform.DesktopFileStore
import dev.couchplay.shared.platform.DesktopSecureStore
import dev.couchplay.shared.ui.CouchPlayApp
import dev.couchplay.shared.ui.CouchPlayController
import dev.couchplay.shared.ui.components.AppPlatform
import dev.couchplay.shared.ui.components.FocusTrapRegistry
import dev.couchplay.shared.ui.components.PlatformConfig
import javax.imageio.ImageIO

fun main(args: Array<String>) {
    val isMac = MacEmbeddedNativeBridge.isMacOs()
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
        val controllerHolder = remember { arrayOfNulls<CouchPlayController>(1) }
        val macUpdater = remember {
            MacAppUpdater(
                onRequestAppShutdownForRelaunch = {
                    javax.swing.SwingUtilities.invokeLater {
                        if (MacEmbeddedNativeBridge.ensureLoaded()) {
                            MacEmbeddedNativeBridge.nativeDetach()
                        }
                        controllerHolder[0]?.dispose()
                        exitApplication()
                    }
                },
            )
        }
        val controller = remember {
            CouchPlayController(
                stateFileStore = DesktopFileStore(dataDir.resolve("couchplay_state.json")),
                secretStore = DesktopSecureStore(dataDir.resolve("secrets.json")),
                simklCacheStore = DesktopFileStore(dataDir.resolve("simkl_watching_cache.json")),
                platformUpdater = macUpdater,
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

        Window(
            onCloseRequest = {
                if (MacEmbeddedNativeBridge.ensureLoaded()) {
                    MacEmbeddedNativeBridge.nativeDetach()
                }
                controller.dispose()
                exitApplication()
            },
            title = if (platformConfig.isSimulatedTvOnDesktop) "Andromeda (TV Mode)" else "Andromeda",
            icon = windowIcon,
            state = rememberWindowState(width = 1360.dp, height = 820.dp),
            onPreviewKeyEvent = { ev ->
                if (ev.type == KeyEventType.KeyDown) {
                    // Dev toggle for TV remote navigation on Mac: Cmd+Shift+T (or Ctrl+Shift+T)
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
            LaunchedEffect(isMac) {
                if (isMac) {
                    window.rootPane.putClientProperty("apple.awt.fullWindowContent", true)
                    window.rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
                    window.rootPane.putClientProperty("apple.awt.windowTitleVisible", false)
                }
            }

            val profileState by controller.activeProfileState.collectAsState()

            CouchPlayApp(
                controller = controller,
                isMacDesktop = isMac,
                platformConfig = platformConfig,
                focusTrapRegistry = focusTrapRegistry,
                trailerContent = { dest ->
                    DesktopTrailerScreen(
                        hostWindow = window,
                        youtubeId = dest.youtubeId,
                        title = dest.title,
                        onExit = { controller.navigateBack() },
                    )
                },
                playerContent = { dest ->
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
                        playerSettings = profileState.playerSettings,
                        simklConfig = profileState.simkl,
                        onUpdateSettings = { controller.updatePlayerSettings(it) },
                        onSaveProgress = { pos, dur, url ->
                            controller.saveWatchProgress(
                                item = dest.item,
                                season = dest.season,
                                episode = dest.episode,
                                episodeTitle = dest.episodeTitle,
                                positionMs = pos,
                                durationMs = dur,
                                streamUrl = url,
                            )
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
                            )
                        },
                        onPlayEpisode = { ep ->
                            dest.detail?.let { controller.playEpisode(it, ep) }
                        },
                        onResolveSimklCandidate = { mItem, s, e, epTitle ->
                            controller.resolveSimklForPrompt(mItem, s, e, epTitle)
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
        }
    }
}
