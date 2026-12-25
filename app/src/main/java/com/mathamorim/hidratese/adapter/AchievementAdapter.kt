package com.mathamorim.hidratese.adapter

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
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
            val accent = achievement.accentColor
            val accentR = Color.red(accent)
            val accentG = Color.green(accent)
            val accentB = Color.blue(accent)

            binding.tvTitle.text = achievement.title
            binding.tvDescription.text = achievement.description
            binding.ivIcon.setImageResource(achievement.iconResId)

            if (achievement.isUnlocked) {
                val badgeBg = Color.argb(48, accentR, accentG, accentB)
                val borderColor = Color.argb(150, accentR, accentG, accentB)
                val successColor = ContextCompat.getColor(context, R.color.success)

                binding.cardAchievement.alpha = 1.0f
                binding.cardAchievement.strokeWidth = (1.5f * density).toInt()
                binding.cardAchievement.strokeColor = borderColor

                binding.iconContainer.backgroundTintList = ColorStateList.valueOf(badgeBg)
                if (achievement.preserveIconColors) {
                    binding.ivIcon.imageTintList = null
                    binding.ivIcon.colorFilter = null
                } else {
                    binding.ivIcon.colorFilter = null
                    binding.ivIcon.imageTintList = ColorStateList.valueOf(accent)
                }

                binding.ivStatus.visibility = View.VISIBLE
                binding.ivStatus.setImageResource(R.drawable.ic_check_circle)
                binding.ivStatus.imageTintList = ColorStateList.valueOf(successColor)

                binding.progressBar.visibility = View.GONE
                binding.tvProgress.visibility = View.GONE
            } else {
                val mutedIcon = ContextCompat.getColor(context, R.color.text_tertiary)
                val mutedBg = ContextCompat.getColor(context, R.color.background_tertiary)

                binding.cardAchievement.alpha = 0.75f
                binding.cardAchievement.strokeWidth = 0

                binding.iconContainer.backgroundTintList = ColorStateList.valueOf(mutedBg)
                if (achievement.preserveIconColors) {
                    binding.ivIcon.imageTintList = null
                    binding.ivIcon.colorFilter = GRAYSCALE_FILTER
                } else {
                    binding.ivIcon.colorFilter = null
                    binding.ivIcon.imageTintList = ColorStateList.valueOf(mutedIcon)
                }
                binding.ivStatus.visibility = View.GONE

                if (achievement.maxProgress > 1) {
                    binding.progressBar.visibility = View.VISIBLE
                    binding.tvProgress.visibility = View.VISIBLE
                    binding.progressBar.setIndicatorColor(accent)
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

    companion object {
        private val GRAYSCALE_FILTER = ColorMatrixColorFilter(
            ColorMatrix().apply { setSaturation(0f) }
        )
    }
}
