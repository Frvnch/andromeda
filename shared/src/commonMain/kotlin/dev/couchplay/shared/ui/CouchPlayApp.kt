package dev.couchplay.shared.ui

import dev.couchplay.shared.ui.components.AlertToastCard
import dev.couchplay.shared.ui.components.AlertToastVariant
import dev.couchplay.shared.ui.components.InsetToast
import dev.couchplay.shared.ui.components.inferAlertToastVariant
import dev.couchplay.shared.ui.components.splitAlertToastMessage
import dev.couchplay.shared.ui.theme.LocalAndromedaAccent
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import dev.couchplay.shared.ui.components.InsetToastStack
import dev.couchplay.shared.model.watchStatusKey
import dev.couchplay.shared.model.AppNotificationCategory
import dev.couchplay.shared.model.AppNotificationItem
import dev.couchplay.shared.model.isFutureUnreleased
import dev.couchplay.shared.model.isHiddenCatalogPlaceholder
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.model.ContentCategory
import dev.couchplay.shared.model.EpisodeKey
import dev.couchplay.shared.model.MediaDetail
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.ShowWatchedHistory
import dev.couchplay.shared.model.UserProfile
import dev.couchplay.shared.model.WatchedIndex
import dev.couchplay.shared.model.WatchProgress
import dev.couchplay.shared.model.WatchedTitleRecord
import dev.couchplay.shared.ui.components.AppPlatform
import dev.couchplay.shared.ui.components.CardQuickActionsController
import dev.couchplay.shared.ui.components.CardQuickActionsModal
import dev.couchplay.shared.ui.components.CardQuickActionsRequest
import dev.couchplay.shared.ui.components.DesktopCardContextMenu
import dev.couchplay.shared.ui.components.DesktopScrollAxisLock
import dev.couchplay.shared.ui.components.FocusTrapRegistry
import dev.couchplay.shared.ui.components.CharacterAvatarPickerModal
import dev.couchplay.shared.ui.components.FocusableSurface
import dev.couchplay.shared.ui.components.LocalAppWindowActive
import dev.couchplay.shared.ui.components.LocalCardQuickActions
import dev.couchplay.shared.ui.components.LocalDesktopScrollAxisLock
import dev.couchplay.shared.ui.components.LocalFocusTrapRegistry
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.shadow
import dev.couchplay.shared.ui.components.LocalIsTvDevice
import dev.couchplay.shared.ui.components.LocalPlatformConfig
import dev.couchplay.shared.ui.components.LocalPlaybackReturnFocus
import dev.couchplay.shared.ui.components.LocalReduceAnimations
import dev.couchplay.shared.ui.components.LocalTvShootingStars
import dev.couchplay.shared.ui.components.LocalTvBrowseNavCoordinator
import dev.couchplay.shared.ui.components.LocalWatchedIndex
import dev.couchplay.shared.ui.components.PlatformConfig
import dev.couchplay.shared.ui.components.PlaybackLoadingOverlay
import dev.couchplay.shared.ui.components.PlaybackReturnFocusHolder
import dev.couchplay.shared.ui.components.ProfileAvatarView
import dev.couchplay.shared.ui.components.RubberSegmentFocusController
import dev.couchplay.shared.ui.components.TopNavBar
import dev.couchplay.shared.ui.components.TopNavScrollState
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.TvBrowseNavCoordinator
import dev.couchplay.shared.ui.components.TvDialogWrapper
import dev.couchplay.shared.ui.components.TvModalFocusEffect
import dev.couchplay.shared.ui.components.tvBringIntoViewSpec
import dev.couchplay.shared.ui.components.UpdatePromptModal
import dev.couchplay.shared.ui.components.blockFocusWhen
import dev.couchplay.shared.ui.components.desktopScrollAxisCoordinator
import dev.couchplay.shared.ui.components.matteSurface
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.i18n.stringsForLanguage
import dev.couchplay.shared.ui.screens.AdminFeedbackToastBanner
import dev.couchplay.shared.ui.screens.BrandCatalogScreen
import dev.couchplay.shared.ui.screens.CatalogScreen
import dev.couchplay.shared.ui.screens.CategoryGridScreen
import dev.couchplay.shared.ui.screens.DetailScreen
import dev.couchplay.shared.ui.screens.EpisodeRatingsScreen
import dev.couchplay.shared.ui.screens.DiscoverScreen
import dev.couchplay.shared.ui.screens.HomeScreen
import dev.couchplay.shared.ui.screens.LiveSportsScreen
import dev.couchplay.shared.ui.screens.OnboardingScreen
import dev.couchplay.shared.ui.screens.PersonScreen
import dev.couchplay.shared.ui.screens.SearchScreen
import dev.couchplay.shared.ui.screens.SettingsScreen
import dev.couchplay.shared.ui.screens.SimklScreen
import dev.couchplay.shared.ui.screens.WatchPartyLobbyScreen
import dev.couchplay.shared.ui.theme.CouchColors
import dev.couchplay.shared.ui.theme.CouchPlayTheme
import coil3.compose.LocalPlatformContext
import androidx.compose.material3.CircularProgressIndicator
import dev.couchplay.shared.ui.components.ResilientCardImage
import dev.couchplay.shared.ui.components.clearImageMemoryCache
import dev.couchplay.shared.ui.components.preloadOptimizedImage
import dev.couchplay.shared.ui.screens.clearPreparedHeroTitles
import dev.couchplay.shared.ui.screens.prepareHeroTitle
import dev.seyfarth.tablericons.TablerIcons
import dev.seyfarth.tablericons.outlined.Bell as TablerBell
import dev.seyfarth.tablericons.outlined.Check as TablerCheck
import dev.seyfarth.tablericons.outlined.Checks as TablerChecks
import dev.seyfarth.tablericons.outlined.ChevronRight as TablerChevronRight
import dev.seyfarth.tablericons.outlined.Message as TablerMessage
import dev.seyfarth.tablericons.outlined.Palette as TablerPalette
import dev.seyfarth.tablericons.outlined.Pencil as TablerPencil
import dev.seyfarth.tablericons.outlined.Settings as TablerSettings
import dev.seyfarth.tablericons.outlined.Trash as TablerTrash
import dev.seyfarth.tablericons.outlined.UserPlus as TablerUserPlus
import dev.seyfarth.tablericons.outlined.X as TablerX
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
fun CouchPlayApp(
    controller: CouchPlayController,
    isMacDesktop: Boolean = false,
    platformConfig: PlatformConfig = PlatformConfig(
        platform = if (isMacDesktop) AppPlatform.DESKTOP else AppPlatform.TV,
    ),
    focusTrapRegistry: FocusTrapRegistry = remember { FocusTrapRegistry() },
    isWindowActive: Boolean = true,
    companionUrl: String? = null,
    liveCreatorsContent: (@Composable (settings: Boolean) -> Unit)? = null,
    creatorsFullscreen: Boolean = false,
    onStartCompanion: (() -> Unit)? = null,
    onStopCompanion: (() -> Unit)? = null,
    trailerContent: @Composable (AppDestination.Trailer) -> Unit,
    playerContent: @Composable (AppDestination.Player) -> Unit,
) {
    val topStartInset = if (isMacDesktop) 76.dp else 0.dp
    val profileState by controller.activeProfileState.collectAsState()

    CouchPlayTheme(accentHex = profileState.preferences.accentColorHex) {
        val allProfiles by controller.allProfiles.collectAsState()
        val selectedTab by controller.selectedTab.collectAsState()
        val destination by controller.destination.collectAsState()
        val simklReleaseNotifications by controller.simklReleaseNotifications.collectAsState()
        val appNotifications by controller.appNotifications.collectAsState()
        val readNotificationIds by controller.readNotificationIds.collectAsState()
        val simklCompletedIndex by controller.simklCompletedIndex.collectAsState()
        val statusBanner by controller.statusBanner.collectAsState()
        val ipFallbackNotice by controller.ipFallbackNotice.collectAsState()
        val directAddonNoticeVisible by controller.directAddonNoticeVisible.collectAsState()
        val adminFeedbackToast by controller.adminFeedbackToast.collectAsState()
        val onboardingUi by controller.onboardingUi.collectAsState()
        val cloudBaseUrl by controller.cloudBaseUrl.collectAsState()
        val playbackLaunch by controller.playbackLaunch.collectAsState()
        val updateUi by controller.updateUi.collectAsState()
        val watchPartySession by controller.watchPartySession.collectAsState()

        val pendingHistory by controller.simklManager.pendingHistory.entries.collectAsState()
        val watchedIndex = remember(profileState, simklCompletedIndex, pendingHistory) {
            controller.combinedWatchedIndex()
        }

        val combinedReadNotifIds = remember(readNotificationIds, profileState.preferences.readAppNotificationIds) {
            readNotificationIds + profileState.preferences.readAppNotificationIds
        }
        val activeAppNotifications = remember(appNotifications, profileState.preferences) {
            val preferences = profileState.preferences
            appNotifications.filter {
                it.id !in preferences.clearedAppNotificationIds &&
                    preferences.notificationPreferences.isCategoryEnabled(it.category)
            }
        }
        val unreadNotifCount = activeAppNotifications.count { it.isReleased && it.id !in combinedReadNotifIds }
        val toasts = remember(profileState.profile.id) { mutableStateListOf<InsetToast>() }
        var toastId by remember { mutableStateOf(0L) }
        var seenNotificationIds by remember(profileState.profile.id) { mutableStateOf<Set<String>?>(null) }
        val frenchUi = profileState.preferences.uiLanguage == "fr"
        val watching = destination is AppDestination.Player || destination is AppDestination.Trailer

        LaunchedEffect(controller, isWindowActive) {
            controller.setAppWindowActive(isWindowActive)
        }

        LaunchedEffect(profileState.profile.id, watching, onboardingUi.active, isWindowActive) {
            if (!watching && !onboardingUi.active && isWindowActive) {
                while (true) {
                    controller.refreshAppNotifications(force = true)
                    delay(60_000L)
                }
            }
        }
        LaunchedEffect(simklReleaseNotifications) {
            if (!watching) controller.refreshAppNotifications()
        }

        var showProfileSwitcher by remember { mutableStateOf(false) }
        var showQuickAvatarPicker by remember { mutableStateOf(false) }
        LaunchedEffect(activeAppNotifications, watching, showProfileSwitcher, platformConfig.isTV) {
            if (watching) return@LaunchedEffect
            val released = activeAppNotifications.filter { it.isReleased }
            val previous = seenNotificationIds
            // Keep incoming notifications silent dot-only on Chromecast / Android TV (no unclickable corner popups).
            if (previous != null && !showProfileSwitcher && !platformConfig.isTV) {
                released.filter { it.id !in previous && it.id !in combinedReadNotifIds }.take(3).asReversed()
                    .forEach {
                        toasts.add(
                            0,
                            InsetToast(
                                id = ++toastId,
                                title = it.category.displayLabel(frenchUi),
                                description = it.title,
                                variant = AlertToastVariant.INFO,
                            ),
                        )
                    }
            }
            seenNotificationIds = (previous.orEmpty() + released.map { it.id }).toList().takeLast(500).toSet()
            while (toasts.size > 3) toasts.removeAt(toasts.lastIndex)
        }
        var activeQuickActions by remember { mutableStateOf<CardQuickActionsRequest?>(null) }
        var pendingQuickActionDetail by remember { mutableStateOf<MediaItem?>(null) }
        var addToListTargetItem by remember { mutableStateOf<MediaItem?>(null) }

        LaunchedEffect(destination, selectedTab) {
            if (activeQuickActions != null) {
                activeQuickActions = null
            }
        }

        // Tear down CardQuickActionsModal & its Focus Trap BEFORE mounting DetailScreen so
        // D-pad focus is never blocked or stranded on the Details page's Back arrow.
        LaunchedEffect(pendingQuickActionDetail, activeQuickActions, focusTrapRegistry.hasRootBlockingOverlay) {
            val targetItem = pendingQuickActionDetail ?: return@LaunchedEffect
            if (activeQuickActions == null && !focusTrapRegistry.hasRootBlockingOverlay) {
                withFrameNanos { }
                pendingQuickActionDetail = null
                controller.openDetail(targetItem)
            }
        }

        val profileBtnFocus = remember { FocusRequester() }
        val cardQuickActionsController = remember {
            CardQuickActionsController { req -> activeQuickActions = req }
        }

        LaunchedEffect(controller) {
            controller.uiToastEvents.collect { ev ->
                val (t, d) = if (!ev.category.isNullOrBlank() && ev.description.isNullOrBlank()) {
                    ev.category.trim() to ev.message.trim()
                } else {
                    splitAlertToastMessage(ev.message, ev.description)
                }
                val v = ev.variant ?: inferAlertToastVariant(ev.message, ev.category)
                toasts.add(0, InsetToast(++toastId, title = t, description = d, variant = v, durationMs = ev.durationMs))
                while (toasts.size > 3) toasts.removeAt(toasts.lastIndex)
            }
        }

        LaunchedEffect(statusBanner) {
            statusBanner?.let { message ->
                val (t, d) = splitAlertToastMessage(message)
                val v = inferAlertToastVariant(message)
                toasts.add(0, InsetToast(++toastId, title = t, description = d, variant = v))
                while (toasts.size > 3) toasts.removeAt(toasts.lastIndex)
                controller.clearStatusBanner()
            }
        }

        val isTvDevice = platformConfig.isTV
        val isDesktopMode = platformConfig.isDesktop
        val reduceAnimations = profileState.preferences.effectiveReduceAnimations(isTvDevice)
        val scrollAxisLock = remember(isDesktopMode) { DesktopScrollAxisLock(enabled = isDesktopMode) }
        val appStrings = remember(profileState.preferences.uiLanguage) {
            stringsForLanguage(profileState.preferences.uiLanguage)
        }
        val canAccessAdmin = profileState.profile.cloudUserId == null &&
            (profileState.profile.isAdmin || profileState.profile.isOwner)

        val defaultBringIntoViewSpec = LocalBringIntoViewSpec.current
        val effectiveBringIntoViewSpec = if (isTvDevice) tvBringIntoViewSpec(reduceAnimations) else defaultBringIntoViewSpec
        val tvNavCoordinator = remember { TvBrowseNavCoordinator() }
        val playbackReturnFocus = remember { PlaybackReturnFocusHolder() }
        var pendingPlaybackCancelFocus by remember { mutableStateOf<FocusRequester?>(null) }

        LaunchedEffect(destination, playbackLaunch) {
            if (destination is AppDestination.Player && playbackLaunch == null) {
                playbackReturnFocus.requester = null
            }
        }

        LaunchedEffect(pendingPlaybackCancelFocus) {
            val target = pendingPlaybackCancelFocus ?: return@LaunchedEffect
            withFrameNanos { }
            val ok = runCatching { target.requestFocus(); true }.getOrDefault(false)
            if (!ok) {
                delay(45L)
                runCatching { target.requestFocus() }
            }
            pendingPlaybackCancelFocus = null
        }

        val statusLibrary by controller.simklLibraryBundle.collectAsState()
        val statusShows by controller.simklWatchingShows.collectAsState()
        val statusToday = dev.couchplay.shared.ui.screens.rememberLibraryDate()
        val statusPrefs = profileState.preferences
        val knownStatusDetails by controller.watchStatusDetails.collectAsState()
        val camOnlyKeys by controller.camOnlyKeys.collectAsState()
        val resolvedRatings by controller.resolvedRatings.collectAsState()
        val watchStatus = remember(statusLibrary, statusShows, watchedIndex, statusPrefs, statusToday, profileState.simkl.connected, knownStatusDetails) {
            dev.couchplay.shared.ui.components.WatchStatusView(
                if (profileState.simkl.connected) statusLibrary else dev.couchplay.shared.data.simkl.SimklLibraryBundle(),
                if (profileState.simkl.connected) statusShows else emptyList(), watchedIndex,
                if (profileState.simkl.connected) emptyMap() else statusPrefs.localWatchStatuses,
                statusPrefs.caughtUpDates, statusToday, knownStatusDetails,
            )
        }
        LaunchedEffect(watchStatus, statusShows, profileState.profile.id) {
            val caught = statusShows.map { it.toMediaItem() }.filter {
                watchStatus.status(it) == dev.couchplay.shared.model.WatchStatus.CAUGHT_UP
            }
            if (caught.isNotEmpty()) controller.rememberCaughtUp(profileState.profile.id, caught, statusToday)
        }

        CompositionLocalProvider(
            LocalPlatformConfig provides platformConfig,
            LocalIsTvDevice provides isTvDevice,
            LocalAppWindowActive provides isWindowActive,
            LocalReduceAnimations provides reduceAnimations,
            LocalTvShootingStars provides (isTvDevice && profileState.preferences.reduceAnimations != true),
            LocalFocusTrapRegistry provides focusTrapRegistry,
            LocalDesktopScrollAxisLock provides scrollAxisLock,
            LocalWatchedIndex provides watchedIndex,
            dev.couchplay.shared.ui.components.LocalCamOnlyKeys provides camOnlyKeys,
            dev.couchplay.shared.ui.components.LocalResolvedRatings provides resolvedRatings,
            dev.couchplay.shared.ui.components.LocalWatchStatus provides watchStatus,
            LocalAppStrings provides appStrings,
            LocalBrowseViewStateStore provides controller.browseViewState,
            LocalBringIntoViewSpec provides effectiveBringIntoViewSpec,
            LocalTvBrowseNavCoordinator provides tvNavCoordinator,
            LocalPlaybackReturnFocus provides playbackReturnFocus,
            LocalCardQuickActions provides cardQuickActionsController,
        ) {
            val backgroundFocusBlocked = focusTrapRegistry.hasRootBlockingOverlay || onboardingUi.active
            val isAuthenticated = allProfiles.isNotEmpty() &&
                profileState.profile.id != dev.couchplay.shared.data.storage.LocalProfileStore.SIGNED_OUT_GUEST_ID &&
                !(onboardingUi.active && (onboardingUi.isFirstLaunch || onboardingUi.loggedOut))

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (creatorsFullscreen && isTvDevice) Color.Transparent else CouchColors.BgVoid)
                    .desktopScrollAxisCoordinator(scrollAxisLock)
                    .desktopTvArrowNavigation(platformConfig.isSimulatedTvOnDesktop),
            ) {
                val activeWp = watchPartySession
                val isGuestPartyLocked = activeWp?.isGuest == true &&
                    (destination is AppDestination.Player || destination is AppDestination.WatchPartyLobby)
                if (isGuestPartyLocked) {
                    // Zero-Catalog Guest Lockout: strictly Waiting Room & Player only (zero access to catalog/settings).
                    when (val dest = destination) {
                        is AppDestination.Player -> playerContent(dest)
                        is AppDestination.WatchPartyLobby -> {
                            activeWp?.let { wpSession ->
                                WatchPartyLobbyScreen(
                                    item = dest.item,
                                    session = wpSession,
                                    season = dest.season,
                                    episode = dest.episode,
                                    episodeTitle = dest.episodeTitle,
                                    topStartInset = topStartInset,
                                    onStartShow = { controller.startWatchPartyShowFromLobby() },
                                    onSendChat = { controller.sendWatchPartyChatMessage(it) },
                                    onToggleGuestControls = { controller.toggleWatchPartyGuestControls(it) },
                                    onEndOrLeave = { controller.endOrLeaveWatchParty() },
                                )
                            }
                        }
                        else -> Unit
                    }
                } else if (isAuthenticated && (!isTvDevice || !onboardingUi.active)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .blockFocusWhen(backgroundFocusBlocked),
                    ) {
                        when (val dest = destination) {
                            is AppDestination.WatchPartyLobby -> {
                                activeWp?.let { wpSession ->
                                    WatchPartyLobbyScreen(
                                        item = dest.item,
                                        session = wpSession,
                                        season = dest.season,
                                        episode = dest.episode,
                                        episodeTitle = dest.episodeTitle,
                                        topStartInset = topStartInset,
                                        onStartShow = { controller.startWatchPartyShowFromLobby() },
                                        onSendChat = { controller.sendWatchPartyChatMessage(it) },
                                        onToggleGuestControls = { controller.toggleWatchPartyGuestControls(it) },
                                        onEndOrLeave = { controller.endOrLeaveWatchParty() },
                                    )
                                }
                            }

                            is AppDestination.Player -> {
                                playerContent(dest)
                            }

                            is AppDestination.Trailer -> trailerContent(dest)

                            is AppDestination.CategoryGrid -> {
                                CategoryGridDestinationHost(
                                    controller = controller,
                                    topStartInset = topStartInset,
                                )
                            }

                            is AppDestination.BrandCatalog -> {
                                BrandCatalogDestinationHost(
                                    dest = dest,
                                    controller = controller,
                                    topStartInset = topStartInset,
                                )
                            }

                            is AppDestination.Detail -> {
                                DetailDestinationHost(
                                    dest = dest,
                                    controller = controller,
                                    preferredQuality = profileState.playerSettings.preferredQuality,
                                    preferredLanguage = profileState.preferences.contentLanguage,
                                    allProgress = profileState.progress,
                                    onOpenAddToList = { addToListTargetItem = it },
                                    topStartInset = topStartInset,
                                )
                            }

                            is AppDestination.Person -> {
                                PersonDestinationHost(
                                    dest = dest,
                                    controller = controller,
                                    topStartInset = topStartInset,
                                )
                            }

                            is AppDestination.EpisodeRatings -> {
                                EpisodeRatingsDestinationHost(
                                    dest = dest,
                                    controller = controller,
                                    allProgress = profileState.progress,
                                    topStartInset = topStartInset,
                                )
                            }

                            AppDestination.Browse -> {
                                val focusManager = LocalFocusManager.current
                                val contentFocusRequester = remember { FocusRequester() }
                                val activeTabFocusRequester = remember { FocusRequester() }
                                val navTabsFocusController = remember { RubberSegmentFocusController() }
                                val searchBtnFocus = remember { FocusRequester() }

                                val topNavScrollState = remember { TopNavScrollState() }
                                val keepTopNavVisible = isTvDevice && selectedTab == NavTab.DISCOVER
                                var navBarHasFocus by remember { mutableStateOf(false) }
                                var navBarHovered by remember { mutableStateOf(false) }
                                var pendingNavBarFocus by remember { mutableStateOf(false) }
                                val pendingRestore by controller.browseViewState.pendingFocusRestore.collectAsState()

                                val topNavNestedScroll = remember(topNavScrollState, isTvDevice, keepTopNavVisible) {
                                    object : NestedScrollConnection {
                                        override fun onPostScroll(
                                            consumed: Offset,
                                            available: Offset,
                                            source: NestedScrollSource,
                                        ): Offset {
                                            if (keepTopNavVisible) return Offset.Zero
                                            // Treat TV mode and programmatic/focus BringIntoView scrolling as D-pad
                                            // so climbing cards upward below the fold never pops the nav bar down.
                                            val isDpad = isTvDevice || source == NestedScrollSource.SideEffect
                                            topNavScrollState.onVerticalScroll(
                                                consumedY = consumed.y,
                                                isDpadScroll = isDpad,
                                            )
                                            return Offset.Zero
                                        }
                                    }
                                }

                                val topEdgeHoverInteraction = remember { MutableInteractionSource() }
                                val topEdgeHovered by topEdgeHoverInteraction.collectIsHoveredAsState()

                                val browsePlatformContext = LocalPlatformContext.current
                                var lastSelectedTab by remember { mutableStateOf(selectedTab) }
                                LaunchedEffect(selectedTab, isTvDevice, browsePlatformContext) {
                                    topNavScrollState.reset()
                                    if (lastSelectedTab != selectedTab) {
                                        if (isTvDevice) {
                                            tvNavCoordinator.resetCarouselsToStart()
                                            controller.browseViewState.resetScrollPositionsWithPrefix("tab_${lastSelectedTab.name}")
                                            controller.browseViewState.resetScrollPositionsWithPrefix("tab_${selectedTab.name}")
                                            clearImageMemoryCache(browsePlatformContext, trimOnly = true)
                                            clearPreparedHeroTitles()
                                        } else {
                                            // Drop off-screen decoded image surfaces when leaving a top-level tab on Desktop/macOS.
                                            clearImageMemoryCache(browsePlatformContext)
                                            clearPreparedHeroTitles()
                                        }
                                    }
                                    lastSelectedTab = selectedTab
                                }

                                // Bridge TvBrowseNavCoordinator so Up from top content & Details-back fallbacks
                                // always reveal & focus TopNavBar and keep scroll-at-top state synchronized.
                                DisposableEffect(tvNavCoordinator, topNavScrollState, selectedTab, keepTopNavVisible) {
                                    tvNavCoordinator.requestTopNavFocus = {
                                        topNavScrollState.revealForRemoteBack()
                                        pendingNavBarFocus = true
                                        true
                                    }
                                    tvNavCoordinator.onScrolledToTop = {
                                        topNavScrollState.syncScrolledToTop()
                                    }
                                    tvNavCoordinator.onScrolledBelowTop = {
                                        if (!keepTopNavVisible) {
                                            topNavScrollState.markScrolledBelowTop()
                                        }
                                    }
                                    onDispose {
                                        tvNavCoordinator.requestTopNavFocus = null
                                        tvNavCoordinator.onScrolledToTop = null
                                        tvNavCoordinator.onScrolledBelowTop = null
                                    }
                                }

                                // Safety net when returning from Details/More: if the exact card key is no longer
                                // mounted within 220ms, land focus cleanly on first content item or TopNavBar
                                // so D-pad focus is NEVER stranded on nothing.
                                LaunchedEffect(pendingRestore, isTvDevice) {
                                    if (isTvDevice && pendingRestore != null) {
                                        delay(220L)
                                        if (controller.browseViewState.pendingFocusRestore.value == pendingRestore) {
                                            if (!tvNavCoordinator.focusFirstContent()) {
                                                tvNavCoordinator.focusTopNav()
                                            }
                                            controller.browseViewState.consumeFocusRestore(
                                                pendingRestore!!.first,
                                                pendingRestore!!.second,
                                            )
                                        }
                                    }
                                }

                                // Pointer / Trackpad top-edge hover intent (Mac Desktop only)
                                LaunchedEffect(topEdgeHovered, navBarHovered, showProfileSwitcher, showQuickAvatarPicker, isTvDevice) {
                                    if (!isTvDevice) {
                                        if (showProfileSwitcher || showQuickAvatarPicker) {
                                            topNavScrollState.reveal()
                                        } else {
                                            topNavScrollState.onTopHoverChanged(topEdgeHovered || navBarHovered)
                                        }
                                    }
                                }

                                // Move focus directly onto the active TopNavBar tab leaf FocusRequester
                                // once the bar un-hides after Back or Up (never jumping to Home / slot 0).
                                LaunchedEffect(pendingNavBarFocus, selectedTab) {
                                    if (pendingNavBarFocus) {
                                        withFrameNanos { }
                                        val focusActiveNav: () -> Boolean = {
                                            when (selectedTab) {
                                                NavTab.SEARCH -> runCatching { searchBtnFocus.requestFocus(); true }.getOrDefault(false)
                                                NavTab.SETTINGS -> runCatching { profileBtnFocus.requestFocus(); true }.getOrDefault(false)
                                                else -> navTabsFocusController.requestActiveItemFocus()
                                            }
                                        }
                                        val granted = focusActiveNav()
                                        if (!granted || !navBarHasFocus) {
                                            delay(40L)
                                            if (!navBarHasFocus) {
                                                focusActiveNav()
                                            }
                                        }
                                        pendingNavBarFocus = false
                                    }
                                }

                                // Register Priority #4 Back handler:
                                // In TV mode, pressing Back while focused anywhere inside tab content (!navBarHasFocus)
                                // ALWAYS reveals TopNavBar & focuses the active tab immediately (never trapped down-page).
                                DisposableEffect(focusTrapRegistry, topNavScrollState, selectedTab, navBarHasFocus, isTvDevice) {
                                    val handler: () -> Boolean = {
                                        val isTopLevelBrowseTab = selectedTab != NavTab.SETTINGS
                                        val shouldSummonNav = if (isTvDevice) {
                                            isTopLevelBrowseTab && !navBarHasFocus
                                        } else {
                                            isTopLevelBrowseTab && !navBarHasFocus &&
                                                (topNavScrollState.isScrolledDown || topNavScrollState.isHidden)
                                        }
                                        if (shouldSummonNav) {
                                            topNavScrollState.revealForRemoteBack()
                                            pendingNavBarFocus = true
                                            true
                                        } else {
                                            false
                                        }
                                    }
                                    focusTrapRegistry.browseBackToNavHandler = handler
                                    onDispose {
                                        if (focusTrapRegistry.browseBackToNavHandler === handler) {
                                            focusTrapRegistry.browseBackToNavHandler = null
                                        }
                                    }
                                }

                                Box(modifier = Modifier.fillMaxSize()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clipToBounds()
                                            .nestedScroll(topNavNestedScroll)
                                            .focusRequester(contentFocusRequester)
                                            .focusGroup(),
                                    ) {
                                        BrowseTabHost(
                                            tab = selectedTab,
                                            creatorsContent = if (!showProfileSwitcher) liveCreatorsContent else null,
                                            creatorsFullscreen = creatorsFullscreen,
                                            controller = controller,
                                            profileState = profileState,
                                            allProfiles = allProfiles,
                                            watchedIndex = watchedIndex,
                                            canAccessAdmin = canAccessAdmin,
                                            isDesktopMode = isDesktopMode,
                                            simklReleaseNotifications = simklReleaseNotifications,
                                            companionUrl = companionUrl,
                                            onStartCompanion = onStartCompanion,
                                            onStopCompanion = onStopCompanion,
                                            onOpenNotifications = { showProfileSwitcher = true },
                                        )
                                    }

                                    // Mac Desktop top-edge hover reveal zone (54dp inside the 48-60px spec)
                                    if (!isTvDevice && topNavScrollState.isHidden) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopCenter)
                                                .fillMaxWidth()
                                                .height(54.dp)
                                                .hoverable(topEdgeHoverInteraction),
                                        )
                                    }

                                    if (!creatorsFullscreen || selectedTab != NavTab.LIVE_CREATORS) TopNavBar(
                                        showLiveCreators = liveCreatorsContent != null && profileState.preferences.showLiveTab,
                                        selectedTab = selectedTab,
                                        activeProfile = profileState.profile,
                                        preferences = profileState.preferences,
                                        unreadNotificationCount = unreadNotifCount,
                                        onSelectTab = {
                                            showProfileSwitcher = false
                                            controller.selectTab(it)
                                        },
                                        onOpenProfileSwitcher = { showProfileSwitcher = true },
                                        topStartInset = topStartInset,
                                        downFocusRequester = null,
                                        activeTabFocusRequester = activeTabFocusRequester,
                                        navTabsFocusController = navTabsFocusController,
                                        searchFocusRequester = searchBtnFocus,
                                        profileFocusRequester = profileBtnFocus,
                                        onDownPressed = {
                                            val moved = tvNavCoordinator.focusFirstContent() ||
                                                focusManager.moveFocus(FocusDirection.Down)
                                            if (moved && topNavScrollState.isScrolledDown && !keepTopNavVisible) {
                                                topNavScrollState.hideAfterRemoteDown()
                                            }
                                            moved
                                        },
                                        onBarHoverChanged = { navBarHovered = it },
                                        onBarFocusChanged = { hasFocus ->
                                            navBarHasFocus = hasFocus
                                            if (hasFocus) {
                                                if (isTvDevice) {
                                                    tvNavCoordinator.scrollToTop()
                                                }
                                                if (topNavScrollState.isHidden) {
                                                    topNavScrollState.revealForRemoteBack()
                                                }
                                            }
                                        },
                                        hidden = !keepTopNavVisible && topNavScrollState.isHidden && !navBarHasFocus && !showProfileSwitcher && !showQuickAvatarPicker,
                                        modifier = Modifier.align(Alignment.TopCenter),
                                    )
                                }
                            }
                        }
                    }
                }

                // Overlays live ABOVE the focus-blocked background layer so focus is 100% trapped inside them.
                if (showProfileSwitcher) {
                    val switcherProfiles = remember(allProfiles, showProfileSwitcher) {
                        controller.getSelectableSavedProfiles()
                    }
                    ProfileSwitcherModal(
                        profiles = switcherProfiles,
                        activeProfile = profileState.profile,
                        notifications = activeAppNotifications,
                        readNotificationIds = combinedReadNotifIds,
                        onMarkAllNotificationsRead = { controller.markAllNotificationsRead() },
                        onMarkNotificationRead = { controller.markNotificationRead(it.id) },
                        onClearNotifications = { controller.clearNotifications(activeAppNotifications.map { it.id }) },
                        onDeleteNotification = { controller.clearNotifications(listOf(it.id)) },
                        onOpenNotification = { item ->
                            controller.markNotificationRead(item.id)
                            if (item.id.startsWith("wp_active:")) {
                                showProfileSwitcher = false
                                controller.joinWatchPartyAsMember(item.id.removePrefix("wp_active:"))
                            } else if (item.mediaItem != null) {
                                showProfileSwitcher = false
                                controller.openDetail(item.mediaItem)
                            }
                        },
                        onSettings = { section ->
                            showProfileSwitcher = false
                            controller.openSettingsSection(section)
                        },
                        onSelect = {
                            showProfileSwitcher = false
                            controller.switchProfile(it.id)
                        },
                        onChangeAvatar = {
                            showProfileSwitcher = false
                            showQuickAvatarPicker = true
                        },
                        onJoinWithInvite = {
                            showProfileSwitcher = false
                            controller.openInviteOnboarding()
                        },
                        onClose = { showProfileSwitcher = false },
                        returnFocusRequester = profileBtnFocus,
                    )
                }

                if (showQuickAvatarPicker) {
                    CharacterAvatarPickerModal(
                        profileName = profileState.profile.name,
                        currentAvatarId = profileState.profile.avatarId,
                        onSave = { avatarId ->
                            showQuickAvatarPicker = false
                            controller.updateProfileAvatarId(profileState.profile.id, avatarId)
                        },
                        onDismiss = { showQuickAvatarPicker = false },
                        returnFocusRequester = profileBtnFocus,
                    )
                }

                if (onboardingUi.active && !isGuestPartyLocked) {
                    val simklAuthUi by controller.simklAuthUi.collectAsState()
                    val savedProfiles = remember(allProfiles, onboardingUi.active, onboardingUi.loggedOut) {
                        controller.getSelectableSavedProfiles()
                    }
                    OnboardingScreen(
                        liveAvailable = liveCreatorsContent != null,
                        uiState = onboardingUi,
                        cloudBaseUrl = cloudBaseUrl,
                        preferences = profileState.preferences,
                        savedProfiles = savedProfiles,
                        onSelectSavedProfile = { controller.selectSavedProfileFromOnboarding(it.id) },
                        simklConfig = profileState.simkl,
                        simklAuthUi = simklAuthUi,
                        onSelectMode = { mode -> controller.setOnboardingMode(mode) },
                        onSubmitCodeRequest = { name, mode, note, url ->
                            controller.submitCodeRequest(name, mode, note, url)
                        },
                        onRedeemCode = { code, url ->
                            controller.redeemOneTimeAccessCode(code, url)
                        },
                        onAdminSignIn = { url, pass ->
                            controller.adminLogin(url, pass, fromOnboarding = true)
                        },
                        onCompleteAvatarStep = { avatarId ->
                            controller.completeOnboardingAvatarStep(avatarId)
                        },
                        onUpdatePreferences = { controller.updateUserPreferences(it) },
                        onBackToPreferences = { controller.returnToOnboardingPreferences() },
                        onContinueToSimklStep = { controller.advanceOnboardingToSimklStep() },
                        onConnectSimklWithKey = { cid ->
                            controller.saveClientIdAndStartSimklSignIn(cid)
                        },
                        onCancelSimklSignIn = { controller.cancelSimklSignIn() },
                        onJoinWatchPartyGuest = { code, guestName, cb ->
                            controller.joinWatchPartyAsGuest(code, guestName, cb)
                        },
                        onFinish = { controller.finishOnboarding() },
                        onCancel = { controller.cancelOnboarding() },
                        returnFocusRequester = profileBtnFocus,
                    )
                }

                playbackLaunch?.let { launchState ->
                    PlaybackLoadingOverlay(
                        state = launchState,
                        onCancel = {
                            val returnTarget = playbackReturnFocus.requester
                            playbackReturnFocus.requester = null
                            controller.cancelPlaybackLaunch()
                            pendingPlaybackCancelFocus = returnTarget
                        },
                        onRetry = { controller.retryPlaybackLaunch() },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                var wasUpdateModalVisible by remember { mutableStateOf(false) }
                LaunchedEffect(updateUi.modalVisible, isTvDevice, destination) {
                    if (wasUpdateModalVisible && !updateUi.modalVisible && isTvDevice) {
                        delay(45L)
                        if (!focusTrapRegistry.hasRootBlockingOverlay && destination is AppDestination.Browse) {
                            if (!tvNavCoordinator.focusFirstContent()) {
                                tvNavCoordinator.focusTopNav()
                            }
                        }
                    }
                    wasUpdateModalVisible = updateUi.modalVisible
                }

                if (updateUi.modalVisible && updateUi.availableManifest != null) {
                    UpdatePromptModal(
                        uiState = updateUi,
                        preferences = profileState.preferences,
                        currentAvatarId = profileState.profile.avatarId,
                        onSelectAvatar = { avatarId ->
                            controller.updateProfileAvatarId(profileState.profile.id, avatarId)
                        },
                        onToggleFeatureOptIn = { featureKey, enabled ->
                            controller.applyUpdateFeatureOptIn(featureKey, enabled)
                        },
                        onUpdateNow = { controller.startUpdateInstall() },
                        onLater = { controller.snoozeAvailableUpdate() },
                        onCancelDownload = { controller.cancelUpdateDownload() },
                        onOpenPermissionSettings = { controller.openInstallPermissionSettings() },
                        onResumeInstall = { controller.resumeUpdateInstallAfterPermission() },
                        onDismiss = { controller.dismissUpdateModal() },
                        onOpenDirectDownload = if (!isTvDevice) {
                            { controller.openDirectInstallerFallback() }
                        } else {
                            null
                        },
                    )
                }

                activeQuickActions?.let { req ->
                    // Observe Simkl lists reactively only while the quick-actions menu is visible
                    val modalLibraryBundle by controller.simklLibraryBundle.collectAsState()
                    val modalPlanToWatch by controller.simklPlanToWatch.collectAsState()
                    val isWatched = remember(watchedIndex, req.item) {
                        watchedIndex.isWatched(req.item)
                    }
                    val isInWatchlist = remember(modalLibraryBundle, modalPlanToWatch, req.item) {
                        controller.isItemInWatchlist(req.item)
                    }
                    val isInFavorites = remember(modalLibraryBundle, req.item) {
                        controller.isItemInFavorites(req.item)
                    }
                    if (!isTvDevice && req.anchorPositionPx != null) {
                        DesktopCardContextMenu(
                            request = req,
                            simklConnected = profileState.simkl.connected,
                            isWatched = isWatched,
                            isInWatchlist = isInWatchlist,
                            isInFavorites = isInFavorites,
                            onToggleWatched = { markWatched ->
                                controller.toggleItemWatched(req.item, markWatched = markWatched)
                            },
                            onRewatch = {
                                controller.startRewatch(req.item)
                            },
                            onToggleWatchlist = {
                                controller.toggleItemWatchlist(req.item)
                            },
                            onToggleFavorite = {
                                controller.toggleItemFavorite(req.item)
                            },
                            onAddToList = {
                                addToListTargetItem = req.item
                            },
                            onOpenDetails = {
                                activeQuickActions = null
                                controller.openDetail(req.item)
                            },
                            onDismiss = {
                                activeQuickActions = null
                            },
                        )
                    } else {
                        CardQuickActionsModal(
                            request = req,
                            simklConnected = profileState.simkl.connected,
                            isWatched = isWatched,
                            isInWatchlist = isInWatchlist,
                            isInFavorites = isInFavorites,
                            onToggleWatched = { markWatched ->
                                controller.toggleItemWatched(req.item, markWatched = markWatched)
                            },
                            onRewatch = {
                                controller.startRewatch(req.item)
                            },
                            onToggleWatchlist = {
                                controller.toggleItemWatchlist(req.item)
                            },
                            onToggleFavorite = {
                                controller.toggleItemFavorite(req.item)
                            },
                            onAddToList = {
                                addToListTargetItem = req.item
                            },
                            onOpenDetails = {
                                pendingQuickActionDetail = req.item
                                activeQuickActions = null
                            },
                            onDismiss = {
                                activeQuickActions = null
                            },
                        )
                    }
                }

                addToListTargetItem?.let { targetItem ->
                    val modalBundle by controller.simklLibraryBundle.collectAsState()
                    val hiddenListIds = profileState.preferences.hiddenSimklListIds
                    val visibleLists = remember(modalBundle.customLists, hiddenListIds) {
                        modalBundle.customLists.filterNot { it.id in hiddenListIds }
                    }
                    val containingIds = remember(modalBundle, hiddenListIds, targetItem) {
                        controller.customListIdsContaining(targetItem)
                    }
                    dev.couchplay.shared.ui.components.AddToSimklListModal(
                        item = targetItem,
                        lists = visibleLists,
                        containingListIds = containingIds,
                        simklConnected = profileState.simkl.connected,
                        onToggleList = { listId, listName ->
                            controller.toggleItemInCustomList(listId, listName, targetItem)
                        },
                        onCreateListAndAdd = { name, desc, privacy, onDone ->
                            controller.createSimklCustomList(
                                name = name,
                                description = desc,
                                privacy = privacy,
                                initialItem = targetItem,
                                onResult = { created -> onDone(created != null) },
                            )
                        },
                        onDismiss = { addToListTargetItem = null },
                    )
                }

                // Admin-only non-blocking floating notification for incoming feedback/problem reports
                // (never displayed for non-admin accounts or during active video/trailer playback)
                if (controller.isCurrentProfileAdminCapable() &&
                    destination !is AppDestination.Player &&
                    destination !is AppDestination.Trailer &&
                    destination !is AppDestination.WatchPartyLobby
                ) {
                    adminFeedbackToast?.let { toast ->
                        AdminFeedbackToastBanner(
                            toast = toast,
                            onView = { controller.openAdminFeedbackInbox() },
                            onDismiss = { controller.dismissAdminFeedbackToast() },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 74.dp, end = 28.dp, start = 28.dp),
                        )
                    }
                }

                if (!watching) {
                    InsetToastStack(
                        items = toasts,
                        onDismiss = { id -> toasts.removeAll { it.id == id } },
                        compactNotice = appStrings.directAddonIpNotice.takeIf { directAddonNoticeVisible },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 28.dp, bottom = 26.dp),
                    )
                }

                // Non-blocking IP relay fallback notice (visible even over playback launch / active player)
                ipFallbackNotice?.let { notice ->
                    val (title, description) = remember(notice) { splitAlertToastMessage(notice) }
                    AlertToastCard(
                        variant = AlertToastVariant.WARNING,
                        title = title,
                        description = description,
                        onClose = { controller.dismissIpFallbackNotice() },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 20.dp, start = 24.dp, end = 24.dp)
                            .widthIn(min = 280.dp, max = 440.dp),
                    )
                }

                // Subtle non-focusable indicator when simulating TV mode on Mac Desktop (`--mode=tv` / `?mode=tv` / Cmd+Shift+T)
                if (platformConfig.isSimulatedTvOnDesktop) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 18.dp, bottom = 14.dp)
                            .focusProperties { canFocus = false }
                            .clip(RoundedCornerShape(999.dp))
                            .background(CouchColors.GlassDark)
                            .border(1.dp, Color(0x40F5C518), RoundedCornerShape(999.dp))
                            .padding(horizontal = 11.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = appStrings.tvModeOverlayHint,
                            color = CouchColors.AccentStarlight,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryGridDestinationHost(
    controller: CouchPlayController,
    topStartInset: androidx.compose.ui.unit.Dp,
) {
    val categoryGridUi by controller.categoryGridUi.collectAsState()
    CategoryGridScreen(
        uiState = categoryGridUi,
        onSortChanged = { sort -> controller.updateCategoryGridSort(sort) },
        onLoadNextPage = { controller.loadNextCategoryGridPage() },
        onOpenDetail = { controller.openDetail(it) },
        onBack = { controller.navigateBack() },
        topStartInset = topStartInset,
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun BrandCatalogDestinationHost(
    dest: AppDestination.BrandCatalog,
    controller: CouchPlayController,
    topStartInset: androidx.compose.ui.unit.Dp,
) {
    val brandCatalogUi by controller.brandCatalogUi.collectAsState()
    val brandLogos by controller.brandLogos.collectAsState()
    BrandCatalogScreen(
        uiState = brandCatalogUi,
        logoUrl = brandLogos[dest.brand.id],
        onFilterChanged = { filter, sort -> controller.updateBrandCatalogFilter(filter, sort) },
        onLoadNextPage = { controller.loadNextBrandCatalogPage() },
        onOpenDetail = { controller.openDetail(it) },
        onBack = { controller.navigateBack() },
        topStartInset = topStartInset,
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun DetailDestinationHost(
    dest: AppDestination.Detail,
    controller: CouchPlayController,
    preferredQuality: String,
    preferredLanguage: String,
    allProgress: List<dev.couchplay.shared.model.WatchProgress>,
    onOpenAddToList: (MediaItem) -> Unit = {},
    topStartInset: androidx.compose.ui.unit.Dp,
) {
    val detailState by controller.detailState.collectAsState()
    val detailLoading by controller.detailLoading.collectAsState()
    val detailMultiRatings by controller.detailMultiRatings.collectAsState()
    val detailReturnFocusTarget by controller.detailReturnFocusTarget.collectAsState()
    val detailTorBoxUnavailable by controller.detailTorBoxUnavailable.collectAsState()
    val detailAvailableLanguages by controller.detailAvailableLanguages.collectAsState()
    val loadedStreams by controller.loadedStreams.collectAsState()
    val streamsLoading by controller.streamsLoading.collectAsState()
    val detailLibraryBundle by controller.simklLibraryBundle.collectAsState()
    val detailProfileState by controller.activeProfileState.collectAsState()
    val detailHiddenListIds = detailProfileState.preferences.hiddenSimklListIds

    val activeDetail = detailState ?: MediaDetail(dest.item)
    LaunchedEffect(activeDetail) { controller.rememberWatchStatusDetail(activeDetail) }
    val isInAnyCustomList = remember(detailLibraryBundle, detailHiddenListIds, activeDetail.item) {
        controller.customListIdsContaining(activeDetail.item).isNotEmpty()
    }
    key(dest.item.canonicalKey()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CouchColors.BgVoid),
            contentAlignment = Alignment.Center,
        ) {
            // Hold the screen until the resolved item and its artwork can be
            // presented together. Later ratings/stream updates never reopen it.
            val context = LocalPlatformContext.current
            val isTv = LocalIsTvDevice.current
            DisposableEffect(dest.item.canonicalKey(), isTv, context) {
                onDispose {
                    clearImageMemoryCache(context, trimOnly = isTv)
                    clearPreparedHeroTitles()
                }
            }
            val art = activeDetail.item.backdropUrl ?: activeDetail.item.posterUrl
            val logo = activeDetail.item.logoUrl
            val backdropWidth = dev.couchplay.shared.platform.homeBackdropWidthPx()
            var revealed by remember { mutableStateOf(false) }
            var useTextTitle by remember { mutableStateOf(false) }
            if (!revealed) {
                val coldOpen = remember { detailLoading }
                LaunchedEffect(art, logo, detailLoading) {
                    var logoReady = logo.isNullOrBlank()
                    coroutineScope {
                        if (!detailLoading && coldOpen) launch { controller.awaitDetailExtras() }
                        launch {
                            withTimeoutOrNull(3500L) {
                                preloadOptimizedImage(context, art, backdropWidth, backdropWidth * 9 / 16, isTv)
                            }
                        }
                        if (!logo.isNullOrBlank()) launch {
                            logoReady = withTimeoutOrNull(3500L) {
                                prepareHeroTitle(context, logo, isTv)
                            } != null
                        }
                    }
                    if (!detailLoading) {
                        useTextTitle = !logoReady
                        revealed = true
                    }
                }
                // Keep the cached card underneath until the full-screen image
                // is decoded. The preview stays on the selected card's artwork.
                var backdropFailed by remember { mutableStateOf(false) }
                val thumbnail = dest.item.backdropUrl?.takeUnless { it.isBlank() || backdropFailed }
                val preview = thumbnail ?: dest.item.posterUrl ?: art
                if (!preview.isNullOrBlank()) {
                    key(preview) {
                        val frostRequest = remember(preview, context) {
                            coil3.request.ImageRequest.Builder(context)
                                .data(dev.couchplay.shared.model.TmdbImageUrls.capTmdbUrl(preview, 300))
                                .size(24, 14)
                                .precision(coil3.size.Precision.EXACT)
                                .memoryCacheKey("frost24:$preview")
                                .build()
                        }
                        coil3.compose.AsyncImage(
                            model = frostRequest,
                            contentDescription = null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
                            onError = { backdropFailed = true },
                            modifier = Modifier
                                .fillMaxSize()
                                .blur(36.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded),
                        )
                    }
                }
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.52f)))
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                return@Box
            }
            val movie = activeDetail.item
            val confirmedMovie = detailLibraryBundle.watched.firstOrNull { it.sameMovie(movie) }
            val totalMovieWatches = if (detailProfileState.simkl.connected) {
                if (detailLibraryBundle.movieRewatchesLoaded || confirmedMovie?.movieRewatchIds?.isNotEmpty() == true)
                    1 + confirmedMovie?.movieRewatchIds.orEmpty().size else null
            } else detailProfileState.preferences.localMovieWatchDates[movie.watchStatusKey].orEmpty().size.coerceAtLeast(1)
            val showSessions = if (movie.type == MediaType.SERIES && detailProfileState.simkl.connected)
                detailLibraryBundle.seriesRewatches.filter { it.item.sameSeries(movie) } else emptyList()
            val episodeCounts = if (detailProfileState.simkl.connected) {
                showSessions.flatMap { it.episodes }.groupingBy { it }.eachCount()
            } else activeDetail.seasons.flatMap { it.episodes }.associate { episode ->
                val key = dev.couchplay.shared.model.EpisodeKey(episode.season, episode.episode)
                key to detailProfileState.preferences.localEpisodeRewatchDates[
                    movie.watchStatusKey + ":S${key.season}E${key.episode}"
                ].orEmpty().size
            }
            DetailScreen(
                detail = if (useTextTitle) activeDetail.copy(item = activeDetail.item.copy(logoUrl = null)) else activeDetail,
                loading = false,
                totalMovieWatches = totalMovieWatches,
                onAddMovieRewatch = { watchedAt -> controller.addMovieRewatch(movie, watchedAt) },
                episodeRewatchCounts = episodeCounts,
                completedSeriesRewatches = showSessions.count { it.completed }.takeIf { detailProfileState.simkl.connected },
                onAddEpisodeRewatch = { episode, watchedAt -> controller.addEpisodeRewatch(movie, episode, watchedAt) },
                streams = loadedStreams,
                streamsLoading = streamsLoading,
                multiRatings = detailMultiRatings,
                torBoxUnavailable = detailTorBoxUnavailable,
                upcoming = detailLibraryBundle.upcoming.firstOrNull { it.sameSeries(activeDetail.item) },
                preferredQuality = preferredQuality,
                preferredLanguage = preferredLanguage,
                simklConnected = controller.activeProfileState.value.simkl.connected,
                availableLanguages = detailAvailableLanguages,
                allProgress = allProgress,
                getProgress = { cid, s, e -> controller.getProgressFor(cid, s, e) },
                onPlayPrimary = { s, e, epTitle ->
                    controller.playItemWithBestOrPicker(
                        item = activeDetail.item,
                        detail = activeDetail,
                        season = s,
                        episode = e,
                        episodeTitle = epTitle,
                    )
                },
                onPlayTrailer = { ytId, title ->
                    controller.openTrailer(activeDetail.item, ytId, title)
                },
                onFetchStreams = { s, e -> controller.fetchStreamsFor(activeDetail.item, s, e) },
                onPickStream = { st, s, e, epTitle ->
                    controller.startPlaybackWithStream(
                        item = activeDetail.item,
                        detail = activeDetail,
                        stream = st,
                        allStreams = loadedStreams,
                        season = s,
                        episode = e,
                        episodeTitle = epTitle,
                    )
                },
                onToggleWatched = { markWatched, s, e, epTitle ->
                    controller.toggleItemWatched(
                        item = activeDetail.item,
                        markWatched = markWatched,
                        season = s,
                        episode = e,
                        episodeTitle = epTitle,
                    )
                },
                onAddSeriesRewatch = { at -> controller.addSeriesRewatch(activeDetail, at) },
                onSetWatchStatus = { controller.setItemWatchStatus(activeDetail.item, it) },
                caughtUpOn = detailProfileState.preferences.caughtUpDates,
                onCaughtUp = { item, today -> controller.rememberCaughtUp(detailProfileState.profile.id, listOf(item), today) },
                isInAnyCustomList = isInAnyCustomList,
                onOpenAddToList = {
                    onOpenAddToList(activeDetail.item)
                },
                onOpenEpisodeRatings = {
                    controller.openEpisodeRatings(activeDetail)
                },
                onSelectItem = { item -> controller.openDetail(item) },
                onSelectPerson = { member -> controller.openPerson(member) },
                canHostWatchParty = controller.canCurrentProfileHostWatchParty(),
                onStartWatchParty = { s, e, epTitle, allowGuests, allowMembers, cb ->
                    controller.startWatchParty(
                        item = activeDetail.item,
                        detail = activeDetail,
                        season = s,
                        episode = e,
                        episodeTitle = epTitle,
                        allowGuestControls = allowGuests,
                        allowAccountMembers = allowMembers,
                        onResult = cb,
                    )
                },
                returnFocusTarget = detailReturnFocusTarget,
                onConsumeReturnFocusTarget = { controller.consumeDetailReturnFocusTarget() },
                loadMovieBackdrops = { controller.tmdbCatalog.loadMovieDetailBackdrops(it, controller.cloudBaseUrl.value) },
                onShowToast = { msg -> controller.showToast(msg) },
                onBack = { controller.navigateBack() },
                topStartInset = topStartInset,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun PersonDestinationHost(
    dest: AppDestination.Person,
    controller: CouchPlayController,
    topStartInset: androidx.compose.ui.unit.Dp,
) {
    val filmography by controller.personFilmography.collectAsState()
    val loading by controller.personLoading.collectAsState()
    PersonScreen(
        personNameFallback = dest.name,
        personProfileFallback = dest.profileUrl,
        filmography = filmography,
        loading = loading,
        onSelectItem = { controller.openDetail(it) },
        onBack = { controller.navigateBack() },
        topStartInset = topStartInset,
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun EpisodeRatingsDestinationHost(
    dest: AppDestination.EpisodeRatings,
    controller: CouchPlayController,
    allProgress: List<dev.couchplay.shared.model.WatchProgress>,
    topStartInset: androidx.compose.ui.unit.Dp,
) {
    val ratings by controller.episodeRatingsState.collectAsState()
    val loading by controller.episodeRatingsLoading.collectAsState()

    key("episode_ratings_${dest.detail.item.canonicalKey()}") {
        EpisodeRatingsScreen(
            detail = dest.detail,
            ratings = ratings,
            loading = loading,
            allProgress = allProgress,
            onPlayEpisode = { s, e, epTitle ->
                controller.playItemWithBestOrPicker(
                    item = dest.detail.item,
                    detail = dest.detail,
                    season = s,
                    episode = e,
                    episodeTitle = epTitle,
                )
            },
            onOpenExternalUrl = { url -> controller.openExternalUrl(url) },
            onBack = { controller.navigateBack() },
            topStartInset = topStartInset,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * Isolated per-tab content host so collecting tab-specific StateFlows (rows, loading states,
 * search results, live sports snapshots) NEVER triggers recomposition of [TopNavBar] or its
 * GPU-composited sliding pill animation.
 */
@Composable
private fun BrowseTabHost(
    tab: NavTab,
    creatorsContent: (@Composable (Boolean) -> Unit)?,
    creatorsFullscreen: Boolean,
    controller: CouchPlayController,
    profileState: dev.couchplay.shared.model.ProfileDataState,
    allProfiles: List<UserProfile>,
    watchedIndex: WatchedIndex,
    canAccessAdmin: Boolean,
    isDesktopMode: Boolean,
    simklReleaseNotifications: List<dev.couchplay.shared.data.simkl.SimklReleaseNotification>,
    companionUrl: String?,
    onStartCompanion: (() -> Unit)?,
    onStopCompanion: (() -> Unit)?,
    onOpenNotifications: () -> Unit = {},
) {
    val appStrings = LocalAppStrings.current
    // Key strictly on the active tab so inactive tab view trees and image painters unmount cleanly.
    key(tab) {
    when (tab) {
        NavTab.HOME -> {
            val homeRows by controller.homeRows.collectAsState()
            val homeLoading by controller.homeLoading.collectAsState()
            val heroSlides by controller.heroSlides.collectAsState()
            val simklWatchingShows by controller.simklWatchingShows.collectAsState()
            val simklPlanToWatch by controller.simklPlanToWatch.collectAsState()
            val simklRecommendations by controller.simklRecommendations.collectAsState()
            val becauseYouWatchedRows by controller.becauseYouWatchedRows.collectAsState()
            val customHomeRowData by controller.customHomeRowData.collectAsState()
            val hiddenCatalogRules by dev.couchplay.shared.model.HiddenCatalogRegistry.dynamicRules.collectAsState()
            val todayIso = remember { dev.couchplay.shared.platform.localDateIsoToday() }
            val filteredRecommendations = remember(simklRecommendations, watchedIndex, profileState.preferences, hiddenCatalogRules, todayIso) {
                dev.couchplay.shared.data.sources.TmdbCatalogProvider.filterByPreferences(
                    simklRecommendations.combined.filterNot {
                        watchedIndex.isWatched(it) ||
                            it.isHiddenCatalogPlaceholder() ||
                            it.isFutureUnreleased(todayIso)
                    },
                    profileState.preferences,
                )
            }
            val visibleHomeRows = remember(homeRows, hiddenCatalogRules, profileState.preferences) {
                homeRows.mapNotNull { row ->
                    val kept = dev.couchplay.shared.data.sources.TmdbCatalogProvider.filterByPreferences(
                        row.items.filterNot { it.isHiddenCatalogPlaceholder() },
                        profileState.preferences,
                    )
                    if (kept.isEmpty()) null else row.copy(items = kept)
                }
            }
            val visibleHeroSlides = remember(heroSlides, hiddenCatalogRules, profileState.preferences) {
                dev.couchplay.shared.data.sources.TmdbCatalogProvider.filterByPreferences(
                    heroSlides.filterNot { it.isHiddenCatalogPlaceholder() },
                    profileState.preferences,
                )
            }
            val visibleBywRows = remember(becauseYouWatchedRows, hiddenCatalogRules, todayIso, profileState.preferences) {
                becauseYouWatchedRows.mapNotNull { row ->
                    val kept = dev.couchplay.shared.data.sources.TmdbCatalogProvider.filterByPreferences(
                        row.items.filterNot { it.isHiddenCatalogPlaceholder() || it.isFutureUnreleased(todayIso) },
                        profileState.preferences,
                    )
                    if (kept.isEmpty()) null else row.copy(items = kept)
                }
            }
            val simklConnected = profileState.simkl.connected
            val dismissed = profileState.preferences.dismissedContinueWatching
            val resumeRows = remember(profileState.profile.id, profileState.progress, dismissed) {
                controller.getContinueWatching()
            }
            val pending by controller.simklManager.pendingHistory.entries.collectAsState()
            val nextEpisodeSeeds = remember(profileState, dismissed, pending) {
                if (!simklConnected) controller.getLocalNextEpisodeSeeds() else pending
                    .filter { !it.remove && it.candidate.explicitRewatchAtMs == null && it.profileId == profileState.profile.id && it.username == profileState.simkl.username }
                    .map { it.progress() }
                    .filter { it.mediaType == MediaType.SERIES && it.episode > 0 && it.canonicalId !in dismissed }
                    .sortedByDescending { it.updatedAtMs }
                    .distinctBy { it.canonicalId }
            }
            val metadataLanguage = profileState.preferences.tmdbLanguageTag()
            var nextEpisodes by remember(profileState.profile.id, resumeRows, nextEpisodeSeeds, profileState.sources, metadataLanguage) {
                mutableStateOf(emptyList<WatchProgress>())
            }
            LaunchedEffect(profileState.profile.id, resumeRows, nextEpisodeSeeds, profileState.sources, metadataLanguage) {
                nextEpisodes = controller.resolveLocalNextEpisodes(nextEpisodeSeeds, resumeRows, profileState.copy(progress = profileState.progress + nextEpisodeSeeds), cacheOnly = simklConnected)
            }
            val continueWatching = remember(resumeRows, nextEpisodes) {
                (resumeRows + nextEpisodes).sortedByDescending { it.updatedAtMs }.take(25)
            }
            HomeScreen(
                rows = visibleHomeRows,
                trendingHeroSlides = visibleHeroSlides,
                continueWatching = continueWatching,
                simklConnected = profileState.simkl.connected,
                simklWatchingShows = simklWatchingShows,
                upcomingShows = controller.simklLibraryBundle.collectAsState().value.upcoming,
                simklPlanToWatch = simklPlanToWatch,
                simklRecommendations = filteredRecommendations,
                becauseYouWatchedRows = visibleBywRows,
                customHomeRowData = customHomeRowData,
                preferences = profileState.preferences,
                isDesktop = isDesktopMode,
                loading = homeLoading,
                onEnrichItem = { controller.enrichHeroItem(it) },
                loadBackdrops = { controller.tmdbCatalog.loadHeroBackdrops(it, controller.cloudBaseUrl.value) },
                onOpenDetail = { controller.openDetail(it) },
                onPlayNow = { item ->
                    controller.playItemWithBestOrPicker(item, null, 0, 0, "")
                },
                onPlayTrailer = { item, ytId ->
                    controller.openTrailer(item, ytId, "${item.title} — Official Trailer")
                },
                onResumeProgress = { controller.resumeFromProgress(it) },
                onRemoveContinueWatching = { controller.removeLocalFromCurrentlyWatching(it) },
                onRemoveSimklWatching = { controller.removeSimklFromCurrentlyWatching(it) },
                onReshuffleRecommendations = { controller.reshuffleSimklRecommendations() },
                onUpdatePreferences = { controller.updateUserPreferences(it) },
                onOpenCategoryMore = { controller.openCategoryGrid(it) },
                onOpenLiveSportsTab = { controller.selectTab(NavTab.LIVE_SPORTS) },
                onOpenSimklSettings = { controller.openSettingsSection("LIBRARY") },
            )
        }

        NavTab.DISCOVER -> {
            val discoverUiState by controller.discoverUiState.collectAsState()
            val discoverItems by controller.discoverItems.collectAsState()
            val discoverLoading by controller.discoverLoading.collectAsState()
            val becauseYouWatchedRows by controller.becauseYouWatchedRows.collectAsState()
            val brandLogos by controller.brandLogos.collectAsState()
            DiscoverScreen(
                uiState = discoverUiState,
                items = discoverItems,
                becauseYouWatchedRows = becauseYouWatchedRows,
                brandLogos = brandLogos,
                loading = discoverLoading,
                showQuebecFilmsSetting = profileState.preferences.showQuebecFilmsFilter,
                onFilterChanged = { f, s, g, qc, prov, mood, yr, country, langCode, minRating ->
                    controller.loadDiscover(
                        mediaFilter = f,
                        sortOption = s,
                        genreId = g,
                        quebecOnly = qc,
                        providerId = prov,
                        moodFilter = mood,
                        decadeFilter = null,
                        yearFilter = yr,
                        countryCode = country,
                        languageCode = langCode,
                        minRating = minRating,
                        page = 1,
                        append = false,
                    )
                },
                onToggleUnwatchedOnly = { controller.setDiscoverUnwatchedOnly(it) },
                onEnsureLoaded = { controller.ensureDiscoverLoaded() },
                onLoadNextPage = { controller.loadNextDiscoverPage() },
                onOpenBrand = { controller.openBrandCatalog(it) },
                onOpenDetail = { controller.openDetail(it) },
            )
        }

        NavTab.MOVIES, NavTab.SHOWS, NavTab.ANIME, NavTab.DOCUMENTARY -> {
            val categoryRowsByCategory by controller.categoryRowsByCategory.collectAsState()
            val categoryLoading by controller.categoryLoading.collectAsState()
            val catalogProviderFilter by controller.catalogProviderFilter.collectAsState()
            val catalogUnwatchedOnly by controller.catalogUnwatchedOnly.collectAsState()
            val (category, title) = when (tab) {
                NavTab.MOVIES -> ContentCategory.MOVIES to appStrings.navMovies
                NavTab.SHOWS -> ContentCategory.TV_SERIES to appStrings.navTvSeries
                NavTab.ANIME -> ContentCategory.ANIME to appStrings.navAnime
                else -> ContentCategory.DOCUMENTARY to appStrings.navDocumentary
            }
            CatalogScreen(
                title = title,
                pageKey = "tab_${tab.name}",
                category = category,
                rows = categoryRowsByCategory[category].orEmpty(),
                loading = categoryLoading,
                selectedProviderId = catalogProviderFilter,
                unwatchedOnly = catalogUnwatchedOnly,
                onSelectProvider = { prov -> controller.setCatalogProviderFilter(prov, category) },
                onToggleUnwatchedOnly = { controller.setCatalogUnwatchedOnly(it) },
                onLoadMoreRow = { rowId -> controller.loadMoreForCategoryRow(category, rowId) },
                onOpenCategoryMore = { controller.openCategoryGrid(it) },
                onOpenDetail = { controller.openDetail(it) },
            )
        }

        NavTab.LIVE_CREATORS -> if (creatorsContent != null) {
            Box(Modifier.fillMaxSize().padding(top = if (creatorsFullscreen) 0.dp else 80.dp)) {
                creatorsContent(false)
            }
        }
        NavTab.LIVE_SPORTS -> {
            val liveSportsSelectedSportId by controller.liveSportsSelectedSportId.collectAsState()
            val liveSportsSnapshot by controller.liveSportsSnapshot.collectAsState()
            val liveSportsLoading by controller.liveSportsLoading.collectAsState()
            val espnTeams by controller.espnTeams.collectAsState()
            LiveSportsScreen(
                snapshot = liveSportsSnapshot,
                preferences = profileState.preferences,
                espnTeams = espnTeams,
                selectedSportIdState = liveSportsSelectedSportId,
                onSelectSportId = { controller.setLiveSportsSelectedSportId(it) },
                loading = liveSportsLoading,
                canAccessAdmin = canAccessAdmin,
                onRefresh = { controller.refreshLiveSports() },
                onOpenLiveSportsSettings = { controller.openSettingsSection("LIVE_SPORTS") },
                onOpenAdminSettings = { controller.openSettingsSection("ADMIN") },
                onGetEventProviders = { ev -> controller.getLiveEventProviders(ev) },
                onLaunchLiveEvent = { ev, preferredAddonId ->
                    controller.playLiveEventFromProvider(ev, preferredAddonId)
                },
            )
        }

        NavTab.SIMKL -> {
            val libraryUiState by controller.libraryUiState.collectAsState()
            val simklWatchingShows by controller.simklWatchingShows.collectAsState()
            val simklPlanToWatch by controller.simklPlanToWatch.collectAsState()
            val simklUserStats by controller.simklUserStats.collectAsState()
            val simklLibraryBundle by controller.simklLibraryBundle.collectAsState()
            val simklSyncStatus by controller.simklSyncStatus.collectAsState()
            val simklSyncErrorMessage by controller.simklSyncErrorMessage.collectAsState()
            val upcomingTheatricalMovies by controller.upcomingTheatricalMovies.collectAsState()
            SimklScreen(
                uiState = libraryUiState,
                onUpdateUiState = { controller.updateLibraryUiState(it) },
                simklConfig = profileState.simkl,
                watchingShows = simklWatchingShows,
                planToWatch = simklPlanToWatch,
                releaseNotifications = simklReleaseNotifications,
                userStats = simklUserStats,
                libraryBundle = simklLibraryBundle,
                syncStatus = simklSyncStatus,
                syncErrorMessage = simklSyncErrorMessage,
                preferences = profileState.preferences,
                isDesktop = isDesktopMode,
                onOpenDetail = { controller.openDetail(it) },
                onSyncNow = { controller.syncSimklWatching() },
                onOpenSimklSettings = { controller.openSettingsSection("LIBRARY") },
                onAddSimklList = { input -> controller.addSimklList(input) },
                onCreateSimklList = { name, desc, privacy ->
                    controller.createSimklCustomList(name = name, description = desc, privacy = privacy)
                },
                onSetSimklListHidden = { listId, hidden -> controller.setSimklListHidden(listId, hidden) },
                onRemoveAddedSimklList = { listId -> controller.removeAddedSimklList(listId) },
                onRefreshCustomLists = { controller.refreshSimklCustomLists() },
                upcomingTheatricalMovies = upcomingTheatricalMovies,
                onRefreshUpcomingTheatricalMovies = { controller.refreshUpcomingTheatricalMovies(it) },
            )
        }

        NavTab.SEARCH -> {
            val searchFilterType by controller.searchFilterType.collectAsState()
            val preSearchItems by controller.preSearchItems.collectAsState()
            val preSearchRows by controller.preSearchRows.collectAsState()
            val preSearchLoading by controller.preSearchLoading.collectAsState()
            val searchQuery by controller.searchQuery.collectAsState()
            val searchResults by controller.searchResults.collectAsState()
            val searchLoading by controller.searchLoading.collectAsState()
            val aiSearchLoading by controller.aiSearchLoading.collectAsState()
            val aiSearchBanner by controller.aiSearchBanner.collectAsState()
            SearchScreen(
                query = searchQuery,
                filterType = searchFilterType,
                results = searchResults,
                preSearchItems = preSearchItems,
                preSearchRows = preSearchRows,
                preSearchLoading = preSearchLoading,
                simklConnected = profileState.simkl.connected,
                loading = searchLoading,
                aiSearchLoading = aiSearchLoading,
                aiSearchBanner = aiSearchBanner,
                onQueryChange = { q, t -> controller.updateSearchQuery(q, t) },
                onSubmitSearch = { q, t -> controller.submitSearch(q, t, forceAi = false) },
                onAiSearch = { q, t -> controller.submitSearch(q, t, forceAi = true) },
                onLoadMorePreSearchRow = { rowId -> controller.loadMorePreSearchRow(rowId) },
                onOpenDetail = { controller.openDetail(it) },
            )
        }

        NavTab.SETTINGS -> {
            val simklAuthUi by controller.simklAuthUi.collectAsState()
            val simklLibraryBundle by controller.simklLibraryBundle.collectAsState()
            val adminUi by controller.adminUi.collectAsState()
            val updateUi by controller.updateUi.collectAsState()
            val feedbackSubmitting by controller.feedbackSubmitting.collectAsState()
            val espnTeams by controller.espnTeams.collectAsState()
            val espnTeamsLoading by controller.espnTeamsLoading.collectAsState()
            val settingsInitialSection by controller.settingsInitialSection.collectAsState()
            SettingsScreen(
                creatorsContent = creatorsContent,
                profileState = profileState,
                allProfiles = allProfiles,
                simklAuthUi = simklAuthUi,
                initialSimklClientId = controller.getSimklClientId(),
                adminUi = adminUi,
                updateUi = updateUi,
                espnTeams = espnTeams,
                espnTeamsLoading = espnTeamsLoading,
                onRefreshEspnTeams = { controller.ensureEspnTeamsLoaded(forceRefresh = true) },
                canAccessAdmin = canAccessAdmin,
                hasActiveTorBox = controller.hasActiveTorBox(),
                initialCategoryKey = settingsInitialSection,
                companionUrl = companionUrl,
                onCloseSettings = { controller.closeSettingsToPreviousTab() },
                onCheckForUpdates = { controller.checkForUpdates(manual = true) },
                onOpenUpdateModal = { controller.openAvailableUpdateModal() },
                onOpenWhatsNew = { controller.openWhatsNewCarousel() },
                onUpdatePreferences = { controller.updateUserPreferences(it) },
                onResetAllSettings = { controller.resetAllSettings() },
                onLogOut = { controller.logOut() },
                onSwitchProfile = { controller.switchProfile(it) },
                onCreateProfile = { n, c -> controller.createProfile(n, c) },
                onDeleteProfile = { controller.deleteProfile(it) },
                onUpdateProfileAvatar = { pid, avatarId -> controller.updateProfileAvatarId(pid, avatarId) },
                onUpdateProfileColor = { pid, hex -> controller.updateProfileAvatarColor(pid, hex) },
                onChangeMyUsername = { newName, cb -> controller.changeMyUsername(newName, cb) },
                onSetAccentColorHex = { hex -> controller.setAccentColorHex(hex) },
                onSaveCustomAccentSwatch = { slot, name, hex -> controller.saveCustomAccentSwatch(slot, name, hex) },
                onRevertCustomAccentSwatch = { slot -> controller.revertCustomAccentSwatch(slot) },
                onRevertAllCustomAccentSwatches = { controller.revertAllCustomAccentSwatches() },
                onOpenNotifications = onOpenNotifications,
                onOpenOnboarding = { mode -> controller.openInviteOnboarding(mode) },
                onAdminLogin = { url, pass -> controller.adminLogin(url, pass, fromOnboarding = false) },
                onAdminSignOut = { controller.adminSignOut() },
                onAdminRefresh = { controller.refreshAdminOverview(silent = false) },
                onAdminSyncTorBoxKey = { key -> controller.adminSyncTorBoxKeyToCloud(key) },
                onAdminSaveTmdbKey = { key -> controller.adminSaveTmdbKey(key) },
                onAdminVerifySportsAddon = { url -> controller.adminVerifySportsAddon(url) },
                onAdminAddSportsAddon = { url -> controller.adminAddSportsAddon(url) },
                onAdminToggleSportsAddon = { id, en -> controller.adminToggleSportsAddon(id, en) },
                onAdminRefreshSportsAddon = { id -> controller.adminRefreshSportsAddon(id) },
                onAdminDeleteSportsAddon = { id -> controller.adminDeleteSportsAddon(id) },
                onAdminSetStreamRoutingMode = { mode -> controller.adminSetStreamRoutingMode(mode) },
                onAdminCreateUser = { uname, col -> controller.adminCreateManagedUser(uname, col) },
                onAdminRenameUser = { uid, newName -> controller.adminRenameUser(uid, newName) },
                onAdminSetUserCanHostWatchParty = { uid, canHost -> controller.adminSetUserCanHostWatchParty(uid, canHost) },
                onAdminSendAnnouncement = { title, msg -> controller.adminSendAnnouncement(title, msg) },
                onAdminDeleteAnnouncement = { annId -> controller.adminDeleteAnnouncement(annId) },
                onAdminAddHiddenTitle = { title, idInput -> controller.adminAddHiddenTitle(title, idInput) },
                onAdminDeleteHiddenTitle = { ruleId -> controller.adminDeleteHiddenTitle(ruleId) },
                onAdminGenerateNewCode = { uid, uname -> controller.adminGenerateNewCodeForUser(uid, uname) },
                onAdminSetUserRevoked = { uid, rev -> controller.adminSetUserRevoked(uid, rev) },
                onAdminDeleteUser = { uid, uname -> controller.adminDeleteManagedUser(uid, uname) },
                onAdminApproveRequest = { rid, name -> controller.adminApproveCodeRequest(rid, name) },
                onAdminDeclineRequest = { rid -> controller.adminDeclineCodeRequest(rid) },
                onAdminEnablePhoneAlerts = { controller.adminEnablePhoneNotifications() },
                onAdminDisablePhoneAlerts = { controller.adminDisablePhoneNotifications() },
                onAdminSendTestPhoneAlert = { controller.adminSendTestPhoneNotification() },
                onUpdatePlayerSettings = { controller.updatePlayerSettings(it) },
                onToggleSource = { id, en -> controller.toggleSource(id, en) },
                onRemoveSource = { id -> controller.removeSource(id) },
                onConnectTorBox = { key, name -> controller.connectTorBox(key, name) },
                onAddStremioAddon = { u, n -> controller.addStremioAddon(u, n) },
                onAddJellyfin = { u, n, usr, pwd -> controller.addJellyfinServer(u, n, usr, pwd) },
                onStartCompanion = onStartCompanion,
                onStopCompanion = onStopCompanion,
                onSetSimklEnabled = { controller.setSimklEnabled(it) },
                onSaveSimklClientId = { controller.saveSimklClientId(it) },
                onUpdateSimklPrefs = { a, t, d -> controller.updateSimklPrefs(a, t, d) },
                onStartSimklSignIn = { cid -> controller.saveClientIdAndStartSimklSignIn(cid) },
                onCancelSimklSignIn = { controller.cancelSimklSignIn() },
                onDisconnectSimkl = { controller.disconnectSimkl() },
                onSyncSimklNow = { controller.syncSimklWatching() },
                simklCustomLists = simklLibraryBundle.customLists,
                onAddSimklList = { input -> controller.addSimklList(input) },
                onSetSimklListHidden = { listId, hidden -> controller.setSimklListHidden(listId, hidden) },
                onRemoveAddedSimklList = { listId -> controller.removeAddedSimklList(listId) },
                onRefreshSimklLists = { controller.refreshSimklCustomLists() },
                feedbackDiagnosticsLabel = controller.currentDiagnosticsLabel(),
                feedbackSubmitting = feedbackSubmitting,
                onSubmitFeedback = { cat, subj, msg -> controller.submitFeedbackReport(cat, subj, msg) },
                onAdminLoadFeedback = { status, unreadOnly ->
                    controller.loadAdminFeedback(statusFilter = status, unreadOnly = unreadOnly)
                },
                onAdminUpdateFeedback = { id, isRead, status, note ->
                    controller.adminUpdateFeedback(reportId = id, isRead = isRead, status = status, adminNote = note)
                },
                onAdminDeleteFeedback = { id -> controller.adminDeleteFeedback(id) },
                onNotifyStatus = { controller.showStatusMessage(it) },
            )
        }
    }
    }
}

@Composable
private fun ProfileSwitcherModal(
    profiles: List<UserProfile>,
    activeProfile: UserProfile,
    notifications: List<AppNotificationItem>,
    readNotificationIds: Set<String>,
    onMarkAllNotificationsRead: () -> Unit,
    onMarkNotificationRead: (AppNotificationItem) -> Unit,
    onClearNotifications: () -> Unit,
    onDeleteNotification: (AppNotificationItem) -> Unit,
    onOpenNotification: (AppNotificationItem) -> Unit,
    onSettings: (String) -> Unit,
    onSelect: (UserProfile) -> Unit,
    onChangeAvatar: () -> Unit,
    onJoinWithInvite: () -> Unit,
    onClose: () -> Unit,
    returnFocusRequester: FocusRequester? = null,
) {
    val strings = LocalAppStrings.current
    val initialFocus = remember { FocusRequester() }
    val isTv = dev.couchplay.shared.ui.components.LocalIsTvDevice.current
    val accent = LocalAndromedaAccent.current
    val unreadCount = remember(notifications, readNotificationIds) {
        notifications.count { it.isReleased && it.id !in readNotificationIds }
    }
    val hasUnreadNotifications = unreadCount > 0

    TvDialogWrapper(onDismissRequest = onClose, overlayId = "profile_switcher", returnFocusRequester = returnFocusRequester) {
        TvModalFocusEffect(initialFocus)
        androidx.compose.foundation.layout.BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (isTv) 0.66f else 0.24f))
                .then(
                    if (isTv) Modifier else Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClose,
                    ),
                ),
            contentAlignment = if (isTv) Alignment.Center else Alignment.TopEnd,
        ) {
            val top = if (isTv) 0.dp else 70.dp
            val shape = RoundedCornerShape(18.dp)
            Column(
                Modifier
                    .padding(start = 16.dp, end = 24.dp, top = top)
                    .width(if (isTv) 420.dp else 380.dp)
                    .heightIn(max = (maxHeight - top - 20.dp).coerceAtLeast(180.dp))
                    .then(
                        if (!isTv) Modifier.shadow(14.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                        else Modifier,
                    )
                    .background(Color(0xFF121216), shape)
                    .border(1.dp, Color(0x1CFFFFFF), shape)
                    .then(
                        if (isTv) Modifier else Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                    )
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Identity Header + Inline Edit Avatar + Subtle Circle Close
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    ProfileAvatarView(profile = activeProfile, size = 42.dp)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = activeProfile.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        FocusableSurface(
                            onClick = onChangeAvatar,
                            shape = RoundedCornerShape(6.dp),
                            containerColor = Color.Transparent,
                            focusedContainerColor = Color(0xFF262630),
                            scaleOnFocus = 1f,
                            contentAlignment = Alignment.CenterStart,
                        ) { focused ->
                            Row(
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = TablerIcons.Outlined.TablerPencil,
                                    contentDescription = null,
                                    tint = if (focused) Color.White else CouchColors.TextSecondary,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = strings.changeAvatarBtn,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (focused) Color.White else CouchColors.TextSecondary,
                                )
                            }
                        }
                    }
                    FocusableSurface(
                        onClick = onClose,
                        modifier = Modifier.size(30.dp),
                        shape = CircleShape,
                        containerColor = Color(0xFF1D1D24),
                        focusedContainerColor = accent.primary,
                        scaleOnFocus = 1.05f,
                        contentAlignment = Alignment.Center,
                    ) { focused ->
                        Icon(
                            imageVector = TablerIcons.Outlined.TablerX,
                            contentDescription = strings.closeBtn,
                            tint = if (focused) accent.onPrimary else CouchColors.TextSecondary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }

                // Clean Left-Aligned Menu Rows
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ProfilePopoverMenuRow(
                        label = strings.navSettings,
                        icon = TablerIcons.Outlined.TablerSettings,
                        onClick = { onSettings("GENERAL") },
                        modifier = Modifier.focusRequester(initialFocus),
                    )
                    ProfilePopoverMenuRow(
                        label = strings.settingsFeedback,
                        icon = TablerIcons.Outlined.TablerMessage,
                        onClick = { onSettings("FEEDBACK") },
                    )
                }

                HorizontalDivider(color = Color(0x16FFFFFF))

                // Notifications Section (Compact when empty)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = TablerIcons.Outlined.TablerBell,
                        contentDescription = null,
                        tint = if (hasUnreadNotifications) accent.primary else CouchColors.TextSecondary,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = strings.notifCenterTitle,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier.weight(1f),
                    )
                    if (hasUnreadNotifications) {
                        Box(
                            modifier = Modifier
                                .background(accent.primary.copy(alpha = 0.18f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = unreadCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = accent.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        FocusableSurface(
                            onClick = onMarkAllNotificationsRead,
                            shape = RoundedCornerShape(7.dp),
                            containerColor = Color.Transparent,
                            focusedContainerColor = Color(0xFF282832),
                            scaleOnFocus = 1f,
                        ) { focused ->
                            Text(
                                text = if (strings.isFrench) "Tout lu" else "Read all",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (focused) Color.White else CouchColors.TextSecondary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            )
                        }
                    }
                    if (notifications.isNotEmpty()) {
                        FocusableSurface(
                            onClick = onClearNotifications,
                            shape = RoundedCornerShape(7.dp),
                            containerColor = Color.Transparent,
                            focusedContainerColor = Color(0xFF282832),
                            scaleOnFocus = 1f,
                        ) { focused ->
                            Text(
                                text = strings.clearBtn,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (focused) Color.White else CouchColors.TextSecondary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            )
                        }
                    }
                }

                if (notifications.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF18181E), RoundedCornerShape(11.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = TablerIcons.Outlined.TablerChecks,
                            contentDescription = null,
                            tint = CouchColors.TextSecondary,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = if (strings.isFrench) "Tout est à jour" else "All caught up",
                            style = MaterialTheme.typography.bodySmall,
                            color = CouchColors.TextSecondary,
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        notifications.forEach { item ->
                            val isUnread = item.isReleased && item.id !in readNotificationIds
                            val canOpen = item.mediaItem != null || item.id.startsWith("wp_active:")
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF191920), RoundedCornerShape(12.dp))
                                    .border(1.dp, Color(0x12FFFFFF), RoundedCornerShape(12.dp))
                                    .padding(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                FocusableSurface(
                                    onClick = {
                                        if (canOpen) {
                                            onOpenNotification(item)
                                        } else {
                                            onMarkNotificationRead(item)
                                        }
                                    },
                                    enabled = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(9.dp),
                                    containerColor = Color.Transparent,
                                    focusedContainerColor = Color(0xFF282832),
                                    contentAlignment = Alignment.CenterStart,
                                    scaleOnFocus = 1f,
                                ) {
                                    Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            if (isUnread) {
                                                Box(
                                                    Modifier
                                                        .size(6.dp)
                                                        .background(accent.primary, CircleShape),
                                                )
                                            }
                                            Text(
                                                item.category.displayLabel(strings.isFrench),
                                                color = accent.primary,
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                        }
                                        Text(item.title, style = MaterialTheme.typography.bodyMedium, color = Color.White, fontWeight = FontWeight.Medium)
                                        listOf(item.subtitle, item.body).filter { it.isNotBlank() }.distinct().forEach {
                                            Text(it, style = MaterialTheme.typography.bodySmall, color = CouchColors.TextSecondary)
                                        }
                                    }
                                }
                                FocusableSurface(
                                    onClick = { onDeleteNotification(item) },
                                    modifier = Modifier.size(30.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    containerColor = Color.Transparent,
                                    focusedContainerColor = Color(0xFF3A1F24),
                                    scaleOnFocus = 1f,
                                    contentAlignment = Alignment.Center,
                                ) { focused ->
                                    Icon(
                                        imageVector = TablerIcons.Outlined.TablerTrash,
                                        contentDescription = if (strings.isFrench) "Supprimer" else "Delete",
                                        tint = if (focused) Color(0xFFFF6B6B) else CouchColors.TextSecondary,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = Color(0x16FFFFFF))

                // Switch Profile Header + Inline Join with Invite
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (profiles.isNotEmpty()) {
                        Text(
                            text = strings.switchProfileTitle,
                            style = MaterialTheme.typography.labelLarge,
                            color = CouchColors.TextSecondary,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    FocusableSurface(
                        onClick = onJoinWithInvite,
                        shape = RoundedCornerShape(8.dp),
                        containerColor = Color(0xFF1D1D24),
                        focusedContainerColor = accent.primary,
                        scaleOnFocus = 1.02f,
                        contentAlignment = Alignment.Center,
                    ) { focused ->
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = TablerIcons.Outlined.TablerUserPlus,
                                contentDescription = null,
                                tint = if (focused) accent.onPrimary else Color.White,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = strings.joinWithInviteBtn,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (focused) accent.onPrimary else Color.White,
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    profiles.forEach { prof ->
                        val isSel = prof.id == activeProfile.id
                        FocusableSurface(
                            onClick = { onSelect(prof) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            containerColor = if (isSel) Color(0xFF1E1E26) else Color(0xFF17171D),
                            focusedContainerColor = accent.primary,
                            scaleOnFocus = 1.01f,
                            contentAlignment = Alignment.CenterStart,
                        ) { highlighted ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (isSel && !highlighted) {
                                            Modifier.border(1.dp, accent.primary.copy(alpha = 0.42f), RoundedCornerShape(12.dp))
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .padding(horizontal = 11.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ProfileAvatarView(
                                    profile = prof,
                                    size = 30.dp,
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    prof.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (highlighted) accent.onPrimary else Color.White,
                                    modifier = Modifier.weight(1f),
                                )
                                if (isSel) {
                                    Icon(
                                        TablerIcons.Outlined.TablerCheck,
                                        contentDescription = null,
                                        tint = if (highlighted) accent.onPrimary else accent.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfilePopoverMenuRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    badge: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAndromedaAccent.current
    FocusableSurface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(11.dp),
        containerColor = Color(0xFF1A1A21),
        focusedContainerColor = accent.primary,
        scaleOnFocus = 1.01f,
        contentAlignment = Alignment.CenterStart,
    ) { focused ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (focused) accent.onPrimary else Color(0xFFD4D4DC),
                modifier = Modifier.size(17.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (focused) accent.onPrimary else Color.White,
                modifier = Modifier.weight(1f),
            )
            if (badge != null) {
                Box(
                    modifier = Modifier
                        .background(
                            if (focused) accent.onPrimary.copy(alpha = 0.16f) else accent.primary.copy(alpha = 0.18f),
                            RoundedCornerShape(6.dp),
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (focused) accent.onPrimary else accent.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Icon(
                imageVector = TablerIcons.Outlined.TablerChevronRight,
                contentDescription = null,
                tint = if (focused) accent.onPrimary.copy(alpha = 0.7f) else Color(0x55FFFFFF),
                modifier = Modifier.size(15.dp),
            )
        }
    }
}


private fun AppNotificationCategory.displayLabel(french: Boolean): String = when (this) {
    AppNotificationCategory.ADMIN_UPDATE -> if (french) "Administration" else "Admin"
    AppNotificationCategory.WATCH_PARTY -> if (french) "Soirée cinéma" else "Watch Party"
    AppNotificationCategory.FUN_RECOMMENDATION -> if (french) "Recommandation" else "Recommendation"
    AppNotificationCategory.NEW_EPISODE -> if (french) "Nouvel épisode" else "New episode"
    AppNotificationCategory.NEW_FILM_RELEASE -> if (french) "Nouveau film" else "New film"
}
