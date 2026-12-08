package com.tvlauncher.tv.core

import android.content.Context
import com.tvlauncher.tv.generic.GenericTvPlatform

/**
 * Entry point for TV features. The platform is built lazily on the TV thread;
 * any failure falls back to the generic platform so the launcher always starts.
 */
object TvPlatforms {
    @Volatile
    private var platform: TvPlatform? = null

    /** Makes binder calls on first use: call it from [TvExecutor]. */
    fun get(context: Context): TvPlatform {
        platform?.let { return it }
        synchronized(this) {
            platform?.let { return it }
            // No vendor platform yet: the Realtek picture/sound services are hidden
            // from regular apps by SELinux (docs/firmware/kivi-32FR55WU.md).
            val created = try {
                GenericTvPlatform.create(context.applicationContext)
            } catch (_: Exception) {
                GenericTvPlatform.empty()
            }
            platform = created
            return created
        }
    }

    /** Drops cached platform state and stops the TV thread; the next [get] rebuilds it. */
    fun release() {
        synchronized(this) {
            platform = null
        }
        TvExecutor.quit()
    }
}
