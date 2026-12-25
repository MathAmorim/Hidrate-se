package com.mathamorim.hidratese.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.mathamorim.hidratese.R
import com.mathamorim.hidratese.data.HydrationRepository
import com.mathamorim.hidratese.data.model.WaterRecord
import com.mathamorim.hidratese.databinding.ItemWaterEntryBinding
import java.text.SimpleDateFormat
import java.util.Locale

class HistoryAdapter(
    private val onDeleteClick: (WaterRecord) -> Unit = {}
) : ListAdapter<WaterRecord, HistoryAdapter.HistoryViewHolder>(WaterRecordDiffCallback) {

    fun updateData(newRecords: List<WaterRecord>) {
        submitList(newRecords)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HistoryViewHolder {
        val binding = ItemWaterEntryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return HistoryViewHolder(binding, onDeleteClick)
    }

    override fun onBindViewHolder(holder: HistoryViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class HistoryViewHolder(
        private val binding: ItemWaterEntryBinding,
        private val onDeleteClick: (WaterRecord) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {
        private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

        fun bind(record: WaterRecord) {
            val context = binding.root.context
            binding.tvAmount.text = "+${record.amount}ml"
            binding.tvTime.text = timeFormat.format(record.timestamp)

            val (iconRes, sourceLabelRes) = when (record.source) {
                HydrationRepository.SOURCE_NOTIFICATION ->
                    R.drawable.ic_bell_express_colored to R.string.origem_notificacao
                HydrationRepository.SOURCE_WIDGET ->
                    R.drawable.ic_widget_star_colored to R.string.origem_widget
                else ->
                    R.drawable.ic_first_sip_colored to R.string.origem_app
            }
            binding.ivSourceIcon.setImageResource(iconRes)
            binding.tvSourceLabel.text = context.getString(sourceLabelRes)
            binding.btnDelete.setOnClickListener { onDeleteClick(record) }
        }
    }

    private object WaterRecordDiffCallback : DiffUtil.ItemCallback<WaterRecord>() {
        override fun areItemsTheSame(oldItem: WaterRecord, newItem: WaterRecord): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: WaterRecord, newItem: WaterRecord): Boolean =
            oldItem == newItem
    }
}
