package com.tvlauncher.tv.keys

import android.view.KeyEvent

/**
 * Turns raw key events into short / long presses of bound buttons. Unbound keys
 * are never consumed, so they keep their normal meaning everywhere.
 *
 * A button with a LONG binding is held back until release or [LONG_PRESS_MS]:
 * its short press can no longer reach the app in focus.
 */
class KeyPressTracker(
    private val bindings: Bindings,
    private val scheduler: Scheduler,
    private val runAction: (KeyAction) -> Unit
) {
    interface Bindings {
        fun find(keyCode: Int, scanCode: Int, press: KeyBinding.Press): KeyBinding?
        fun hasBindingFor(keyCode: Int, scanCode: Int): Boolean
    }

    interface Scheduler {
        /** Returns a handle that cancels [task]. */
        fun schedule(delayMs: Long, task: () -> Unit): () -> Unit
    }

    private var activeKeyCode = KeyEvent.KEYCODE_UNKNOWN
    private var activeScanCode = 0
    private var active = false
    private var longFired = false
    private var cancelLong: (() -> Unit)? = null

    /** Returns true when the event belongs to a bound button and was consumed. */
    fun onKeyEvent(action: Int, keyCode: Int, scanCode: Int, repeatCount: Int): Boolean {
        if (paused) return false
        return when (action) {
            KeyEvent.ACTION_DOWN -> onDown(keyCode, scanCode, repeatCount)
            KeyEvent.ACTION_UP -> onUp(keyCode, scanCode)
            else -> false
        }
    }

    private fun onDown(keyCode: Int, scanCode: Int, repeatCount: Int): Boolean {
        if (repeatCount > 0) return isActive(keyCode, scanCode)
        if (!bindings.hasBindingFor(keyCode, scanCode)) return false
        reset()
        active = true
        activeKeyCode = keyCode
        activeScanCode = scanCode
        val long = bindings.find(keyCode, scanCode, KeyBinding.Press.LONG)
        if (long != null) {
            cancelLong = scheduler.schedule(LONG_PRESS_MS) {
                longFired = true
                cancelLong = null
                runAction(long.action)
            }
        }
        return true
    }

    private fun onUp(keyCode: Int, scanCode: Int): Boolean {
        if (!isActive(keyCode, scanCode)) return false
        val fireShort = !longFired
        reset()
        if (fireShort) {
            bindings.find(keyCode, scanCode, KeyBinding.Press.SHORT)?.let { runAction(it.action) }
        }
        return true
    }

    private fun isActive(keyCode: Int, scanCode: Int): Boolean =
        active && keyCode == activeKeyCode &&
            (keyCode != KeyEvent.KEYCODE_UNKNOWN || scanCode == activeScanCode)

    private fun reset() {
        cancelLong?.invoke()
        cancelLong = null
        longFired = false
        active = false
    }

    companion object {
        const val LONG_PRESS_MS = 600L

        /** Set while the binding screen records a button, so bound keys reach it. */
        @Volatile
        var paused = false
    }
}
