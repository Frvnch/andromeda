package dev.couchplay.shared.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import dev.couchplay.shared.ui.components.LocalTvBrowseNavCoordinator
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged

data class SavedScrollPosition(
    val index: Int = 0,
    val offset: Int = 0,
)

/**
 * Lightweight session state store surviving Compose screen unmounts (e.g., Browse -> Detail -> Back).
 * Captures vertical scroll offsets, horizontal carousel offsets, and last-clicked card focus keys
 * per page so returning via UI Back, Escape, or Android TV / Chromecast Remote Back restores exact
 * position and D-pad focus immediately once content is laid out.
 */
class BrowseViewStateStore {
    private val scrollPositions = HashMap<String, SavedScrollPosition>()
    private val lastFocusedCardByPage = HashMap<String, String>()

    private val _pendingFocusRestore = MutableStateFlow<Pair<String, String>?>(null)
    val pendingFocusRestore: StateFlow<Pair<String, String>?> = _pendingFocusRestore.asStateFlow()

    fun getScrollPosition(key: String): SavedScrollPosition =
        scrollPositions[key] ?: SavedScrollPosition()

    fun saveScrollPosition(key: String, index: Int, offset: Int) {
        scrollPositions[key] = SavedScrollPosition(
            index = index.coerceAtLeast(0),
            offset = offset.coerceAtLeast(0),
        )
    }

    fun resetScrollPosition(key: String) {
        scrollPositions.remove(key)
    }

    fun resetScrollPositionsWithPrefix(prefix: String) {
        val keys = scrollPositions.keys.filter { it == prefix || it.startsWith("$prefix::") }
        keys.forEach { scrollPositions.remove(it) }
    }

    fun recordClickedCard(pageKey: String, cardKey: String) {
        lastFocusedCardByPage[pageKey] = cardKey
    }

    fun lastClickedCardFor(pageKey: String): String? = lastFocusedCardByPage[pageKey]

    fun triggerFocusRestoreFor(pageKey: String) {
        val cardKey = lastFocusedCardByPage[pageKey]
        _pendingFocusRestore.value = if (cardKey != null) pageKey to cardKey else null
    }

    fun consumeFocusRestore(pageKey: String, cardKey: String) {
        if (_pendingFocusRestore.value == (pageKey to cardKey)) {
            _pendingFocusRestore.value = null
        }
    }

    fun clearPage(pageKey: String) {
        resetScrollPositionsWithPrefix(pageKey)
        lastFocusedCardByPage.remove(pageKey)
        if (_pendingFocusRestore.value?.first == pageKey) {
            _pendingFocusRestore.value = null
        }
    }

    fun clearAll() {
        scrollPositions.clear()
        lastFocusedCardByPage.clear()
        _pendingFocusRestore.value = null
    }
}

val LocalBrowseViewStateStore = staticCompositionLocalOf { BrowseViewStateStore() }

/**
 * Persistent [LazyListState] bound to [LocalBrowseViewStateStore].
 * - Initializes directly at the saved (index, offset) so returning from Details never flashes at top.
 * - Guards against overwriting saved offsets while the list is empty (loading skeleton / height 0).
 * - If content populates asynchronously after mount, restores once `itemCount > 0`.
 */
@Composable
fun rememberPersistentLazyListState(
    key: String,
    itemCount: Int = -1,
): LazyListState {
    val store = LocalBrowseViewStateStore.current
    val initial = remember(key) { store.getScrollPosition(key) }
    val state = remember(key) {
        LazyListState(
            firstVisibleItemIndex = initial.index,
            firstVisibleItemScrollOffset = initial.offset,
        )
    }
    var pendingRestore by remember(key) { mutableStateOf(initial.index > 0 || initial.offset > 0) }

    val hasContent = itemCount > 0 || (itemCount < 0 && state.layoutInfo.totalItemsCount > 0)

    LaunchedEffect(key, hasContent) {
        if (pendingRestore && hasContent) {
            val saved = store.getScrollPosition(key)
            if (saved.index > 0 || saved.offset > 0) {
                if (state.firstVisibleItemIndex != saved.index || state.firstVisibleItemScrollOffset != saved.offset) {
                    runCatching { state.scrollToItem(saved.index, saved.offset) }
                }
            }
            pendingRestore = false
        }
    }

    LaunchedEffect(key, state) {
        snapshotFlow {
            val count = state.layoutInfo.totalItemsCount
            Triple(count, state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset)
        }
            .distinctUntilChanged()
            .collect { (count, idx, off) ->
                if (count > 0) {
                    if (pendingRestore && idx == 0 && off == 0) {
                        val saved = store.getScrollPosition(key)
                        if (saved.index > 0 || saved.offset > 0) {
                            runCatching { state.scrollToItem(saved.index, saved.offset) }
                            pendingRestore = false
                            return@collect
                        }
                    }
                    pendingRestore = false
                    store.saveScrollPosition(key, idx, off)
                }
            }
    }

    return state
}

/**
 * Persistent [LazyGridState] bound to [LocalBrowseViewStateStore].
 */
@Composable
fun rememberPersistentLazyGridState(
    key: String,
    itemCount: Int = -1,
): LazyGridState {
    val store = LocalBrowseViewStateStore.current
    val initial = remember(key) { store.getScrollPosition(key) }
    val state = remember(key) {
        LazyGridState(
            firstVisibleItemIndex = initial.index,
            firstVisibleItemScrollOffset = initial.offset,
        )
    }
    var pendingRestore by remember(key) { mutableStateOf(initial.index > 0 || initial.offset > 0) }

    val hasContent = itemCount > 0 || (itemCount < 0 && state.layoutInfo.totalItemsCount > 0)

    LaunchedEffect(key, hasContent) {
        if (pendingRestore && hasContent) {
            val saved = store.getScrollPosition(key)
            if (saved.index > 0 || saved.offset > 0) {
                if (state.firstVisibleItemIndex != saved.index || state.firstVisibleItemScrollOffset != saved.offset) {
                    runCatching { state.scrollToItem(saved.index, saved.offset) }
                }
            }
            pendingRestore = false
        }
    }

    LaunchedEffect(key, state) {
        snapshotFlow {
            val count = state.layoutInfo.totalItemsCount
            Triple(count, state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset)
        }
            .distinctUntilChanged()
            .collect { (count, idx, off) ->
                if (count > 0) {
                    if (pendingRestore && idx == 0 && off == 0) {
                        val saved = store.getScrollPosition(key)
                        if (saved.index > 0 || saved.offset > 0) {
                            runCatching { state.scrollToItem(saved.index, saved.offset) }
                            pendingRestore = false
                            return@collect
                        }
                    }
                    pendingRestore = false
                    store.saveScrollPosition(key, idx, off)
                }
            }
    }

    return state
}

/**
 * Collects the pending focus-restore card key once per screen so individual cards only attach
 * a [FocusRequester] when they are the target to restore.
 */
@Composable
fun rememberPendingFocusKeyFor(pageKey: String): String? {
    val store = LocalBrowseViewStateStore.current
    val pending by store.pendingFocusRestore.collectAsState()
    return pending?.takeIf { it.first == pageKey }?.second
}

/**
 * Returns a [FocusRequester] for [cardKey] when [pendingFocusKey] matches it, and automatically
 * requests focus after the current composition frame lays out the card.
 */
@Composable
fun rememberCardRestoreFocusRequester(
    pageKey: String,
    cardKey: String,
    pendingFocusKey: String?,
): FocusRequester? {
    if (pendingFocusKey != cardKey) return null
    val store = LocalBrowseViewStateStore.current
    val navCoordinator = LocalTvBrowseNavCoordinator.current
    val requester = remember(pageKey, cardKey) { FocusRequester() }
    LaunchedEffect(pageKey, cardKey, pendingFocusKey) {
        withFrameNanos { }
        var granted = runCatching {
            requester.requestFocus()
            true
        }.getOrDefault(false)
        if (!granted) {
            delay(48L)
            granted = runCatching {
                requester.requestFocus()
                true
            }.getOrDefault(false)
        }
        if (!granted) {
            delay(80L)
            granted = runCatching {
                requester.requestFocus()
                true
            }.getOrDefault(false)
        }
        if (!granted) {
            if (!navCoordinator.focusFirstContent()) {
                navCoordinator.focusTopNav()
            }
        }
        store.consumeFocusRestore(pageKey, cardKey)
    }
    return requester
}
