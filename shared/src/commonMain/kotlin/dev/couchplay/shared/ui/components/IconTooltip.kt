package dev.couchplay.shared.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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

enum class IconTooltipPlacement {
    ABOVE,
    BELOW,
}

/**
 * Lightweight container kept for call-site compatibility.
 * Each icon button now renders its own MUI-style centered tooltip directly over itself.
 */
@Composable
fun IconTooltipHost(
    modifier: Modifier = Modifier,
    placement: IconTooltipPlacement = IconTooltipPlacement.ABOVE,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = modifier, content = content)
}

/**
 * MUI-style `<Tooltip title="...">` for icon-only buttons across macOS, Windows, and Android TV.
 * - Always centered directly over (or under) the individual button.
 * - Shows ONLY while hovering on Desktop (macOS & Windows), and on D-pad focus on Android TV.
 * - Uses a compact dark rounded pill with a crisp 150ms fade + subtle scale transition.
 */
fun Modifier.andromedaIconTooltip(
    label: String,
    placement: IconTooltipPlacement = IconTooltipPlacement.ABOVE,
    enabled: Boolean = true,
): Modifier = composed {
    if (!enabled || label.isBlank()) return@composed this

    val isTv = LocalIsTvDevice.current
    val reduceAnimations = LocalReduceAnimations.current
    val currentLabel by rememberUpdatedState(label)

    var isHovered by remember { mutableStateOf(false) }
    var isFocused by remember { mutableStateOf(false) }

    val active = if (isTv) isFocused else isHovered

    val density = LocalDensity.current
    val gapPx = with(density) { 6.dp.roundToPx() }
    val durationMs = if (isTv && reduceAnimations) 0 else 150

    val alpha by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (active) durationMs else (durationMs * 2) / 3,
            easing = FastOutSlowInEasing,
        ),
        label = "muiIconTooltipAlpha",
    )
    val scale by animateFloatAsState(
        targetValue = if (active) 1f else 0.92f,
        animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
        label = "muiIconTooltipScale",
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
                    this.scaleX = scale
                    this.scaleY = scale
                },
            )
        }
    }

    this
        .then(
            if (isTv) {
                Modifier.onFocusChanged { state ->
                    isFocused = state.isFocused
                }
            } else {
                Modifier.pointerInput(Unit) {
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
            },
        )
}

@Composable
private fun AndromedaIconTooltipPill(
    label: String,
    isTv: Boolean,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = modifier
            .then(
                if (!isTv) {
                    Modifier.shadow(
                        elevation = 4.dp,
                        shape = shape,
                        ambientColor = Color(0x66000000),
                        spotColor = Color(0x88000000),
                    )
                } else {
                    Modifier
                },
            )
            .background(Color(0xEB222228), shape)
            .border(1.dp, Color(0x1FFFFFFF), shape)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
        )
    }
}
