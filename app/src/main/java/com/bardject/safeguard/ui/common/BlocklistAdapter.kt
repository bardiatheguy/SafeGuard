package com.bardject.safeguard.ui.common

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bardject.safeguard.R
import com.bardject.safeguard.databinding.ItemBlockedSiteBinding

class BlocklistAdapter(
    var isRemovalAllowed: Boolean = true,
    var isCopyAllowed: Boolean = true,
    private val onRemoveClick: ((String, Int) -> Unit)? = null
) : ListAdapter<String, BlocklistAdapter.ViewHolder>(DIFF) {

    var nameTransform: ((String) -> String)? = null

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

        val displayText = nameTransform?.invoke(item) ?: item
        holder.binding.tvSiteName.text = displayText

        if (isCopyAllowed) {
            holder.binding.ivCopy.visibility = View.VISIBLE
            holder.binding.ivCopy.setOnClickListener {
                val ctx = it.context
                val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                @Suppress("UsePropertyAccessSyntax")
                clipboard.setPrimaryClip(ClipData.newPlainText("item", item))
                if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
                    Toast.makeText(ctx, ctx.getString(R.string.toast_copied), Toast.LENGTH_SHORT).show()
                }
            }
        }
        else {
            holder.binding.ivCopy.visibility = View.GONE
            holder.binding.ivCopy.setOnClickListener(null)
        }

        if (isRemovalAllowed) {
            holder.binding.ivRemove.visibility = View.VISIBLE
            holder.binding.ivRemove.setOnRippleClickListener {
                val pos = holder.bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) {
                    onRemoveClick?.invoke(getItem(pos), pos)
                }
            }
        }
        else {
            holder.binding.ivRemove.visibility = View.GONE
            holder.binding.ivRemove.setOnClickListener(null)
        }
    }
}