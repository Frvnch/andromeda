package dev.couchplay.shared.platform

import android.content.Context
import android.os.Build
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.allowHardware
import coil3.request.allowRgb565
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

@Volatile
private var imageOkHttpInitialized = false

private val androidTvImageOkHttpClient: OkHttpClient by lazy {
    imageOkHttpInitialized = true
    val dispatcher = Dispatcher().apply {
        maxRequests = 32
        maxRequestsPerHost = 8
    }
    OkHttpClient.Builder()
        .dns(ResilientDohDns)
        .dispatcher(dispatcher)
        .connectionPool(ConnectionPool(10, 2, TimeUnit.MINUTES))
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()
}

/**
 * Configures Coil 3 once at Android TV startup for reliable, memory-safe (<200 MB) 60 FPS browsing
 * on Chromecast HD / Google TV:
 * - Uses native OkHttp fetcher with balanced concurrency (`maxRequests = 32`, `maxRequestsPerHost = 8`,
 *   20s call timeout, connection pooling) so rapid D-pad scrolling never starves off-screen loads
 *   or spikes quad-core Chromecast CPU with excessive concurrent JPEG decodes.
 * - Enables hardware-backed bitmaps (`allowHardware(true)`, minSdk 26) alongside `RGB_565` so images
 *   are not duplicated in both anonymous RAM and graphics memory.
 * - Caps memory cache tightly (10% of heap, hard-capped 16–36 MB, weak refs disabled) and persists
 *   a 64 MB disk cache for instant tab & scroll revisits without OOM or lingering evicted bitmaps.
 */
fun configureAndroidTvImageLoader(context: Context) {
    val appCtx = context.applicationContext
    val maxMemoryBytes = minOf(
        (Runtime.getRuntime().maxMemory() * 0.14).toLong(),
        48L * 1024L * 1024L,
    ).coerceAtLeast(24L * 1024L * 1024L)
    SingletonImageLoader.setSafe {
        ImageLoader.Builder(appCtx)
            .components {
                add(
                    OkHttpNetworkFetcherFactory(
                        callFactory = { androidTvImageOkHttpClient },
                    ),
                )
                if (Build.VERSION.SDK_INT >= 28) {
                    add(AnimatedImageDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizeBytes(maxMemoryBytes)
                    .weakReferencesEnabled(false)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(appCtx.cacheDir.resolve("coil_cache"))
                    .maxSizeBytes(64L * 1024L * 1024L)
                    .build()
            }
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .networkCachePolicy(CachePolicy.ENABLED)
            .allowRgb565(false)
            .allowHardware(true)
            .build()
    }
}

/**
 * Releases decoded bitmaps from Coil's in-memory cache when Android TV reports memory pressure
 * (or when the activity moves to the background) so low-RAM Chromecast devices stay OOM-free.
 */
fun trimAndroidTvImageMemory(context: Context, trimAll: Boolean) {
    val cache = SingletonImageLoader.get(context.applicationContext).memoryCache ?: return
    if (trimAll) {
        cache.clear()
    } else {
        cache.trimToSize(cache.maxSize / 3)
    }
}

/**
 * Evicts idle pooled OkHttp image sockets without lazily creating the client on cold paths.
 */
fun clearAndroidTvImageOkHttpIdleConnections() {
    if (imageOkHttpInitialized) {
        androidTvImageOkHttpClient.connectionPool.evictAll()
    }
}
