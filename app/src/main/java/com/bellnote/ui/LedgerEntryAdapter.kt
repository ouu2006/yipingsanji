package com.bellnote.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.bellnote.R
import com.bellnote.ledger.LedgerEntry
import com.bellnote.ledger.LedgerMath
import com.bellnote.ledger.LedgerSource

class LedgerEntryAdapter(
    private val onClick: (LedgerEntry) -> Unit,
    private val onLongClick: (LedgerEntry) -> Unit
) : RecyclerView.Adapter<LedgerEntryAdapter.Holder>() {

    private var items: List<LedgerEntry> = emptyList()

    fun submit(newItems: List<LedgerEntry>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_ledger_entry, parent, false)
        return Holder(view)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(items[position])
    }

    inner class Holder(view: View) : RecyclerView.ViewHolder(view) {
        private val merchant: TextView = view.findViewById(R.id.tvItemMerchant)
        private val category: TextView = view.findViewById(R.id.tvItemCategory)
        private val meta: TextView = view.findViewById(R.id.tvItemMeta)
        private val amount: TextView = view.findViewById(R.id.tvItemAmount)

        init {
            view.setOnClickListener {
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) onClick(items[position])
            }
            view.setOnLongClickListener {
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) onLongClick(items[position])
                true
            }
        }

        fun bind(entry: LedgerEntry) {
            val context = itemView.context
            merchant.text = entry.merchant
            category.text = entry.category
            category.setTextColor(ContextCompat.getColor(context, categoryColor(entry.category)))
            val source = LedgerSource.shortLabel(entry.source)
            val note = if (entry.note.isBlank()) "" else " · ${entry.note}"
            meta.text = "${LedgerFormat.short(entry.occurredAt)} · $source$note"
            amount.text = "¥${LedgerMath.formatYuan(entry.amountFen)}"
        }

        private fun categoryColor(category: String): Int = when (category) {
            "餐饮" -> R.color.ys_accent
            "交通" -> R.color.ys_moss
            "购物" -> R.color.ys_red
            "学习", "娱乐" -> R.color.ys_moss
            else -> R.color.ys_ink_soft
        }
    }
}
