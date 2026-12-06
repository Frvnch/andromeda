package dev.couchplay.shared.platform

import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.allowHardware
import coil3.request.allowRgb565

/**
 * Configures Coil 3 once at Android TV startup for smooth 60 FPS browsing on Chromecast HD:
 * - Caps memory cache to 20% of RAM (prevents GC pauses during fast D-pad scrolling)
 * - Uses a 96 MB persistent disk cache (instant artwork loads across tabs & relaunches)
 * - Enables RGB_565 + hardware bitmaps (cuts Mali-G31 GPU memory bandwidth in half)
 */
fun configureAndroidTvImageLoader(context: Context) {
    val appCtx = context.applicationContext
    SingletonImageLoader.setSafe {
        ImageLoader.Builder(appCtx)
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
            .allowRgb565(true)
            .allowHardware(true)
            .build()
    }
}
