package dev.couchplay.shared.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlin.math.roundToInt

enum class IconTooltipPlacement {
    ABOVE,
    BELOW,
}

@Stable
class IconTooltipHostState {
    internal var activeKey by mutableStateOf<Any?>(null)
    internal var activeLabel by mutableStateOf("")
    internal var activeTargetCenterXInHost by mutableFloatStateOf(0f)
    internal var hostLeftInWindow by mutableFloatStateOf(0f)
    internal var hostWidthPx by mutableIntStateOf(0)

    internal fun updateHostBounds(coords: LayoutCoordinates) {
        val bounds = coords.boundsInWindow()
        hostLeftInWindow = bounds.left
        hostWidthPx = coords.size.width
    }

    internal fun setActive(key: Any, label: String, targetCenterXInWindow: Float) {
        if (label.isBlank()) {
            clearIfActive(key)
            return
        }
        activeKey = key
        activeLabel = label
        activeTargetCenterXInHost = targetCenterXInWindow - hostLeftInWindow
    }

    internal fun updatePositionIfActive(key: Any, label: String, targetCenterXInWindow: Float) {
        if (activeKey == key) {
            if (label.isBlank()) {
                clearIfActive(key)
            } else {
                activeLabel = label
                activeTargetCenterXInHost = targetCenterXInWindow - hostLeftInWindow
            }
        }
    }

    internal fun clearIfActive(key: Any) {
        if (activeKey == key) {
            activeKey = null
        }
    }
}

val LocalIconTooltipHost = compositionLocalOf<IconTooltipHostState?> { null }

/**
 * Shared floating tooltip host inspired by 21st.dev/@yadwinder/components/bottom-menu.
 * Wrap any row/bar of icon-only buttons in [IconTooltipHost] so a single rounded-lg OLED
 * tooltip pill fades in on hover (Desktop) or focus (Android TV) and glides smoothly
 * horizontally as the pointer or D-pad moves across sibling icon buttons.
 */
@Composable
fun IconTooltipHost(
    modifier: Modifier = Modifier,
    placement: IconTooltipPlacement = IconTooltipPlacement.ABOVE,
    content: @Composable BoxScope.() -> Unit,
) {
    val hostState = remember { IconTooltipHostState() }
    val isTv = LocalIsTvDevice.current
    val reduceAnimations = LocalReduceAnimations.current
    val density = LocalDensity.current
    val gapPx = with(density) { 5.dp.roundToPx() }
    val slideOffsetPx = with(density) { 5.dp.toPx() }

    val isVisible = hostState.activeKey != null && hostState.activeLabel.isNotBlank()
    var lastRenderedLabel by remember { mutableStateOf("") }
    if (isVisible) {
        lastRenderedLabel = hostState.activeLabel
    }

    val durationMs = if (isTv && reduceAnimations) 0 else 200
    val alpha by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0f,
        animationSpec = tween(durationMillis = if (isVisible) durationMs else (durationMs * 3) / 4, easing = FastOutSlowInEasing),
        label = "iconTooltipHostAlpha",
    )
    val slideY by animateFloatAsState(
        targetValue = if (isVisible) 0f else if (placement == IconTooltipPlacement.ABOVE) slideOffsetPx else -slideOffsetPx,
        animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
        label = "iconTooltipHostSlideY",
    )
    val animatedCenterX by animateFloatAsState(
        targetValue = hostState.activeTargetCenterXInHost,
        animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
        label = "iconTooltipHostCenterX",
    )

    CompositionLocalProvider(LocalIconTooltipHost provides hostState) {
        Box(
            modifier = modifier.onGloballyPositioned { hostState.updateHostBounds(it) },
        ) {
            content()

            if (alpha > 0.01f && lastRenderedLabel.isNotBlank()) {
                val positionProvider = remember(placement, gapPx) {
                    object : PopupPositionProvider {
                        override fun calculatePosition(
                            anchorBounds: IntRect,
                            windowSize: IntSize,
                            layoutDirection: LayoutDirection,
                            popupContentSize: IntSize,
                        ): IntOffset {
                            val rawCenterInHost = animatedCenterX.roundToInt()
                            val desiredLeftInHost = rawCenterInHost - popupContentSize.width / 2
                            val maxLeftInHost = (anchorBounds.width - popupContentSize.width).coerceAtLeast(0)
                            val clampedLeftInHost = if (anchorBounds.width >= popupContentSize.width) {
                                desiredLeftInHost.coerceIn(0, maxLeftInHost)
                            } else {
                                desiredLeftInHost
                            }
                            val x = (anchorBounds.left + clampedLeftInHost)
                                .coerceIn(4, (windowSize.width - popupContentSize.width - 4).coerceAtLeast(4))
                            val y = when (placement) {
                                IconTooltipPlacement.ABOVE -> anchorBounds.top - popupContentSize.height - gapPx
                                IconTooltipPlacement.BELOW -> anchorBounds.bottom + gapPx
                            }.coerceIn(4, (windowSize.height - popupContentSize.height - 4).coerceAtLeast(4))
                            return IntOffset(x, y)
                        }
                    }
                }

                Popup(
                    popupPositionProvider = positionProvider,
                    properties = PopupProperties(focusable = false),
                ) {
                    AndromedaIconTooltipPill(
                        label = lastRenderedLabel,
                        isTv = isTv,
                        modifier = Modifier.graphicsLayer {
                            this.alpha = alpha
                            this.translationY = slideY
                        },
                    )
                }
            }
        }
    }
}

/**
 * Attaches a 21st.dev bottom-menu style floating tooltip pill to any icon-only button.
 * - Inside an [IconTooltipHost], drives the shared horizontally gliding tooltip pill.
 * - Standalone, renders an identical floating tooltip pill centered above/below this button.
 * - Triggers on mouse hover (Desktop) and D-pad focus (Android TV).
 */
fun Modifier.andromedaIconTooltip(
    label: String,
    placement: IconTooltipPlacement = IconTooltipPlacement.ABOVE,
    enabled: Boolean = true,
): Modifier = composed {
    if (!enabled || label.isBlank()) return@composed this

    val host = LocalIconTooltipHost.current
    val isTv = LocalIsTvDevice.current
    val reduceAnimations = LocalReduceAnimations.current
    val currentLabel by rememberUpdatedState(label)
    val itemKey = remember { Any() }

    var isHovered by remember { mutableStateOf(false) }
    var isFocused by remember { mutableStateOf(false) }
    var centerXInWindow by remember { mutableFloatStateOf(0f) }

    val active = if (isTv) isFocused else isHovered

    DisposableEffect(host, itemKey) {
        onDispose {
            host?.clearIfActive(itemKey)
        }
    }

    if (host != null) {
        DisposableEffect(host, itemKey, active, currentLabel, centerXInWindow) {
            if (active) {
                host.setActive(itemKey, currentLabel, centerXInWindow)
            } else {
                host.clearIfActive(itemKey)
            }
            onDispose {}
        }
    } else {
        val density = LocalDensity.current
        val gapPx = with(density) { 5.dp.roundToPx() }
        val slideOffsetPx = with(density) { 5.dp.toPx() }
        val durationMs = if (isTv && reduceAnimations) 0 else 200
        val alpha by animateFloatAsState(
            targetValue = if (active) 1f else 0f,
            animationSpec = tween(durationMillis = if (active) durationMs else (durationMs * 3) / 4, easing = FastOutSlowInEasing),
            label = "standaloneIconTooltipAlpha",
        )
        val slideY by animateFloatAsState(
            targetValue = if (active) 0f else if (placement == IconTooltipPlacement.ABOVE) slideOffsetPx else -slideOffsetPx,
            animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
            label = "standaloneIconTooltipSlideY",
        )
        if (alpha > 0.01f) {
            val positionProvider = remember(placement, gapPx) {
                object : PopupPositionProvider {
                    override fun calculatePosition(
                        anchorBounds: IntRect,
                        windowSize: IntSize,
                        layoutDirection: LayoutDirection,
                        popupContentSize: IntSize,
                    ): IntOffset {
                        val x = (anchorBounds.left + (anchorBounds.width - popupContentSize.width) / 2)
                            .coerceIn(4, (windowSize.width - popupContentSize.width - 4).coerceAtLeast(4))
                        val y = when (placement) {
                            IconTooltipPlacement.ABOVE -> anchorBounds.top - popupContentSize.height - gapPx
                            IconTooltipPlacement.BELOW -> anchorBounds.bottom + gapPx
                        }.coerceIn(4, (windowSize.height - popupContentSize.height - 4).coerceAtLeast(4))
                        return IntOffset(x, y)
                    }
                }
            }
            Popup(
                popupPositionProvider = positionProvider,
                properties = PopupProperties(focusable = false),
            ) {
                AndromedaIconTooltipPill(
                    label = currentLabel,
                    isTv = isTv,
                    modifier = Modifier.graphicsLayer {
                        this.alpha = alpha
                        this.translationY = slideY
                    },
                )
            }
        }
    }

    this
        .onGloballyPositioned { coords ->
            val bounds = coords.boundsInWindow()
            centerXInWindow = bounds.left + bounds.width / 2f
            if (active && host != null) {
                host.updatePositionIfActive(itemKey, currentLabel, centerXInWindow)
            }
        }
        .onFocusChanged { state ->
            isFocused = state.isFocused
        }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    when (event.type) {
                        PointerEventType.Enter -> isHovered = true
                        PointerEventType.Exit -> isHovered = false
                    }
                }
            }
        }
}

@Composable
private fun AndromedaIconTooltipPill(
    label: String,
    isTv: Boolean,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .height(28.dp)
            .then(
                if (!isTv) {
                    Modifier.shadow(
                        elevation = 6.dp,
                        shape = shape,
                        ambientColor = Color(0x88000000),
                        spotColor = Color(0xAA000000),
                    )
                } else {
                    Modifier
                },
            )
            .background(Color(0xF2121216), shape)
            .border(1.dp, Color(0x28FFFFFF), shape)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
        )
    }
}
