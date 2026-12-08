package com.tvlauncher.tv.ui

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tvlauncher.AppIdentifier
import com.tvlauncher.AppManager
import com.tvlauncher.R
import com.tvlauncher.TvHomeOverrideService
import com.tvlauncher.tv.core.TvExecutor
import com.tvlauncher.tv.core.TvPlatforms
import com.tvlauncher.tv.keys.FirmwareKeys
import com.tvlauncher.tv.keys.KeyAction
import com.tvlauncher.tv.keys.KeyBinding
import com.tvlauncher.tv.keys.KeyBindingStore
import com.tvlauncher.tv.keys.KeyPressTracker

/** Lists remote button bindings and records new ones. */
class RemoteKeysActivity : AppCompatActivity() {

    private lateinit var globalSwitch: SwitchCompat
    private lateinit var globalStatus: TextView
    private lateinit var emptyText: TextView
    private val adapter = BindingAdapter()
    private val appManager by lazy { AppManager(this) }
    private var sourceLabels: Map<String, String> = emptyMap()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_remote_keys)
        globalSwitch = findViewById(R.id.globalSwitch)
        globalStatus = findViewById(R.id.globalStatus)
        emptyText = findViewById(R.id.emptyText)

        val list = findViewById<RecyclerView>(R.id.bindingList)
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter

        findViewById<View>(R.id.globalCard).setOnClickListener { toggleGlobal() }
        findViewById<View>(R.id.addButton).setOnClickListener { recordButton() }
        findViewById<View>(R.id.resetButton).setOnClickListener { confirmReset() }

        val appContext = applicationContext
        TvExecutor.load({
            TvPlatforms.get(appContext).inputs?.sources().orEmpty().associate { it.id to it.label }
        }) { labels ->
            if (isFinishing || isDestroyed) return@load
            sourceLabels = labels
            adapter.notifyDataSetChanged()
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onDestroy() {
        KeyPressTracker.paused = false
        super.onDestroy()
    }

    private fun refresh() {
        val global = KeyBindingStore.isGlobalEnabled(this)
        val serviceOn = TvHomeOverrideService.isAccessibilityServiceEnabled(this)
        globalSwitch.isChecked = global
        globalStatus.setText(
            when {
                !global -> R.string.keys_global_off
                serviceOn -> R.string.keys_global_on
                else -> R.string.keys_global_needs_service
            }
        )
        val bindings = KeyBindingStore.bindings(this)
        adapter.submit(bindings)
        emptyText.visibility = if (bindings.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun toggleGlobal() {
        val enable = !KeyBindingStore.isGlobalEnabled(this)
        KeyBindingStore.setGlobalEnabled(this, enable)
        if (enable && !TvHomeOverrideService.isAccessibilityServiceEnabled(this)) {
            Toast.makeText(this, R.string.keys_global_needs_service, Toast.LENGTH_LONG).show()
            TvHomeOverrideService.pauseOverrideFor(5000)
            try {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            } catch (_: Exception) {
            }
        }
        refresh()
    }

    private fun recordButton() {
        // Bound keys must reach this dialog instead of running their action.
        KeyPressTracker.paused = true
        val dialog = AlertDialog.Builder(this, R.style.Theme_TVLauncher_AboutDialog)
            .setTitle(R.string.keys_record_title)
            .setMessage(R.string.keys_record_message)
            .setOnDismissListener { KeyPressTracker.paused = false }
            .create()
        dialog.setOnKeyListener { d, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK) return@setOnKeyListener false
            if (event.action != KeyEvent.ACTION_UP) return@setOnKeyListener true
            if (KeyBinding.isProtected(keyCode)) {
                Toast.makeText(this, R.string.keys_protected, Toast.LENGTH_SHORT).show()
                return@setOnKeyListener true
            }
            d.dismiss()
            if (FirmwareKeys.alsoHandledByFirmware(this, keyCode)) {
                warnFirmwareKey(keyCode, event.scanCode)
            } else {
                choosePress(keyCode, event.scanCode)
            }
            true
        }
        dialog.show()
    }

    private fun warnFirmwareKey(keyCode: Int, scanCode: Int) {
        AlertDialog.Builder(this, R.style.Theme_TVLauncher_AboutDialog)
            .setTitle(keyLabel(keyCode, scanCode))
            .setMessage(R.string.keys_firmware_warning)
            .setPositiveButton(R.string.keys_assign_anyway) { _, _ -> choosePress(keyCode, scanCode) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun choosePress(keyCode: Int, scanCode: Int) {
        val presses = arrayOf(KeyBinding.Press.SHORT, KeyBinding.Press.LONG)
        AlertDialog.Builder(this, R.style.Theme_TVLauncher_AboutDialog)
            .setTitle(keyLabel(keyCode, scanCode))
            .setItems(arrayOf(getString(R.string.keys_press_short), getString(R.string.keys_press_long))) { _, which ->
                chooseAction(keyCode, scanCode, presses[which])
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun chooseAction(keyCode: Int, scanCode: Int, press: KeyBinding.Press) {
        fun save(action: KeyAction) {
            KeyBindingStore.put(this, KeyBinding(keyCode, scanCode, press, action))
            refresh()
        }
        val items = arrayOf(
            getString(R.string.keys_action_app),
            getString(R.string.keys_action_sources),
            getString(R.string.keys_action_source),
            getString(R.string.keys_action_live_tv),
            getString(R.string.keys_action_home),
            getString(R.string.keys_action_nothing)
        )
        AlertDialog.Builder(this, R.style.Theme_TVLauncher_AboutDialog)
            .setTitle(R.string.keys_action_title)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> chooseApp { save(it) }
                    1 -> save(KeyAction.OpenSources)
                    2 -> chooseSource { save(it) }
                    3 -> save(KeyAction.LiveTv)
                    4 -> save(KeyAction.Home)
                    else -> save(KeyAction.DoNothing)
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun chooseApp(onChosen: (KeyAction) -> Unit) {
        appManager.loadInstalledAppsAsync(includeShortcuts = false) { apps ->
            if (isFinishing || isDestroyed || apps.isEmpty()) return@loadInstalledAppsAsync
            AlertDialog.Builder(this, R.style.Theme_TVLauncher_AboutDialog)
                .setTitle(R.string.keys_action_app)
                .setItems(apps.map { it.getDisplayName() }.toTypedArray()) { _, which ->
                    onChosen(KeyAction.LaunchApp(AppIdentifier.encode(apps[which])))
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }

    private fun chooseSource(onChosen: (KeyAction) -> Unit) {
        val appContext = applicationContext
        TvExecutor.load({ TvPlatforms.get(appContext).inputs?.sources().orEmpty() }) { sources ->
            if (isFinishing || isDestroyed) return@load
            if (sources.isEmpty()) {
                Toast.makeText(this, R.string.keys_no_inputs, Toast.LENGTH_SHORT).show()
                return@load
            }
            AlertDialog.Builder(this, R.style.Theme_TVLauncher_AboutDialog)
                .setTitle(R.string.keys_action_source)
                .setItems(sources.map { it.label }.toTypedArray()) { _, which ->
                    onChosen(KeyAction.SwitchSource(sources[which].id))
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }

    private fun confirmReset() {
        AlertDialog.Builder(this, R.style.Theme_TVLauncher_AboutDialog)
            .setMessage(R.string.keys_reset_confirm)
            .setPositiveButton(R.string.keys_reset) { _, _ ->
                KeyBindingStore.clear(this)
                refresh()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun confirmRemove(binding: KeyBinding) {
        AlertDialog.Builder(this, R.style.Theme_TVLauncher_AboutDialog)
            .setTitle(R.string.keys_remove_title)
            .setMessage("${keyLabel(binding.keyCode, binding.scanCode)} · ${actionLabel(binding.action)}")
            .setPositiveButton(R.string.remove) { _, _ ->
                KeyBindingStore.remove(this, binding)
                refresh()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun keyLabel(keyCode: Int, scanCode: Int): String = when {
        keyCode == KeyEvent.KEYCODE_UNKNOWN -> getString(R.string.keys_scan_code, scanCode)
        // Codes after the last Android 7 key are vendor keys. Their firmware names
        // can be wrong (KIVI names 315 "INTO_CIORBCAS" though it is LOOK_BACK).
        keyCode > KeyEvent.KEYCODE_REFRESH -> getString(R.string.keys_vendor_code, keyCode, scanCode)
        else -> KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_")
    }

    private fun actionLabel(action: KeyAction): String = when (action) {
        is KeyAction.LaunchApp -> appLabel(action.appId)
        KeyAction.OpenSources -> getString(R.string.keys_action_sources)
        is KeyAction.SwitchSource -> sourceLabels[action.inputId] ?: action.inputId.substringAfterLast('/')
        KeyAction.LiveTv -> getString(R.string.keys_action_live_tv)
        KeyAction.Home -> getString(R.string.keys_action_home)
        KeyAction.DoNothing -> getString(R.string.keys_action_nothing)
    }

    private fun appLabel(appId: String): String {
        val packageName = AppIdentifier.decode(appId).packageName
        return try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
        } catch (_: Exception) {
            packageName
        }
    }

    private inner class BindingAdapter : RecyclerView.Adapter<BindingAdapter.Holder>() {
        private var items: List<KeyBinding> = emptyList()

        fun submit(bindings: List<KeyBinding>) {
            items = bindings
            notifyDataSetChanged()
        }

        inner class Holder(view: View) : RecyclerView.ViewHolder(view) {
            val key: TextView = view.findViewById(R.id.keyName)
            val press: TextView = view.findViewById(R.id.keyPress)
            val action: TextView = view.findViewById(R.id.keyAction)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_key_binding, parent, false))

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val binding = items[position]
            holder.key.text = keyLabel(binding.keyCode, binding.scanCode)
            holder.press.setText(
                if (binding.press == KeyBinding.Press.LONG) R.string.keys_press_long else R.string.keys_press_short
            )
            holder.action.text = actionLabel(binding.action)
            holder.itemView.setOnClickListener { confirmRemove(binding) }
        }
    }
}
