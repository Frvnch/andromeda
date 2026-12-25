package dev.couchplay.shared.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.couchplay.shared.platform.currentTimeMillis
import dev.couchplay.shared.ui.LocalBrowseViewStateStore
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.rememberPersistentLazyListState
import dev.couchplay.shared.ui.theme.CouchColors
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class LockedScrollAxis {
    NONE,
    VERTICAL,
    HORIZONTAL,
}

/**
 * Time-windowed trackpad gesture axis lock for macOS / Desktop Compose.
 *
 * On macOS AWT/Swing, a single diagonal two-finger swipe arrives as SEPARATE MouseWheelEvents
 * (one with dx=0, dy!=0 and another milliseconds later with dx!=0, dy=0).
 * This coordinator accumulates dominant direction over the opening milliseconds of each gesture
 * and locks the axis until 180ms of idle time, completely eliminating:
 * 1) Horizontal shelves sliding/stuttering while scrolling vertically on Home
 * 2) Vertical grids/pages jumping up or down while scrolling horizontally in Shows categories or rows
 */
class DesktopScrollAxisLock(
    val enabled: Boolean = true,
) {
    private var lastEventMs: Long = 0L
    private var accumX: Float = 0f
    private var accumY: Float = 0f
    var lockedAxis: LockedScrollAxis = LockedScrollAxis.NONE
        private set

    fun classifyAndShouldBlock(
        dx: Float,
        dy: Float,
        nowMs: Long = currentTimeMillis(),
    ): Pair<LockedScrollAxis, Boolean> {
        if (!enabled) return LockedScrollAxis.NONE to false

        if (nowMs - lastEventMs > IDLE_RESET_MS) {
            lockedAxis = LockedScrollAxis.NONE
            accumX = 0f
            accumY = 0f
        }
        lastEventMs = nowMs

        val adx = abs(dx)
        val ady = abs(dy)

        if (lockedAxis == LockedScrollAxis.NONE) {
            accumX += adx
            accumY += ady
            val total = accumX + accumY
            if (total >= LOCK_THRESHOLD) {
                lockedAxis = if (accumX > accumY * HORIZONTAL_BIAS) {
                    LockedScrollAxis.HORIZONTAL
                } else {
                    LockedScrollAxis.VERTICAL
                }
            } else {
                // Swallow micro-jitter before gesture direction is established
                return LockedScrollAxis.NONE to true
            }
        }

        val shouldBlockAtRoot = when (lockedAxis) {
            // During a vertical gesture, block ALL stray horizontal components so no LazyRow slides
            LockedScrollAxis.VERTICAL -> adx > 0.0001f && adx >= ady
            // During a horizontal gesture, block ALL stray vertical components so no LazyColumn/Grid jumps
            LockedScrollAxis.HORIZONTAL -> ady > 0.0001f && ady >= adx
            LockedScrollAxis.NONE -> true
        }
        return lockedAxis to shouldBlockAtRoot
    }

    companion object {
        private const val IDLE_RESET_MS = 180L
        private const val LOCK_THRESHOLD = 0.28f
        private const val HORIZONTAL_BIAS = 1.25f
    }
}

val LocalDesktopScrollAxisLock = compositionLocalOf { DesktopScrollAxisLock(enabled = false) }

/**
 * Attach ONCE to the root app container on Desktop.
 * Intercepts Scroll events in PointerEventPass.Initial so off-axis macOS trackpad jitter
 * is consumed before ANY LazyColumn, LazyVerticalGrid, or LazyRow sees it.
 */
fun Modifier.desktopScrollAxisCoordinator(lock: DesktopScrollAxisLock): Modifier {
    if (!lock.enabled) return this
    return pointerInput(lock) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type == PointerEventType.Scroll) {
                    val change = event.changes.firstOrNull() ?: continue
                    val (_, shouldBlock) = lock.classifyAndShouldBlock(
                        dx = change.scrollDelta.x,
                        dy = change.scrollDelta.y,
                    )
                    if (shouldBlock) {
                        change.consume()
                    }
                }
            }
        }
    }
}

/**
 * Attach to any horizontal LazyRow (with `userScrollEnabled = !lock.enabled`) on Desktop:
 * only moves the horizontal list when the root coordinator has locked to HORIZONTAL.
 */
fun Modifier.fluidHorizontalWheelScroll(
    listState: LazyListState,
    lock: DesktopScrollAxisLock,
): Modifier {
    if (!lock.enabled) return this
    return pointerInput(listState, lock) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                if (event.type == PointerEventType.Scroll) {
                    val change = event.changes.firstOrNull() ?: continue
                    if (change.isConsumed) continue
                    val dx = change.scrollDelta.x
                    if (lock.lockedAxis == LockedScrollAxis.HORIZONTAL && abs(dx) > 0.0001f) {
                        change.consume()
                        listState.dispatchRawDelta(dx * 56f)
                    }
                }
            }
        }
    }
}

/**
 * Fluid horizontal carousel shelf for Home & Simkl:
 * - On Desktop (`lock.enabled == true`), locks gesture axis so vertical scrolling never slides shelves
 *   and horizontal scrolling never jumps the page vertically; also offers circular chevron buttons.
 * - On Android TV (`lock.enabled == false`), keeps native touch/D-pad scrolling.
 */
@Composable
fun FluidShelfSection(
    title: String,
    subtitle: String? = null,
    axisLockDesktopScroll: Boolean = true,
    topPadding: Dp = 28.dp,
    horizontalPadding: Dp = 48.dp,
    itemSpacing: Dp = 18.dp,
    shelfStateKey: String? = null,
    trailingAction: (@Composable () -> Unit)? = null,
    onUpFromRow: (() -> Boolean)? = null,
    modifier: Modifier = Modifier,
    content: LazyListScope.() -> Unit,
) {
    val isTv = LocalIsTvDevice.current
    val axisLock = LocalDesktopScrollAxisLock.current
    val useDesktopAxisLock = axisLockDesktopScroll && axisLock.enabled
    val navCoordinator = LocalTvBrowseNavCoordinator.current
    val viewStateStore = LocalBrowseViewStateStore.current
    val listState = if (shelfStateKey != null) {
        rememberPersistentLazyListState(key = shelfStateKey)
    } else {
        rememberLazyListState()
    }
    val scope = rememberCoroutineScope()

    // Android TV: reset horizontal carousel back to index 0 whenever D-pad returns to TopNavBar or switches tabs.
    // Never runs on macOS/Windows desktop so mouse/trackpad horizontal scrolling stays completely intact.
    if (isTv) {
        DisposableEffect(navCoordinator, listState, shelfStateKey) {
            val unregister = navCoordinator.registerCarouselReset {
                if (shelfStateKey != null) {
                    viewStateStore.resetScrollPosition(shelfStateKey)
                }
                if (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0) {
                    scope.launch { runCatching { listState.scrollToItem(0, 0) } }
                }
            }
            onDispose { unregister() }
        }
    }

    Column(modifier = modifier.padding(top = topPadding)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = CouchColors.TextPrimary,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = CouchColors.TextMuted,
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (trailingAction != null) {
                    trailingAction()
                }
                if (useDesktopAxisLock) {
                    val strings = LocalAppStrings.current
                    ShelfChevronButton(
                        icon = Icons.Rounded.ChevronLeft,
                        contentDescription = strings.scrollLeftDesc,
                        enabled = listState.canScrollBackward,
                        onClick = { scope.launch { listState.animateScrollBy(-620f) } },
                    )
                    ShelfChevronButton(
                        icon = Icons.Rounded.ChevronRight,
                        contentDescription = strings.scrollRightDesc,
                        enabled = listState.canScrollForward,
                        onClick = { scope.launch { listState.animateScrollBy(620f) } },
                    )
                }
            }
        }

        // Reserve generous vertical padding inside LazyRow on BOTH TV and Desktop so 3dp focus rings,
        // drop shadows, and 1.045x scale never clip against the carousel viewport edges.
        Spacer(Modifier.height(if (isTv) 0.dp else 2.dp))

        ProvideTvPivotRowBringIntoViewSpec {
            LazyRow(
                state = listState,
                userScrollEnabled = !useDesktopAxisLock,
                contentPadding = PaddingValues(
                    start = horizontalPadding,
                    end = horizontalPadding,
                    top = 14.dp,
                    bottom = 14.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(itemSpacing),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isTv) Modifier.focusGroup() else Modifier)
                    .then(
                        if (isTv && onUpFromRow != null) {
                            Modifier.onPreviewKeyEvent { ev ->
                                if (ev.key == Key.DirectionUp && ev.type == KeyEventType.KeyDown) {
                                    onUpFromRow()
                                } else {
                                    false
                                }
                            }
                        } else {
                            Modifier
                        },
                    )
                    .then(
                        if (useDesktopAxisLock) Modifier.fluidHorizontalWheelScroll(listState, axisLock) else Modifier,
                    ),
                content = content,
            )
        }
    }
}

@Composable
private fun ShelfChevronButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    FocusableSurface(
        onClick = { if (enabled) onClick() },
        enabled = enabled,
        modifier = Modifier.size(30.dp),
        shape = CircleShape,
        containerColor = if (enabled) Color(0x88121215) else Color(0x33121215),
        focusedContainerColor = CouchColors.FocusWhite,
        scaleOnFocus = if (enabled) 1.06f else 1.0f,
        contentAlignment = Alignment.Center,
    ) { highlighted ->
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = when {
                !enabled -> Color.White.copy(alpha = 0.22f)
                highlighted -> CouchColors.BgVoid
                else -> Color.White.copy(alpha = 0.88f)
            },
            modifier = Modifier.size(18.dp),
        )
    }
}
