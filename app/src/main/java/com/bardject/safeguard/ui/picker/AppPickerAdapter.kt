package com.bardject.safeguard.ui.picker

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bardject.safeguard.databinding.ItemAppPickerBinding
import com.bardject.safeguard.ui.common.setOnRippleClickListener

class AppPickerAdapter(
    private val onAppClick: (InstalledApp) -> Unit
) : ListAdapter<InstalledApp, AppPickerAdapter.ViewHolder>(DIFF) {

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<InstalledApp>() {
            override fun areItemsTheSame(a: InstalledApp, b: InstalledApp) = a.packageName == b.packageName
            override fun areContentsTheSame(a: InstalledApp, b: InstalledApp) = a == b
        }
    }

    class ViewHolder(val binding: ItemAppPickerBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ViewHolder(ItemAppPickerBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = getItem(position)
        val packageManager = holder.itemView.context.packageManager

        holder.binding.tvAppName.text = item.label
        holder.binding.tvAppPackage.text = item.packageName
        holder.binding.ivAppIcon.setImageDrawable(runCatching { packageManager.getApplicationIcon(item.packageName) }.getOrNull())

        holder.binding.root.setOnRippleClickListener {
            val pos = holder.bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION)
                onAppClick(getItem(pos))
        }
    }
}