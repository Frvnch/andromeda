package dev.couchplay.shared.ui.components

import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.ExperimentalFoundationApi
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.platform.InMemoryFileStore
import dev.couchplay.shared.platform.KeyValueSecretStore
import dev.couchplay.shared.ui.AppDestination
import dev.couchplay.shared.ui.CouchPlayController
import dev.couchplay.shared.ui.PlaybackLaunchStage
import dev.couchplay.shared.ui.PlaybackLaunchState
import dev.couchplay.shared.ui.i18n.EnglishStrings
import dev.couchplay.shared.ui.i18n.FrenchStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TvModeAndNavigationTest {

    @Test
    fun platformDetectionSupportsDesktopDefaultAndTvSimulationFlags() {
        val defaultDesktop = PlatformConfig.resolveDesktopPlatform()
        assertEquals(AppPlatform.DESKTOP, defaultDesktop.platform)
        assertFalse(defaultDesktop.isTV)
        assertFalse(defaultDesktop.isSimulatedTvOnDesktop)

        val queryFlag = PlatformConfig.resolveDesktopPlatform(args = arrayOf("?mode=tv"))
        assertEquals(AppPlatform.TV, queryFlag.platform)
        assertTrue(queryFlag.isTV)
        assertTrue(queryFlag.isSimulatedTvOnDesktop)

        val cliFlag = PlatformConfig.resolveDesktopPlatform(args = arrayOf("--mode=tv"))
        assertTrue(cliFlag.isTV)
        assertTrue(cliFlag.isSimulatedTvOnDesktop)

        val propFlag = PlatformConfig.resolveDesktopPlatform(modeProperty = "tv")
        assertTrue(propFlag.isTV)

        val envFlag = PlatformConfig.resolveDesktopPlatform(modeEnv = "TV")
        assertTrue(envFlag.isTV)
    }

    @Test
    fun topNavPointerIntentStaysHiddenOnSlowUpScrollAndRevealsOnFastFlickOrHover() {
        val state = TopNavScrollState()
        var now = 1_000L

        // Scroll down deep past hero -> hides smoothly
        state.onVerticalScroll(consumedY = -900f, isDpadScroll = false, nowMs = now)
        assertTrue(state.isHidden)
        assertTrue(state.isScrolledDown)

        // Gentle / moderate upward scroll (<220px) stays hidden
        now += 100L
        state.onVerticalScroll(consumedY = 80f, isDpadScroll = false, nowMs = now)
        now += 100L
        state.onVerticalScroll(consumedY = 80f, isDpadScroll = false, nowMs = now)
        assertTrue(state.isHidden, "Gentle upward scroll should keep TopNavBar hidden")

        // Wait (scroll pause / idle) -> never auto-reveals
        now += 2_000L
        assertTrue(state.isHidden, "Scroll pause must never auto-reveal TopNavBar")

        // Slow upward scroll (>220px over >480ms with pauses) still stays hidden
        state.onVerticalScroll(consumedY = 120f, isDpadScroll = false, nowMs = now)
        now += 350L
        state.onVerticalScroll(consumedY = 120f, isDpadScroll = false, nowMs = now)
        assertTrue(state.isHidden, "Slow fragmented upward scroll must stay hidden")

        // Scroll back down deeper so we have plenty of headroom
        now += 50L
        state.onVerticalScroll(consumedY = -500f, isDpadScroll = false, nowMs = now)
        assertTrue(state.isHidden)

        // Fast deliberate upward flick (>220px within 180ms) -> reveals smoothly
        now += 50L
        state.onVerticalScroll(consumedY = 120f, isDpadScroll = false, nowMs = now)
        now += 60L
        state.onVerticalScroll(consumedY = 130f, isDpadScroll = false, nowMs = now)
        assertFalse(state.isHidden, "Fast deliberate upward flick (>220px) should reveal TopNavBar")

        // Any downward scroll hides immediately
        now += 60L
        state.onVerticalScroll(consumedY = -12f, isDpadScroll = false, nowMs = now)
        assertTrue(state.isHidden, "Downward scroll must immediately hide revealed TopNavBar")

        // Top-edge hover reveals while scrolled down and hides again when leaving
        state.onTopHoverChanged(true)
        assertFalse(state.isHidden)
        assertTrue(state.revealedByHover)
        state.onTopHoverChanged(false)
        assertTrue(state.isHidden)
        assertFalse(state.revealedByHover)

        // Reaching top of page (<= 40px) restores stationary bar
        state.onVerticalScroll(consumedY = 1_000f, isDpadScroll = false, nowMs = now + 50L)
        assertFalse(state.isHidden)
        assertFalse(state.isScrolledDown)
    }

    @Test
    fun topNavDpadIntentClimbsCardsHiddenAndSummonsOnRemoteBack() {
        val state = TopNavScrollState()

        // Scroll down 600px in TV mode
        state.onVerticalScroll(consumedY = -600f, isDpadScroll = true, nowMs = 1_000L)
        assertTrue(state.isHidden)
        assertEquals(600f, state.scrollDepthPx)

        // Press Up across rows (even large 300px jump) while still below fold -> MUST stay hidden!
        state.onVerticalScroll(consumedY = 300f, isDpadScroll = true, nowMs = 1_050L)
        assertTrue(state.isHidden, "Climbing cards via D-pad Up must NOT pop down TopNavBar mid-page")
        assertEquals(300f, state.scrollDepthPx)

        // Press Back while scrolled down -> reveals TopNavBar WITHOUT resetting scrollDepthPx
        state.revealForRemoteBack()
        assertFalse(state.isHidden)
        assertEquals(300f, state.scrollDepthPx)

        // Press Down from revealed TopNavBar -> hides again WITHOUT resetting scrollDepthPx
        state.hideAfterRemoteDown()
        assertTrue(state.isHidden)
        assertEquals(300f, state.scrollDepthPx)

        // Continue climbing up to top-most content row (scrollDepthPx <= 40f) -> restores stationary bar
        state.onVerticalScroll(consumedY = 280f, isDpadScroll = true, nowMs = 1_200L)
        assertFalse(state.isHidden)
        assertFalse(state.isScrolledDown)
    }

    @Test
    fun focusTrapRegistryEnforcesExactBackPriorityOrder() {
        val registry = FocusTrapRegistry()
        val events = mutableListOf<String>()

        var textEditing = true
        registry.activeTextEditDismiss = {
            if (textEditing) {
                textEditing = false
                events.add("exit_text_edit")
                true
            } else {
                false
            }
        }

        registry.pushOverlay(
            OverlayTrapEntry(
                id = "outer_modal",
                dismissible = true,
                onDismiss = {
                    events.add("dismiss_outer")
                    registry.popOverlay("outer_modal")
                },
            ),
        )
        registry.pushOverlay(
            OverlayTrapEntry(
                id = "inner_modal",
                dismissible = true,
                onDismiss = {
                    events.add("dismiss_inner")
                    registry.popOverlay("inner_modal")
                },
            ),
        )
        registry.activePlayerBackHandler = {
            events.add("player_back")
            true
        }
        registry.browseBackToNavHandler = {
            events.add("browse_to_nav")
            true
        }

        val dummyItem = MediaItem(id = "tt1", title = "Test", type = MediaType.MOVIE, sourceId = "src_test")
        val dummyStream = dev.couchplay.shared.model.StreamSource(
            id = "s1",
            providerId = "torbox",
            providerName = "TorBox",
            title = "1080p",
            url = "https://example.com/video.mp4",
        )

        // 0. Active text edit exits first
        assertTrue(registry.dispatchBack(AppDestination.Browse, false) { events.add("fallback"); true })
        // 1a. Inner modal dismisses next
        assertTrue(registry.dispatchBack(AppDestination.Browse, false) { events.add("fallback"); true })
        // 1b. Outer modal dismisses next
        assertTrue(registry.dispatchBack(AppDestination.Browse, false) { events.add("fallback"); true })
        // 2. Video Player Back handler fires on Player destination
        assertTrue(
            registry.dispatchBack(
                AppDestination.Player(
                    item = dummyItem,
                    detail = null,
                    stream = dummyStream,
                    allStreams = listOf(dummyStream),
                    externalSubtitles = emptyList(),
                    season = 0,
                    episode = 0,
                    episodeTitle = "",
                    startPositionMs = 0L,
                ),
                false,
            ) { events.add("fallback"); true },
        )
        // 3. Subpage (Detail) goes straight to fallback navigateBack()
        assertTrue(registry.dispatchBack(AppDestination.Detail(dummyItem), false) { events.add("detail_back"); true })
        // 4. Browse scrolled down summons TopNavBar
        assertTrue(registry.dispatchBack(AppDestination.Browse, false) { events.add("fallback"); true })

        assertEquals(
            listOf("exit_text_edit", "dismiss_inner", "dismiss_outer", "player_back", "detail_back", "browse_to_nav"),
            events,
        )
    }

    @Test
    fun playerSeekAcceleratorEscalatesOnHeldScrubAndResetsOnPauseOrReverse() {
        val accel = PlayerSeekAccelerator(resetGapMs = 750L)
        var t = 1_000L

        val s1 = accel.nextStep(+1, t)
        assertEquals(10_000L, s1.stepDeltaMs)
        assertEquals("+10s", s1.badgeLabel)

        t += 150L
        val s2 = accel.nextStep(+1, t)
        assertEquals(10_000L, s2.stepDeltaMs)
        assertEquals("+20s", s2.badgeLabel)

        t += 150L
        val s3 = accel.nextStep(+1, t)
        assertEquals(30_000L, s3.stepDeltaMs)
        assertEquals("+50s", s3.badgeLabel)

        t += 150L
        val s4 = accel.nextStep(+1, t)
        assertEquals(30_000L, s4.stepDeltaMs)
        assertEquals("+1m 20s", s4.badgeLabel)

        // Reversing direction resets immediately to -10s
        t += 150L
        val rev = accel.nextStep(-1, t)
        assertEquals(-10_000L, rev.stepDeltaMs)
        assertEquals("-10s", rev.badgeLabel)

        // Pausing > 750ms resets to -10s
        t += 900L
        val afterPause = accel.nextStep(-1, t)
        assertEquals(-10_000L, afterPause.stepDeltaMs)
        assertEquals("-10s", afterPause.badgeLabel)
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Test
    fun tvPivotBringIntoViewSpecKeepsFocusedItemComfortablyPadded() {
        val spec = TvPivotBringIntoViewSpec
        // Item already comfortably inside safe window -> zero scroll jitter
        assertEquals(0f, spec.calculateScrollDistance(offset = 240f, size = 200f, containerSize = 800f))
        // Item clipped past bottom/right safe edge -> positive scroll forward
        assertTrue(spec.calculateScrollDistance(offset = 650f, size = 200f, containerSize = 800f) > 0f)
        // Item above top/leading pivot -> negative scroll back to comfortable pivot
        assertTrue(spec.calculateScrollDistance(offset = 10f, size = 200f, containerSize = 800f) < 0f)
    }

    @Test
    fun focusTrapOverlayBackHandlerReturnsFormFocusToRoleSelectorBeforeDismiss() {
        val registry = FocusTrapRegistry()
        var roleSelectorHasFocus = false
        var dismissed = false

        registry.pushOverlay(
            OverlayTrapEntry(
                id = "onboarding_login",
                dismissible = false, // Mandatory first-launch / logged-out login screen
                onDismiss = { dismissed = true },
                onBackPressed = {
                    if (!roleSelectorHasFocus) {
                        roleSelectorHasFocus = true
                        true
                    } else {
                        false
                    }
                },
            ),
        )

        // 1. Pressing Back from inside Returning Viewer / Admin form returns focus to role selector
        assertTrue(registry.dispatchBack(AppDestination.Browse, isOnboardingActive = true) { false })
        assertTrue(roleSelectorHasFocus, "Back inside login form should restore focus to role selector")
        assertFalse(dismissed, "Mandatory onboarding must not dismiss")

        // 2. Pressing Back while already on role selector keeps mandatory login trapped without dismissing
        assertTrue(registry.dispatchBack(AppDestination.Browse, isOnboardingActive = true) { false })
        assertFalse(dismissed)
    }

    @Test
    fun slidingPillTransitionStateMachinePreventsTeleportAndMidFlightSnapping() {
        // 1. First layout placement snaps directly to active tab (never flies from x = 0)
        assertEquals(
            PillTransitionMode.FIRST_PLACE_SNAP,
            resolvePillTransitionMode(
                hasActivePill = true,
                initialized = false,
                thumbAlpha = 0f,
                lastSelectionChanged = true,
                wasHiddenSelection = true,
                isAnimationRunning = false,
            ),
        )

        // 2. Normal tab switch animates smoothly to new tab
        assertEquals(
            PillTransitionMode.ANIMATE_TO_TARGET,
            resolvePillTransitionMode(
                hasActivePill = true,
                initialized = true,
                thumbAlpha = 1f,
                lastSelectionChanged = true,
                wasHiddenSelection = false,
                isAnimationRunning = false,
            ),
        )

        // 3. Layout bounds update while animation is in-flight must NEVER cancel/snap mid-flight
        assertEquals(
            PillTransitionMode.ANIMATE_TO_TARGET,
            resolvePillTransitionMode(
                hasActivePill = true,
                initialized = true,
                thumbAlpha = 1f,
                lastSelectionChanged = false,
                wasHiddenSelection = false,
                isAnimationRunning = true,
            ),
        )

        // 4. Idle container resize snaps cleanly to updated coordinates
        assertEquals(
            PillTransitionMode.IDLE_RESIZE_SNAP,
            resolvePillTransitionMode(
                hasActivePill = true,
                initialized = true,
                thumbAlpha = 1f,
                lastSelectionChanged = false,
                wasHiddenSelection = false,
                isAnimationRunning = false,
            ),
        )

        // 5. Navigating to Search/Settings fades out; returning fades in directly at target tab
        assertEquals(
            PillTransitionMode.FADE_OUT,
            resolvePillTransitionMode(
                hasActivePill = false,
                initialized = true,
                thumbAlpha = 1f,
                lastSelectionChanged = true,
                wasHiddenSelection = false,
                isAnimationRunning = false,
            ),
        )
        assertEquals(
            PillTransitionMode.FADE_IN_AT_TARGET,
            resolvePillTransitionMode(
                hasActivePill = true,
                initialized = true,
                thumbAlpha = 0f,
                lastSelectionChanged = true,
                wasHiddenSelection = true,
                isAnimationRunning = false,
            ),
        )
    }

    @Test
    fun tmdbUrlOptimizationDownscalesOversizedImagesForChromecastTv() {
        assertEquals(
            "https://image.tmdb.org/t/p/w342/abc.jpg",
            optimizeTmdbUrlForTv("https://image.tmdb.org/t/p/original/abc.jpg", tvWidthPx = 340),
        )
        assertEquals(
            "https://image.tmdb.org/t/p/w500/abc.jpg",
            optimizeTmdbUrlForTv("https://image.tmdb.org/t/p/w1280/abc.jpg", tvWidthPx = 420),
        )
        assertEquals(
            "https://image.tmdb.org/t/p/w780/abc.jpg",
            optimizeTmdbUrlForTv("https://image.tmdb.org/t/p/original/abc.jpg", tvWidthPx = 960),
        )
        assertEquals(
            "https://image.tmdb.org/t/p/w1280/abc.jpg",
            optimizeTmdbUrlForTv("https://image.tmdb.org/t/p/original/abc.jpg", tvWidthPx = 1280),
        )
        for (width in listOf(1920, 3840)) {
            assertEquals(
                "https://image.tmdb.org/t/p/w1280/abc.jpg",
                optimizeTmdbUrlForTv("https://image.tmdb.org/t/p/w1280/abc.jpg", tvWidthPx = width),
            )
            assertEquals(
                "https://image.tmdb.org/t/p/w1280/abc.jpg",
                optimizeTmdbUrlForTv("https://image.tmdb.org/t/p/original/abc.jpg", tvWidthPx = width),
            )
        }
        // Never upscales smaller CDN variants
        assertEquals(
            "https://image.tmdb.org/t/p/w185/abc.jpg",
            optimizeTmdbUrlForTv("https://image.tmdb.org/t/p/w185/abc.jpg", tvWidthPx = 420),
        )
    }

    @Test
    fun topNavScrollStateSyncsTopAndBelowTopAfterDetailsReturn() {
        val state = TopNavScrollState()
        state.markScrolledBelowTop()
        assertTrue(state.isScrolledDown)
        state.revealForRemoteBack()
        assertFalse(state.isHidden)
        state.hideAfterRemoteDown()
        assertTrue(state.isHidden)
        state.syncScrolledToTop()
        assertFalse(state.isHidden)
        assertFalse(state.isScrolledDown)
    }

    @Test
    fun tvBrowseNavCoordinatorSnapsScrollToTopWhenFocusingTopNav() {
        val coord = TvBrowseNavCoordinator()
        var scrolledToTop = false
        var topNavFocused = false
        coord.onScrollToTop = { scrolledToTop = true }
        coord.requestTopNavFocus = {
            topNavFocused = true
            true
        }
        assertTrue(coord.focusTopNav())
        assertTrue(scrolledToTop)
        assertTrue(topNavFocused)
    }

    @Test
    fun inlinePlayerSheetOverlayDoesNotBlockAppRootFocus() {
        val registry = FocusTrapRegistry()
        var dismissed = false
        registry.pushOverlay(
            OverlayTrapEntry(
                id = "player_sheet_QUALITY_1",
                dismissible = true,
                onDismiss = {
                    dismissed = true
                    registry.popOverlay("player_sheet_QUALITY_1")
                },
                blocksAppRoot = false,
            ),
        )
        assertTrue(registry.hasActiveOverlay)
        assertFalse(registry.hasRootBlockingOverlay)
        assertTrue(
            registry.dispatchBack(
                destination = AppDestination.Browse,
                isOnboardingActive = false,
                fallbackNavigateBack = { false },
            ),
        )
        assertTrue(dismissed)
        assertFalse(registry.hasActiveOverlay)
    }

    @Test
    fun activeSegmentResolutionAlwaysTargetsActiveTabNotHome() {
        // Non-Home tabs (Discover = 1, Movies = 2, Library = 7) resolve directly to their exact slot
        assertEquals(1, resolveActiveSegmentIndex(selectedIndex = 1, itemCount = 8))
        assertEquals(7, resolveActiveSegmentIndex(selectedIndex = 7, itemCount = 8))
        // Only falls back to Home (0) when no tab matches (e.g. Search/Settings utility screens)
        assertEquals(0, resolveActiveSegmentIndex(selectedIndex = -1, itemCount = 8))
        assertEquals(-1, resolveActiveSegmentIndex(selectedIndex = 0, itemCount = 0))
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Test
    fun tvPivotBringIntoViewSpecNeverOscillatesForTallCardsInShortLibraryViewport() {
        val spec = TvPivotBringIntoViewSpec
        val scenarios = listOf(
            // Exact Chromecast HD Library -> Favorites -> TV Shows geometry (591px grid viewport, 425px card)
            Triple(591f, 425f, 380f),
            Triple(591f, 425f, -220f),
            Triple(591f, 425f, 130f),
            Triple(591f, 425f, 83f),
            // Even tighter wrapped filter bar viewport
            Triple(500f, 425f, 320f),
            Triple(440f, 425f, 200f),
            // Standard full-height viewport
            Triple(1080f, 300f, 820f),
            Triple(1080f, 300f, 20f),
            // Item taller than container (Hero banner)
            Triple(500f, 620f, 140f),
        )
        for ((containerSize, cardSize, startOffset) in scenarios) {
            val firstDelta = spec.calculateScrollDistance(startOffset, cardSize, containerSize)
            val settledOffset = startOffset - firstDelta
            val secondDelta = spec.calculateScrollDistance(settledOffset, cardSize, containerSize)
            assertEquals(
                0f,
                secondDelta,
                "BringIntoView must reach a fixed point in 1 step (container=$containerSize, card=$cardSize, start=$startOffset, settled=$settledOffset)",
            )
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Test
    fun tvFocusScrollGlidesSmoothlyRegardlessOfLowAnimationSetting() {
        val reduced = tvBringIntoViewSpec(smoothScroll = true)
        val standard = tvBringIntoViewSpec(smoothScroll = false)
        val distance = standard.calculateScrollDistance(offset = 720f, size = 120f, containerSize = 720f)
        assertEquals(distance, reduced.calculateScrollDistance(offset = 720f, size = 120f, containerSize = 720f))

        for (spec in listOf(reduced, standard)) {
            val topLocked = TopLockedTvBringIntoViewSpec(isAtTop = { true }, pivot = spec)
            assertEquals(0f, topLocked.calculateScrollDistance(offset = 0f, size = 120f, containerSize = 720f))
            assertEquals(distance, topLocked.calculateScrollDistance(offset = 720f, size = 120f, containerSize = 720f))
            val animation = TargetBasedAnimation(topLocked.scrollAnimationSpec, Float.VectorConverter, distance, 0f)
            val earlyFrame = animation.getValueFromNanos(32_000_000)
            assertTrue(earlyFrame > 0f && earlyFrame < distance)
            assertEquals(0f, animation.getValueFromNanos(350_000_000))
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Test
    fun topLockedTvBringIntoViewSpecPreventsHeroShiftAtTopAndScrollsOffscreenRows() {
        val atTopSpec = TopLockedTvBringIntoViewSpec(isAtTop = { true }, lockAllVisible = { false })
        // Hero Play/Trailer/Details button near the bottom of a 765px viewport must NOT shift vertically
        assertEquals(0f, atTopSpec.calculateScrollDistance(offset = 693f, size = 44f, containerSize = 765f))
        assertEquals(0f, atTopSpec.calculateScrollDistance(offset = 0f, size = 44f, containerSize = 765f))

        // Lower row extending past containerSize must still scroll cleanly into view
        val offscreenDelta = atTopSpec.calculateScrollDistance(offset = 765f, size = 200f, containerSize = 765f)
        assertTrue(offscreenDelta > 0f, "Offscreen row below fold must scroll into view, got $offscreenDelta")

        // When hero row explicitly holds focus, lockAllVisible suppresses any vertical shift
        val heroLockedSpec = TopLockedTvBringIntoViewSpec(isAtTop = { false }, lockAllVisible = { true })
        assertEquals(0f, heroLockedSpec.calculateScrollDistance(offset = 693f, size = 44f, containerSize = 765f))
        assertEquals(0f, heroLockedSpec.calculateScrollDistance(offset = -120f, size = 200f, containerSize = 765f))
    }

    @Test
    fun playerHudFocusActionRestoresSubmenuTriggerAndNeverOverwritesToPlayPause() {
        // 1. HUD hidden -> visible via Down/OK focuses Play/Pause
        assertEquals(
            PlayerHudFocusAction.FOCUS_PLAY_PAUSE,
            resolvePlayerHudFocusAction(
                wasHudVisible = false,
                hudVisible = true,
                wasSubmenuOpen = false,
                submenuOpen = false,
                autoPlayVisible = false,
                focusSeekbarOnHudOpen = false,
                isLiveStream = false,
            ),
        )

        // 2. HUD hidden -> visible via Up focuses Seekbar
        assertEquals(
            PlayerHudFocusAction.FOCUS_SEEKBAR,
            resolvePlayerHudFocusAction(
                wasHudVisible = false,
                hudVisible = true,
                wasSubmenuOpen = false,
                submenuOpen = false,
                autoPlayVisible = false,
                focusSeekbarOnHudOpen = true,
                isLiveStream = false,
            ),
        )

        // 3. Closing Quality / Audio / Speed / Subtitles submenu via Back OR selecting an item
        //    MUST restore focus to the trigger control (NEVER Play/Pause!)
        assertEquals(
            PlayerHudFocusAction.RESTORE_SUBMENU_TRIGGER,
            resolvePlayerHudFocusAction(
                wasHudVisible = true,
                hudVisible = true,
                wasSubmenuOpen = true,
                submenuOpen = false,
                autoPlayVisible = false,
                focusSeekbarOnHudOpen = false,
                isLiveStream = false,
            ),
        )

        // 4. Subsequent HUD recomposition / stream switch / buffering change while HUD is already open
        //    MUST NOT overwrite focus back to Play/Pause
        assertEquals(
            PlayerHudFocusAction.NONE,
            resolvePlayerHudFocusAction(
                wasHudVisible = true,
                hudVisible = true,
                wasSubmenuOpen = false,
                submenuOpen = false,
                autoPlayVisible = false,
                focusSeekbarOnHudOpen = false,
                isLiveStream = false,
            ),
        )

        // 5. Hiding HUD returns focus to root
        assertEquals(
            PlayerHudFocusAction.FOCUS_ROOT,
            resolvePlayerHudFocusAction(
                wasHudVisible = true,
                hudVisible = false,
                wasSubmenuOpen = false,
                submenuOpen = false,
                autoPlayVisible = false,
                focusSeekbarOnHudOpen = false,
                isLiveStream = false,
            ),
        )
    }

    @Test
    fun reduceAnimationsDefaultsOnForTvOffForMacAndRespectsUserToggle() {
        val defaultPrefs = UserPreferences()
        assertTrue(defaultPrefs.effectiveReduceAnimations(isTv = true), "TV must default Reduce Animations ON")
        assertFalse(defaultPrefs.effectiveReduceAnimations(isTv = false), "Mac Desktop must default Reduce Animations OFF")

        val forcedOff = defaultPrefs.copy(reduceAnimations = false)
        assertFalse(forcedOff.effectiveReduceAnimations(isTv = true))
        assertFalse(forcedOff.effectiveReduceAnimations(isTv = false))

        val forcedOn = defaultPrefs.copy(reduceAnimations = true)
        assertTrue(forcedOn.effectiveReduceAnimations(isTv = true))
        assertTrue(forcedOn.effectiveReduceAnimations(isTv = false))
    }

    @Test
    fun playbackLaunchStateFormatsLivePipelineStagesAndEpisodeSubtitles() {
        val movie = MediaItem(id = "tt1375666", title = "Inception", type = MediaType.MOVIE, sourceId = "tmdb")
        val finding = PlaybackLaunchState(
            requestId = 1L,
            item = movie,
            title = movie.title,
            backdropUrl = "https://image.tmdb.org/t/p/w1280/bg.jpg",
            stage = PlaybackLaunchStage.FINDING_STREAMS,
        )
        assertNull(finding.episodeSubtitle)
        assertEquals("Finding streams...", resolvePlaybackLaunchStatusText(finding, EnglishStrings))
        assertEquals("Recherche de flux...", resolvePlaybackLaunchStatusText(finding, FrenchStrings))

        val selecting = finding.copy(stage = PlaybackLaunchStage.SELECTING_QUALITY, qualityLabel = null)
        assertEquals("Selecting best quality...", resolvePlaybackLaunchStatusText(selecting, EnglishStrings))

        val loading1080 = finding.copy(stage = PlaybackLaunchStage.SELECTING_QUALITY, qualityLabel = "1080p")
        assertEquals("Loading 1080p stream...", resolvePlaybackLaunchStatusText(loading1080, EnglishStrings))
        assertEquals("Chargement du flux 1080p...", resolvePlaybackLaunchStatusText(loading1080, FrenchStrings))

        val buffering = finding.copy(stage = PlaybackLaunchStage.BUFFERING_VIDEO, qualityLabel = "1080p")
        assertEquals("Buffering video...", resolvePlaybackLaunchStatusText(buffering, EnglishStrings))

        val noStreams = finding.copy(stage = PlaybackLaunchStage.ERROR, isErrorNoStreams = true)
        assertEquals("No streams available for this title.", resolvePlaybackLaunchStatusText(noStreams, EnglishStrings))

        val seriesEp = finding.copy(season = 2, episode = 4, episodeTitle = "The Constant")
        assertEquals("S2 · E04 · The Constant", seriesEp.episodeSubtitle)
    }

    @Test
    fun controllerSetsOptimisticLaunchSynchronouslyBlocksDoubleClicksAndCancelsCleanly() {
        val secrets = object : KeyValueSecretStore {
            private val map = HashMap<String, String>()
            override fun putSecret(key: String, value: String) { map[key] = value }
            override fun getSecret(key: String): String = map[key] ?: ""
            override fun removeSecret(key: String) { map.remove(key) }
        }
        val controller = CouchPlayController(
            stateFileStore = InMemoryFileStore(),
            secretStore = secrets,
            simklCacheStore = InMemoryFileStore(),
        )
        try {
            val movie = MediaItem(
                id = "tt0133093",
                title = "The Matrix",
                type = MediaType.MOVIE,
                sourceId = "tmdb",
                backdropUrl = "https://image.tmdb.org/t/p/w1280/matrix.jpg",
            )
            // 1. First Play press synchronously sets FINDING_STREAMS before any network call
            controller.playItemWithBestOrPicker(movie, null, 0, 0, "")
            val firstLaunch = controller.playbackLaunch.value
            assertTrue(firstLaunch != null, "Playback launch state must appear synchronously (0ms)")
            assertEquals(PlaybackLaunchStage.FINDING_STREAMS, firstLaunch.stage)
            assertEquals("The Matrix", firstLaunch.title)

            // 2. Rapid duplicate Play press while in-flight is strictly ignored (same requestId)
            val otherMovie = movie.copy(id = "tt9999999", title = "Duplicate Tap")
            controller.playItemWithBestOrPicker(otherMovie, null, 0, 0, "")
            assertEquals(firstLaunch.requestId, controller.playbackLaunch.value?.requestId)
            assertEquals("The Matrix", controller.playbackLaunch.value?.title)

            // 3. Pressing Back / Cancel aborts launch immediately and keeps destination off Player
            assertTrue(controller.navigateBack())
            assertNull(controller.playbackLaunch.value)
            assertFalse(controller.destination.value is AppDestination.Player)
        } finally {
            controller.dispose()
        }
    }
}
