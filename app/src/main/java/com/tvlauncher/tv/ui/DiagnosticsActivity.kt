package com.tvlauncher.tv.ui

import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.tvlauncher.R
import com.tvlauncher.tv.core.TvExecutor
import com.tvlauncher.tv.core.TvPlatformProbe
import com.tvlauncher.tv.core.TvPlatforms

/**
 * Read-only report of what the TV exposes, plus a remote key tester.
 * The report is also written to logcat (tag [LOG_TAG]) for `adb logcat`.
 */
class DiagnosticsActivity : AppCompatActivity() {

    private lateinit var keyTester: TextView
    private lateinit var reportText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_diagnostics)
        keyTester = findViewById(R.id.keyTester)
        reportText = findViewById(R.id.reportText)

        val appContext = applicationContext
        TvExecutor.load({
            buildReport(TvPlatforms.get(appContext).id, TvPlatformProbe.probe(appContext))
        }) { report ->
            if (isFinishing || isDestroyed) return@load
            reportText.text = report
            report.lineSequence().forEach { Log.w(LOG_TAG, it) }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            keyTester.text = describeKey(event)
            Log.w(LOG_TAG, "key: ${keyTester.text}")
        }
        return super.dispatchKeyEvent(event)
    }

    private fun describeKey(event: KeyEvent): String {
        val device = event.device?.name ?: "?"
        return "${KeyEvent.keyCodeToString(event.keyCode)} (${event.keyCode})" +
            " · scanCode ${event.scanCode} · $device"
    }

    private fun buildReport(platformId: String, probe: TvPlatformProbe.Result): String {
        val sb = StringBuilder()
        fun section(title: String) {
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append("== ").append(title).append(" ==\n")
        }
        fun line(key: String, value: Any?) {
            sb.append(key.padEnd(30)).append(value ?: "?").append('\n')
        }

        section("Platform")
        line("Active platform", platformId)
        line("Looks like Realtek", probe.looksRealtek)
        line("Looks like KIVI", probe.looksKivi)
        line("android.software.live_tv", probe.hasLiveTvFeature)
        TvPlatformProbe.buildInfo().forEach { (k, v) -> line(k, v) }

        section("System properties")
        probe.properties.forEach { (k, v) -> line(k, v.ifEmpty { "-" }) }

        section("Vendor services (presence only)")
        probe.services.forEach { (name, found) ->
            line(name, when (found) {
                true -> "registered"
                false -> "not visible"
                null -> "lookup failed"
            })
        }

        section("Packages")
        probe.packages.forEach { (name, state) -> line(name, state.name.lowercase()) }

        section("TV Input Framework (${probe.inputs.size})")
        if (probe.inputs.isEmpty()) sb.append("no inputs\n")
        probe.inputs.forEach { input ->
            sb.append(input.label.ifEmpty { "(no label)" })
                .append(" · type ").append(input.type)
                .append(" · state ").append(input.state ?: "?")
                .append(if (input.passthrough) " · passthrough" else "")
                .append('\n')
            sb.append("  ").append(input.id).append('\n')
            input.parentId?.let { sb.append("  parent ").append(it).append('\n') }
        }
        return sb.toString()
    }

    companion object {
        const val LOG_TAG = "KiviTvDiag"
    }
}
