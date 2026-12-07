package com.tvlauncher.tv.kivi

import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import com.tvlauncher.tv.core.InputController
import com.tvlauncher.tv.core.TvPlatform
import com.tvlauncher.tv.core.TvPlatformProbe
import com.tvlauncher.tv.generic.GenericTvPlatform
import com.tvlauncher.tv.generic.TifInputController

/**
 * KIVI (Realtek + Hikeen firmware). Inputs work through the standard TV Input
 * Framework; picture and sound stay in the firmware's TV app, because its
 * Realtek services are hidden from regular apps by SELinux
 * (docs/firmware/kivi-32FR55WU.md).
 */
class KiviTvPlatform private constructor(
    override val inputs: InputController?,
    override val tvMenuIntent: Intent?
) : TvPlatform {

    override val id: String = "kivi"

    companion object {
        private const val LIVE_TV_MAIN_ACTIVITY = "com.android.tv.MainActivity"

        /** Returns null when this is not a KIVI firmware. */
        fun probe(context: Context, generic: GenericTvPlatform): KiviTvPlatform? {
            if (!TvPlatformProbe.isRealtekBoard() || !TvPlatformProbe.hasKiviPackages(context)) return null
            return KiviTvPlatform(generic.inputs, tvMenuIntent(context))
        }

        /**
         * The Hikeen TV app handles an int "keycode" extra as if that key was
         * pressed; MENU opens its "TV menu" with picture and sound settings.
         */
        private fun tvMenuIntent(context: Context): Intent? {
            val intent = Intent()
                .setClassName(TifInputController.LIVE_TV_PACKAGE, LIVE_TV_MAIN_ACTIVITY)
                .putExtra("keycode", KeyEvent.KEYCODE_MENU)
            return if (intent.resolveActivity(context.packageManager) != null) intent else null
        }
    }
}
