package com.mathamorim.hidratese.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.mathamorim.hidratese.data.model.WaterRecord
import com.mathamorim.hidratese.databinding.ItemWaterEntryBinding
import java.text.SimpleDateFormat
import java.util.Locale

class HistoryAdapter :
    ListAdapter<WaterRecord, HistoryAdapter.HistoryViewHolder>(WaterRecordDiffCallback) {

    fun updateData(newRecords: List<WaterRecord>) {
        submitList(newRecords)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HistoryViewHolder {
        val binding = ItemWaterEntryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return HistoryViewHolder(binding)
    }

    override fun onBindViewHolder(holder: HistoryViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class HistoryViewHolder(
        private val binding: ItemWaterEntryBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

        fun bind(record: WaterRecord) {
            binding.tvAmount.text = "${record.amount}ml"
            binding.tvTime.text = timeFormat.format(record.timestamp)
        }
    }

    private object WaterRecordDiffCallback : DiffUtil.ItemCallback<WaterRecord>() {
        override fun areItemsTheSame(oldItem: WaterRecord, newItem: WaterRecord): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: WaterRecord, newItem: WaterRecord): Boolean =
            oldItem == newItem
    }
}
