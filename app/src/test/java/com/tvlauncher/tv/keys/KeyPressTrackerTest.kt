package com.tvlauncher.tv.keys

import android.view.KeyEvent
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyPressTrackerTest {

    private val ran = mutableListOf<KeyAction>()
    private val pending = mutableListOf<() -> Unit>()
    private var bindings = listOf<KeyBinding>()

    private val tracker = KeyPressTracker(
        object : KeyPressTracker.Bindings {
            override fun find(keyCode: Int, scanCode: Int, press: KeyBinding.Press) =
                bindings.firstOrNull { it.press == press && it.matches(keyCode, scanCode) }

            override fun hasBindingFor(keyCode: Int, scanCode: Int) =
                bindings.any { it.matches(keyCode, scanCode) }
        },
        object : KeyPressTracker.Scheduler {
            override fun schedule(delayMs: Long, task: () -> Unit): () -> Unit {
                pending.add(task)
                return { pending.remove(task) }
            }
        }
    ) { ran.add(it) }

    @After
    fun tearDown() {
        KeyPressTracker.paused = false
    }

    private fun down(keyCode: Int, repeat: Int = 0) =
        tracker.onKeyEvent(KeyEvent.ACTION_DOWN, keyCode, 0, repeat)

    private fun up(keyCode: Int) = tracker.onKeyEvent(KeyEvent.ACTION_UP, keyCode, 0, 0)

    private fun timeout() = pending.toList().forEach { it() }

    @Test
    fun unbound_keys_pass_through() {
        assertFalse(down(311))
        assertFalse(up(311))
        assertTrue(ran.isEmpty())
    }

    @Test
    fun short_press_runs_on_release() {
        bindings = listOf(KeyBinding(315, 0, KeyBinding.Press.SHORT, KeyAction.OpenSources))
        assertTrue(down(315))
        assertTrue(ran.isEmpty())
        assertTrue(up(315))
        assertEquals(listOf<KeyAction>(KeyAction.OpenSources), ran)
    }

    @Test
    fun long_press_runs_once_and_skips_short() {
        bindings = listOf(
            KeyBinding(315, 0, KeyBinding.Press.SHORT, KeyAction.OpenSources),
            KeyBinding(315, 0, KeyBinding.Press.LONG, KeyAction.LiveTv)
        )
        assertTrue(down(315))
        assertTrue(down(315, repeat = 1))
        timeout()
        assertTrue(down(315, repeat = 2))
        assertTrue(up(315))
        assertEquals(listOf<KeyAction>(KeyAction.LiveTv), ran)
    }

    @Test
    fun quick_release_with_long_binding_runs_short() {
        bindings = listOf(
            KeyBinding(315, 0, KeyBinding.Press.SHORT, KeyAction.OpenSources),
            KeyBinding(315, 0, KeyBinding.Press.LONG, KeyAction.LiveTv)
        )
        down(315)
        up(315)
        assertTrue(pending.isEmpty())
        assertEquals(listOf<KeyAction>(KeyAction.OpenSources), ran)
    }

    @Test
    fun paused_tracker_consumes_nothing() {
        bindings = listOf(KeyBinding(315, 0, KeyBinding.Press.SHORT, KeyAction.OpenSources))
        KeyPressTracker.paused = true
        assertFalse(down(315))
        assertFalse(up(315))
        assertTrue(ran.isEmpty())
    }

    @Test
    fun release_of_other_key_is_not_consumed() {
        bindings = listOf(KeyBinding(315, 0, KeyBinding.Press.SHORT, KeyAction.OpenSources))
        down(315)
        assertFalse(up(311))
    }
}
