package com.tvlauncher.tv.keys

import android.content.Context

/** Remote button bindings in SharedPreferences, cached in memory. */
object KeyBindingStore {
    private const val PREFS_NAME = "key_bindings"
    private const val PREF_BINDINGS = "bindings"
    private const val PREF_GLOBAL = "global_enabled"

    @Volatile
    private var cached: List<KeyBinding>? = null

    fun bindings(context: Context): List<KeyBinding> {
        cached?.let { return it }
        val raw = prefs(context).getStringSet(PREF_BINDINGS, emptySet()).orEmpty()
        val loaded = raw.mapNotNull { KeyBinding.decode(it) }
            .sortedWith(compareBy({ it.keyCode }, { it.scanCode }, { it.press }))
        cached = loaded
        return loaded
    }

    /** Adds [binding], replacing any binding for the same button and press type. */
    fun put(context: Context, binding: KeyBinding) {
        val updated = bindings(context).filterNot { it.sameSlot(binding) } + binding
        save(context, updated)
    }

    fun remove(context: Context, binding: KeyBinding) {
        save(context, bindings(context).filterNot { it.sameSlot(binding) })
    }

    fun clear(context: Context) {
        save(context, emptyList())
    }

    fun find(context: Context, keyCode: Int, scanCode: Int, press: KeyBinding.Press): KeyBinding? =
        bindings(context).firstOrNull { it.press == press && it.matches(keyCode, scanCode) }

    fun hasBindingFor(context: Context, keyCode: Int, scanCode: Int): Boolean =
        bindings(context).any { it.matches(keyCode, scanCode) }

    /** Bindings also work over other apps (through the accessibility service). */
    fun isGlobalEnabled(context: Context): Boolean =
        prefs(context).getBoolean(PREF_GLOBAL, false)

    fun setGlobalEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(PREF_GLOBAL, enabled).apply()
    }

    private fun KeyBinding.sameSlot(other: KeyBinding): Boolean =
        press == other.press && keyCode == other.keyCode &&
            (keyCode != android.view.KeyEvent.KEYCODE_UNKNOWN || scanCode == other.scanCode)

    private fun save(context: Context, bindings: List<KeyBinding>) {
        prefs(context).edit().putStringSet(PREF_BINDINGS, bindings.map { it.encode() }.toSet()).apply()
        cached = null
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
