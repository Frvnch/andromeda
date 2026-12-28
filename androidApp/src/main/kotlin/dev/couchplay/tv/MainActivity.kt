package dev.couchplay.tv

import android.app.UiModeManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.media.MediaCodecList
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.Display
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import dev.couchplay.shared.data.live.LiveCreatorsMetadataProvider
import dev.couchplay.shared.data.simkl.SimklMarkStatus
import dev.couchplay.shared.data.sources.TorBoxProvider
import dev.couchplay.shared.data.update.UpdateInstallPhase
import dev.couchplay.shared.platform.AndroidFileStore
import dev.couchplay.shared.platform.AndroidSecureStore
import dev.couchplay.shared.platform.clearAndroidTvImageOkHttpIdleConnections
import dev.couchplay.shared.platform.configureAndroidTvImageLoader
import dev.couchplay.shared.platform.trimAndroidTvImageMemory
import dev.couchplay.shared.ui.CouchPlayApp
import dev.couchplay.shared.ui.CouchPlayController
import dev.couchplay.shared.ui.components.AppPlatform
import dev.couchplay.shared.ui.components.FocusTrapRegistry
import dev.couchplay.shared.ui.components.PlatformConfig
import dev.couchplay.tv.companion.TvCompanionServer
import dev.couchplay.tv.live.TvFollowingFeedProvider
import dev.couchplay.tv.live.TvLiveCreatorsHost
import dev.couchplay.tv.live.TvProviderAuthStore
import dev.couchplay.tv.live.TvProviderDeviceAuthClient
import dev.couchplay.tv.player.AndroidMedia3Player
import dev.couchplay.tv.player.AndroidTrailerPlayer
import dev.couchplay.tv.updater.AndroidAppUpdater
import dev.couchplay.tv.updater.ApkInstallResultReceiver
import java.io.File

class MainActivity : ComponentActivity() {
    private lateinit var controller: CouchPlayController
    private lateinit var companionServer: TvCompanionServer
    private lateinit var androidUpdater: AndroidAppUpdater
    private lateinit var liveMetadataProvider: LiveCreatorsMetadataProvider
    private lateinit var liveAuthStore: TvProviderAuthStore
    private lateinit var liveDeviceAuthClient: TvProviderDeviceAuthClient
    private lateinit var liveFollowingProvider: TvFollowingFeedProvider
    private var isWindowActive by mutableStateOf(true)
    private var wasBackgrounded: Boolean = false

    private fun detectAndroidPlatform(): PlatformConfig {
        val uiModeManager = getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        val isTvUiMode = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
        val hasLeanback = packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            packageManager.hasSystemFeature("android.software.leanback")
        val hasTouchscreen = packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
        val isTv = isTvUiMode || hasLeanback || !hasTouchscreen
        return PlatformConfig(
            platform = if (isTv) AppPlatform.TV else AppPlatform.TV, // androidApp targets TV / Chromecast
            isSimulatedTvOnDesktop = false,
        )
    }

    private fun detectAndroidVideoCapabilities(): Pair<String?, Boolean> {
        var supports4K = false
        var codecSupportsDolbyVision = false
        runCatching {
            val codecs = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            for (info in codecs) {
                if (info.isEncoder) continue
                for (type in info.supportedTypes) {
                    if (type.equals("video/dolby-vision", ignoreCase = true)) {
                        codecSupportsDolbyVision = true
                    }
                    if (type.equals("video/hevc", ignoreCase = true) || type.equals("video/avc", ignoreCase = true)) {
                        val isHardware = !info.name.startsWith("c2.android.", ignoreCase = true) &&
                            !info.name.startsWith("OMX.google.", ignoreCase = true)
                        if (isHardware) {
                            val vcaps = runCatching { info.getCapabilitiesForType(type).videoCapabilities }.getOrNull()
                            if (vcaps != null && vcaps.isSizeSupported(3840, 2160)) {
                                supports4K = true
                            }
                        }
                    }
                }
            }
        }
        val displaySupportsDolbyVision = runCatching {
            @Suppress("DEPRECATION")
            val activeDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display ?: windowManager.defaultDisplay
            } else {
                windowManager.defaultDisplay
            }
            val hdrTypes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                activeDisplay?.mode?.supportedHdrTypes
            } else {
                @Suppress("DEPRECATION")
                activeDisplay?.hdrCapabilities?.supportedHdrTypes
            }
            hdrTypes?.contains(Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION) == true
        }.getOrDefault(false)
        val supportsDolbyVision = codecSupportsDolbyVision && displaySupportsDolbyVision
        val maxQ = if (supports4K) null else "1080p"
        Log.i(
            "AndromedaTV",
            "Hardware video caps: supports4K=$supports4K maxQuality=${maxQ ?: "4K"} " +
                "codecDV=$codecSupportsDolbyVision displayDV=$displaySupportsDolbyVision supportsDolbyVision=$supportsDolbyVision",
        )
        return maxQ to supportsDolbyVision
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAndroidTvImageLoader(this)

        val stateStore = AndroidFileStore(File(filesDir, "couchplay_state.json"))
        val secretStore = AndroidSecureStore(this)
        val simklCache = AndroidFileStore(File(cacheDir, "simkl_watching_cache.json"))
        val espnTeamsCache = AndroidFileStore(File(cacheDir, "espn_teams_cache.json"))
        val (deviceMaxVideoQuality, deviceSupportsDolbyVision) = detectAndroidVideoCapabilities()
        androidUpdater = AndroidAppUpdater(applicationContext)
        androidUpdater.setActivityLauncher { settingsIntent ->
            if (isFinishing || isDestroyed || settingsIntent.resolveActivity(packageManager) == null) {
                false
            } else {
                runCatching {
                    runOnUiThread {
                        runCatching { startActivity(settingsIntent) }
                            .onFailure { err -> Log.w("AndromedaUpdater", "Foreground settings launch failed: ${err.message}") }
                    }
                    true
                }.getOrDefault(false)
            }
        }
        controller = CouchPlayController(
            stateFileStore = stateStore,
            secretStore = secretStore,
            simklCacheStore = simklCache,
            simklPendingStore = AndroidFileStore(File(filesDir, "simkl_pending_history.json")),
            espnTeamsCacheStore = espnTeamsCache,
            deviceMaxVideoQuality = deviceMaxVideoQuality,
            deviceSupportsDolbyVision = deviceSupportsDolbyVision,
            platformUpdater = androidUpdater,
        )
        ApkInstallResultReceiver.setActivityLauncher { confirmIntent ->
            if (isFinishing || isDestroyed) {
                false
            } else {
                runOnUiThread {
                    runCatching {
                        startActivity(confirmIntent)
                    }.onFailure { err ->
                        Log.w("AndromedaUpdater", "Foreground confirmIntent failed: ${err.message}")
                        if (!androidUpdater.launchPendingViaFileProvider(this)) {
                            controller.onNativeInstallResult(false, "Could not open installer prompt: ${err.message}")
                        }
                    }
                }
                true
            }
        }
        ApkInstallResultReceiver.setFallbackInstaller {
            androidUpdater.launchPendingViaFileProvider(this)
        }
        ApkInstallResultReceiver.setCallback { ok, errMsg ->
            runOnUiThread {
                controller.onNativeInstallResult(ok, errMsg)
            }
        }
        companionServer = TvCompanionServer(
            syncRepository = controller.store,
            secretStore = secretStore,
            simklManager = controller.simklManager,
            onSourcesOrSettingsChanged = { controller.onCompanionStateChanged() },
        )
        liveMetadataProvider = LiveCreatorsMetadataProvider()
        liveAuthStore = TvProviderAuthStore(applicationContext)
        liveDeviceAuthClient = TvProviderDeviceAuthClient(liveAuthStore)
        liveFollowingProvider = TvFollowingFeedProvider(applicationContext, liveAuthStore)
        val platformConfig = detectAndroidPlatform()

        setContent {
            val baseDensity = LocalDensity.current
            val widthPx = resources.displayMetrics.widthPixels
            // Match Mac Desktop's 1360dp reference width on 1080p & 4K TVs so the UI isn't
            // zoomed in (Chromecast HD's default 320dpi/2.0x density only yields 960x540dp).
            val tvDensity = remember(widthPx, baseDensity) {
                val scaled = if (widthPx > 0) widthPx / 1360f else baseDensity.density
                Density(density = scaled.coerceIn(1.0f, 4.0f), fontScale = 1.0f)
            }

            CompositionLocalProvider(LocalDensity provides tvDensity) {
                val profileState by controller.activeProfileState.collectAsState()
                val currentDestination by controller.destination.collectAsState()
                val focusTrapRegistry = remember { FocusTrapRegistry() }
                var companionUrl by remember { mutableStateOf<String?>(null) }
                var creatorsFullscreen by remember { mutableStateOf(false) }
                val needsTranslucentVideoWindow = creatorsFullscreen ||
                    currentDestination is dev.couchplay.shared.ui.AppDestination.Trailer

                DisposableEffect(needsTranslucentVideoWindow) {
                    if (needsTranslucentVideoWindow) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        // Allow Android 14 Chromium WebView SurfaceControl video underlays to show through
                        window.setFormat(android.graphics.PixelFormat.TRANSLUCENT)
                        window.setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        window.setBackgroundDrawable(ColorDrawable(AndroidColor.BLACK))
                    }
                    onDispose {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        window.setBackgroundDrawable(ColorDrawable(AndroidColor.BLACK))
                    }
                }

                BackHandler {
                    val handled = focusTrapRegistry.dispatchBack(
                        destination = controller.destination.value,
                        isOnboardingActive = controller.onboardingUi.value.active,
                        fallbackNavigateBack = { controller.navigateBack() },
                    )
                    if (!handled) {
                        finish()
                    }
                }

                CouchPlayApp(
                    controller = controller,
                    isMacDesktop = false,
                    platformConfig = platformConfig,
                    focusTrapRegistry = focusTrapRegistry,
                    isWindowActive = isWindowActive,
                    companionUrl = companionUrl,
                    creatorsFullscreen = creatorsFullscreen,
                    liveCreatorsContent = { isSettings ->
                        TvLiveCreatorsHost(
                            isSettings = isSettings,
                            profileState = profileState,
                            metadataProvider = liveMetadataProvider,
                            authStore = liveAuthStore,
                            deviceAuthClient = liveDeviceAuthClient,
                            followingProvider = liveFollowingProvider,
                            onUpdateLibrary = { nextLib ->
                                controller.updateLiveLibrary(
                                    profileId = profileState.profile.id,
                                    cloudUserId = profileState.profile.cloudUserId,
                                    library = nextLib,
                                )
                            },
                            onSyncCloud = { force -> controller.syncLiveLibraryFromCloud(force = force) },
                            onOpenSettings = { controller.openSettingsSection("LIVE_CREATORS") },
                            onFullscreenChanged = { creatorsFullscreen = it },
                        )
                    },
                    onStartCompanion = { companionUrl = companionServer.start() },
                    onStopCompanion = {
                        companionServer.stop()
                        companionUrl = null
                    },
                    trailerContent = { dest ->
                        AndroidTrailerPlayer(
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
                        AndroidMedia3Player(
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
            }
        }
        // Solid black window background ensures SurfaceView video hole-punching renders cleanly on Android TV
        window.setBackgroundDrawable(ColorDrawable(AndroidColor.BLACK))
    }

    override fun onStart() {
        super.onStart()
        isWindowActive = true
        if (wasBackgrounded) {
            wasBackgrounded = false
            if (::controller.isInitialized) {
                controller.onAppReturnedToForeground()
            }
        }
    }

    override fun onStop() {
        super.onStop()
        isWindowActive = false
        wasBackgrounded = true
    }

    override fun onResume() {
        super.onResume()
        if (::controller.isInitialized && ::androidUpdater.isInitialized) {
            val st = controller.updateUi.value
            if (st.modalVisible &&
                st.phase == UpdateInstallPhase.NEEDS_PERMISSION &&
                androidUpdater.canInstallPackagesDirectly()
            ) {
                controller.resumeUpdateInstallAfterPermission()
            }
        }
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
                level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> {
                trimAndroidTvImageMemory(this, trimAll = true)
                clearAndroidTvImageOkHttpIdleConnections()
                if (::controller.isInitialized) {
                    controller.trimReloadableCachesOnMemoryPressure()
                }
                if (::liveFollowingProvider.isInitialized) {
                    liveFollowingProvider.trimMemory(clearFollows = level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
                }
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE -> {
                trimAndroidTvImageMemory(this, trimAll = false)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::androidUpdater.isInitialized) androidUpdater.setActivityLauncher(null)
        ApkInstallResultReceiver.setActivityLauncher(null)
        ApkInstallResultReceiver.setFallbackInstaller(null)
        ApkInstallResultReceiver.setCallback(null)
        if (::companionServer.isInitialized) companionServer.stop()
        if (::liveFollowingProvider.isInitialized) liveFollowingProvider.close()
        if (::liveMetadataProvider.isInitialized) liveMetadataProvider.close()
        if (::controller.isInitialized) controller.dispose()
    }
}
