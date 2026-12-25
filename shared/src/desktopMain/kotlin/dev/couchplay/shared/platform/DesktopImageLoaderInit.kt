package dev.couchplay.shared.platform

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.CachePolicy
import java.io.File

/**
 * Configures Coil 3 once at Desktop/macOS startup with a strict bounded LRU memory cache
 * and disk cache so navigating across tabs never accumulates unbounded decoded textures
 * in macOS unified memory, while tab revisits reload quickly from disk without refetching.
 */
fun configureDesktopImageLoader(cacheDir: File, isMacOs: Boolean) {
    val maxMemoryBytes = (if (isMacOs) 96L else 64L) * 1024L * 1024L
    val diskCacheDir = cacheDir.resolve("coil_cache")
    SingletonImageLoader.setSafe { context ->
        ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizeBytes(maxMemoryBytes)
                    .weakReferencesEnabled(isMacOs)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(diskCacheDir)
                    .maxSizeBytes(128L * 1024L * 1024L)
                    .build()
            }
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .networkCachePolicy(CachePolicy.ENABLED)
            .build()
    }
}

/**
 * Clears or trims decoded images from Coil's Desktop/macOS in-memory cache and drops
 * cached hero title bitmaps on tab switches, leaving Details screens, or memory pressure.
 */
fun clearDesktopImageMemoryCache(trimOnly: Boolean = false) {
    dev.couchplay.shared.ui.screens.clearPreparedHeroTitles()
    val cache = SingletonImageLoader.get(PlatformContext.INSTANCE).memoryCache ?: return
    if (trimOnly) {
        cache.trimToSize(cache.maxSize / 4)
    } else {
        cache.clear()
    }
}
