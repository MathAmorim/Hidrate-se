package com.mathamorim.hidratese.util

import android.content.Context
import com.mathamorim.hidratese.R

object MotivationManager {

    private val fallbackGeneral = listOf(
        "Time to hydrate! 💧",
        "Your body is asking for water...",
        "Drink water and feel the difference!",
        "Hydrate for more energy! ⚡"
    )

    private val fallbackAlmostThere = listOf(
        "Almost there! 💪",
        "Halfway done already! 🚀",
        "Almost at your goal!",
        "Keep up the pace!"
    )

    private val fallbackGoalReached = listOf(
        "Goal Reached! 🎉",
        "You beat thirst today! 🔥",
        "Mission accomplished! 🏆"
    )

    fun getPhrase(context: Context, progressPercentage: Int): String {
        val arrayRes = when {
            progressPercentage >= 100 -> R.array.motivation_goal_reached
            progressPercentage >= 50 -> R.array.motivation_almost_there
            else -> R.array.motivation_general
        }
        val phrases = context.resources.getStringArray(arrayRes)
        return if (phrases.isNotEmpty()) phrases.random() else getPhrase(progressPercentage)
    }

    fun getPhrase(progressPercentage: Int): String {
        return when {
            progressPercentage >= 100 -> fallbackGoalReached.random()
            progressPercentage >= 50 -> fallbackAlmostThere.random()
            else -> fallbackGeneral.random()
        }
    }
}
