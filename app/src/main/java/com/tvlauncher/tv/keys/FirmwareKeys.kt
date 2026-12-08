package com.tvlauncher.tv.keys

import android.content.Context
import com.tvlauncher.tv.core.TvPlatformProbe

/**
 * Buttons the KIVI firmware forwards to com.wezom.kiviremoteserver from
 * PhoneWindowManager.interceptKeyBeforeQueueing, before any app or accessibility
 * service sees them. A binding on them runs, but the firmware action runs too.
 */
object FirmwareKeys {
    /** KIVI KeyEvent codes: KEYCODE_MEDIA (media browser), KEYCODE_MTC_ASSISTANT (picture format bar). */
    private val KIVI_FORWARDED = setOf(303, 420)

    fun alsoHandledByFirmware(context: Context, keyCode: Int): Boolean =
        keyCode in KIVI_FORWARDED && TvPlatformProbe.hasKiviPackages(context)
}
