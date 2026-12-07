package dev.couchplay.shared.platform

import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.allowHardware
import coil3.request.allowRgb565
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

private val androidTvImageOkHttpClient: OkHttpClient by lazy {
    val dispatcher = Dispatcher().apply {
        maxRequests = 64
        maxRequestsPerHost = 16
    }
    OkHttpClient.Builder()
        .dns(ResilientDohDns)
        .dispatcher(dispatcher)
        .connectionPool(ConnectionPool(16, 2, TimeUnit.MINUTES))
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()
}

/**
 * Configures Coil 3 once at Android TV startup for reliable, smooth 60 FPS browsing on Chromecast HD:
 * - Uses native OkHttp fetcher with tuned concurrency (`maxRequestsPerHost = 16`, 20s call timeout,
 *   connection pooling) instead of the bare default Ktor3/OkHttp client (`maxRequestsPerHost = 5`)
 *   so scrolling down rows or sideways across carousels never stalls or starves off-screen image loads.
 * - Disables `HARDWARE` bitmaps (`allowHardware(false)`) while keeping `RGB_565` (`allowRgb565(true)`)
 *   to halve Mali-G31 decoded bitmap memory without exhausting Chromecast gralloc/hardware-bitmap slots.
 * - Caps memory cache to 20% of RAM and persists a 96 MB disk cache for instant tab & scroll revisits.
 */
fun configureAndroidTvImageLoader(context: Context) {
    val appCtx = context.applicationContext
    SingletonImageLoader.setSafe {
        ImageLoader.Builder(appCtx)
            .components {
                add(
                    OkHttpNetworkFetcherFactory(
                        callFactory = { androidTvImageOkHttpClient },
                    ),
                )
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(appCtx, 0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(appCtx.cacheDir.resolve("coil_cache"))
                    .maxSizeBytes(96L * 1024L * 1024L)
                    .build()
            }
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .networkCachePolicy(CachePolicy.ENABLED)
            .allowRgb565(true)
            .allowHardware(false)
            .build()
    }
}
