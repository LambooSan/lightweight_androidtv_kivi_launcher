package com.tvlauncher.tv.ui

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.tvlauncher.R
import com.tvlauncher.tv.core.TvSource

class TvSourceAdapter(
    private val onClick: (Row) -> Unit
) : RecyclerView.Adapter<TvSourceAdapter.Holder>() {

    /** [source] is null for the "Smart TV" row that returns to the launcher. */
    data class Row(
        val source: TvSource?,
        val label: String,
        val subtitle: String,
        val signal: TvSource.Signal,
        val isLastUsed: Boolean
    )

    private var rows: List<Row> = emptyList()

    init {
        // Keeps the focused row focused when signal updates rebind the list.
        setHasStableIds(true)
    }

    override fun getItemId(position: Int): Long =
        (rows[position].source?.id ?: "").hashCode().toLong()

    fun submit(newRows: List<Row>) {
        rows = newRows
        notifyDataSetChanged()
    }

    class Holder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val dot: View = itemView.findViewById(R.id.signalDot)
        val label: TextView = itemView.findViewById(R.id.sourceLabel)
        val subtitle: TextView = itemView.findViewById(R.id.sourceSubtitle)
        val mark: TextView = itemView.findViewById(R.id.sourceMark)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_tv_source, parent, false))

    override fun getItemCount(): Int = rows.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val row = rows[position]
        val context = holder.itemView.context
        holder.label.text = row.label
        holder.subtitle.text = row.subtitle
        holder.subtitle.visibility = if (row.subtitle.isEmpty()) View.GONE else View.VISIBLE
        holder.mark.text = if (row.isLastUsed) context.getString(R.string.tv_last_used) else ""
        val dotColor = if (row.signal == TvSource.Signal.CONNECTED) R.color.signal_on else R.color.signal_off
        holder.dot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(ContextCompat.getColor(context, dotColor))
        }
        holder.itemView.setOnClickListener {
            val pos = holder.bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION) onClick(rows[pos])
        }
    }
}
