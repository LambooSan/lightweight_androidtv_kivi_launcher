package com.tvlauncher.tv.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tvlauncher.MainActivity
import com.tvlauncher.R
import com.tvlauncher.tv.core.InputController
import com.tvlauncher.tv.core.TvExecutor
import com.tvlauncher.tv.core.TvPlatforms
import com.tvlauncher.tv.core.TvSource
import java.io.Closeable

/** Side panel listing TV inputs. Drawn over whatever is on screen. */
class TvPanelActivity : AppCompatActivity() {

    private lateinit var sourceList: RecyclerView
    private lateinit var emptyText: TextView
    private lateinit var adapter: TvSourceAdapter
    private var inputs: InputController? = null
    private var observer: Closeable? = null
    private var focusedInitialRow = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_tv_panel)

        sourceList = findViewById(R.id.sourceList)
        emptyText = findViewById(R.id.emptyText)
        findViewById<View>(R.id.panelRoot).setOnClickListener { finish() }

        adapter = TvSourceAdapter { row -> onRowClick(row) }
        sourceList.layoutManager = LinearLayoutManager(this)
        sourceList.adapter = adapter
    }

    override fun onStart() {
        super.onStart()
        val appContext = applicationContext
        TvExecutor.load({
            val controller = TvPlatforms.get(appContext).inputs
            controller to (controller?.sources() ?: emptyList())
        }) { (controller, sources) ->
            if (isFinishing || isDestroyed) return@load
            inputs = controller
            if (controller == null) {
                finish()
                return@load
            }
            show(sources)
            observer?.close()
            observer = controller.observe { fresh -> if (!isFinishing) show(fresh) }
        }
    }

    override fun onStop() {
        super.onStop()
        observer?.close()
        observer = null
    }

    private fun show(sources: List<TvSource>) {
        val lastId = inputs?.lastSourceId()
        val rows = ArrayList<TvSourceAdapter.Row>(sources.size + 1)
        rows.add(
            TvSourceAdapter.Row(
                source = null,
                label = getString(R.string.tv_smart_tv),
                subtitle = getString(R.string.tv_smart_tv_desc),
                signal = TvSource.Signal.CONNECTED,
                isLastUsed = false
            )
        )
        sources.forEach { source ->
            rows.add(
                TvSourceAdapter.Row(
                    source = source,
                    label = source.label,
                    subtitle = signalText(source.signal),
                    signal = source.signal,
                    isLastUsed = source.id == lastId
                )
            )
        }
        adapter.submit(rows)
        emptyText.visibility = if (sources.isEmpty()) View.VISIBLE else View.GONE

        if (!focusedInitialRow) {
            focusedInitialRow = true
            val target = rows.indexOfFirst { it.isLastUsed }.coerceAtLeast(0)
            sourceList.scrollToPosition(target)
            sourceList.post {
                sourceList.findViewHolderForAdapterPosition(target)?.itemView?.requestFocus()
            }
        }
    }

    private fun signalText(signal: TvSource.Signal): String = when (signal) {
        TvSource.Signal.CONNECTED -> getString(R.string.tv_signal_connected)
        TvSource.Signal.STANDBY -> getString(R.string.tv_signal_standby)
        TvSource.Signal.DISCONNECTED -> getString(R.string.tv_signal_disconnected)
        TvSource.Signal.UNKNOWN -> ""
    }

    private fun onRowClick(row: TvSourceAdapter.Row) {
        val source = row.source
        if (source == null) {
            startActivity(
                Intent(this, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            )
            finish()
            return
        }
        if (inputs?.switchTo(this, source) == true) {
            finish()
        } else {
            Toast.makeText(this, R.string.tv_switch_failed, Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        fun open(context: Context) {
            val intent = Intent(context, TvPanelActivity::class.java)
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }
}
