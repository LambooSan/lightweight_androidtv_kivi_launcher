package com.tvlauncher.tv.core

import android.os.Handler
import android.os.HandlerThread
import android.os.Looper

/**
 * Single background thread for every TV hardware call, so binder calls never
 * run on the UI thread. Started on first use, stopped by [quit].
 */
object TvExecutor {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var thread: HandlerThread? = null
    private var handler: Handler? = null

    @Synchronized
    fun handler(): Handler {
        handler?.let { return it }
        val newThread = HandlerThread("tv-io").also { it.start() }
        thread = newThread
        return Handler(newThread.looper).also { handler = it }
    }

    /** Runs [task] on the TV thread and hands its result to [onResult] on the main thread. */
    fun <T> load(task: () -> T, onResult: (T) -> Unit) {
        handler().post {
            val result = try {
                task()
            } catch (_: Exception) {
                return@post
            }
            mainHandler.post { onResult(result) }
        }
    }

    fun postToMain(task: () -> Unit) {
        mainHandler.post(task)
    }

    @Synchronized
    fun quit() {
        thread?.quitSafely()
        thread = null
        handler = null
    }
}
