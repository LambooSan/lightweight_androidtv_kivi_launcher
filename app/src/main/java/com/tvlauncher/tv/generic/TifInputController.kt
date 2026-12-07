package com.tvlauncher.tv.generic

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.os.Build
import com.tvlauncher.tv.core.InputController
import com.tvlauncher.tv.core.TvExecutor
import com.tvlauncher.tv.core.TvSource
import com.tvlauncher.tv.core.TvSourceOrder
import java.io.Closeable

/**
 * Inputs through the public TV Input Framework. Switching opens a passthrough
 * channel URI in the system TV app, the standard way on API 21+.
 */
class TifInputController(
    private val context: Context,
    private val manager: TvInputManager
) : InputController {

    override fun sources(): List<TvSource> {
        val infos = try {
            manager.tvInputList
        } catch (_: Exception) {
            return emptyList()
        }
        return TvSourceOrder.sort(infos.mapNotNull { toSource(it) })
    }

    private fun toSource(info: TvInputInfo): TvSource? {
        // Child inputs (HDMI-CEC devices behind a port) would duplicate their parent port.
        if (info.parentId != null) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && info.isHidden(context)) return null
        return TvSource(
            id = info.id,
            type = TvSource.Type.fromTif(info.type),
            label = labelOf(info),
            signal = signalOf(info.id),
            isPassthrough = info.isPassthroughInput
        )
    }

    private fun labelOf(info: TvInputInfo): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            info.loadCustomLabel(context)?.toString()?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return info.loadLabel(context)?.toString()?.takeIf { it.isNotBlank() } ?: info.id
    }

    private fun signalOf(inputId: String): TvSource.Signal = try {
        when (manager.getInputState(inputId)) {
            TvInputManager.INPUT_STATE_CONNECTED -> TvSource.Signal.CONNECTED
            TvInputManager.INPUT_STATE_CONNECTED_STANDBY -> TvSource.Signal.STANDBY
            TvInputManager.INPUT_STATE_DISCONNECTED -> TvSource.Signal.DISCONNECTED
            else -> TvSource.Signal.UNKNOWN
        }
    } catch (_: Exception) {
        TvSource.Signal.UNKNOWN
    }

    override fun lastSourceId(): String? =
        prefs().getString(PREF_LAST_SOURCE, null)

    override fun switchTo(context: Context, source: TvSource): Boolean {
        // Tuner inputs have no passthrough channel; the TV app picks their last channel.
        val intent = if (source.isPassthrough) {
            passthroughIntent(context, source.id)
        } else {
            liveTvIntent()
        } ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            prefs().edit().putString(PREF_LAST_SOURCE, source.id).apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Prefers the system TV app: other apps may also accept channel URIs (on the
     * KIVI reference TV a "Save as" app does), and the chooser that Android shows
     * then never switches the input.
     */
    private fun passthroughIntent(context: Context, inputId: String): Intent? {
        val uri = TvContract.buildChannelUriForPassthroughInput(inputId)
        val pm = context.packageManager
        val liveTv = Intent(Intent.ACTION_VIEW, uri).setPackage(LIVE_TV_PACKAGE)
        if (liveTv.resolveActivity(pm) != null) return liveTv
        val any = Intent(Intent.ACTION_VIEW, uri)
        return if (any.resolveActivity(pm) != null) any else null
    }

    override fun liveTvIntent(): Intent? {
        val pm: PackageManager = context.packageManager
        return try {
            pm.getLeanbackLaunchIntentForPackage(LIVE_TV_PACKAGE)
                ?: pm.getLaunchIntentForPackage(LIVE_TV_PACKAGE)
                ?: liveTvMainActivityIntent(pm)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Some firmwares (KIVI 32FR55WU) disable the TV app's launcher entry
     * (com.android.tv.TvActivity). That entry only forwards to MainActivity with
     * "from_launcher", so do the same.
     */
    private fun liveTvMainActivityIntent(pm: PackageManager): Intent? {
        val intent = Intent()
            .setClassName(LIVE_TV_PACKAGE, "$LIVE_TV_PACKAGE.MainActivity")
            .putExtra("from_launcher", true)
        return if (intent.resolveActivity(pm) != null) intent else null
    }

    override fun observe(listener: (List<TvSource>) -> Unit): Closeable {
        val handler = TvExecutor.handler()
        val callback = object : TvInputManager.TvInputCallback() {
            override fun onInputStateChanged(inputId: String, state: Int) = publish()
            override fun onInputAdded(inputId: String) = publish()
            override fun onInputRemoved(inputId: String) = publish()
            override fun onInputUpdated(inputId: String) = publish()

            private fun publish() {
                val fresh = sources()
                TvExecutor.postToMain { listener(fresh) }
            }
        }
        try {
            manager.registerCallback(callback, handler)
        } catch (_: Exception) {
        }
        return Closeable {
            try {
                manager.unregisterCallback(callback)
            } catch (_: Exception) {
            }
        }
    }

    private fun prefs() = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        /** AOSP Live TV app; present on the reference KIVI firmware. */
        const val LIVE_TV_PACKAGE = "com.android.tv"
        private const val PREFS_NAME = "tv_settings"
        private const val PREF_LAST_SOURCE = "last_source_id"
    }
}
