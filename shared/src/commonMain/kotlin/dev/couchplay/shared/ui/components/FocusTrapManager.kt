package dev.couchplay.shared.ui.components

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.couchplay.shared.ui.AppDestination
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class OverlayTrapEntry(
    val id: String,
    val dismissible: Boolean = true,
    val onDismiss: () -> Unit,
    val onBackPressed: (() -> Boolean)? = null,
    val returnFocusRequester: FocusRequester? = null,
    val blocksAppRoot: Boolean = true,
)

/**
 * Unified Focus Trap, Focus Stack, and Back-Priority coordinator shared across Android TV
 * and Mac Desktop (including `?mode=tv` simulation).
 *
 * Enforces the strict Back / Escape priority order:
 *  0. Exit active TV click-to-edit text input (if currently typing)
 *  1. Dismiss top-most open modal / overlay / drawer / player submenu & restore caller focus
 *  2. Inside Video Player: close open submenu -> dismiss overlay -> hide HUD -> exit to Details
 *  3. On subpages (Details, Category Grid, Brand Catalog, Trailer): navigate back with scroll/focus restore
 *  4. On top-level tabs while scrolled down in content rows: summon & focus Top Navigation Bar
 */
class FocusTrapRegistry {
    private val _overlayStack = mutableStateListOf<OverlayTrapEntry>()
    val overlayStack: List<OverlayTrapEntry> get() = _overlayStack

    val hasActiveOverlay: Boolean
        get() = _overlayStack.isNotEmpty()

    val hasRootBlockingOverlay: Boolean
        get() = _overlayStack.any { it.blocksAppRoot }

    var activeTextEditDismiss: (() -> Boolean)? = null
    var activePlayerBackHandler: (() -> Boolean)? = null
    var browseBackToNavHandler: (() -> Boolean)? = null

    private var nextInstanceSeq: Long = 0L

    fun nextOverlayId(prefix: String): String = "${prefix}_${++nextInstanceSeq}"

    fun isTopOverlay(id: String): Boolean = _overlayStack.lastOrNull()?.id == id

    fun pushOverlay(entry: OverlayTrapEntry) {
        _overlayStack.removeAll { it.id == entry.id }
        _overlayStack.add(entry)
    }

    fun popOverlay(id: String): OverlayTrapEntry? {
        val idx = _overlayStack.indexOfLast { it.id == id }
        return if (idx >= 0) _overlayStack.removeAt(idx) else null
    }

    fun dispatchBack(
        destination: AppDestination,
        isOnboardingActive: Boolean,
        fallbackNavigateBack: () -> Boolean,
    ): Boolean {
        // Priority 0: Exit active click-to-edit text field without leaving the modal/screen
        if (activeTextEditDismiss?.invoke() == true) {
            return true
        }

        // Priority 1: Close top-most open modal / overlay / drawer (or let it handle internal Back first)
        val topOverlay = _overlayStack.lastOrNull()
        if (topOverlay != null) {
            if (topOverlay.onBackPressed?.invoke() == true) {
                return true
            }
            if (topOverlay.dismissible) {
                topOverlay.onDismiss()
            }
            return true
        }

        // Priority 2: Video Player (submenu -> overlay -> HUD -> exit to Details)
        if (destination is AppDestination.Player) {
            if (activePlayerBackHandler?.invoke() == true) {
                return true
            }
            return fallbackNavigateBack()
        }

        // Priority 3: Subpages (Trailer, Detail, CategoryGrid, BrandCatalog) & Onboarding
        if (isOnboardingActive || destination !is AppDestination.Browse) {
            return fallbackNavigateBack()
        }

        // Priority 4: Top-level tabs while scrolled down -> reveal & focus TopNavBar
        if (browseBackToNavHandler?.invoke() == true) {
            return true
        }

        return fallbackNavigateBack()
    }
}

val LocalFocusTrapRegistry = staticCompositionLocalOf { FocusTrapRegistry() }

/**
 * Blocks all descendant focus entry & focusability whenever [blocked] is true.
 * Used to hard-lock D-pad/keyboard focus inside the front-most overlay with zero background bleed.
 */
@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.blockFocusWhen(blocked: Boolean): Modifier =
    if (!blocked) {
        this
    } else {
        this.focusProperties {
            canFocus = false
            enter = { FocusRequester.Cancel }
        }
    }

/**
 * Registers an overlay in [LocalFocusTrapRegistry], blocks focus & pointer/scroll bleed to any
 * underlying screen or lower modal, traps D-pad/keyboard navigation inside, handles Back/Escape,
 * and restores focus to [returnFocusRequester] upon close.
 */
@Composable
fun FocusTrappedOverlay(
    overlayId: String,
    onDismissRequest: () -> Unit,
    dismissible: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    returnFocusRequester: FocusRequester? = null,
    shouldRestoreFocus: () -> Boolean = { true },
    useNativeTvDialog: Boolean = true,
    blocksAppRoot: Boolean = true,
    onBackPressed: (() -> Boolean)? = null,
    content: @Composable () -> Unit,
) {
    val registry = LocalFocusTrapRegistry.current
    val platformConfig = LocalPlatformConfig.current
    val restoreScope = rememberCoroutineScope()
    val currentOnDismiss by rememberUpdatedState(onDismissRequest)
    val currentOnBackPressed by rememberUpdatedState(onBackPressed)
    val currentReturnFocus by rememberUpdatedState(returnFocusRequester)
    val currentShouldRestoreFocus by rememberUpdatedState(shouldRestoreFocus)
    val entryId = remember(overlayId) { registry.nextOverlayId(overlayId) }

    DisposableEffect(entryId, dismissible, blocksAppRoot) {
        registry.pushOverlay(
            OverlayTrapEntry(
                id = entryId,
                dismissible = dismissible,
                onDismiss = { currentOnDismiss() },
                onBackPressed = { currentOnBackPressed?.invoke() == true },
                returnFocusRequester = currentReturnFocus,
                blocksAppRoot = blocksAppRoot,
            ),
        )
        onDispose {
            val popped = registry.popOverlay(entryId)
            val target = popped?.returnFocusRequester ?: currentReturnFocus
            if (currentShouldRestoreFocus() && target != null && !registry.hasActiveOverlay) {
                restoreScope.launch {
                    delay(32L)
                    if (currentShouldRestoreFocus() && !registry.hasActiveOverlay) {
                        runCatching { target.requestFocus() }
                    }
                }
            }
        }
    }

    val isTop = registry.isTopOverlay(entryId)
    val useRealAndroidDialog = useNativeTvDialog && platformConfig.isTV && !platformConfig.isSimulatedTvOnDesktop

    val trappedBody: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .blockFocusWhen(!isTop)
                // Consume scroll wheel events at the overlay root so background lists never scroll behind a modal
                .pointerInput(entryId) {
                    awaitPointerEventScope {
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Final)
                            if (ev.type == PointerEventType.Scroll) {
                                ev.changes.forEach { it.consume() }
                            }
                        }
                    }
                }
                .focusGroup()
                .onPreviewKeyEvent { ev ->
                    if (isTop && ev.type == KeyEventType.KeyDown && (ev.key == Key.Escape || ev.key == Key.Back)) {
                        if (registry.activeTextEditDismiss?.invoke() == true) {
                            true
                        } else if (currentOnBackPressed?.invoke() == true) {
                            true
                        } else if (dismissible) {
                            currentOnDismiss()
                            true
                        } else {
                            true
                        }
                    } else {
                        false
                    }
                },
        ) {
            content()
        }
    }

    if (useRealAndroidDialog) {
        Dialog(
            onDismissRequest = {
                if (registry.activeTextEditDismiss?.invoke() == true) return@Dialog
                if (currentOnBackPressed?.invoke() == true) return@Dialog
                if (dismissible) currentOnDismiss()
            },
            properties = DialogProperties(
                dismissOnBackPress = dismissible,
                dismissOnClickOutside = dismissible && dismissOnClickOutside,
                usePlatformDefaultWidth = false,
            ),
        ) {
            trappedBody()
        }
    } else {
        trappedBody()
    }
}

/**
 * Helper effect for click-to-edit text inputs in TV mode:
 * registers [onExitEdit] with [LocalFocusTrapRegistry] while [isEditing] is true so pressing
 * Back / Escape ALWAYS exits text editing first (restoring focus to the input container)
 * instead of closing a modal or navigating away.
 */
@Composable
fun RegisterTvTextEditBackHandler(
    isEditing: Boolean,
    onExitEdit: () -> Unit,
) {
    val registry = LocalFocusTrapRegistry.current
    val currentExit by rememberUpdatedState(onExitEdit)
    DisposableEffect(isEditing, registry) {
        if (!isEditing) {
            onDispose { }
        } else {
            val handler: () -> Boolean = {
                currentExit()
                true
            }
            registry.activeTextEditDismiss = handler
            onDispose {
                if (registry.activeTextEditDismiss === handler) {
                    registry.activeTextEditDismiss = null
                }
            }
        }
    }
}

/**
 * Requests focus once after composition frame settles (with a brief retry for slow TV frames).
 */
@Composable
fun RequestInitialFocusEffect(
    focusRequester: FocusRequester,
    enabled: Boolean = true,
    key: Any? = Unit,
) {
    LaunchedEffect(focusRequester, enabled, key) {
        if (!enabled) return@LaunchedEffect
        runCatching { focusRequester.requestFocus() }
        delay(55L)
        runCatching { focusRequester.requestFocus() }
    }
}
