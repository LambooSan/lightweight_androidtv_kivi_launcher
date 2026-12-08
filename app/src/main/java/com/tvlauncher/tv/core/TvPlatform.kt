package com.tvlauncher.tv.core

/**
 * What the current TV can do. A null controller means the feature is
 * unavailable and its UI must stay hidden.
 */
interface TvPlatform {
    val id: String
    val inputs: InputController?
}
