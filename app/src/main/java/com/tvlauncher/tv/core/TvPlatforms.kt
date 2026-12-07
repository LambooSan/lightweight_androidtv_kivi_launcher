package com.tvlauncher.tv.core

import android.content.Context
import com.tvlauncher.tv.generic.GenericTvPlatform
import com.tvlauncher.tv.kivi.KiviTvPlatform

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
            val appContext = context.applicationContext
            val created: TvPlatform = try {
                val generic = GenericTvPlatform.create(appContext)
                KiviTvPlatform.probe(appContext, generic) ?: generic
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
