package com.tvlauncher.tv.core

import android.content.Intent

/**
 * What the current TV can do. A null controller means the feature is
 * unavailable and its UI must stay hidden.
 */
interface TvPlatform {
    val id: String
    val inputs: InputController?

    /** Opens the firmware's own TV menu (picture, sound) over the current input. */
    val tvMenuIntent: Intent?
}
