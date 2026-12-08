package com.tvlauncher.tv.core

import android.content.Context
import android.content.Intent
import java.io.Closeable

interface InputController {
    /** Lists visible inputs. Makes binder calls: run it on [TvExecutor]. */
    fun sources(): List<TvSource>

    /** The input last opened from this launcher. The TV does not report the live one. */
    fun lastSourceId(): String?

    /** Opens [source] in the TV app. Returns false when nothing can show it. */
    fun switchTo(context: Context, source: TvSource): Boolean

    /** Intent for the system TV app, or null when it is not installed. */
    fun liveTvIntent(): Intent?

    /**
     * Calls [listener] on the main thread with a fresh list whenever inputs are
     * added, removed or change signal state. Close the result to stop listening.
     */
    fun observe(listener: (List<TvSource>) -> Unit): Closeable
}
