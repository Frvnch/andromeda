package dev.couchplay.shared.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.ui.i18n.AppStrings
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors

enum class CardQuickActionId {
    TOGGLE_WATCHED,
    TOGGLE_WATCHLIST,
    TOGGLE_FAVORITE,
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
)

class CardQuickActionsController(
    private val onOpen: (CardQuickActionsRequest) -> Unit,
) {
    fun open(
        item: MediaItem,
        returnFocusRequester: FocusRequester?,
        onRemoveFromCurrentlyWatching: (() -> Unit)? = null,
    ) {
        onOpen(
            CardQuickActionsRequest(
                item = item,
                returnFocusRequester = returnFocusRequester,
                onRemoveFromCurrentlyWatching = onRemoveFromCurrentlyWatching,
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
@Composable
fun CardQuickActionsModal(
    request: CardQuickActionsRequest,
    simklConnected: Boolean,
    isWatched: Boolean,
    isInWatchlist: Boolean,
    isInFavorites: Boolean,
    onToggleWatched: (markWatched: Boolean) -> Unit,
    onToggleWatchlist: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenDetails: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val firstActionFocus = remember(request) { FocusRequester() }
    // Swallow any lingering KeyUp from the long-press hold that opened this modal
    var sawFreshSelectKeyDown by remember(request) { mutableStateOf(false) }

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

    TvModalFocusEffect(focusRequester = firstActionFocus, key = request)

    TvDialogWrapper(
        onDismissRequest = onDismiss,
        overlayId = "card_quick_actions",
        returnFocusRequester = request.returnFocusRequester,
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 380.dp, max = 460.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF131622))
                .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(20.dp))
                .onPreviewKeyEvent { ev ->
                    if (isTvSelectKey(ev.key)) {
                        when (ev.type) {
                            KeyEventType.KeyDown -> {
                                sawFreshSelectKeyDown = true
                                false
                            }
                            KeyEventType.KeyUp -> {
                                if (!sawFreshSelectKeyDown) {
                                    // Absorb the release of the long-press button that opened the modal
                                    true
                                } else {
                                    false
                                }
                            }
                            else -> false
                        }
                    } else {
                        false
                    }
                }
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
                    CardQuickActionId.TOGGLE_WATCHLIST ->
                        (if (action.active) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd) to
                            (if (action.active) CouchColors.AccentStarlight else Color.White)
                    CardQuickActionId.TOGGLE_FAVORITE ->
                        (if (action.active) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder) to
                            (if (action.active) Color(0xFFFF4D6D) else Color.White)
                    CardQuickActionId.REMOVE_FROM_CURRENTLY_WATCHING ->
                        Icons.Rounded.DeleteOutline to Color(0xFFFF6B6B)
                    CardQuickActionId.OPEN_DETAILS ->
                        Icons.Rounded.Info to Color.White
                }
                QuickActionRowButton(
                    label = action.label,
                    icon = icon,
                    iconTint = tint,
                    destructive = action.destructive,
                    modifier = if (idx == 0) Modifier.focusRequester(firstActionFocus) else Modifier,
                    onClick = {
                        when (action.id) {
                            CardQuickActionId.TOGGLE_WATCHED -> {
                                onToggleWatched(!isWatched)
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
                            CardQuickActionId.REMOVE_FROM_CURRENTLY_WATCHING -> {
                                request.onRemoveFromCurrentlyWatching?.invoke()
                                onDismiss()
                            }
                            CardQuickActionId.OPEN_DETAILS -> {
                                onDismiss()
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
        containerColor = if (destructive) Color(0x22FF453A) else Color(0xFF1B1F2E),
        focusedContainerColor = if (destructive) Color(0xFF3E1C1E) else Color(0xFF2B3146),
        border = BorderStroke(0.75.dp, if (destructive) Color(0x45FF453A) else Color(0x1EFFFFFF)),
        focusedBorder = BorderStroke(if (isTv) 3.dp else 2.dp, Color.White),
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
