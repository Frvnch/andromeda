package dev.couchplay.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.platform.currentTimeMillis
import dev.couchplay.shared.platform.isRepeatedKeyDown
import dev.couchplay.shared.ui.i18n.AppStrings
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors

enum class CardQuickActionId {
    TOGGLE_WATCHED,
    REWATCH,
    TOGGLE_WATCHLIST,
    TOGGLE_FAVORITE,
    ADD_TO_LIST,
    REMOVE_FROM_CURRENTLY_WATCHING,
    OPEN_DETAILS,
}

data class CardQuickActionSpec(
    val id: CardQuickActionId,
    val label: String,
    val active: Boolean = false,
    val destructive: Boolean = false,
)

/**
 * Pure key gate for [CardQuickActionsModal] opened by holding OK/Select on a media card.
 *
 * Prevents the classic Android TV long-press bug where:
 * 1. The modal opens while OK/DPAD_CENTER is still physically held down.
 * 2. Android keeps dispatching repeated `KeyDown` (`repeatCount > 0`) into the newly focused Dialog,
 *    arming `.clickable()` on the top option.
 * 3. Releasing OK (`KeyUp`) immediately clicks the top option and dismisses the menu.
 *
 * Rules:
 * - Every repeated Select `KeyDown` (`isRepeat == true`) is ALWAYS consumed (never arms a click).
 * - While the opening long-press has not been released yet, any stray Select `KeyDown` within
 *   [initialGuardMs] is consumed, and the opening hold's `KeyUp` is consumed & clears the hold.
 * - Any D-pad directional key (`Up`/`Down`/`Left`/`Right`) immediately clears the hold and passes
 *   through untouched so D-pad navigation works immediately.
 * - Only a genuine fresh non-repeat Select `KeyDown` after hold release arms `KeyUp` to click.
 */
internal class QuickActionsKeyGate(
    private val nowMs: () -> Long = { currentTimeMillis() },
    private val initialGuardMs: Long = 300L,
    private val isHoldActiveExternally: () -> Boolean = { TvSelectHoldTracker.holdActive },
    private val clearExternalHold: () -> Unit = { TvSelectHoldTracker.markReleased() },
) {
    private val openedAtMs: Long = nowMs()
    var initialHoldCleared: Boolean = false
        private set
    var freshPressArmed: Boolean = false
        private set

    fun onKeyEvent(key: Key, type: KeyEventType, isRepeat: Boolean): Boolean {
        if (isDirectionalKey(key)) {
            if (type == KeyEventType.KeyDown) {
                initialHoldCleared = true
                freshPressArmed = false
                clearExternalHold()
            }
            return false
        }
        if (!isTvSelectKey(key)) return false

        return when (type) {
            KeyEventType.KeyDown -> {
                // Never pass OS key-repeat events from a held button to menu buttons.
                if (isRepeat) {
                    true
                } else if (!initialHoldCleared) {
                    val elapsed = nowMs() - openedAtMs
                    val releasedExternally = !isHoldActiveExternally()
                    if (!releasedExternally && elapsed < initialGuardMs) {
                        true
                    } else if (releasedExternally || elapsed >= initialGuardMs) {
                        initialHoldCleared = true
                        freshPressArmed = true
                        clearExternalHold()
                        false
                    } else {
                        true
                    }
                } else {
                    freshPressArmed = true
                    false
                }
            }
            KeyEventType.KeyUp -> {
                if (!freshPressArmed) {
                    // Absorb the release of the long-press hold that opened the modal.
                    initialHoldCleared = true
                    clearExternalHold()
                    true
                } else {
                    freshPressArmed = false
                    initialHoldCleared = true
                    clearExternalHold()
                    false
                }
            }
            else -> false
        }
    }

    private fun isDirectionalKey(key: Key): Boolean =
        key == Key.DirectionUp ||
            key == Key.DirectionDown ||
            key == Key.DirectionLeft ||
            key == Key.DirectionRight
}

/**
 * Pure builder for the Android TV card long-press quick-actions menu.
 *
 * Mirrors Mac/PC Currently Watching rules exactly:
 * - Shows "Remove from Currently Watching" ONLY when [canRemoveFromCurrentlyWatching] is true
 *   (i.e. local Continue Watching items where `onRemove != null`, NEVER for Simkl-synced shows).
 */
internal fun buildCardQuickActions(
    isWatched: Boolean,
    isInWatchlist: Boolean,
    isInFavorites: Boolean,
    canRemoveFromCurrentlyWatching: Boolean,
    isUnreleased: Boolean,
    strings: AppStrings,
): List<CardQuickActionSpec> = buildList {
    if (!isUnreleased) {
        add(
            CardQuickActionSpec(
                id = CardQuickActionId.TOGGLE_WATCHED,
                label = if (isWatched) strings.quickActionsMarkUnwatched else strings.quickActionsMarkWatched,
                active = isWatched,
            ),
        )
        if (isWatched) {
            add(
                CardQuickActionSpec(
                    id = CardQuickActionId.REWATCH,
                    label = strings.quickActionsRewatch,
                ),
            )
        }
    }
    add(
        CardQuickActionSpec(
            id = CardQuickActionId.TOGGLE_WATCHLIST,
            label = if (isInWatchlist) strings.quickActionsRemoveWatchlist else strings.quickActionsAddWatchlist,
            active = isInWatchlist,
        ),
    )
    add(
        CardQuickActionSpec(
            id = CardQuickActionId.TOGGLE_FAVORITE,
            label = if (isInFavorites) strings.quickActionsRemoveFavorites else strings.quickActionsAddFavorites,
            active = isInFavorites,
        ),
    )
    add(
        CardQuickActionSpec(
            id = CardQuickActionId.ADD_TO_LIST,
            label = strings.addToListBtn,
        ),
    )
    if (canRemoveFromCurrentlyWatching) {
        add(
            CardQuickActionSpec(
                id = CardQuickActionId.REMOVE_FROM_CURRENTLY_WATCHING,
                label = strings.quickActionsRemoveCurrentlyWatching,
                destructive = true,
            ),
        )
    }
    add(
        CardQuickActionSpec(
            id = CardQuickActionId.OPEN_DETAILS,
            label = strings.quickActionsViewDetails,
        ),
    )
}

data class CardQuickActionsRequest(
    val item: MediaItem,
    val returnFocusRequester: FocusRequester?,
    val onRemoveFromCurrentlyWatching: (() -> Unit)? = null,
    val anchorPositionPx: Offset? = null,
)

class CardQuickActionsController(
    private val onOpen: (CardQuickActionsRequest) -> Unit,
) {
    fun open(
        item: MediaItem,
        returnFocusRequester: FocusRequester?,
        onRemoveFromCurrentlyWatching: (() -> Unit)? = null,
        anchorPositionPx: Offset? = null,
    ) {
        onOpen(
            CardQuickActionsRequest(
                item = item,
                returnFocusRequester = returnFocusRequester,
                onRemoveFromCurrentlyWatching = onRemoveFromCurrentlyWatching,
                anchorPositionPx = anchorPositionPx,
            ),
        )
    }
}

val LocalCardQuickActions = staticCompositionLocalOf<CardQuickActionsController?> { null }

/**
 * Focus-trapped, zero-blur Android TV quick-actions modal opened by holding OK/Select (~500ms)
 * on any media card. Pressing Back or completing an action dismisses the modal and restores
 * D-pad focus straight back to the exact card that was long-pressed.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun CardQuickActionsModal(
    request: CardQuickActionsRequest,
    simklConnected: Boolean,
    isWatched: Boolean,
    isInWatchlist: Boolean,
    isInFavorites: Boolean,
    onToggleWatched: (markWatched: Boolean) -> Unit,
    onRewatch: () -> Unit = {},
    onToggleWatchlist: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToList: () -> Unit = {},
    onOpenDetails: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val keyGate = remember(request) { QuickActionsKeyGate() }
    var suppressReturnFocus by remember(request) { mutableStateOf(false) }
    DisposableEffect(request) {
        onDispose { TvSelectHoldTracker.markReleased() }
    }

    val actions = remember(
        isWatched,
        isInWatchlist,
        isInFavorites,
        request.onRemoveFromCurrentlyWatching != null,
        request.item.isUnreleased,
        strings,
    ) {
        buildCardQuickActions(
            isWatched = isWatched,
            isInWatchlist = isInWatchlist,
            isInFavorites = isInFavorites,
            canRemoveFromCurrentlyWatching = request.onRemoveFromCurrentlyWatching != null,
            isUnreleased = request.item.isUnreleased,
            strings = strings,
        )
    }
    val actionFocusRequesters = remember(request, actions.size) {
        List(actions.size) { FocusRequester() }
    }

    TvDialogWrapper(
        onDismissRequest = onDismiss,
        overlayId = "card_quick_actions",
        returnFocusRequester = request.returnFocusRequester,
        shouldRestoreFocus = { !suppressReturnFocus },
    ) {
        if (actionFocusRequesters.isNotEmpty()) {
            TvModalFocusEffect(focusRequester = actionFocusRequesters.first(), key = request)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f))
                .onPreviewKeyEvent { ev ->
                    keyGate.onKeyEvent(
                        key = ev.key,
                        type = ev.type,
                        isRepeat = ev.isRepeatedKeyDown(),
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(min = 380.dp, max = 460.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(CouchColors.SurfaceDark)
                    .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(20.dp))
                    .padding(horizontal = 24.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = request.item.title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = buildString {
                        append(if (request.item.type == MediaType.SERIES) strings.discoverTvShows else strings.discoverMovies)
                        request.item.year?.let { append(" · $it") }
                        if (simklConnected) append(" · Simkl")
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CouchColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                HorizontalDivider(color = Color(0x1AFFFFFF))

                actions.forEachIndexed { idx, action ->
                    val (icon, tint) = when (action.id) {
                        CardQuickActionId.TOGGLE_WATCHED ->
                            (if (action.active) Icons.Rounded.CheckCircle else Icons.Rounded.CheckCircleOutline) to
                                (if (action.active) CouchColors.WatchedEmerald else Color.White)
                        CardQuickActionId.REWATCH ->
                            Icons.Rounded.Replay to CouchColors.AccentStarlight
                        CardQuickActionId.TOGGLE_WATCHLIST ->
                            (if (action.active) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd) to
                                (if (action.active) CouchColors.AccentStarlight else Color.White)
                        CardQuickActionId.TOGGLE_FAVORITE ->
                            (if (action.active) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder) to
                                (if (action.active) Color(0xFFFF4D6D) else Color.White)
                        CardQuickActionId.ADD_TO_LIST ->
                            Icons.Rounded.PlaylistAdd to Color.White
                        CardQuickActionId.REMOVE_FROM_CURRENTLY_WATCHING ->
                            Icons.Rounded.DeleteOutline to Color(0xFFFF6B6B)
                        CardQuickActionId.OPEN_DETAILS ->
                            Icons.Rounded.Info to Color.White
                    }
                    val upTarget = if (idx > 0) actionFocusRequesters[idx - 1] else FocusRequester.Cancel
                    val downTarget = if (idx < actionFocusRequesters.lastIndex) actionFocusRequesters[idx + 1] else FocusRequester.Cancel
                    QuickActionRowButton(
                        label = action.label,
                        icon = icon,
                        iconTint = tint,
                        destructive = action.destructive,
                        modifier = Modifier
                            .focusRequester(actionFocusRequesters[idx])
                            .focusProperties {
                                up = upTarget
                                down = downTarget
                                left = FocusRequester.Cancel
                                right = FocusRequester.Cancel
                            },
                        onClick = {
                            when (action.id) {
                                CardQuickActionId.TOGGLE_WATCHED -> {
                                    onToggleWatched(!isWatched)
                                    onDismiss()
                                }
                                CardQuickActionId.REWATCH -> {
                                    onRewatch()
                                    onDismiss()
                                }
                                CardQuickActionId.TOGGLE_WATCHLIST -> {
                                    onToggleWatchlist()
                                    onDismiss()
                                }
                                CardQuickActionId.TOGGLE_FAVORITE -> {
                                    onToggleFavorite()
                                    onDismiss()
                                }
                                CardQuickActionId.ADD_TO_LIST -> {
                                    suppressReturnFocus = true
                                    onAddToList()
                                    onDismiss()
                                }
                                CardQuickActionId.REMOVE_FROM_CURRENTLY_WATCHING -> {
                                    request.onRemoveFromCurrentlyWatching?.invoke()
                                    onDismiss()
                                }
                                CardQuickActionId.OPEN_DETAILS -> {
                                    // Suppress restoring focus to the old Browse card and dismiss
                                    // the Focus Trap cleanly BEFORE navigating to Details.
                                    suppressReturnFocus = true
                                    onOpenDetails()
                                }
                            }
                        },
                    )
                }

                if (!simklConnected) {
                    Text(
                        text = strings.quickActionsSimklConnectHint,
                        color = CouchColors.TextMuted,
                        fontSize = 11.5.sp,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }

                Spacer(Modifier.height(2.dp))
                Text(
                    text = strings.quickActionsBackHint,
                    color = CouchColors.TextMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        }
    }
}

/**
 * macOS & Windows cursor-anchored right-click context menu for media cards.
 * Shares the exact action builder, toggle states, and EN/FR labels with Android TV's
 * [CardQuickActionsModal], clamps automatically inside the window bounds, and dismisses
 * cleanly on outside click, scroll, action selection, or Escape.
 */
@Composable
fun DesktopCardContextMenu(
    request: CardQuickActionsRequest,
    simklConnected: Boolean,
    isWatched: Boolean,
    isInWatchlist: Boolean,
    isInFavorites: Boolean,
    onToggleWatched: (markWatched: Boolean) -> Unit,
    onRewatch: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToList: () -> Unit = {},
    onOpenDetails: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val density = LocalDensity.current
    val focusTrapRegistry = LocalFocusTrapRegistry.current
    val overlayId = remember(request) { focusTrapRegistry.nextOverlayId("desktop_card_menu") }

    DisposableEffect(focusTrapRegistry, overlayId) {
        focusTrapRegistry.pushOverlay(
            OverlayTrapEntry(
                id = overlayId,
                dismissible = true,
                onDismiss = onDismiss,
                returnFocusRequester = null,
                blocksAppRoot = false,
            ),
        )
        onDispose {
            focusTrapRegistry.popOverlay(overlayId)
        }
    }

    val actions = remember(
        isWatched,
        isInWatchlist,
        isInFavorites,
        request.onRemoveFromCurrentlyWatching != null,
        request.item.isUnreleased,
        strings,
    ) {
        buildCardQuickActions(
            isWatched = isWatched,
            isInWatchlist = isInWatchlist,
            isInFavorites = isInFavorites,
            canRemoveFromCurrentlyWatching = request.onRemoveFromCurrentlyWatching != null,
            isUnreleased = request.item.isUnreleased,
            strings = strings,
        )
    }

    val fallbackWidthPx = with(density) { 268.dp.roundToPx() }
    val fallbackHeightPx = with(density) { (76 + actions.size * 44).dp.roundToPx() }
    var menuSize by remember(request) { mutableStateOf(IntSize(fallbackWidthPx, fallbackHeightPx)) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(90f)
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Escape || ev.key == Key.Back)) {
                    onDismiss()
                    true
                } else {
                    false
                }
            }
            .pointerInput(request) {
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        if (ev.type == PointerEventType.Scroll) {
                            onDismiss()
                        }
                    }
                }
            },
    ) {
        val viewportWidthPx = constraints.maxWidth
        val viewportHeightPx = constraints.maxHeight
        val padPx = with(density) { 12.dp.roundToPx() }
        val anchor = request.anchorPositionPx ?: Offset(viewportWidthPx * 0.5f, viewportHeightPx * 0.5f)
        val clampedX = anchor.x.roundToInt()
            .coerceIn(padPx, (viewportWidthPx - menuSize.width - padPx).coerceAtLeast(padPx))
        val clampedY = anchor.y.roundToInt()
            .coerceIn(padPx, (viewportHeightPx - menuSize.height - padPx).coerceAtLeast(padPx))

        // Full-viewport transparent backdrop behind the menu card: clicking anywhere outside dismisses immediately.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(request) {
                    awaitPointerEventScope {
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Main)
                            if (ev.type == PointerEventType.Press) {
                                ev.changes.forEach { it.consume() }
                                onDismiss()
                            }
                        }
                    }
                },
        )

        Column(
            modifier = Modifier
                .offset { IntOffset(clampedX, clampedY) }
                .width(268.dp)
                .onSizeChanged { measured ->
                    if (measured.width > 0 && measured.height > 0) {
                        menuSize = measured
                    }
                }
                .shadow(10.dp, RoundedCornerShape(14.dp), ambientColor = Color(0x66000000), spotColor = Color(0x88000000))
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFA121215))
                .border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(14.dp))
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = request.item.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = buildString {
                    append(if (request.item.type == MediaType.SERIES) strings.discoverTvShows else strings.discoverMovies)
                    request.item.year?.let { append(" · $it") }
                    if (simklConnected) append(" · Simkl")
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                    color = CouchColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            HorizontalDivider(
                color = Color(0x1CFFFFFF),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )

            actions.forEach { action ->
                val (icon, tint) = when (action.id) {
                    CardQuickActionId.TOGGLE_WATCHED ->
                        (if (action.active) Icons.Rounded.CheckCircle else Icons.Rounded.CheckCircleOutline) to
                            (if (action.active) CouchColors.WatchedEmerald else Color.White)
                    CardQuickActionId.REWATCH ->
                        Icons.Rounded.Replay to CouchColors.AccentStarlight
                    CardQuickActionId.TOGGLE_WATCHLIST ->
                        (if (action.active) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd) to
                            (if (action.active) CouchColors.AccentStarlight else Color.White)
                    CardQuickActionId.TOGGLE_FAVORITE ->
                        (if (action.active) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder) to
                            (if (action.active) Color(0xFFFF4D6D) else Color.White)
                    CardQuickActionId.ADD_TO_LIST ->
                        Icons.Rounded.PlaylistAdd to Color.White
                    CardQuickActionId.REMOVE_FROM_CURRENTLY_WATCHING ->
                        Icons.Rounded.DeleteOutline to Color(0xFFFF6B6B)
                    CardQuickActionId.OPEN_DETAILS ->
                        Icons.Rounded.Info to Color.White
                }
                DesktopContextMenuRow(
                    label = action.label,
                    icon = icon,
                    iconTint = tint,
                    destructive = action.destructive,
                    onClick = {
                        when (action.id) {
                            CardQuickActionId.TOGGLE_WATCHED -> {
                                onToggleWatched(!isWatched)
                                onDismiss()
                            }
                            CardQuickActionId.REWATCH -> {
                                onRewatch()
                                onDismiss()
                            }
                            CardQuickActionId.TOGGLE_WATCHLIST -> {
                                onToggleWatchlist()
                                onDismiss()
                            }
                            CardQuickActionId.TOGGLE_FAVORITE -> {
                                onToggleFavorite()
                                onDismiss()
                            }
                            CardQuickActionId.ADD_TO_LIST -> {
                                onAddToList()
                                onDismiss()
                            }
                            CardQuickActionId.REMOVE_FROM_CURRENTLY_WATCHING -> {
                                request.onRemoveFromCurrentlyWatching?.invoke()
                                onDismiss()
                            }
                            CardQuickActionId.OPEN_DETAILS -> {
                                onOpenDetails()
                            }
                        }
                    },
                )
            }

            if (!simklConnected) {
                Text(
                    text = strings.quickActionsSimklConnectHint,
                    color = CouchColors.TextMuted,
                    fontSize = 10.5.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun DesktopContextMenuRow(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    destructive: Boolean,
    onClick: () -> Unit,
) {
    FocusableSurface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(9.dp),
        containerColor = Color.Transparent,
        focusedContainerColor = if (destructive) Color(0x38FF453A) else Color(0x28FFFFFF),
        scaleOnFocus = 1.0f,
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(17.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = if (destructive) Color(0xFFFFB4B0) else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun QuickActionRowButton(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    destructive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isTv = LocalIsTvDevice.current
    FocusableSurface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        containerColor = if (destructive) Color(0x22FF453A) else Color.Transparent,
        focusedContainerColor = if (destructive) Color(0xFF3E1C1E) else Color(0xFF38333C),
        scaleOnFocus = 1.02f,
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = if (destructive) Color(0xFFFFB4B0) else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
