package dev.couchplay.shared.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.couchplay.shared.ui.theme.CouchColors

/**
 * Unified Apple tvOS / macOS focusable & hoverable surface.
 * - When [enabled] is false, automatically skips D-pad / keyboard focus (`canFocus = false`) and disables clicks.
 * - When Reduced Animations is active (default ON in TV mode), uses an instant zero-transition,
 *   zero-`graphicsLayer`, zero-scale solid focus outline (`3dp` crisp `#FFFFFF` with optional
 *   [outlineOffsetDp]) so rapid D-pad navigation never exhausts Chromecast GPU memory or triggers
 *   multi-frame transitions. When [recomposeContentOnFocus] is false (used by media cards), focus
 *   updates stay strictly in Compose's Draw Phase with ZERO card/row recomposition.
 * - On Mac Desktop with Reduced Animations OFF, preserves the exact spring hover + Liquid Glass sheen.
 */
@Composable
fun FocusableSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(14.dp),
    containerColor: Color = CouchColors.GlassDark,
    focusedContainerColor: Color = CouchColors.GlassElevated,
    border: BorderStroke? = null,
    focusedBorder: BorderStroke = BorderStroke(2.dp, CouchColors.FocusWhite),
    scaleOnFocus: Float = 1.05f,
    showGlassSheen: Boolean = false,
    recomposeContentOnFocus: Boolean = true,
    outlineOffsetDp: Dp = 0.dp,
    contentAlignment: Alignment = Alignment.Center,
    onFocusedChange: (Boolean) -> Unit = {},
    content: @Composable BoxScope.(isHighlighted: Boolean) -> Unit,
) {
    if (!enabled) {
        Box(
            contentAlignment = contentAlignment,
            modifier = modifier
                .focusProperties { canFocus = false }
                .clip(shape)
                .background(containerColor)
                .then(if (border != null) Modifier.border(border, shape) else Modifier),
        ) {
            content(false)
        }
        return
    }

    val isTv = LocalIsTvDevice.current
    val reduceAnimations = LocalReduceAnimations.current
    val interactionSource = remember { MutableInteractionSource() }

    if (isTv && reduceAnimations) {
        // Chromecast / Android TV Reduced-Animations zero-lag fast path:
        // - Zero graphicsLayer allocation per card (no blanket `will-change: transform` GPU memory pressure)
        // - Zero scale transform, zero zIndex resorting, zero transition delay
        // - Instant high-contrast 3dp solid outline (offset outward by `outlineOffsetDp` when requested)
        // - When `recomposeContentOnFocus == false`, focus state is read ONLY in draw phase (0 recompositions)
        val isFocusedState = remember { mutableStateOf(false) }
        val currentOnFocusedChange by rememberUpdatedState(onFocusedChange)
        val focusRingDp = if (focusedBorder.width < 3.dp) 3.dp else focusedBorder.width
        val hasOuterOffset = outlineOffsetDp > 0.dp

        Box(
            contentAlignment = contentAlignment,
            modifier = modifier
                .onFocusChanged { state ->
                    val next = state.isFocused
                    if (isFocusedState.value != next) {
                        isFocusedState.value = next
                        currentOnFocusedChange(next)
                    }
                }
                .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
                .then(if (!hasOuterOffset) Modifier.clip(shape) else Modifier)
                .drawBehind {
                    val fill = if (isFocusedState.value) focusedContainerColor else containerColor
                    if (fill.alpha > 0f) {
                        if (hasOuterOffset) {
                            drawOutline(
                                outline = shape.createOutline(size, layoutDirection, this),
                                color = fill,
                            )
                        } else {
                            drawRect(fill)
                        }
                    }
                }
                .drawWithContent {
                    drawContent()
                    if (isFocusedState.value) {
                        val ringPx = focusRingDp.toPx()
                        if (hasOuterOffset) {
                            val offsetPx = outlineOffsetDp.toPx()
                            val expand = offsetPx + ringPx * 0.5f
                            val outline = shape.createOutline(size, layoutDirection, this)
                            val radius = when (outline) {
                                is Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x + expand
                                else -> 0f
                            }
                            drawRoundRect(
                                brush = focusedBorder.brush,
                                topLeft = Offset(-expand, -expand),
                                size = Size(size.width + expand * 2f, size.height + expand * 2f),
                                cornerRadius = CornerRadius(radius, radius),
                                style = Stroke(width = ringPx),
                            )
                        } else {
                            val outline = shape.createOutline(size, layoutDirection, this)
                            drawOutline(
                                outline = outline,
                                color = Color(0xCC000000),
                                style = Stroke(width = (ringPx + 1.dp.toPx()) * 2f),
                            )
                            drawOutline(
                                outline = outline,
                                brush = focusedBorder.brush,
                                style = Stroke(width = ringPx * 2f),
                            )
                        }
                    } else if (border != null) {
                        val outline = shape.createOutline(size, layoutDirection, this)
                        drawOutline(
                            outline = outline,
                            brush = border.brush,
                            style = Stroke(width = if (hasOuterOffset) border.width.toPx() else border.width.toPx() * 2f),
                        )
                    }
                },
        ) {
            if (hasOuterOffset) {
                Box(
                    contentAlignment = contentAlignment,
                    modifier = Modifier
                        .matchParentSize()
                        .clip(shape),
                ) {
                    content(if (recomposeContentOnFocus) isFocusedState.value else false)
                }
            } else {
                content(if (recomposeContentOnFocus) isFocusedState.value else false)
            }
        }
        return
    }

    if (isTv) {
        // Android TV path when user explicitly turned "Reduce Animations" OFF in Settings > General:
        // Keeps GPU-composited scale + crisp focus ring with structurally invariant modifier chain.
        var isFocused by remember { mutableStateOf(false) }
        val currentOnFocusedChange by rememberUpdatedState(onFocusedChange)
        val bg = if (isFocused) focusedContainerColor else containerColor
        val s = if (isFocused) scaleOnFocus.coerceAtLeast(1.04f) else 1f
        val focusRingDp = if (focusedBorder.width < 3.dp) 3.dp else focusedBorder.width

        Box(
            contentAlignment = contentAlignment,
            modifier = modifier
                .zIndex(if (isFocused) 2f else 0f)
                .graphicsLayer {
                    scaleX = s
                    scaleY = s
                    this.shape = shape
                    clip = true
                }
                .background(bg)
                .onFocusChanged { state ->
                    val next = state.isFocused
                    if (isFocused != next) {
                        isFocused = next
                        currentOnFocusedChange(next)
                    }
                }
                .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
                .drawWithContent {
                    drawContent()
                    if (isFocused) {
                        val outline = shape.createOutline(size, layoutDirection, this)
                        val ringPx = focusRingDp.toPx()
                        drawOutline(
                            outline = outline,
                            color = Color(0xCC000000),
                            style = Stroke(width = (ringPx + 1.dp.toPx()) * 2f),
                        )
                        drawOutline(
                            outline = outline,
                            brush = focusedBorder.brush,
                            style = Stroke(width = ringPx * 2f),
                        )
                    } else if (border != null) {
                        val outline = shape.createOutline(size, layoutDirection, this)
                        drawOutline(
                            outline = outline,
                            brush = border.brush,
                            style = Stroke(width = border.width.toPx() * 2f),
                        )
                    }
                },
        ) {
            content(isFocused)
        }
        return
    }

    // Mac Desktop implementation — preserves spring hover, glass sheen, and keyboard activation
    // (or snaps instantaneously without spring scaling if the user manually enables Reduce Animations).
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val highlighted = isFocused || isHovered || isPressed

    LaunchedEffect(isFocused) {
        onFocusedChange(isFocused)
    }

    val scale = if (reduceAnimations) {
        1f
    } else {
        animateFloatAsState(
            targetValue = when {
                isPressed -> 0.97f
                highlighted -> scaleOnFocus
                else -> 1f
            },
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "fsScale",
        ).value
    }
    val bg = if (reduceAnimations) {
        if (highlighted) focusedContainerColor else containerColor
    } else {
        animateColorAsState(
            targetValue = if (highlighted) focusedContainerColor else containerColor,
            label = "fsBg",
        ).value
    }
    val activeBorder = if (highlighted) focusedBorder else border

    val glassTopSheen = Brush.verticalGradient(
        0.0f to Color(if (highlighted) 0x20FFFFFF else 0x10FFFFFF),
        0.45f to Color(0x04FFFFFF),
        1.0f to Color.Transparent,
    )
    val focusGlint = Brush.linearGradient(
        0.0f to Color.Transparent,
        0.42f to Color(0x1EFFFFFF),
        0.58f to Color(0x06FFFFFF),
        1.0f to Color.Transparent,
    )

    Box(
        contentAlignment = contentAlignment,
        modifier = modifier
            .then(if (scale != 1f) Modifier.scale(scale) else Modifier)
            .clip(shape)
            .background(bg)
            .then(if (showGlassSheen && !reduceAnimations) Modifier.background(glassTopSheen) else Modifier)
            .then(if (highlighted && !reduceAnimations) Modifier.background(focusGlint) else Modifier)
            .then(if (activeBorder != null) Modifier.border(activeBorder, shape) else Modifier)
            .hoverable(interactionSource)
            .focusable(interactionSource = interactionSource)
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown &&
                    (ev.key == Key.Enter || ev.key == Key.NumPadEnter ||
                        ev.key == Key.DirectionCenter || ev.key == Key.Spacebar)
                ) {
                    onClick()
                    true
                } else {
                    false
                }
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
    ) {
        content(highlighted)
    }
}
