package com.example.personalsiteblocker

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.personalsiteblocker.databinding.ItemBlockedSiteBinding

class BlocklistAdapter(
    var isRemovalAllowed: Boolean = true,
    private val onRemoveClick: ((String, Int) -> Unit)? = null
) : ListAdapter<String, BlocklistAdapter.ViewHolder>(DIFF) {

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<String>() {
            override fun areItemsTheSame(a: String, b: String) = a == b
            override fun areContentsTheSame(a: String, b: String) = a == b
        }
    }

    class ViewHolder(val binding: ItemBlockedSiteBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ViewHolder(ItemBlockedSiteBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = getItem(position)
        holder.binding.tvSiteName.text = item
        if (isRemovalAllowed) {
            holder.binding.ivRemove.visibility = View.VISIBLE
            holder.binding.ivRemove.setOnClickListener {
                val pos = holder.bindingAdapterPosition
                if (pos != RecyclerView.NO_ID.toInt())
                    onRemoveClick?.invoke(getItem(pos), pos)
            }
        }
        else {
            holder.binding.ivRemove.visibility = View.GONE
            holder.binding.ivRemove.setOnClickListener(null)
        }
    }
}