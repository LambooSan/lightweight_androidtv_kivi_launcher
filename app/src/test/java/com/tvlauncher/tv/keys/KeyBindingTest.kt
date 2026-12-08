package com.tvlauncher.tv.keys

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyBindingTest {

    @Test
    fun encode_decode_round_trips_every_action() {
        val actions = listOf(
            KeyAction.LaunchApp("com.example.app\u001Fshortcut:1"),
            KeyAction.OpenSources,
            KeyAction.SwitchSource("com.realtek.tv.hdmitvinput/.HDMITvInputService/HW151519488"),
            KeyAction.LiveTv,
            KeyAction.Home,
            KeyAction.DoNothing
        )
        actions.forEach { action ->
            val binding = KeyBinding(315, 696, KeyBinding.Press.LONG, action)
            assertEquals(binding, KeyBinding.decode(binding.encode()))
        }
    }

    @Test
    fun decode_rejects_garbage() {
        assertNull(KeyBinding.decode(""))
        assertNull(KeyBinding.decode("x\u001E1\u001ESHORT\u001Ehome"))
        assertNull(KeyBinding.decode("1\u001E1\u001EMEDIUM\u001Ehome"))
        assertNull(KeyBinding.decode("1\u001E1\u001ESHORT\u001Eunknown_action"))
    }

    @Test
    fun matches_by_key_code_or_scan_code_for_unknown_keys() {
        val known = KeyBinding(315, 696, KeyBinding.Press.SHORT, KeyAction.Home)
        assertTrue(known.matches(315, 0))
        assertFalse(known.matches(311, 696))

        val unknown = KeyBinding(KeyEvent.KEYCODE_UNKNOWN, 801, KeyBinding.Press.SHORT, KeyAction.Home)
        assertTrue(unknown.matches(KeyEvent.KEYCODE_UNKNOWN, 801))
        assertFalse(unknown.matches(KeyEvent.KEYCODE_UNKNOWN, 802))
    }

    @Test
    fun navigation_keys_are_protected() {
        assertTrue(KeyBinding.isProtected(KeyEvent.KEYCODE_BACK))
        assertTrue(KeyBinding.isProtected(KeyEvent.KEYCODE_HOME))
        assertTrue(KeyBinding.isProtected(KeyEvent.KEYCODE_DPAD_CENTER))
        assertFalse(KeyBinding.isProtected(315))
    }
}
