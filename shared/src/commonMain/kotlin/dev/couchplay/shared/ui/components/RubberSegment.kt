package dev.couchplay.shared.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.ui.theme.CouchColors
import kotlinx.coroutines.launch

data class RubberSegmentItem<T>(
    val value: T,
    val label: String,
    val icon: ImageVector? = null,
)

/**
 * Direct active-item focus handle for [RubberSegmentControl].
 * Calls `requestFocus()` directly on the active slot's leaf [FocusRequester] instead of the
 * outer `.focusGroup()`, where Compose 1.7's `FocusRequester.requestFocus()` bypasses
 * `focusProperties { enter }` and falls back to child index 0 (`Home`).
 */
class RubberSegmentFocusController {
    internal var resolveActiveFocusRequester: (() -> FocusRequester?)? = null

    fun activeFocusRequester(): FocusRequester? = resolveActiveFocusRequester?.invoke()

    fun requestActiveItemFocus(): Boolean {
        val target = resolveActiveFocusRequester?.invoke() ?: return false
        return runCatching {
            target.requestFocus()
            true
        }.getOrDefault(false)
    }
}

internal fun resolveActiveSegmentIndex(selectedIndex: Int, itemCount: Int): Int {
    if (itemCount <= 0) return -1
    return if (selectedIndex in 0 until itemCount) selectedIndex else 0
}

private val TvPillEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private const val TV_PILL_DURATION_MS = 160

internal enum class PillTransitionMode {
    FADE_OUT,
    FIRST_PLACE_SNAP,
    FADE_IN_AT_TARGET,
    IDLE_RESIZE_SNAP,
    ANIMATE_TO_TARGET,
}

internal fun resolvePillTransitionMode(
    hasActivePill: Boolean,
    initialized: Boolean,
    thumbAlpha: Float,
    lastSelectionChanged: Boolean,
    wasHiddenSelection: Boolean,
    isAnimationRunning: Boolean,
): PillTransitionMode {
    if (!hasActivePill) return PillTransitionMode.FADE_OUT
    if (!initialized) return PillTransitionMode.FIRST_PLACE_SNAP
    if (thumbAlpha < 0.05f && wasHiddenSelection) return PillTransitionMode.FADE_IN_AT_TARGET
    if (!lastSelectionChanged) {
        return if (!isAnimationRunning) {
            PillTransitionMode.IDLE_RESIZE_SNAP
        } else {
            PillTransitionMode.ANIMATE_TO_TARGET
        }
    }
    return PillTransitionMode.ANIMATE_TO_TARGET
}

/**
 * GPU-composited segmented pill control:
 * - Renders the sliding active pill on its own dedicated sibling `graphicsLayer` (`translationX` +
 *   exact capsule width behind the tabs Row) so animating the pill never relayouts or re-rasterizes
 *   tab text labels, never distorts capsule radii, and never collapses/overshoots on rapid D-pad taps.
 * - Measures stable container-relative layout geometry (`onPlaced` -> `positionInParent().x` &
 *   `size.width`) with an invariant SemiBold width anchor so selection changes never shift tab widths
 *   or cancel/snap the pill mid-flight.
 * - Fires `autoSelectOnFocus` synchronously on focus (zero artificial 110ms delay) and wires explicit
 *   deterministic Left/Right/Down D-pad focus links between segments.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun <T> RubberSegmentControl(
    items: List<RubberSegmentItem<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 38.dp,
    cornerRadius: Dp = 19.dp,
    trackTint: Color = Color(0xCC11131B),
    thumbColor: Color = Color(0xFFFFFFFF),
    activeContentColor: Color = CouchColors.BgVoid,
    inactiveContentColor: Color = CouchColors.TextSecondary,
    horizontalItemPadding: Dp = 14.dp,
    fontSize: TextUnit = 13.sp,
    glassTrack: Boolean = true,
    autoSelectOnFocus: Boolean = false,
    blockLeftAtStart: Boolean = false,
    activeItemFocusRequester: FocusRequester? = null,
    focusController: RubberSegmentFocusController? = null,
    blockRightAtEnd: Boolean = false,
    downFocusRequester: FocusRequester? = null,
    onItemActivated: ((T) -> Unit)? = null,
) {
    val isTv = LocalIsTvDevice.current
    val reduceAnimations = LocalReduceAnimations.current
    val density = LocalDensity.current
    val inset = 4.dp
    val thumbRadius = (cornerRadius - inset).coerceAtLeast(8.dp)
    val thumbRadiusPx = with(density) { thumbRadius.toPx() }

    val layoutSignature = remember(items) { items.map { "${it.value}:${it.label}" } }
    // Stores stable container-relative (leftPx, widthPx) per segment value
    val slotBounds = remember { mutableStateMapOf<T, Pair<Float, Float>>() }
    var containerWidthPx by remember { mutableIntStateOf(0) }

    val selectedIndex = items.indexOfFirst { it.value == selected }
    val hasActivePill = selectedIndex >= 0
    val itemFocusRequesters = remember(items.size) { List(items.size) { FocusRequester() } }
    val currentSelected by rememberUpdatedState(selected)
    val currentSelectedIndex by rememberUpdatedState(selectedIndex)
    val currentItemFocusRequesters by rememberUpdatedState(itemFocusRequesters)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentAutoSelect by rememberUpdatedState(autoSelectOnFocus)
    val currentOnItemActivated by rememberUpdatedState(onItemActivated)

    DisposableEffect(focusController) {
        if (focusController != null) {
            val resolver: () -> FocusRequester? = {
                val list = currentItemFocusRequesters
                val idx = resolveActiveSegmentIndex(currentSelectedIndex, list.size)
                if (idx >= 0) list[idx] else null
            }
            focusController.resolveActiveFocusRequester = resolver
            onDispose {
                if (focusController.resolveActiveFocusRequester === resolver) {
                    focusController.resolveActiveFocusRequester = null
                }
            }
        } else {
            onDispose { }
        }
    }

    val pillLeft = remember { Animatable(0f) }
    val pillWidth = remember { Animatable(0f) }
    val thumbAlpha = remember { Animatable(0f) }
    var initialized by remember { mutableStateOf(false) }
    var lastAnimatedSelection by remember { mutableStateOf<T?>(null) }

    LaunchedEffect(layoutSignature) {
        val validKeys = items.map { it.value }.toSet()
        slotBounds.keys.retainAll(validKeys)
    }

    val targetBounds = if (hasActivePill) slotBounds[selected] else null

    LaunchedEffect(selected, hasActivePill, targetBounds, layoutSignature, containerWidthPx, reduceAnimations) {
        val mode = resolvePillTransitionMode(
            hasActivePill = hasActivePill,
            initialized = initialized,
            thumbAlpha = thumbAlpha.value,
            lastSelectionChanged = lastAnimatedSelection != selected,
            wasHiddenSelection = lastAnimatedSelection == null,
            isAnimationRunning = pillLeft.isRunning || pillWidth.isRunning,
        )

        if (mode == PillTransitionMode.FADE_OUT) {
            lastAnimatedSelection = null
            if (reduceAnimations) {
                thumbAlpha.snapTo(0f)
            } else {
                thumbAlpha.animateTo(0f, tween(durationMillis = 140, easing = TvPillEasing))
            }
            return@LaunchedEffect
        }

        val target = targetBounds ?: return@LaunchedEffect
        val targetLeft = target.first
        val targetWidth = target.second

        when (mode) {
            PillTransitionMode.FIRST_PLACE_SNAP -> {
                pillLeft.snapTo(targetLeft)
                pillWidth.snapTo(targetWidth)
                thumbAlpha.snapTo(1f)
                initialized = true
                lastAnimatedSelection = selected
            }

            PillTransitionMode.FADE_IN_AT_TARGET -> {
                pillLeft.snapTo(targetLeft)
                pillWidth.snapTo(targetWidth)
                lastAnimatedSelection = selected
                if (reduceAnimations) {
                    thumbAlpha.snapTo(1f)
                } else {
                    thumbAlpha.animateTo(1f, tween(durationMillis = 150, easing = TvPillEasing))
                }
            }

            PillTransitionMode.IDLE_RESIZE_SNAP -> {
                pillLeft.snapTo(targetLeft)
                pillWidth.snapTo(targetWidth)
                if (thumbAlpha.value < 1f) {
                    if (reduceAnimations) {
                        thumbAlpha.snapTo(1f)
                    } else {
                        thumbAlpha.animateTo(1f, tween(durationMillis = 120, easing = TvPillEasing))
                    }
                }
            }

            PillTransitionMode.ANIMATE_TO_TARGET -> {
                lastAnimatedSelection = selected
                if (reduceAnimations) {
                    pillLeft.snapTo(targetLeft)
                    pillWidth.snapTo(targetWidth)
                    thumbAlpha.snapTo(1f)
                } else {
                    if (thumbAlpha.value < 1f) {
                        launch { thumbAlpha.animateTo(1f, tween(durationMillis = 120, easing = TvPillEasing)) }
                    }
                    if (isTv) {
                        val tvSpec = tween<Float>(durationMillis = TV_PILL_DURATION_MS, easing = TvPillEasing)
                        launch { pillLeft.animateTo(targetLeft, tvSpec) }
                        launch { pillWidth.animateTo(targetWidth, tvSpec) }
                    } else {
                        val desktopSpec = spring<Float>(dampingRatio = 0.84f, stiffness = 480f)
                        launch { pillLeft.animateTo(targetLeft, desktopSpec) }
                        launch { pillWidth.animateTo(targetWidth, desktopSpec) }
                    }
                }
            }

            PillTransitionMode.FADE_OUT -> Unit
        }
    }

    val trackModifier = if (glassTrack) {
        modifier
            .height(height)
            .liquidGlassSurface(
                shape = RoundedCornerShape(cornerRadius),
                tint = trackTint,
                elevation = 10.dp,
            )
            .padding(inset)
    } else {
        modifier
            .height(height)
            .clip(RoundedCornerShape(cornerRadius))
            .background(trackTint)
            .then(
                if (trackTint.alpha > 0f) {
                    Modifier.border(BorderStroke(0.75.dp, Color(0x1AFFFFFF)), RoundedCornerShape(cornerRadius))
                } else {
                    Modifier
                },
            )
            .padding(if (trackTint.alpha > 0f) inset else 2.dp)
    }

    Box(
        modifier = trackModifier
            .onPlaced { coords ->
                if (coords.size.width != containerWidthPx) {
                    containerWidthPx = coords.size.width
                }
            }
            .then(if (activeItemFocusRequester != null) Modifier.focusRequester(activeItemFocusRequester) else Modifier)
            .focusProperties {
                enter = { direction ->
                    val list = currentItemFocusRequesters
                    val activeIdx = resolveActiveSegmentIndex(currentSelectedIndex, list.size)
                    if (activeIdx < 0) {
                        FocusRequester.Default
                    } else {
                        when (direction) {
                            FocusDirection.Left -> list.last()
                            FocusDirection.Right -> list.first()
                            else -> list[activeIdx]
                        }
                    }
                }
            }
            .focusGroup(),
    ) {
        // Dedicated GPU-composited pill layer behind the tabs Row (isolated from text draw invalidation)
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    translationX = pillLeft.value
                    alpha = thumbAlpha.value
                    clip = false
                }
                .drawBehind {
                    val width = pillWidth.value
                    if (initialized && width > 1f) {
                        val r = minOf(thumbRadiusPx, size.height / 2f)
                        drawRoundRect(
                            color = thumbColor,
                            topLeft = Offset.Zero,
                            size = Size(width, size.height),
                            cornerRadius = CornerRadius(r, r),
                        )
                    }
                },
        )

        Row(
            modifier = Modifier.fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items.forEachIndexed { idx, item ->
                key(item.value, item.label) {
                    val isSelected = idx == selectedIndex
                    val interaction = remember { MutableInteractionSource() }
                    var focused by remember { mutableStateOf(false) }
                    val hovered by interaction.collectIsHoveredAsState()

                    val targetFg = when {
                        isSelected -> activeContentColor
                        focused || hovered -> Color.White
                        else -> inactiveContentColor
                    }
                    val fg = if (reduceAnimations) {
                        targetFg
                    } else {
                        animateColorAsState(
                            targetValue = targetFg,
                            animationSpec = tween(durationMillis = TV_PILL_DURATION_MS, easing = TvPillEasing),
                            label = "navTabLabelColor",
                        ).value
                    }

                    // Structurally INVARIANT modifier chain (zero conditional modifiers before `.clickable`
                    // and zero dynamic FocusRequester swaps) so Compose never detaches the focused
                    // FocusTargetNode or bounces focus back to slot 0 during selection changes.
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxHeight()
                            .onPlaced { coords ->
                                val left = coords.positionInParent().x
                                val width = coords.size.width.toFloat()
                                val prev = slotBounds[item.value]
                                if (prev == null || prev.first != left || prev.second != width) {
                                    slotBounds[item.value] = left to width
                                }
                            }
                            .focusRequester(itemFocusRequesters[idx])
                            .focusProperties {
                                if (idx > 0) {
                                    left = itemFocusRequesters[idx - 1]
                                } else if (blockLeftAtStart) {
                                    left = FocusRequester.Cancel
                                }
                                if (idx < items.lastIndex) {
                                    right = itemFocusRequesters[idx + 1]
                                } else if (blockRightAtEnd) {
                                    right = FocusRequester.Cancel
                                }
                                if (downFocusRequester != null) {
                                    down = downFocusRequester
                                }
                            }
                            .onFocusChanged { state ->
                                val nowFocused = state.isFocused
                                if (focused != nowFocused) {
                                    focused = nowFocused
                                }
                                if (nowFocused && currentAutoSelect && currentSelected != item.value) {
                                    currentOnSelect(item.value)
                                }
                            }
                            .onPreviewKeyEvent { ev ->
                                when (ev.key) {
                                    Key.DirectionRight -> {
                                        if (idx < items.lastIndex) {
                                            if (ev.type == KeyEventType.KeyDown) {
                                                runCatching { itemFocusRequesters[idx + 1].requestFocus() }
                                            }
                                            true
                                        } else if (blockRightAtEnd) {
                                            true
                                        } else {
                                            false
                                        }
                                    }

                                    Key.DirectionLeft -> {
                                        if (idx > 0) {
                                            if (ev.type == KeyEventType.KeyDown) {
                                                runCatching { itemFocusRequesters[idx - 1].requestFocus() }
                                            }
                                            true
                                        } else if (blockLeftAtStart) {
                                            true
                                        } else {
                                            false
                                        }
                                    }

                                    Key.DirectionDown -> {
                                        if (downFocusRequester != null) {
                                            if (ev.type == KeyEventType.KeyDown) {
                                                runCatching { downFocusRequester.requestFocus() }
                                            }
                                            true
                                        } else {
                                            false
                                        }
                                    }

                                    Key.Enter, Key.NumPadEnter, Key.DirectionCenter, Key.Spacebar -> {
                                        if (!isTv) {
                                            if (ev.type == KeyEventType.KeyDown) {
                                                currentOnSelect(item.value)
                                                currentOnItemActivated?.invoke(item.value)
                                            }
                                            true
                                        } else {
                                            false
                                        }
                                    }

                                    else -> false
                                }
                            }
                            .clip(RoundedCornerShape(thumbRadius))
                            .then(if (isTv) Modifier else Modifier.hoverable(interaction))
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                role = Role.Tab,
                            ) {
                                currentOnSelect(item.value)
                                currentOnItemActivated?.invoke(item.value)
                            }
                            .drawWithContent {
                                val r = minOf(thumbRadiusPx, size.height / 2f)
                                val cr = CornerRadius(r, r)
                                if (focused && !isSelected && isTv) {
                                    drawRoundRect(
                                        color = Color(0x28FFFFFF),
                                        cornerRadius = cr,
                                    )
                                } else if (!isTv && hovered && !isSelected) {
                                    drawRoundRect(
                                        color = Color(0x16FFFFFF),
                                        cornerRadius = cr,
                                    )
                                }
                                drawContent()
                                if (focused) {
                                    val borderColor = if (isSelected) {
                                        CouchColors.AccentStarlight
                                    } else {
                                        Color.White.copy(alpha = 0.96f)
                                    }
                                    val strokeDp = if (isSelected) {
                                        if (isTv) 3.dp else 2.dp
                                    } else {
                                        if (isTv) 2.5.dp else 1.5.dp
                                    }
                                    val strokePx = strokeDp.toPx()
                                    drawRoundRect(
                                        color = borderColor,
                                        topLeft = Offset(strokePx / 2f, strokePx / 2f),
                                        size = Size(
                                            (size.width - strokePx).coerceAtLeast(0f),
                                            (size.height - strokePx).coerceAtLeast(0f),
                                        ),
                                        cornerRadius = CornerRadius(
                                            (r - strokePx / 2f).coerceAtLeast(0f),
                                            (r - strokePx / 2f).coerceAtLeast(0f),
                                        ),
                                        style = Stroke(width = strokePx),
                                    )
                                }
                            }
                            .padding(horizontal = horizontalItemPadding),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (item.icon != null) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label,
                                    tint = fg,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            // Invariant SemiBold width anchor prevents Medium <-> SemiBold relayout shifts
                            // from changing slotBounds and snapping the sliding pill mid-flight.
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        lineHeight = (fontSize.value + 2f).sp,
                                    ),
                                    color = Color.Transparent,
                                    maxLines = 1,
                                    modifier = Modifier.clearAndSetSemantics {},
                                )
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = fontSize,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        lineHeight = (fontSize.value + 2f).sp,
                                    ),
                                    color = fg,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
