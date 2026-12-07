package com.tvlauncher.tv.generic

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.tv.TvInputManager
import com.tvlauncher.tv.core.InputController
import com.tvlauncher.tv.core.TvPlatform

/** Standard Android TV: inputs through the TV Input Framework, nothing vendor-specific. */
class GenericTvPlatform private constructor(
    override val inputs: InputController?
) : TvPlatform {

    override val id: String = "generic"

    /** Standard TV apps have no documented way to open their settings menu. */
    override val tvMenuIntent: Intent? = null

    companion object {
        fun create(context: Context): GenericTvPlatform {
            val hasLiveTv = context.packageManager.hasSystemFeature(PackageManager.FEATURE_LIVE_TV)
            val manager = context.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
            val inputs = if (hasLiveTv && manager != null) TifInputController(context, manager) else null
            return GenericTvPlatform(inputs)
        }

        fun empty(): GenericTvPlatform = GenericTvPlatform(null)
    }
}
