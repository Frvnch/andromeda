package dev.couchplay.shared.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.couchplay.shared.data.simkl.SimklReleaseNotification
import dev.couchplay.shared.data.sources.DiscoveryFeedProvider
import dev.couchplay.shared.model.ContentCategory
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.model.UserProfile
import dev.couchplay.shared.platform.currentTimeMillis
import dev.couchplay.shared.platform.localDateIsoToday
import dev.couchplay.shared.ui.NavTab
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors

private val TopNavRevealEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * Smart Intent-Based Top Navigation Bar scroll & reveal controller (Mac Desktop + Android TV):
 *
 * 1. Zero idle / scroll-stop reveal: pausing while scrolled down NEVER pops the bar down.
 * 2. Top of page (`scrollDepthPx <= 40f`): always shows the stationary top bar with its seamless fade.
 * 3. Any downward scroll past the top zone immediately hides the bar.
 * 4. Pointer / Trackpad intent (`isDpadScroll = false`):
 *    - Gentle or moderate upward scrolling keeps the bar hidden so upper cards stay unobstructed.
 *    - Fast deliberate upward flick (`>= 220f` continuous upward travel within 480ms, or >= 850 px/s
 *      burst over >= 220px) smoothly reveals the bar.
 *    - Hovering the top edge (`48–60px` reveal zone) or the revealed bar keeps it open; leaving
 *      hides it smoothly again while scrolled down.
 * 5. Remote / D-Pad intent (`isDpadScroll = true`):
 *    - Pressing Up through cards below the fold NEVER pops the bar down mid-page; only reaching the
 *      top-most row (`scrollDepthPx <= 40f`) restores it so Up from the top-most row focuses the bar.
 *    - Pressing Back while scrolled down calls [revealForRemoteBack] to summon the bar without
 *      resetting scroll; pressing Down calls [hideAfterRemoteDown] to dismiss it back to the card.
 */
class TopNavScrollState(
    private val hideAfterPx: Float = 80f,
    private val downTriggerPx: Float = 12f,
    private val revealNearTopPx: Float = 40f,
    private val tvRevealNearTopPx: Float = 24f,
    private val fastUpFlickDistancePx: Float = 220f,
    private val fastUpFlickMaxGapMs: Long = 220L,
    private val fastUpFlickMaxDurationMs: Long = 480L,
    private val fastUpFlickMinVelocityPxPerSec: Float = 520f,
) {
    var scrollDepthPx by mutableStateOf(0f)
        private set

    var isHidden by mutableStateOf(false)
        private set

    var revealedByHover by mutableStateOf(false)
        private set

    var revealedByRemoteBack by mutableStateOf(false)
        private set

    private var downAccumPx: Float = 0f
    private var upFlickAccumPx: Float = 0f
    private var upFlickStartMs: Long = 0L
    private var lastUpEventMs: Long = 0L

    val isScrolledDown: Boolean
        get() = scrollDepthPx > revealNearTopPx

    fun onVerticalScroll(
        consumedY: Float,
        isDpadScroll: Boolean = false,
        nowMs: Long = currentTimeMillis(),
    ) {
        if (consumedY == 0f) return
        // Compose scroll sign: negative consumedY = scrolling down, positive consumedY = scrolling up
        scrollDepthPx = (scrollDepthPx - consumedY).coerceAtLeast(0f)
        // Clear hysteresis gap in TV mode (reveal <= 24px, hide >= 80px) so hovering near a threshold
        // can never oscillate the fixed TopNavBar open and closed.
        val effectiveRevealTopPx = if (isDpadScroll) tvRevealNearTopPx else revealNearTopPx

        if (scrollDepthPx <= effectiveRevealTopPx) {
            clearUpFlick()
            downAccumPx = 0f
            revealedByHover = false
            revealedByRemoteBack = false
            isHidden = false
            return
        }

        if (consumedY < -0.5f) {
            // Any downward scroll immediately clears upward intent and hides the bar
            clearUpFlick()
            downAccumPx += -consumedY
            if (!isHidden) {
                if (revealedByHover || revealedByRemoteBack || (scrollDepthPx >= hideAfterPx && downAccumPx >= downTriggerPx)) {
                    revealedByHover = false
                    revealedByRemoteBack = false
                    isHidden = true
                }
            } else if (scrollDepthPx >= hideAfterPx) {
                revealedByHover = false
                revealedByRemoteBack = false
            }
            return
        }

        if (consumedY > 0.5f) {
            downAccumPx = 0f
            // In D-pad / TV mode, climbing upward through cards below the fold NEVER pops the bar down.
            // It only restores when scrollDepthPx reaches the top-most row (<= revealNearTopPx).
            if (isDpadScroll) {
                clearUpFlick()
                if (revealedByRemoteBack) {
                    revealedByRemoteBack = false
                    isHidden = true
                }
                return
            }

            // Pointer / Trackpad fast deliberate upward flick detection
            if (lastUpEventMs == 0L || (nowMs - lastUpEventMs) > fastUpFlickMaxGapMs) {
                upFlickAccumPx = consumedY
                upFlickStartMs = nowMs
            } else {
                upFlickAccumPx += consumedY
            }
            lastUpEventMs = nowMs

            if (isHidden && upFlickAccumPx >= fastUpFlickDistancePx) {
                val elapsedMs = (nowMs - upFlickStartMs).coerceAtLeast(16L)
                val velocityPxPerSec = (upFlickAccumPx * 1000f) / elapsedMs.toFloat()
                if (elapsedMs <= fastUpFlickMaxDurationMs && velocityPxPerSec >= fastUpFlickMinVelocityPxPerSec) {
                    revealedByHover = false
                    revealedByRemoteBack = false
                    isHidden = false
                    clearUpFlick()
                }
            }
        }
    }

    fun onTopHoverChanged(isHovered: Boolean) {
        if (isHovered) {
            if (isHidden) {
                revealedByHover = true
                isHidden = false
            }
        } else if (revealedByHover) {
            revealedByHover = false
            if (scrollDepthPx > revealNearTopPx) {
                isHidden = true
            }
        }
    }

    fun revealForRemoteBack() {
        clearUpFlick()
        downAccumPx = 0f
        revealedByHover = false
        revealedByRemoteBack = isScrolledDown
        isHidden = false
    }

    fun hideAfterRemoteDown() {
        clearUpFlick()
        downAccumPx = 0f
        revealedByHover = false
        revealedByRemoteBack = false
        if (isScrolledDown) {
            isHidden = true
        }
    }

    fun reveal() {
        clearUpFlick()
        downAccumPx = 0f
        isHidden = false
    }

    fun syncScrolledToTop() {
        if (scrollDepthPx > 0f || isHidden || revealedByRemoteBack) {
            scrollDepthPx = 0f
            downAccumPx = 0f
            clearUpFlick()
            revealedByHover = false
            revealedByRemoteBack = false
            isHidden = false
        }
    }

    fun markScrolledBelowTop() {
        if (scrollDepthPx <= revealNearTopPx) {
            scrollDepthPx = hideAfterPx + 1f
        }
    }

    fun reset() {
        scrollDepthPx = 0f
        downAccumPx = 0f
        clearUpFlick()
        revealedByHover = false
        revealedByRemoteBack = false
        isHidden = false
    }

    private fun clearUpFlick() {
        upFlickAccumPx = 0f
        upFlickStartMs = 0L
        lastUpEventMs = 0L
    }
}

/**
 * Full-Width Edge-to-Edge Inline Cinema Header:
 * - Static, non-interactive Concept 1 wide-tracked `ANDROMEDA` wordmark on the left
 *   (no click handler, default cursor, excluded from D-pad navigation; pressing Left from `Home`
 *   stops cleanly at `Home`).
 * - Inline animated tabs (`RubberSegmentControl`) in the center and utility controls on the right.
 * - Soft stationary vertical top-down gradient fade (`#090A0E` -> `transparent`) extending cleanly
 *   over the hero artwork with zero solid box or cutoff edge.
 * - Strictly GPU-accelerated slide/fade (`graphicsLayer` `translationY` + `alpha`) on both Mac
 *   Desktop and Android TV / Chromecast.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TopNavBar(
    selectedTab: NavTab,
    activeProfile: UserProfile,
    preferences: UserPreferences = UserPreferences(),
    unreadNotificationCount: Int = 0,
    settingsBadgeCount: Int = 0,
    notificationsOpen: Boolean = false,
    onSelectTab: (NavTab) -> Unit,
    onToggleNotifications: () -> Unit = {},
    onOpenProfileSwitcher: () -> Unit,
    topStartInset: Dp = 0.dp,
    downFocusRequester: FocusRequester? = null,
    activeTabFocusRequester: FocusRequester? = null,
    navTabsFocusController: RubberSegmentFocusController? = null,
    searchFocusRequester: FocusRequester? = null,
    notificationsFocusRequester: FocusRequester? = null,
    settingsFocusRequester: FocusRequester? = null,
    profileFocusRequester: FocusRequester? = null,
    onDownPressed: (() -> Boolean)? = null,
    onBarHoverChanged: (Boolean) -> Unit = {},
    onBarFocusChanged: (Boolean) -> Unit = {},
    hidden: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val navItems = remember(preferences.enabledCategories, strings) {
        buildList {
            add(RubberSegmentItem(NavTab.HOME, strings.navHome))
            add(RubberSegmentItem(NavTab.DISCOVER, strings.navDiscover))
            if (preferences.isCategoryEnabled(ContentCategory.MOVIES)) {
                add(RubberSegmentItem(NavTab.MOVIES, strings.navMovies))
            }
            if (preferences.isCategoryEnabled(ContentCategory.TV_SERIES)) {
                add(RubberSegmentItem(NavTab.SHOWS, strings.navTvSeries))
            }
            if (preferences.isCategoryEnabled(ContentCategory.ANIME)) {
                add(RubberSegmentItem(NavTab.ANIME, strings.navAnime))
            }
            if (preferences.isCategoryEnabled(ContentCategory.DOCUMENTARY)) {
                add(RubberSegmentItem(NavTab.DOCUMENTARY, strings.navDocumentary))
            }
            if (preferences.isCategoryEnabled(ContentCategory.LIVE_SPORTS)) {
                add(RubberSegmentItem(NavTab.LIVE_SPORTS, strings.navLiveSports))
            }
            add(RubberSegmentItem(NavTab.SIMKL, strings.navLibrary))
        }
    }

    val isTv = LocalIsTvDevice.current
    val reduceAnimations = LocalReduceAnimations.current
    val effectiveTabsFocusController = navTabsFocusController ?: remember { RubberSegmentFocusController() }
    val currentSelectedTab by rememberUpdatedState(selectedTab)
    val currentHidden by rememberUpdatedState(hidden)
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val barHoverInteraction = remember { MutableInteractionSource() }
    val barHovered by barHoverInteraction.collectIsHoveredAsState()

    LaunchedEffect(barHovered, isTv) {
        if (!isTv) {
            onBarHoverChanged(barHovered)
        }
    }

    val revealProgress = if (reduceAnimations) {
        if (hidden) 0f else 1f
    } else {
        animateFloatAsState(
            targetValue = if (hidden) 0f else 1f,
            animationSpec = tween(durationMillis = if (isTv) 180 else 240, easing = TopNavRevealEasing),
            label = "topNavBarReveal",
        ).value
    }

    val extraFadeTailDp = if (isTv) 54.dp else 72.dp
    val (startHorizontalPadding, endHorizontalPadding) = TvSafeSpacing.topBarHorizontalPadding(
        isTv = isTv,
        topStartInset = topStartInset,
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { sz -> if (sz.height > 0) headerHeightPx = sz.height }
            .then(if (!isTv) Modifier.hoverable(barHoverInteraction) else Modifier)
            .graphicsLayer {
                clip = false
                val extraFadePx = extraFadeTailDp.toPx()
                val travel = (if (headerHeightPx > 0) headerHeightPx.toFloat() else 72f) + extraFadePx + 12f
                translationY = -(1f - revealProgress) * travel
                alpha = revealProgress
            }
            .drawWithCache {
                val totalFadeHeight = size.height + extraFadeTailDp.toPx()
                val fadeBrush = if (isTv) {
                    // Lightweight 2-stop cached top gradient on Chromecast HD (zero per-frame allocations)
                    Brush.verticalGradient(
                        0.0f to Color(0xF0090A0E),
                        0.68f to Color(0xB8090A0E),
                        1.0f to Color.Transparent,
                        startY = 0f,
                        endY = totalFadeHeight,
                    )
                } else {
                    Brush.verticalGradient(
                        0.00f to Color(0xE0090A0E), // ~88% at very top edge
                        0.32f to Color(0xB3090A0E), // ~70% behind wordmark & nav links
                        0.58f to Color(0x6B090A0E), // ~42% smooth vignette shoulder
                        0.80f to Color(0x26090A0E), // ~15% soft feather
                        1.00f to Color.Transparent, // 0% seamless vanish into hero artwork
                        startY = 0f,
                        endY = totalFadeHeight,
                    )
                }
                onDrawBehind {
                    drawRect(
                        brush = fadeBrush,
                        topLeft = Offset.Zero,
                        size = Size(size.width, totalFadeHeight),
                    )
                }
            }
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isTv) 58.dp else 64.dp)
                .padding(
                    start = startHorizontalPadding,
                    end = endHorizontalPadding,
                    top = if (isTv) 6.dp else 4.dp,
                )
                .onFocusChanged { state -> onBarFocusChanged(state.hasFocus) }
                .focusProperties {
                    if (currentHidden) {
                        canFocus = false
                        enter = { FocusRequester.Cancel }
                    } else {
                        enter = { direction ->
                            if (direction == FocusDirection.Up || direction == FocusDirection.Enter) {
                                when (currentSelectedTab) {
                                    NavTab.SEARCH -> searchFocusRequester ?: FocusRequester.Default
                                    NavTab.SETTINGS -> settingsFocusRequester ?: FocusRequester.Default
                                    else -> effectiveTabsFocusController.activeFocusRequester() ?: FocusRequester.Default
                                }
                            } else {
                                FocusRequester.Default
                            }
                        }
                    }
                    if (downFocusRequester != null) {
                        down = downFocusRequester
                    }
                }
                .focusGroup()
                .onPreviewKeyEvent { ev ->
                    if (ev.key == Key.DirectionDown) {
                        if (ev.type == KeyEventType.KeyDown) {
                            if (onDownPressed != null) {
                                onDownPressed()
                            } else if (downFocusRequester != null) {
                                runCatching { downFocusRequester.requestFocus() }.isSuccess
                            } else {
                                false
                            }
                        } else {
                            // Never swallow KeyUp unless we handled Down; let default work cleanly
                            false
                        }
                    } else {
                        false
                    }
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // Left: Strictly non-interactive Concept 1 Brand Wordmark (static brand element, excluded from D-pad)
            Box(
                modifier = Modifier
                    .focusProperties { canFocus = false }
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                AndromedaWordmark(
                    modifier = Modifier.height(if (isTv) 16.dp else 19.dp),
                    tint = Color.White,
                )
            }

            // Center: Inline Animated Navigation Tabs (Left from Home stops cleanly at Home)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = if (isTv) 10.dp else 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                RubberSegmentControl(
                    items = navItems,
                    selected = selectedTab,
                    onSelect = onSelectTab,
                    height = if (isTv) 38.dp else 40.dp,
                    cornerRadius = if (isTv) 19.dp else 20.dp,
                    trackTint = Color.Transparent,
                    thumbColor = Color.White,
                    activeContentColor = CouchColors.BgVoid,
                    inactiveContentColor = Color(0xCCEEF1F8),
                    horizontalItemPadding = when {
                        navItems.size >= 7 -> if (isTv) 9.dp else 11.dp
                        navItems.size >= 6 -> if (isTv) 11.dp else 13.dp
                        else -> if (isTv) 13.dp else 16.dp
                    },
                    fontSize = when {
                        navItems.size >= 7 -> if (isTv) 12.5.sp else 13.sp
                        else -> if (isTv) 13.5.sp else 14.sp
                    },
                    glassTrack = false,
                    autoSelectOnFocus = isTv,
                    blockLeftAtStart = true,
                    activeItemFocusRequester = activeTabFocusRequester,
                    focusController = effectiveTabsFocusController,
                )
            }

            // Right: Utility Icons (Search · Notifications · Settings · Profile Avatar)
            Row(
                horizontalArrangement = Arrangement.spacedBy(if (isTv) 4.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeaderUtilityIcon(
                    icon = Icons.Rounded.Search,
                    contentDescription = strings.navSearch,
                    active = selectedTab == NavTab.SEARCH,
                    onClick = { onSelectTab(NavTab.SEARCH) },
                    modifier = if (searchFocusRequester != null) Modifier.focusRequester(searchFocusRequester) else Modifier,
                )

                HeaderBellButton(
                    unreadCount = unreadNotificationCount,
                    active = notificationsOpen,
                    onClick = onToggleNotifications,
                    modifier = if (notificationsFocusRequester != null) Modifier.focusRequester(notificationsFocusRequester) else Modifier,
                )

                HeaderSettingsButton(
                    badgeCount = settingsBadgeCount,
                    active = selectedTab == NavTab.SETTINGS,
                    onClick = { onSelectTab(NavTab.SETTINGS) },
                    modifier = if (settingsFocusRequester != null) Modifier.focusRequester(settingsFocusRequester) else Modifier,
                )

                Spacer(Modifier.width(2.dp))
                ProfileAvatarButton(
                    profile = activeProfile,
                    onClick = onOpenProfileSwitcher,
                    modifier = if (profileFocusRequester != null) Modifier.focusRequester(profileFocusRequester) else Modifier,
                )
            }
        }
    }
}

@Composable
private fun HeaderUtilityIcon(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isTv = LocalIsTvDevice.current
    FocusableSurface(
        onClick = onClick,
        modifier = modifier.size(40.dp),
        shape = CircleShape,
        containerColor = if (active) Color.White else Color.Transparent,
        focusedContainerColor = Color.White,
        border = null,
        focusedBorder = if (isTv && active) {
            BorderStroke(2.5.dp, CouchColors.AccentStarlight)
        } else {
            BorderStroke(2.dp, Color.White)
        },
        scaleOnFocus = 1.07f,
        showGlassSheen = false,
        contentAlignment = Alignment.Center,
    ) { highlighted ->
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active || highlighted) CouchColors.BgVoid else Color(0xE8EEF1F8),
            modifier = Modifier.size(23.dp),
        )
    }
}

@Composable
private fun HeaderSettingsButton(
    badgeCount: Int,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    Box(contentAlignment = Alignment.Center) {
        HeaderUtilityIcon(
            icon = Icons.Rounded.Settings,
            contentDescription = strings.navSettings,
            active = active,
            onClick = onClick,
            modifier = modifier,
        )
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 1.dp, y = (-1).dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFF3B5C))
                    .border(1.dp, Color(0xFF0D0F16), CircleShape)
                    .padding(horizontal = if (badgeCount >= 10) 4.dp else 5.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                    color = Color.White,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 11.sp,
                )
            }
        }
    }
}

@Composable
private fun HeaderBellButton(
    unreadCount: Int,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isTv = LocalIsTvDevice.current
    val strings = LocalAppStrings.current
    Box(contentAlignment = Alignment.Center) {
        FocusableSurface(
            onClick = onClick,
            modifier = modifier.size(40.dp),
            shape = CircleShape,
            containerColor = if (active) Color.White else Color.Transparent,
            focusedContainerColor = Color.White,
            border = null,
            focusedBorder = if (isTv && active) {
                BorderStroke(2.5.dp, CouchColors.AccentStarlight)
            } else {
                BorderStroke(2.dp, Color.White)
            },
            scaleOnFocus = 1.07f,
            showGlassSheen = false,
            contentAlignment = Alignment.Center,
        ) { highlighted ->
            Icon(
                imageVector = if (unreadCount > 0 || active) Icons.Rounded.Notifications else Icons.Rounded.NotificationsNone,
                contentDescription = strings.navReleaseAlertsDesc,
                tint = if (active || highlighted) CouchColors.BgVoid else Color(0xE8EEF1F8),
                modifier = Modifier.size(23.dp),
            )
        }
        if (unreadCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 1.dp, y = (-1).dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFF3B5C))
                    .border(1.dp, Color(0xFF0D0F16), CircleShape)
                    .padding(horizontal = if (unreadCount >= 10) 4.dp else 5.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (unreadCount > 9) "9+" else unreadCount.toString(),
                    color = Color.White,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 11.sp,
                )
            }
        }
    }
}

/**
 * Shared Netflix-style rounded-square character avatar renderer.
 * Uses the profile's validated character [UserProfile.avatarId] with graceful fallback
 * to `classic_red_smile` for legacy profiles without a chosen character.
 */
@Composable
fun ProfileAvatarView(
    profile: UserProfile,
    size: Dp,
    invertedFallback: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val _unused = invertedFallback
    ProfileAvatar(
        avatarId = profile.avatarId,
        size = size,
        contentDescription = "${profile.name} profile picture",
        cornerRadius = if (size <= 36.dp) 9.dp else 11.dp,
        modifier = modifier,
    )
}

@Composable
private fun ProfileAvatarButton(
    profile: UserProfile,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FocusableSurface(
        onClick = onClick,
        modifier = modifier.size(38.dp),
        shape = RoundedCornerShape(10.dp),
        containerColor = Color(0x28FFFFFF),
        focusedContainerColor = CouchColors.FocusWhite,
        border = BorderStroke(0.75.dp, Color(0x38FFFFFF)),
        focusedBorder = BorderStroke(2.dp, CouchColors.FocusWhite),
        scaleOnFocus = 1.07f,
        showGlassSheen = false,
        recomposeContentOnFocus = false,
        contentAlignment = Alignment.Center,
    ) {
        ProfileAvatarView(
            profile = profile,
            size = 33.dp,
        )
    }
}

/**
 * Floating Liquid Glass Release Notifications Panel anchored cleanly below the header bell.
 * Strictly focus-trapped on both Android TV and Desktop, restoring focus to [returnFocusRequester].
 */
@Composable
fun ReleaseNotificationsOverlay(
    simklConnected: Boolean,
    notifications: List<SimklReleaseNotification>,
    readIds: Set<String>,
    onSelectNotification: (SimklReleaseNotification) -> Unit,
    onMarkAllRead: () -> Unit,
    onRefresh: () -> Unit,
    onConnectSimkl: () -> Unit,
    onClose: () -> Unit,
    returnFocusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    val isTv = LocalIsTvDevice.current
    val strings = LocalAppStrings.current
    val closeFocus = remember { FocusRequester() }
    val firstItemFocus = remember { FocusRequester() }
    val initialTarget = if (simklConnected && notifications.isNotEmpty()) firstItemFocus else closeFocus

    TvDialogWrapper(
        onDismissRequest = onClose,
        overlayId = "notifications_drawer",
        returnFocusRequester = returnFocusRequester,
    ) {
        TvModalFocusEffect(initialTarget, key = notifications.isNotEmpty())
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (isTv) 0.68f else 0.42f))
                .then(if (isTv) Modifier else Modifier.clickable { onClose() }),
            contentAlignment = if (isTv) Alignment.Center else Alignment.TopEnd,
        ) {
            Column(
                modifier = Modifier
                    .padding(top = if (isTv) 0.dp else 72.dp, start = 24.dp, end = 28.dp)
                    .width(460.dp)
                    .liquidGlassSurface(
                        shape = RoundedCornerShape(22.dp),
                        tint = Color(0xF010121A),
                        elevation = 28.dp,
                    )
                    .then(if (isTv) Modifier else Modifier.clickable(enabled = false) {})
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Notifications,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = strings.navReleaseAlertsTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (simklConnected && notifications.isNotEmpty()) {
                            TvIconCircleButton(
                                icon = Icons.Rounded.DoneAll,
                                contentDescription = strings.navMarkAllReadDesc,
                                sizeDp = 30,
                                onClick = onMarkAllRead,
                            )
                        }
                        if (simklConnected) {
                            TvIconCircleButton(
                                icon = Icons.Rounded.Refresh,
                                contentDescription = strings.navRefreshReleasesDesc,
                                sizeDp = 30,
                                onClick = onRefresh,
                            )
                        }
                        TvIconCircleButton(
                            icon = Icons.Rounded.Close,
                            contentDescription = strings.closeBtn,
                            sizeDp = 30,
                            onClick = onClose,
                            modifier = Modifier.focusRequester(closeFocus),
                        )
                    }
                }

                HorizontalDivider(color = Color(0x16FFFFFF))

                when {
                    !simklConnected -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = CouchColors.AccentStarlight,
                                modifier = Modifier.size(28.dp),
                            )
                            Text(
                                text = strings.navTrackDropsTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                            )
                            Text(
                                text = strings.navTrackDropsBody,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CouchColors.TextSecondary,
                            )
                            Spacer(Modifier.height(2.dp))
                            TvActionButton(
                                label = strings.homeConnectSimklBtn,
                                primary = true,
                                compact = true,
                                onClick = {
                                    onClose()
                                    onConnectSimkl()
                                },
                            )
                        }
                    }

                    notifications.isEmpty() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = strings.navAllCaughtUpTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                            )
                            Text(
                                text = strings.navAllCaughtUpBody,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CouchColors.TextSecondary,
                            )
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 380.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(
                                items = notifications,
                                key = { it.id },
                                contentType = { "release_notification" },
                            ) { notif ->
                                val isFirst = notif.id == notifications.firstOrNull()?.id
                                val unread = notif.id !in readIds && notif.isReleased
                                FocusableSurface(
                                    onClick = { onSelectNotification(notif) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(if (isFirst) Modifier.focusRequester(firstItemFocus) else Modifier),
                                    shape = RoundedCornerShape(14.dp),
                                    containerColor = if (unread) Color(0x20FFFFFF) else Color(0x0DFFFFFF),
                                    focusedContainerColor = CouchColors.FocusWhite,
                                    border = BorderStroke(0.75.dp, if (unread) Color(0x30FFFFFF) else Color(0x12FFFFFF)),
                                    focusedBorder = BorderStroke(2.dp, Color.White),
                                    scaleOnFocus = 1.015f,
                                    showGlassSheen = false,
                                    contentAlignment = Alignment.CenterStart,
                                ) { highlighted ->
                                    val fg = if (highlighted) CouchColors.BgVoid else Color.White
                                    val subFg = if (highlighted) CouchColors.BgVoid.copy(alpha = 0.72f) else CouchColors.TextSecondary
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(74.dp)
                                                .height(44.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(CouchColors.SurfaceDark),
                                        ) {
                                            val art = notif.mediaItem.backdropUrl ?: notif.mediaItem.posterUrl
                                            val thumbModel = rememberOptimizedImageModel(art, tvWidthPx = 180, tvHeightPx = 104)
                                            if (thumbModel != null) {
                                                AsyncImage(
                                                    model = thumbModel,
                                                    contentDescription = notif.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                            }
                                        }

                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                if (unread) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(7.dp)
                                                            .clip(CircleShape)
                                                            .background(Color(0xFF30D158)),
                                                    )
                                                }
                                                Text(
                                                    text = notif.title,
                                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                                                    color = fg,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            val localizedAirDate = remember(
                                                notif.airDateIso,
                                                notif.isReleased,
                                                notif.mediaItem.type,
                                                strings.isFrench,
                                            ) {
                                                val iso = notif.airDateIso.take(10)
                                                if (iso.length == 10) {
                                                    val todayIso = localDateIsoToday()
                                                    val formatted = DiscoveryFeedProvider.formatShortDate(iso, strings.isFrench)
                                                    val isSeries = notif.mediaItem.type == MediaType.SERIES
                                                    when {
                                                        iso == todayIso -> if (isSeries) strings.simklAiredToday else strings.simklOutToday
                                                        notif.isReleased -> "${if (isSeries) strings.outOnPrefix else strings.simklReleasedPrefix} $formatted"
                                                        else -> "${if (isSeries) strings.simklAirsPrefix else strings.simklReleasesPrefix} $formatted"
                                                    }
                                                } else {
                                                    notif.airDateLabel
                                                }
                                            }
                                            Text(
                                                text = "${notif.subtitle} · $localizedAirDate",
                                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                                                color = subFg,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(
                                                    when {
                                                        highlighted -> CouchColors.BgVoid.copy(alpha = 0.14f)
                                                        notif.isReleased -> Color(0x2A30D158)
                                                        else -> Color(0x2AF5C518)
                                                    },
                                                )
                                                .padding(horizontal = 7.dp, vertical = 3.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = if (notif.isReleased) strings.badgeOutUpper else strings.badgeSoonUpper,
                                                color = when {
                                                    highlighted -> CouchColors.BgVoid
                                                    notif.isReleased -> Color(0xFF30D158)
                                                    else -> CouchColors.AccentStarlight
                                                },
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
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
    }
}

fun parseHexColor(hex: String): Color = try {
    val clean = hex.removePrefix("#")
    Color(("FF$clean").toLong(16))
} catch (_: Throwable) {
    CouchColors.AccentNebula
}
