package com.bardject.safeguard.ui.history

import android.content.Context
import android.text.format.DateUtils
import android.transition.TransitionManager
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bardject.safeguard.R
import com.bardject.safeguard.database.HistoryLog
import com.bardject.safeguard.databinding.ItemHistoryBinding
import com.bardject.safeguard.databinding.ItemHistoryDetailBinding
import com.bardject.safeguard.ui.common.getReadableAppName

class HistoryAdapter : ListAdapter<HistoryLog, HistoryAdapter.ViewHolder>(DIFF) {
    private val expandedIds = mutableSetOf<Int>()

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<HistoryLog>() {
            override fun areItemsTheSame(a: HistoryLog, b: HistoryLog) = a.id == b.id
            override fun areContentsTheSame(a: HistoryLog, b: HistoryLog) = a == b
        }
    }

    class ViewHolder(val binding: ItemHistoryBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ViewHolder(ItemHistoryBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = getItem(position)
        val context = holder.itemView.context
        val type = LogType.fromOrdinalSafe(item.type)

        holder.binding.ivLogIcon.setImageResource(type.iconRes)
        holder.binding.tvLogTarget.text = item.target
        holder.binding.tvLogReason.text = if (type == LogType.WEBSITE)
            context.getString(type.reasonRes, item.detail)
        else
            context.getString(type.reasonRes)
        holder.binding.tvLogTime.text = formatTime(context, item.timestamp)

        updateDetails(holder, item, type, animate = false)

        holder.binding.root.setOnClickListener {
            if (!expandedIds.remove(item.id))
                expandedIds.add(item.id)
            updateDetails(holder, item, type, animate = true)
        }
    }

    private fun formatTime(context: Context, timestamp: Long): String {
        val time = DateUtils.formatDateTime(context, timestamp, DateUtils.FORMAT_SHOW_TIME)
        return if (DateUtils.isToday(timestamp))
            time
        else
            context.getString(R.string.log_time_yesterday, time)
    }

    private fun updateDetails(holder: ViewHolder, item: HistoryLog, type: LogType, animate: Boolean) {
        val isExpanded = item.id in expandedIds
        if (isExpanded)
            fillDetailRows(holder.binding, item, type)
        if (animate)
            TransitionManager.beginDelayedTransition(holder.itemView.parent as ViewGroup)
        holder.binding.llLogDetails.visibility = if (isExpanded) View.VISIBLE else View.GONE
    }

    private fun fillDetailRows(binding: ItemHistoryBinding, item: HistoryLog, type: LogType) {
        val context = binding.root.context
        val rows = buildList {
            if (type == LogType.WEBSITE) {
                add(R.string.log_detail_browser to context.getReadableAppName(item.packageName))
                add(R.string.log_detail_matched to item.detail)
                add(R.string.log_detail_text to item.sourceText)
            }
            else
                add(R.string.log_detail_package to item.packageName)
            add(R.string.log_detail_time to formatFullTime(context, item.timestamp))
        }

        binding.llLogDetailRows.removeAllViews()
        for ((labelRes, value) in rows) {
            val row = ItemHistoryDetailBinding.inflate(LayoutInflater.from(context), binding.llLogDetailRows, false)
            row.tvDetailLabel.setText(labelRes)
            row.tvDetailValue.text = value
            binding.llLogDetailRows.addView(row.root)
        }
    }

    private fun formatFullTime(context: Context, timestamp: Long): String =
        DateUtils.formatDateTime(
            context,
            timestamp,
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH
        )
}