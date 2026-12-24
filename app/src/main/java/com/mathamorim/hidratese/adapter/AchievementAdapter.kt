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
            val context = binding.root.context
            val density = context.resources.displayMetrics.density

            binding.tvTitle.text = achievement.title
            binding.tvDescription.text = achievement.description
            binding.ivIcon.setImageResource(achievement.iconResId)

            if (achievement.isUnlocked) {
                val accentColor = if (achievement.id.startsWith("streak_")) {
                    ContextCompat.getColor(context, R.color.fire_color)
                } else {
                    ContextCompat.getColor(context, R.color.primary_color)
                }
                val accentBadgeBg = Color.argb(
                    38,
                    Color.red(accentColor),
                    Color.green(accentColor),
                    Color.blue(accentColor)
                )

                binding.cardAchievement.alpha = 1.0f
                binding.cardAchievement.strokeWidth = (1 * density).toInt()
                binding.cardAchievement.strokeColor = accentColor

                binding.iconContainer.backgroundTintList = ColorStateList.valueOf(accentBadgeBg)
                binding.ivIcon.imageTintList = ColorStateList.valueOf(accentColor)

                binding.ivStatus.visibility = View.VISIBLE
                binding.ivStatus.setImageResource(R.drawable.ic_check_circle)
                binding.ivStatus.imageTintList = ColorStateList.valueOf(accentColor)

                binding.progressBar.visibility = View.GONE
                binding.tvProgress.visibility = View.GONE
            } else {
                val mutedIcon = ContextCompat.getColor(context, R.color.text_tertiary)
                val mutedBg = ContextCompat.getColor(context, R.color.background_tertiary)
                val progressColor = if (achievement.id.startsWith("streak_")) {
                    ContextCompat.getColor(context, R.color.fire_color)
                } else {
                    ContextCompat.getColor(context, R.color.primary_color)
                }

                binding.cardAchievement.alpha = 0.72f
                binding.cardAchievement.strokeWidth = 0

                binding.iconContainer.backgroundTintList = ColorStateList.valueOf(mutedBg)
                binding.ivIcon.imageTintList = ColorStateList.valueOf(mutedIcon)
                binding.ivStatus.visibility = View.GONE

                if (achievement.maxProgress > 1) {
                    binding.progressBar.visibility = View.VISIBLE
                    binding.tvProgress.visibility = View.VISIBLE
                    binding.progressBar.setIndicatorColor(progressColor)
                    binding.progressBar.max = achievement.maxProgress
                    binding.progressBar.progress = achievement.progress
                    binding.tvProgress.text = if (achievement.progressUnit.isNotBlank()) {
                        "${achievement.progress} / ${achievement.maxProgress} ${achievement.progressUnit}"
                    } else {
                        "${achievement.progress} / ${achievement.maxProgress}"
                    }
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
