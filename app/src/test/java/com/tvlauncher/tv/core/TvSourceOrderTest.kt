package com.tvlauncher.tv.core

import android.media.tv.TvInputInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TvSourceOrderTest {

    private fun source(id: String, type: TvSource.Type, label: String) =
        TvSource(id, type, label, TvSource.Signal.UNKNOWN, isPassthrough = true)

    @Test
    fun sort_groups_by_type_then_natural_label() {
        val sorted = TvSourceOrder.sort(
            listOf(
                source("av", TvSource.Type.AV, "AV"),
                source("h10", TvSource.Type.HDMI, "HDMI 10"),
                source("tuner", TvSource.Type.TUNER, "ATV"),
                source("h2", TvSource.Type.HDMI, "HDMI 2"),
                source("h1", TvSource.Type.HDMI, "HDMI 1")
            )
        )
        assertEquals(listOf("h1", "h2", "h10", "av", "tuner"), sorted.map { it.id })
    }

    @Test
    fun sort_falls_back_to_id_for_equal_labels() {
        val sorted = TvSourceOrder.sort(
            listOf(
                source("b", TvSource.Type.HDMI, "HDMI"),
                source("a", TvSource.Type.HDMI, "HDMI")
            )
        )
        assertEquals(listOf("a", "b"), sorted.map { it.id })
    }

    @Test
    fun compareNatural_handles_numbers_case_and_prefixes() {
        assertTrue(TvSourceOrder.compareNatural("HDMI 2", "HDMI 10") < 0)
        assertTrue(TvSourceOrder.compareNatural("hdmi 3", "HDMI 2") > 0)
        assertTrue(TvSourceOrder.compareNatural("HDMI", "HDMI 1") < 0)
        assertTrue(TvSourceOrder.compareNatural("HDMI 02", "HDMI 2") == 0)
    }

    @Test
    fun fromTif_maps_hardware_types() {
        assertEquals(TvSource.Type.HDMI, TvSource.Type.fromTif(TvInputInfo.TYPE_HDMI))
        assertEquals(TvSource.Type.HDMI, TvSource.Type.fromTif(TvInputInfo.TYPE_DVI))
        assertEquals(TvSource.Type.AV, TvSource.Type.fromTif(TvInputInfo.TYPE_COMPOSITE))
        assertEquals(TvSource.Type.YPBPR, TvSource.Type.fromTif(TvInputInfo.TYPE_COMPONENT))
        assertEquals(TvSource.Type.VGA, TvSource.Type.fromTif(TvInputInfo.TYPE_VGA))
        assertEquals(TvSource.Type.TUNER, TvSource.Type.fromTif(TvInputInfo.TYPE_TUNER))
        assertEquals(TvSource.Type.OTHER, TvSource.Type.fromTif(TvInputInfo.TYPE_OTHER))
    }
}
