package dev.couchplay.shared.ui.components

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.compose.rememberAsyncImagePainter
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Precision
import dev.couchplay.shared.model.TmdbImageUrls
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Runtime target platform for Andromeda's shared UI layer.
 * - [TV]: Android TV / Chromecast with Google TV (or simulated TV mode on Desktop via `--mode=tv` / `?mode=tv`).
 * - [DESKTOP]: macOS desktop window with trackpad/mouse hover & fluid scroll gestures.
 * - [MOBILE]: Touch-first mobile form factor.
 */
enum class AppPlatform {
    TV,
    DESKTOP,
    MOBILE,
}

data class PlatformConfig(
    val platform: AppPlatform = AppPlatform.DESKTOP,
    val isSimulatedTvOnDesktop: Boolean = false,
) {
    val isTV: Boolean get() = platform == AppPlatform.TV
    val isDesktop: Boolean get() = platform == AppPlatform.DESKTOP
    val isMobile: Boolean get() = platform == AppPlatform.MOBILE

    companion object {
        /**
         * Parses CLI arguments, query-style flags (`?mode=tv`), JVM properties, or env vars
         * to determine whether simulated TV mode should be enabled on Desktop.
         */
        fun resolveDesktopPlatform(
            args: Array<String> = emptyArray(),
            modeProperty: String? = null,
            modeEnv: String? = null,
        ): PlatformConfig {
            val fromArgs = args.any { raw ->
                val clean = raw.trim().lowercase()
                clean == "--mode=tv" ||
                    clean == "?mode=tv" ||
                    clean == "mode=tv" ||
                    clean == "--tv" ||
                    clean.contains("?mode=tv") ||
                    clean.contains("&mode=tv")
            }
            val fromProp = modeProperty?.trim()?.equals("tv", ignoreCase = true) == true
            val fromEnv = modeEnv?.trim()?.equals("tv", ignoreCase = true) == true
            val simulatedTv = fromArgs || fromProp || fromEnv
            return if (simulatedTv) {
                PlatformConfig(platform = AppPlatform.TV, isSimulatedTvOnDesktop = true)
            } else {
                PlatformConfig(platform = AppPlatform.DESKTOP, isSimulatedTvOnDesktop = false)
            }
        }
    }
}

val LocalPlatformConfig = staticCompositionLocalOf { PlatformConfig(AppPlatform.DESKTOP) }

/**
 * True when running in TV mode (Android TV / Chromecast OR Desktop dev `?mode=tv` toggle).
 * Drives D-pad spatial navigation, TV overscan spacing, unmistakable focus rings,
 * click-to-edit text inputs, and Mali-G31 / Chromecast 60fps GPU optimizations.
 */
val LocalIsTvDevice = staticCompositionLocalOf { false }

/**
 * True when Reduced Animations / Performance Profile is active.
 * Defaults ON for Android TV / Chromecast (`isTV`) and OFF for Mac Desktop,
 * and can be toggled live in Settings > General.
 */
val LocalReduceAnimations = staticCompositionLocalOf { false }

/**
 * True when the application window is visible, active, and not minimized/occluded.
 * Defaults `true` so Android TV and headless previews keep normal behavior.
 */
val LocalAppWindowActive = androidx.compose.runtime.compositionLocalOf { true }

/**
 * TV overscan-safe margin helpers so cards, titles, and controls stay cleanly inside
 * Chromecast / Android TV 5% safe zones without affecting Mac Desktop margins.
 */
object TvSafeSpacing {
    fun horizontalMargin(isTv: Boolean, desktopDefault: Dp = 44.dp): Dp =
        if (isTv) 48.dp else desktopDefault

    fun topBarHorizontalPadding(isTv: Boolean, topStartInset: Dp = 0.dp): Pair<Dp, Dp> {
        val start = when {
            topStartInset > 0.dp -> topStartInset + 18.dp
            isTv -> 48.dp
            else -> 32.dp
        }
        val end = if (isTv) 48.dp else 32.dp
        return start to end
    }
}

/**
 * Deterministic TV navigation coordinator bridging [TopNavBar] and active tab screens:
 * - [requestTopNavFocus]: pressing Up from the top-most content zone or Back inside content
 *   immediately reveals TopNavBar and focuses the active tab (never trapped below the top bar).
 * - [firstContentFocusRequester]: pressing Down from TopNavBar deterministically focuses the
 *   active tab's first content control/card (zero dead Down presses on fresh tabs).
 * - [onScrolledToTop]: synchronizes TopNavScrollState when a LazyList/Grid reaches index 0.
 */
class TvBrowseNavCoordinator {
    var requestTopNavFocus: (() -> Boolean)? = null
    var firstContentFocusRequester: FocusRequester? = null
    var onScrolledToTop: (() -> Unit)? = null
    var onScrolledBelowTop: (() -> Unit)? = null
    var onScrollToTop: (() -> Unit)? = null
    private val carouselResetHandlers = LinkedHashSet<() -> Unit>()

    fun registerCarouselReset(handler: () -> Unit): () -> Unit {
        carouselResetHandlers.add(handler)
        return { carouselResetHandlers.remove(handler) }
    }

    fun resetCarouselsToStart() {
        carouselResetHandlers.toList().forEach { runCatching { it.invoke() } }
    }

    fun scrollToTop() {
        onScrollToTop?.invoke()
    }

    fun focusTopNav(): Boolean {
        onScrollToTop?.invoke()
        resetCarouselsToStart()
        return requestTopNavFocus?.invoke() == true
    }

    fun focusFirstContent(): Boolean {
        resetCarouselsToStart()
        val target = firstContentFocusRequester ?: return false
        return runCatching {
            target.requestFocus()
            true
        }.getOrDefault(false)
    }
}

val LocalTvBrowseNavCoordinator = staticCompositionLocalOf { TvBrowseNavCoordinator() }

/**
 * Holds the exact [FocusRequester] of the button/card (Hero Play, Details Play, Continue Watching,
 * Episode row, etc.) that triggered playback so cancelling the loading overlay restores focus
 * directly back to that exact control.
 */
class PlaybackReturnFocusHolder {
    var requester: FocusRequester? = null
}

val LocalPlaybackReturnFocus = staticCompositionLocalOf { PlaybackReturnFocusHolder() }

/**
 * TV pivot [BringIntoViewSpec] for Chromecast / Android TV D-pad scrolling.
 *
 * Guarantees a mathematically non-empty fixed-point deadband `[minOffset, maxOffset]` for every
 * `(size, containerSize)` pair so focusing tall cards inside a shorter viewport (such as Library ->
 * Favorites' `LazyVerticalGrid` below the stats/filter header) always converges in a single step
 * with zero up/down bounce loop.
 */
@OptIn(ExperimentalFoundationApi::class)
object TvPivotBringIntoViewSpec : BringIntoViewSpec {
    // Smooth retargetable spring for repeated D-pad presses (both Low Animation ON and OFF).
    override val scrollAnimationSpec: AnimationSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 1100f,
        visibilityThreshold = 1f,
    )

    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float,
    ): Float {
        if (containerSize <= 0f || size <= 0f) return 0f
        // If item is larger than or equal to the container (e.g. Hero banner), align its top cleanly to 0
        if (size >= containerSize) {
            return if (kotlin.math.abs(offset) <= 1f) 0f else offset
        }

        val availableSlack = containerSize - size
        val desiredLeading = (containerSize * 0.22f).coerceIn(48f, 180f)
        val desiredTrailing = (containerSize * 0.14f).coerceIn(48f, 140f)

        val minOffset: Float
        val maxOffset: Float
        if (desiredLeading + desiredTrailing > availableSlack) {
            // Card fills most of the viewport: center it cleanly so leading and trailing bounds coincide
            // and never push each other into an infinite oscillation loop.
            val centered = availableSlack * 0.5f
            minOffset = centered
            maxOffset = centered
        } else {
            minOffset = desiredLeading
            maxOffset = availableSlack - desiredTrailing
        }

        return when {
            offset < minOffset - 1f -> offset - minOffset
            offset > maxOffset + 1f -> offset - maxOffset
            else -> 0f
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
internal fun tvBringIntoViewSpec(@Suppress("UNUSED_PARAMETER") smoothScroll: Boolean): BringIntoViewSpec =
    TvPivotBringIntoViewSpec

/**
 * TV vertical [BringIntoViewSpec] that prevents vertical screen shifts when moving focus
 * horizontally across elements that are already fully visible at the top of the screen
 * (e.g., Home hero Play/Trailer/Details, Details hero action bar, top rows of grids).
 * Once scrolled or when a lower item extends off-screen, delegates to [TvPivotBringIntoViewSpec].
 */
@OptIn(ExperimentalFoundationApi::class)
internal class TopLockedTvBringIntoViewSpec(
    private val isAtTop: () -> Boolean,
    private val lockAllVisible: () -> Boolean = { false },
    private val pivot: BringIntoViewSpec = TvPivotBringIntoViewSpec,
) : BringIntoViewSpec {
    override val scrollAnimationSpec: AnimationSpec<Float> = pivot.scrollAnimationSpec

    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float,
    ): Float {
        if (containerSize <= 0f || size <= 0f) return 0f
        if (lockAllVisible()) return 0f
        if (isAtTop() && offset >= 0f && offset + size <= containerSize) return 0f
        return pivot.calculateScrollDistance(offset, size, containerSize)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberTopLockedTvBringIntoViewSpec(
    isAtTop: () -> Boolean,
    lockAllVisible: () -> Boolean = { false },
): BringIntoViewSpec {
    val isTv = LocalIsTvDevice.current
    val fallback = LocalBringIntoViewSpec.current
    val currentIsAtTop by rememberUpdatedState(isAtTop)
    val currentLockAll by rememberUpdatedState(lockAllVisible)
    return if (isTv) {
        val pivot = tvBringIntoViewSpec(LocalReduceAnimations.current)
        remember(pivot) {
            TopLockedTvBringIntoViewSpec(
                isAtTop = { currentIsAtTop() },
                lockAllVisible = { currentLockAll() },
                pivot = pivot,
            )
        }
    } else {
        fallback
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProvideTopLockedTvBringIntoViewSpec(
    isAtTop: () -> Boolean,
    lockAllVisible: () -> Boolean = { false },
    content: @Composable () -> Unit,
) {
    val spec = rememberTopLockedTvBringIntoViewSpec(isAtTop = isAtTop, lockAllVisible = lockAllVisible)
    androidx.compose.runtime.CompositionLocalProvider(
        LocalBringIntoViewSpec provides spec,
        content = content,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProvideTvPivotRowBringIntoViewSpec(content: @Composable () -> Unit) {
    val spec = if (LocalIsTvDevice.current) {
        tvBringIntoViewSpec(LocalReduceAnimations.current)
    } else {
        LocalBringIntoViewSpec.current
    }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalBringIntoViewSpec provides spec,
        content = content,
    )
}

/**
 * Unified modal / overlay wrapper backed by [FocusTrappedOverlay].
 * Traps D-pad & keyboard focus inside the overlay on BOTH Android TV and Desktop,
 * blocks background page scrolling/interaction, and restores focus on close.
 */
@Composable
fun TvDialogWrapper(
    onDismissRequest: () -> Unit,
    overlayId: String = "dialog",
    dismissible: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    returnFocusRequester: FocusRequester? = null,
    shouldRestoreFocus: () -> Boolean = { true },
    content: @Composable () -> Unit,
) {
    FocusTrappedOverlay(
        overlayId = overlayId,
        onDismissRequest = onDismissRequest,
        dismissible = dismissible,
        dismissOnClickOutside = dismissOnClickOutside,
        returnFocusRequester = returnFocusRequester,
        shouldRestoreFocus = shouldRestoreFocus,
        content = content,
    )
}

/**
 * Reliably lands initial focus inside a newly opened modal/overlay (both Android TV and Desktop),
 * retrying once after layout/window focus settles so the first interactive element is immediately active.
 */
@Composable
fun TvModalFocusEffect(focusRequester: FocusRequester, key: Any? = Unit) {
    LaunchedEffect(focusRequester, key) {
        runCatching { focusRequester.requestFocus() }
        delay(60L)
        runCatching { focusRequester.requestFocus() }
    }
}

/**
 * Rewrites oversized TMDB CDN image URLs (`original`, `w1280`) to appropriately sized variants
 * (`w342` for poster cards, `w500` for 16:9/episode stills, `w780`/`w1280` max for hero/backdrops)
 * so neither TV nor macOS Desktop ever downloads or decodes multi-megabyte 4K `original` bitmaps.
 */
internal fun optimizeTmdbUrlForTv(url: String, tvWidthPx: Int): String =
    TmdbImageUrls.capTmdbUrl(url, tvWidthPx)

/**
 * Clears or trims decoded bitmaps from Coil's in-memory cache (called on tab switches,
 * leaving Details screens, or macOS memory pressure warnings).
 */
fun clearImageMemoryCache(platformContext: PlatformContext, trimOnly: Boolean = false) {
    val cache = SingletonImageLoader.get(platformContext).memoryCache ?: return
    if (trimOnly) {
        cache.trimToSize(cache.maxSize / 4)
    } else {
        cache.clear()
    }
}

/**
 * Builds the exact [ImageRequest] used by [rememberOptimizedImageModel] so background preloading
 * populates the exact same Coil memory cache entry (URL + target size + precision).
 */
fun buildOptimizedImageRequest(
    platformContext: PlatformContext,
    url: String,
    tvWidthPx: Int,
    tvHeightPx: Int,
    isTv: Boolean,
): ImageRequest {
    val resolvedUrl = if (tvWidthPx > 1280) {
        TmdbImageUrls.resolveHeroBackdropUrl(url, tvWidthPx)
    } else {
        TmdbImageUrls.capTmdbUrl(url, tvWidthPx)
    }
    val builder = ImageRequest.Builder(platformContext)
        .data(resolvedUrl)
        .memoryCachePolicy(CachePolicy.ENABLED)
        .diskCachePolicy(CachePolicy.ENABLED)
        .networkCachePolicy(CachePolicy.ENABLED)
    if (isTv) {
        val cappedW = tvWidthPx.coerceAtMost(1920)
        val cappedH = tvHeightPx.coerceAtMost(1080)
        if (cappedW > 1280) {
            dev.couchplay.shared.platform.configureBackdropColor(builder)
            // Separate full-screen decodes from the low-resolution card even
            // when the provider uses the same URL for every requested size.
            builder.memoryCacheKey("backdrop:${cappedW}x${cappedH}:$resolvedUrl")
        }
        builder.size(cappedW, cappedH).precision(Precision.INEXACT)
    } else if (tvWidthPx > 1280) {
        // Full-screen Home & Details hero backdrops stay crisp on Retina macOS (2560x1440)
        // and Full HD desktop (1920x1080) without affecting card/poster decodes.
        val cappedW = tvWidthPx.coerceAtMost(2560)
        val cappedH = tvHeightPx.coerceAtMost(1440)
        builder.memoryCacheKey("backdrop:${cappedW}x${cappedH}:$resolvedUrl")
        builder.size(cappedW, cappedH).precision(Precision.INEXACT)
    } else {
        // Bound Desktop/macOS decoded textures to Retina 2x display dimensions
        // so oversized textures are never retained in unified memory.
        val maxW = when {
            tvWidthPx <= 200 -> 200
            tvWidthPx <= 300 -> 300
            tvWidthPx <= 360 -> 360
            tvWidthPx <= 540 -> 540
            tvWidthPx <= 1080 -> 780
            else -> 1280
        }
        val scale = if (tvWidthPx > 0) (maxW.toFloat() / tvWidthPx.toFloat()).coerceAtMost(1.35f) else 1f
        val decodeW = (tvWidthPx * scale).toInt().coerceIn(64, maxW)
        val decodeH = (tvHeightPx * scale).toInt().coerceIn(64, maxW)
        builder.size(decodeW, decodeH).precision(Precision.INEXACT)
    }
    return builder.build()
}

/**
 * Preloads and decodes an image into Coil's memory cache off the main thread.
 * Returns true if the image decoded cleanly, false on error/missing URL (never throws).
 */
suspend fun preloadOptimizedImage(
    platformContext: PlatformContext,
    url: String?,
    tvWidthPx: Int,
    tvHeightPx: Int,
    isTv: Boolean,
): Boolean {
    if (url.isNullOrBlank()) return false
    return runCatching {
        val req = buildOptimizedImageRequest(platformContext, url, tvWidthPx, tvHeightPx, isTv)
        SingletonImageLoader.get(platformContext).execute(req) is SuccessResult
    }.getOrDefault(false)
}

/**
 * Builds a CDN-downsampled and size-constrained [ImageRequest] so neither Chromecast HD
 * nor macOS Desktop downloads or decodes full 4K/`original` bitmaps for cards.
 */
@Composable
fun rememberOptimizedImageModel(
    url: String?,
    tvWidthPx: Int,
    tvHeightPx: Int,
): Any? {
    if (url.isNullOrBlank()) return null
    val isTv = LocalIsTvDevice.current
    val platformContext = LocalPlatformContext.current
    return remember(url, tvWidthPx, tvHeightPx, isTv, platformContext) {
        buildOptimizedImageRequest(
            platformContext = platformContext,
            url = url,
            tvWidthPx = tvWidthPx,
            tvHeightPx = tvHeightPx,
            isTv = isTv,
        )
    }
}

/**
 * Lazy-list / TV-resilient card thumbnail image:
 * - Downsamples TMDB URLs (`w342` / `w500`) and constrains decoded dimensions in TV mode.
 * - Restarts any Coil 3.0.4 painter left `Empty` after LazyRow/LazyColumn/LazyVerticalGrid
 *   prefetch cancellation (#3379) so cards revealed by scrolling always load cleanly.
 * - Automatically retries once on transient network/socket error before invoking [onFinalError].
 */
@Composable
fun ResilientCardImage(
    url: String,
    contentDescription: String?,
    tvWidthPx: Int,
    tvHeightPx: Int,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    onFinalError: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val currentOnFinalError by rememberUpdatedState(onFinalError)
    val model = rememberOptimizedImageModel(url, tvWidthPx = tvWidthPx, tvHeightPx = tvHeightPx)
    val painter = rememberAsyncImagePainter(model = model, filterQuality = FilterQuality.Medium)

    // Observe painter state strictly inside a single coroutine without collectAsState() so
    // Empty -> Loading -> Success transitions never trigger Compose recompositions on TV cards.
    LaunchedEffect(model, painter) {
        withFrameNanos { }
        if (painter.state.value is AsyncImagePainter.State.Empty) {
            painter.restart()
        }
        var retryCount = 0
        var reportedFinalError = false
        var checkedDelayedEmpty = false
        painter.state.collect { state ->
            when (state) {
                is AsyncImagePainter.State.Empty -> {
                    if (!checkedDelayedEmpty) {
                        checkedDelayedEmpty = true
                        delay(150L)
                        if (painter.state.value is AsyncImagePainter.State.Empty) {
                            painter.restart()
                        }
                    }
                }
                is AsyncImagePainter.State.Error -> {
                    if (retryCount < 1) {
                        retryCount++
                        delay(350L)
                        painter.restart()
                    } else if (!reportedFinalError) {
                        reportedFinalError = true
                        currentOnFinalError()
                    }
                }
                else -> Unit
            }
        }
    }

    Image(
        painter = painter,
        contentDescription = contentDescription,
        contentScale = contentScale,
        alignment = alignment,
        modifier = modifier,
    )
}

/**
 * Preserves the active column when pressing D-pad Up/Down inside any [androidx.compose.foundation.lazy.grid.LazyVerticalGrid]
 * on Android TV / simulated TV mode.
 *
 * Works around Jetpack Compose's LazyVerticalGrid BeyondBounds focus bug (#363984115 / #385774015),
 * where pressing Down toward an offscreen row composes only column 0 of that row and jumps focus
 * back to the far-left card instead of moving straight down.
 */
class TvGridColumnNavigator(
    private val gridState: LazyGridState,
    private val scope: CoroutineScope,
) {
    private val requesters = HashMap<Int, FocusRequester>()
    private var pendingScrollJob: Job? = null

    fun register(gridIndex: Int, requester: FocusRequester) {
        requesters[gridIndex] = requester
    }

    fun unregister(gridIndex: Int, requester: FocusRequester) {
        if (requesters[gridIndex] === requester) {
            requesters.remove(gridIndex)
        }
    }

    fun handleVerticalKey(
        gridIndex: Int,
        firstCardGridIndex: Int,
        cardCount: Int,
        down: Boolean,
    ): Boolean {
        val layoutInfo = gridState.layoutInfo
        val visible = layoutInfo.visibleItemsInfo
        val current = visible.firstOrNull { it.index == gridIndex } ?: return false
        val columns = visible
            .filter { it.index >= firstCardGridIndex && it.index < firstCardGridIndex + cardCount }
            .maxOfOrNull { it.column + 1 }
            ?: return false
        if (columns <= 1) return false

        val lastCardGridIndex = firstCardGridIndex + cardCount - 1
        val targetRow = current.row + if (down) 1 else -1

        // 1. If the target row is already composed & visible, focus the exact same column directly.
        val visibleInTargetRow = visible.filter {
            it.row == targetRow && it.index in firstCardGridIndex..lastCardGridIndex
        }
        if (visibleInTargetRow.isNotEmpty()) {
            val target = visibleInTargetRow.firstOrNull { it.column == current.column }
                ?: visibleInTargetRow.minByOrNull { abs(it.column - current.column) }
                ?: return false
            val req = requesters[target.index] ?: return false
            pendingScrollJob?.cancel()
            return runCatching { req.requestFocus(); true }.getOrDefault(false)
        }

        // 2. Target row is offscreen: compute the exact target index in the same column,
        //    scroll by one row so the entire target row composes, then focus it cleanly.
        val targetIndex = if (down) {
            val nextRowStart = gridIndex + (columns - current.column)
            if (nextRowStart > lastCardGridIndex) return false
            (gridIndex + columns).coerceAtMost(lastCardGridIndex)
        } else {
            val candidate = gridIndex - columns
            if (candidate < firstCardGridIndex) return false
            candidate
        }

        val stepPx = (current.size.height + layoutInfo.mainAxisItemSpacing).coerceAtLeast(1).toFloat()
        val deltaPx = if (down) stepPx else -stepPx

        pendingScrollJob?.cancel()
        pendingScrollJob = scope.launch {
            gridState.scrollBy(deltaPx)
            withFrameNanos { }
            val focusedNow = requesters[targetIndex]?.let { req ->
                runCatching { req.requestFocus(); true }.getOrDefault(false)
            } ?: false
            if (!focusedNow) {
                gridState.scrollToItem(targetIndex)
                withFrameNanos { }
                requesters[targetIndex]?.let { req ->
                    runCatching { req.requestFocus() }
                }
            }
        }
        return true
    }
}

@Composable
fun rememberTvGridColumnNavigator(gridState: LazyGridState): TvGridColumnNavigator {
    val scope = rememberCoroutineScope()
    return remember(gridState, scope) { TvGridColumnNavigator(gridState, scope) }
}

@Composable
fun rememberTvGridItemFocusRequester(
    navigator: TvGridColumnNavigator,
    gridIndex: Int,
    externalRequester: FocusRequester? = null,
): FocusRequester {
    val requester = externalRequester ?: remember(gridIndex) { FocusRequester() }
    DisposableEffect(navigator, gridIndex, requester) {
        navigator.register(gridIndex, requester)
        onDispose { navigator.unregister(gridIndex, requester) }
    }
    return requester
}

fun Modifier.tvGridColumnVerticalNav(
    enabled: Boolean,
    navigator: TvGridColumnNavigator,
    gridIndex: Int,
    firstCardGridIndex: Int = 0,
    cardCount: Int,
): Modifier {
    if (!enabled) return this
    return onPreviewKeyEvent { ev ->
        if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        when (ev.key) {
            Key.DirectionDown -> navigator.handleVerticalKey(
                gridIndex = gridIndex,
                firstCardGridIndex = firstCardGridIndex,
                cardCount = cardCount,
                down = true,
            )
            Key.DirectionUp -> navigator.handleVerticalKey(
                gridIndex = gridIndex,
                firstCardGridIndex = firstCardGridIndex,
                cardCount = cardCount,
                down = false,
            )
            else -> false
        }
    }
}
