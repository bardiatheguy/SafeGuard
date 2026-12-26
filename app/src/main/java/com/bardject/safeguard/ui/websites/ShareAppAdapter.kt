package com.bardject.safeguard.ui.websites

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bardject.safeguard.databinding.ItemShareAppBinding

class ShareAppAdapter(
    private val onAppClick: (ShareApp) -> Unit
) : ListAdapter<ShareApp, ShareAppAdapter.ViewHolder>(DIFF) {

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<ShareApp>() {
            override fun areItemsTheSame(a: ShareApp, b: ShareApp) = a.packageName == b.packageName
            override fun areContentsTheSame(a: ShareApp, b: ShareApp) = a == b
        }
    }

    class ViewHolder(val binding: ItemShareAppBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ViewHolder(ItemShareAppBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = getItem(position)
        val packageManager = holder.itemView.context.packageManager

        holder.binding.tvShareAppName.text = item.label
        holder.binding.ivShareAppIcon.setImageDrawable(runCatching { packageManager.getApplicationIcon(item.packageName) }.getOrNull())

        holder.binding.root.setOnClickListener {
            val pos = holder.bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION)
                onAppClick(getItem(pos))
        }
    }
}