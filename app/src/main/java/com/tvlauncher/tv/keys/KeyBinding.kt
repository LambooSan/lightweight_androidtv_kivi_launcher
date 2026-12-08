package com.tvlauncher.tv.keys

import android.view.KeyEvent

/** A remote button press mapped to a launcher action. */
data class KeyBinding(
    val keyCode: Int,
    /** Kept to tell apart vendor keys that share KEYCODE_UNKNOWN. */
    val scanCode: Int,
    val press: Press,
    val action: KeyAction
) {
    enum class Press { SHORT, LONG }

    fun matches(eventKeyCode: Int, eventScanCode: Int): Boolean =
        if (keyCode == KeyEvent.KEYCODE_UNKNOWN) {
            eventKeyCode == KeyEvent.KEYCODE_UNKNOWN && scanCode == eventScanCode
        } else {
            keyCode == eventKeyCode
        }

    fun encode(): String =
        listOf(keyCode.toString(), scanCode.toString(), press.name, action.encode())
            .joinToString(FIELD_SEPARATOR)

    companion object {
        /** Unit separator, as in AppIdentifier; app ids may contain ':' or '|'. */
        private const val FIELD_SEPARATOR = "\u001E"

        /**
         * Keys that must keep working so the TV stays usable. Volume, mute and
         * power stay with the system too.
         */
        private val PROTECTED_KEYS = setOf(
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_HOME,
            KeyEvent.KEYCODE_POWER,
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_MUTE
        )

        fun isProtected(keyCode: Int): Boolean = keyCode in PROTECTED_KEYS

        fun decode(raw: String): KeyBinding? {
            val parts = raw.split(FIELD_SEPARATOR)
            if (parts.size != 4) return null
            return try {
                KeyBinding(
                    keyCode = parts[0].toInt(),
                    scanCode = parts[1].toInt(),
                    press = Press.valueOf(parts[2]),
                    action = KeyAction.decode(parts[3]) ?: return null
                )
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }
}

sealed class KeyAction {
    data class LaunchApp(val appId: String) : KeyAction()
    object OpenSources : KeyAction()
    data class SwitchSource(val inputId: String) : KeyAction()
    object LiveTv : KeyAction()
    object Home : KeyAction()

    /** Swallows the key: useful to silence a button the firmware handles badly. */
    object DoNothing : KeyAction()

    fun encode(): String = when (this) {
        is LaunchApp -> "app$ARG_SEPARATOR$appId"
        OpenSources -> "sources"
        is SwitchSource -> "source$ARG_SEPARATOR$inputId"
        LiveTv -> "live_tv"
        Home -> "home"
        DoNothing -> "nothing"
    }

    companion object {
        private const val ARG_SEPARATOR = "\u001D"

        fun decode(raw: String): KeyAction? {
            val type = raw.substringBefore(ARG_SEPARATOR)
            val arg = raw.substringAfter(ARG_SEPARATOR, "")
            return when (type) {
                "app" -> if (arg.isNotEmpty()) LaunchApp(arg) else null
                "sources" -> OpenSources
                "source" -> if (arg.isNotEmpty()) SwitchSource(arg) else null
                "live_tv" -> LiveTv
                "home" -> Home
                "nothing" -> DoNothing
                else -> null
            }
        }
    }
}
