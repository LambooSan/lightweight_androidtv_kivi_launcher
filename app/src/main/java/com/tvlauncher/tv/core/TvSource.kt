package com.tvlauncher.tv.core

import android.media.tv.TvInputInfo

/**
 * A TV input as the launcher shows it (HDMI, AV, tuner...). Signal state is not
 * kept: KIVI reports analog inputs as connected and HDMI as disconnected
 * regardless of what is plugged in (docs/firmware/kivi-32FR55WU.md).
 */
data class TvSource(
    val id: String,
    val type: Type,
    val label: String,
    val isPassthrough: Boolean
) {
    /** Declaration order is the display order in the source panel. */
    enum class Type {
        HDMI, AV, YPBPR, VGA, TUNER, OTHER;

        companion object {
            fun fromTif(tifType: Int): Type = when (tifType) {
                TvInputInfo.TYPE_HDMI,
                TvInputInfo.TYPE_DVI,
                TvInputInfo.TYPE_DISPLAY_PORT -> HDMI
                TvInputInfo.TYPE_COMPOSITE,
                TvInputInfo.TYPE_SVIDEO,
                TvInputInfo.TYPE_SCART -> AV
                TvInputInfo.TYPE_COMPONENT -> YPBPR
                TvInputInfo.TYPE_VGA -> VGA
                TvInputInfo.TYPE_TUNER -> TUNER
                else -> OTHER
            }
        }
    }
}

object TvSourceOrder {

    /**
     * Groups sources by type, then orders labels naturally ("HDMI 2" before "HDMI 10").
     * Hardware port indexes are deliberately not used: they need not match the
     * labels printed on the TV.
     */
    fun sort(sources: List<TvSource>): List<TvSource> =
        sources.sortedWith(
            compareBy<TvSource> { it.type.ordinal }
                .thenComparator { a, b -> compareNatural(a.label, b.label) }
                .thenBy { it.id }
        )

    fun compareNatural(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                val startA = i
                val startB = j
                while (i < a.length && a[i].isDigit()) i++
                while (j < b.length && b[j].isDigit()) j++
                val numA = a.substring(startA, i).trimStart('0')
                val numB = b.substring(startB, j).trimStart('0')
                if (numA.length != numB.length) return numA.length - numB.length
                val cmp = numA.compareTo(numB)
                if (cmp != 0) return cmp
            } else {
                val cmp = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                if (cmp != 0) return cmp
                i++
                j++
            }
        }
        return (a.length - i) - (b.length - j)
    }
}
