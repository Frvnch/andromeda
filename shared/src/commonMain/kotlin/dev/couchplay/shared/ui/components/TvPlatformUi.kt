package dev.couchplay.shared.ui.components

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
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
import kotlinx.coroutines.delay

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
 * TV overscan-safe margin helpers so cards, titles, and controls stay cleanly inside
 * Chromecast / Android TV 5% safe zones without affecting Mac Desktop margins.
 */
object TvSafeSpacing {
    fun horizontalMargin(isTv: Boolean, desktopDefault: Dp = 44.dp): Dp =
        if (isTv) 48.dp else desktopDefault

    fun topBarHorizontalPadding(isTv: Boolean, topStartInset: Dp = 0.dp): Pair<Dp, Dp> {
        val start = when {
            topStartInset > 0.dp -> topStartInset + 18.dp
            isTv -> 44.dp
            else -> 32.dp
        }
        val end = if (isTv) 44.dp else 32.dp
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
 * Snappy, oscillation-free TV pivot [BringIntoViewSpec] for Chromecast / Android TV D-pad scrolling.
 * Uses immediate `snap()` alignment so rapid D-pad presses never queue multi-second scroll
 * animation lag on Mali-G31 / Chromecast HD.
 *
 * Guarantees a mathematically non-empty fixed-point deadband `[minOffset, maxOffset]` for every
 * `(size, containerSize)` pair so focusing tall cards inside a shorter viewport (such as Library ->
 * Favorites' `LazyVerticalGrid` below the stats/filter header) always converges in a single step
 * with zero up/down bounce loop.
 */
@OptIn(ExperimentalFoundationApi::class)
object TvPivotBringIntoViewSpec : BringIntoViewSpec {
    override val scrollAnimationSpec: AnimationSpec<Float> = snap()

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

private val TmdbSizeRegex = Regex("""(https?://image\.tmdb\.org/t/p/)(original|w\d+)(/)""")

/**
 * Rewrites oversized TMDB CDN image URLs (`original`, `w1280`) to appropriately sized variants
 * for Chromecast HD (`w342` for poster cards, `w500` for 16:9 cards, `w780` for hero/backdrops)
 * so Android TV never downloads or decodes multi-megabyte 4K bitmaps during D-pad scrolling.
 */
internal fun optimizeTmdbUrlForTv(url: String, tvWidthPx: Int): String {
    if (!url.contains("image.tmdb.org/t/p/")) return url
    if (tvWidthPx > 1280) return TmdbSizeRegex.replace(url) { "${it.groupValues[1]}original/" }
    val targetBucket = when {
        tvWidthPx <= 200 -> "w185"
        tvWidthPx <= 360 -> "w342"
        tvWidthPx <= 540 -> "w500"
        tvWidthPx <= 1080 -> "w780"
        else -> "w1280"
    }
    return TmdbSizeRegex.replace(url) { match ->
        val current = match.groupValues[2]
        // Never upscale a smaller variant (e.g., keep w185/w300 as-is)
        val currentPx = current.removePrefix("w").toIntOrNull()
        val targetPx = targetBucket.removePrefix("w").toIntOrNull() ?: 780
        if (currentPx != null && currentPx <= targetPx) {
            match.value
        } else {
            "${match.groupValues[1]}$targetBucket${match.groupValues[3]}"
        }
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
    val resolvedUrl = if (isTv) optimizeTmdbUrlForTv(url, tvWidthPx) else url
    val builder = ImageRequest.Builder(platformContext)
        .data(resolvedUrl)
        .memoryCachePolicy(CachePolicy.ENABLED)
        .diskCachePolicy(CachePolicy.ENABLED)
        .networkCachePolicy(CachePolicy.ENABLED)
    if (isTv) {
        if (tvWidthPx > 1280) {
            dev.couchplay.shared.platform.configureBackdropColor(builder)
            // Separate full-screen decodes from the low-resolution card even
            // when the provider uses the same URL for every requested size.
            builder.memoryCacheKey("backdrop:${tvWidthPx}x${tvHeightPx}:$resolvedUrl")
        }
        builder.size(tvWidthPx, tvHeightPx).precision(Precision.INEXACT)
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
 * In TV mode, builds a CDN-downsampled and size-constrained [ImageRequest] so Chromecast HD
 * never downloads or decodes full 1080p/4K bitmaps for cards. On Mac Desktop, returns the raw URL unchanged.
 */
@Composable
fun rememberOptimizedImageModel(
    url: String?,
    tvWidthPx: Int,
    tvHeightPx: Int,
): Any? {
    if (url.isNullOrBlank()) return null
    val isTv = LocalIsTvDevice.current
    if (!isTv) return url
    val platformContext = LocalPlatformContext.current
    return remember(url, tvWidthPx, tvHeightPx, platformContext) {
        buildOptimizedImageRequest(
            platformContext = platformContext,
            url = url,
            tvWidthPx = tvWidthPx,
            tvHeightPx = tvHeightPx,
            isTv = true,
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
    val painter = rememberAsyncImagePainter(model = model)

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
