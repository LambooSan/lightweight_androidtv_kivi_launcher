package com.tvlauncher.tv.keys

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import com.tvlauncher.AppIdentifier
import com.tvlauncher.MainActivity
import com.tvlauncher.ShortcutHelper
import com.tvlauncher.tv.core.TvExecutor
import com.tvlauncher.tv.core.TvPlatforms
import com.tvlauncher.tv.ui.TvPanelActivity

/** Runs a bound action. Works from activities and from the accessibility service. */
object KeyActionRunner {

    fun run(context: Context, action: KeyAction) {
        val app = context.applicationContext
        when (action) {
            is KeyAction.LaunchApp -> launchApp(app, action.appId)
            KeyAction.OpenSources -> TvPanelActivity.open(app)
            is KeyAction.SwitchSource -> switchSource(app, action.inputId)
            KeyAction.LiveTv -> TvExecutor.load({ TvPlatforms.get(app).inputs?.liveTvIntent() }) { intent ->
                intent?.let { start(app, it) }
            }
            KeyAction.Home -> start(
                app,
                Intent(app, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            )
            KeyAction.DoNothing -> Unit
        }
    }

    private fun launchApp(context: Context, appId: String) {
        val decoded = AppIdentifier.decode(appId)
        val shortcutId = decoded.shortcutId
        if (shortcutId != null) {
            ShortcutHelper.launchShortcut(context, decoded.packageName, shortcutId)
            return
        }
        val pm = context.packageManager
        val intent = try {
            pm.getLeanbackLaunchIntentForPackage(decoded.packageName)
                ?: pm.getLaunchIntentForPackage(decoded.packageName)
        } catch (_: Exception) {
            null
        } ?: return
        start(context, intent)
    }

    /** Falls back to the source panel when the input is gone. */
    private fun switchSource(context: Context, inputId: String) {
        TvExecutor.load({
            val inputs = TvPlatforms.get(context).inputs
            inputs to inputs?.sources()?.firstOrNull { it.id == inputId }
        }) { (inputs, source) ->
            if (inputs == null) return@load
            if (source == null || !inputs.switchTo(context, source)) TvPanelActivity.open(context)
        }
    }

    private fun start(context: Context, intent: Intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }

    /** Main-thread scheduler for [KeyPressTracker]. */
    fun mainScheduler(): KeyPressTracker.Scheduler {
        val handler = Handler(Looper.getMainLooper())
        return object : KeyPressTracker.Scheduler {
            override fun schedule(delayMs: Long, task: () -> Unit): () -> Unit {
                val runnable = Runnable { task() }
                handler.postDelayed(runnable, delayMs)
                return { handler.removeCallbacks(runnable) }
            }
        }
    }

    /** Tracker backed by the stored bindings, running actions with [context]. */
    fun tracker(context: Context): KeyPressTracker {
        val app = context.applicationContext
        val store = object : KeyPressTracker.Bindings {
            override fun find(keyCode: Int, scanCode: Int, press: KeyBinding.Press) =
                KeyBindingStore.find(app, keyCode, scanCode, press)

            override fun hasBindingFor(keyCode: Int, scanCode: Int) =
                KeyBindingStore.hasBindingFor(app, keyCode, scanCode)
        }
        return KeyPressTracker(store, mainScheduler()) { action -> run(app, action) }
    }
}
