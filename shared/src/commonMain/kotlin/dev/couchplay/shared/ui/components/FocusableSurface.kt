package dev.couchplay.shared.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.couchplay.shared.platform.currentTimeMillis
import dev.couchplay.shared.ui.theme.CouchColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal const val TV_LONG_PRESS_THRESHOLD_MS = 500L

/**
 * Coordinates the physical OK/Select hold across the Activity window (card) and a newly opened
 * Android TV Dialog window (quick-actions menu), so whichever window receives the release `KeyUp`
 * clears the hold cleanly and never triggers an accidental click on the first menu option.
 */
internal object TvSelectHoldTracker {
    @kotlin.concurrent.Volatile
    var holdActive: Boolean = false
        private set

    fun markLongPressOpened() {
        holdActive = true
    }

    fun markReleased() {
        holdActive = false
    }
}

/**
 * Deterministic Android TV D-pad OK / Select long-press detector:
 * - Supports both single KeyDown + coroutine hold timer and continuous repeated KeyDown events.
 * - Cancels normal short-press activation when long-press fires so releasing Select never clicks through.
 * - Preserves instant short-press click on KeyUp before [holdThresholdMs].
 */
internal class TvLongPressState(
    private val holdThresholdMs: Long = TV_LONG_PRESS_THRESHOLD_MS,
    private val nowMs: () -> Long = { currentTimeMillis() },
) {
    var pressed: Boolean = false
        private set
    var longPressTriggered: Boolean = false
        private set
    private var pressStartMs: Long = 0L
    private var timerJob: Job? = null

    fun onSelectKeyDown(
        scope: CoroutineScope,
        onLongClick: () -> Unit,
    ): Boolean {
        val now = nowMs()
        if (!pressed) {
            pressed = true
            longPressTriggered = false
            pressStartMs = now
            timerJob?.cancel()
            timerJob = scope.launch {
                delay(holdThresholdMs)
                if (pressed && !longPressTriggered) {
                    longPressTriggered = true
                    TvSelectHoldTracker.markLongPressOpened()
                    onLongClick()
                }
            }
        } else if (!longPressTriggered && (now - pressStartMs) >= holdThresholdMs) {
            timerJob?.cancel()
            timerJob = null
            longPressTriggered = true
            TvSelectHoldTracker.markLongPressOpened()
            onLongClick()
        }
        return true
    }

    fun onSelectKeyUp(onShortClick: () -> Unit): Boolean {
        val wasPressed = pressed
        val wasLong = longPressTriggered
        cancel()
        TvSelectHoldTracker.markReleased()
        if (!wasPressed) return true
        if (!wasLong) {
            onShortClick()
        }
        return true
    }

    fun cancel() {
        timerJob?.cancel()
        timerJob = null
        pressed = false
        longPressTriggered = false
        pressStartMs = 0L
    }
}

internal fun isTvSelectKey(key: Key): Boolean =
    key == Key.DirectionCenter || key == Key.Enter || key == Key.NumPadEnter

internal fun isTvCancelLongPressKey(key: Key): Boolean =
    key == Key.DirectionUp ||
        key == Key.DirectionDown ||
        key == Key.DirectionLeft ||
        key == Key.DirectionRight ||
        key == Key.Back ||
        key == Key.Escape

/**
 * Shared hover and D-pad surface. Reduced-motion TV focus draws immediately, with
 * no scale layer or card recomposition when [recomposeContentOnFocus] is false.
 */
@Composable
fun FocusableSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(14.dp),
    containerColor: Color = CouchColors.GlassDark,
    focusedContainerColor: Color = Color(0xFF414141),
    scaleOnFocus: Float = 1.05f,
    recomposeContentOnFocus: Boolean = true,
    contentAlignment: Alignment = Alignment.Center,
    onFocusedChange: (Boolean) -> Unit = {},
    onLongClick: (() -> Unit)? = null,
    onSecondaryClick: ((Offset) -> Unit)? = null,
    content: @Composable BoxScope.(isHighlighted: Boolean) -> Unit,
) {
    if (!enabled) {
        Box(
            contentAlignment = contentAlignment,
            modifier = modifier
                .focusProperties { canFocus = false }
                .clip(shape)
                .background(containerColor),
        ) {
            content(false)
        }
        return
    }

    val isTv = LocalIsTvDevice.current
    val reduceAnimations = LocalReduceAnimations.current
    val interactionSource = remember { MutableInteractionSource() }
    val focusFill = if (focusedContainerColor == containerColor) {
        val contrast = if (containerColor.luminance() > 0.45f) Color.Black else Color.White
        lerp(containerColor, contrast, 0.26f)
    } else {
        focusedContainerColor
    }

    if (isTv && reduceAnimations) {
        val isFocusedState = remember { mutableStateOf(false) }
        val currentOnFocusedChange by rememberUpdatedState(onFocusedChange)
        val currentOnClick by rememberUpdatedState(onClick)
        val currentOnLongClick by rememberUpdatedState(onLongClick)
        val longPressScope = if (onLongClick != null) rememberCoroutineScope() else null
        val longPressState = remember(onLongClick != null) {
            if (onLongClick != null) TvLongPressState() else null
        }
        if (longPressState != null) {
            DisposableEffect(longPressState) {
                onDispose { longPressState.cancel() }
            }
        }
        Box(
            contentAlignment = contentAlignment,
            modifier = modifier
                .onFocusChanged { state ->
                    val next = state.isFocused
                    if (!next) longPressState?.cancel()
                    if (isFocusedState.value != next) {
                        isFocusedState.value = next
                        currentOnFocusedChange(next)
                    }
                }
                .then(
                    if (longPressState != null && longPressScope != null) {
                        Modifier.onPreviewKeyEvent { ev ->
                            when {
                                isTvSelectKey(ev.key) -> when (ev.type) {
                                    KeyEventType.KeyDown -> longPressState.onSelectKeyDown(longPressScope) {
                                        currentOnLongClick?.invoke()
                                    }
                                    KeyEventType.KeyUp -> longPressState.onSelectKeyUp {
                                        currentOnClick()
                                    }
                                    else -> false
                                }
                                isTvCancelLongPressKey(ev.key) -> {
                                    longPressState.cancel()
                                    false
                                }
                                else -> false
                            }
                        }
                    } else {
                        Modifier
                    },
                )
                .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
                .clip(shape)
                .drawBehind {
                    val fill = if (isFocusedState.value) focusFill else containerColor
                    if (fill.alpha > 0f) drawRect(fill)
                }
                .tvFocusOutline(
                    shape = shape,
                    strokeWidth = if (!recomposeContentOnFocus) 3.dp else 2.5.dp,
                ) { isFocusedState.value },
        ) {
            content(if (recomposeContentOnFocus) isFocusedState.value else false)
        }
        return
    }

    if (isTv) {
        val isFocusedState = remember { mutableStateOf(false) }
        val currentOnFocusedChange by rememberUpdatedState(onFocusedChange)
        val currentOnClick by rememberUpdatedState(onClick)
        val currentOnLongClick by rememberUpdatedState(onLongClick)
        val longPressScope = if (onLongClick != null) rememberCoroutineScope() else null
        val longPressState = remember(onLongClick != null) {
            if (onLongClick != null) TvLongPressState() else null
        }
        if (longPressState != null) {
            DisposableEffect(longPressState) {
                onDispose { longPressState.cancel() }
            }
        }

        Box(
            contentAlignment = contentAlignment,
            modifier = modifier
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) {
                        placeable.place(0, 0, zIndex = if (isFocusedState.value) 2f else 0f)
                    }
                }
                .graphicsLayer {
                    val s = if (isFocusedState.value) scaleOnFocus else 1f
                    scaleX = s
                    scaleY = s
                    this.shape = shape
                    clip = true
                }
                .drawBehind {
                    val fill = if (isFocusedState.value) focusFill else containerColor
                    if (fill.alpha > 0f) {
                        drawRect(fill)
                    }
                }
                .onFocusChanged { state ->
                    val next = state.isFocused
                    if (!next) longPressState?.cancel()
                    if (isFocusedState.value != next) {
                        isFocusedState.value = next
                        currentOnFocusedChange(next)
                    }
                }
                .then(
                    if (longPressState != null && longPressScope != null) {
                        Modifier.onPreviewKeyEvent { ev ->
                            when {
                                isTvSelectKey(ev.key) -> when (ev.type) {
                                    KeyEventType.KeyDown -> longPressState.onSelectKeyDown(longPressScope) {
                                        currentOnLongClick?.invoke()
                                    }
                                    KeyEventType.KeyUp -> longPressState.onSelectKeyUp {
                                        currentOnClick()
                                    }
                                    else -> false
                                }
                                isTvCancelLongPressKey(ev.key) -> {
                                    longPressState.cancel()
                                    false
                                }
                                else -> false
                            }
                        }
                    } else {
                        Modifier
                    },
                )
                .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
                .tvFocusOutline(
                    shape = shape,
                    strokeWidth = if (!recomposeContentOnFocus) 3.dp else 2.5.dp,
                ) { isFocusedState.value },
        ) {
            content(if (recomposeContentOnFocus) isFocusedState.value else false)
        }
        return
    }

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
        if (highlighted) focusFill else containerColor
    } else {
        animateColorAsState(
            targetValue = if (highlighted) focusFill else containerColor,
            label = "fsBg",
        ).value
    }
    val currentOnSecondaryClick by rememberUpdatedState(onSecondaryClick)
    var desktopCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    Box(
        contentAlignment = contentAlignment,
        modifier = modifier
            .then(
                if (onSecondaryClick != null) {
                    Modifier.onGloballyPositioned { desktopCoords = it }
                } else {
                    Modifier
                },
            )
            .then(if (scale != 1f) Modifier.scale(scale) else Modifier)
            .clip(shape)
            .background(bg)
            .artworkFocusTint(!recomposeContentOnFocus) { isFocused }
            .hoverable(interactionSource)
            .focusable(interactionSource = interactionSource)
            .then(
                if (onSecondaryClick != null) {
                    Modifier.pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.type == PointerEventType.Press) {
                                    val isSecondary = event.buttons.isSecondaryPressed ||
                                        (event.buttons.isPrimaryPressed && event.keyboardModifiers.isCtrlPressed)
                                    if (isSecondary) {
                                        val firstChange = event.changes.firstOrNull()
                                        if (firstChange != null) {
                                            event.changes.forEach { it.consume() }
                                            val rootPos = desktopCoords?.takeIf { it.isAttached }
                                                ?.localToRoot(firstChange.position)
                                                ?: firstChange.position
                                            currentOnSecondaryClick?.invoke(rootPos)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Modifier
                },
            )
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


private fun Modifier.tvFocusOutline(
    shape: Shape,
    strokeWidth: Dp,
    focused: () -> Boolean,
): Modifier = drawWithContent {
    drawContent()
    if (focused()) {
        val outline = shape.createOutline(size, layoutDirection, this)
        drawOutline(
            outline = outline,
            color = Color.White,
            style = Stroke(width = strokeWidth.toPx()),
        )
    }
}

private fun Modifier.artworkFocusTint(enabled: Boolean, focused: () -> Boolean): Modifier {
    if (!enabled) return this
    return drawWithContent {
        drawContent()
        if (focused()) drawRect(Color(0x55000000))
    }
}
