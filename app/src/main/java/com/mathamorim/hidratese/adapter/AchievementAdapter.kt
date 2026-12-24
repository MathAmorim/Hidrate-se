package com.mathamorim.hidratese.adapter

import android.content.res.ColorStateList
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.mathamorim.hidratese.R
import com.mathamorim.hidratese.data.model.Achievement
import com.mathamorim.hidratese.databinding.ItemAchievementBinding

class AchievementAdapter :
    ListAdapter<Achievement, AchievementAdapter.AchievementViewHolder>(AchievementDiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AchievementViewHolder {
        val binding = ItemAchievementBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return AchievementViewHolder(binding)
    }

    override fun onBindViewHolder(holder: AchievementViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class AchievementViewHolder(
        private val binding: ItemAchievementBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(achievement: Achievement) {
            binding.tvTitle.text = achievement.title
            binding.tvDescription.text = achievement.description
            binding.ivIcon.setImageResource(achievement.iconResId)

            if (achievement.isUnlocked) {
                val primaryColor = ContextCompat.getColor(binding.root.context, R.color.primary_color)
                binding.ivIcon.imageTintList = ColorStateList.valueOf(primaryColor)
                binding.ivStatus.visibility = View.VISIBLE
                binding.ivStatus.setImageResource(R.drawable.ic_check_circle)
                binding.ivStatus.imageTintList = ColorStateList.valueOf(primaryColor)

                binding.progressBar.visibility = View.GONE
                binding.tvProgress.visibility = View.GONE
            } else {
                binding.ivIcon.imageTintList = ColorStateList.valueOf(Color.GRAY)
                binding.ivStatus.visibility = View.INVISIBLE

                if (achievement.maxProgress > 1) {
                    binding.progressBar.visibility = View.VISIBLE
                    binding.tvProgress.visibility = View.VISIBLE
                    binding.progressBar.max = achievement.maxProgress
                    binding.progressBar.progress = achievement.progress
                    binding.tvProgress.text = "${achievement.progress}/${achievement.maxProgress}"
                } else {
                    binding.progressBar.visibility = View.GONE
                    binding.tvProgress.visibility = View.GONE
                }
            }
        }
    }

    private object AchievementDiffCallback : DiffUtil.ItemCallback<Achievement>() {
        override fun areItemsTheSame(oldItem: Achievement, newItem: Achievement): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: Achievement, newItem: Achievement): Boolean =
            oldItem == newItem
    }
}
