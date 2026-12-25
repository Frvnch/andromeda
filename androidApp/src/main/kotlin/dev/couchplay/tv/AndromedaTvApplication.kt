package dev.couchplay.tv

import android.app.Application
import android.content.ComponentCallbacks2
import dev.couchplay.shared.platform.clearAndroidTvImageOkHttpIdleConnections
import dev.couchplay.shared.platform.configureAndroidTvImageLoader
import dev.couchplay.shared.platform.trimAndroidTvImageMemory

/**
 * Lightweight Android TV [Application] class:
 * - Registers the bounded hardware-bitmap Coil 3 ImageLoader lazily (zero blocking disk/network I/O on cold start).
 * - Responds to OS memory-pressure signals cleanly without ever calling `System.gc()` (avoids zRAM thrashing).
 */
class AndromedaTvApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        configureAndroidTvImageLoader(this)
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
                level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> {
                trimAndroidTvImageMemory(this, trimAll = true)
                clearAndroidTvImageOkHttpIdleConnections()
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE -> {
                trimAndroidTvImageMemory(this, trimAll = false)
            }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        trimAndroidTvImageMemory(this, trimAll = true)
        clearAndroidTvImageOkHttpIdleConnections()
    }
}
