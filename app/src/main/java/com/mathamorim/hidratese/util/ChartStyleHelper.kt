package com.mathamorim.hidratese.util

/**
 * Pure styling helpers for hydration charts (JVM-testable without android.graphics.Color).
 */
object ChartStyleHelper {

    const val COLOR_GOAL_MET: Int = 0xFF06B6D4.toInt()
    const val COLOR_BELOW_GOAL: Int = 0xFF475569.toInt()
    const val COLOR_ZERO: Int = 0xFF334155.toInt()

    fun resolveBarColor(amountMl: Int, dailyGoalMl: Int): Int = when {
        amountMl <= 0 -> COLOR_ZERO
        dailyGoalMl > 0 && amountMl >= dailyGoalMl -> COLOR_GOAL_MET
        else -> COLOR_BELOW_GOAL
    }

    fun resolveBarColors(amounts: List<Int>, dailyGoalMl: Int): List<Int> =
        amounts.map { resolveBarColor(it, dailyGoalMl) }

    fun computeAxisMaximum(amounts: List<Int>, dailyGoalMl: Int): Float {
        val maxVal = maxOf(amounts.maxOrNull() ?: 0, dailyGoalMl, 500)
        return (maxVal * 1.18f)
    }
}
