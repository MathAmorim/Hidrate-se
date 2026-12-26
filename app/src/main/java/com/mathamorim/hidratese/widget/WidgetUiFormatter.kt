package com.mathamorim.hidratese.widget

/**
 * Pure JVM-testable formatting and layout decision helpers for home screen widgets.
 */
object WidgetUiFormatter {

    enum class LayoutMode {
        COMPACT_4X1,
        WIDE_5X1,
        EXPANDED_4X2
    }

    enum class CircularLayoutMode {
        COMPACT_2X2,
        WIDE_HORIZONTAL
    }

    data class ProgressSummary(
        val currentMl: Int,
        val goalMl: Int,
        val percentage: Int,
        val progressBarValue: Int,
        val isGoalMet: Boolean,
        val progressText: String,
        val percentageText: String
    )

    const val EXPANDED_MIN_HEIGHT_DP = 110
    const val WIDE_BAR_MIN_WIDTH_DP = 310
    const val CIRCULAR_TWO_BUTTONS_MIN_WIDTH_DP = 175
    const val CIRCULAR_THREE_BUTTONS_MIN_WIDTH_DP = 250

    fun chooseLayoutMode(minWidthDp: Int, minHeightDp: Int): LayoutMode = when {
        minHeightDp >= EXPANDED_MIN_HEIGHT_DP -> LayoutMode.EXPANDED_4X2
        minWidthDp >= WIDE_BAR_MIN_WIDTH_DP -> LayoutMode.WIDE_5X1
        else -> LayoutMode.COMPACT_4X1
    }

    fun chooseCircularLayoutMode(minWidthDp: Int): CircularLayoutMode =
        if (minWidthDp >= CIRCULAR_TWO_BUTTONS_MIN_WIDTH_DP) {
            CircularLayoutMode.WIDE_HORIZONTAL
        } else {
            CircularLayoutMode.COMPACT_2X2
        }

    fun chooseCircularButtonSlots(minWidthDp: Int, configuredCount: Int): Int {
        val maxAllowed = WidgetPrefs.sanitizeButtonCount(configuredCount)
        return when {
            minWidthDp >= CIRCULAR_THREE_BUTTONS_MIN_WIDTH_DP -> maxAllowed
            minWidthDp >= CIRCULAR_TWO_BUTTONS_MIN_WIDTH_DP -> minOf(2, maxAllowed)
            else -> 1
        }
    }

    fun formatProgress(currentMl: Int, goalMl: Int): ProgressSummary {
        val safeCurrent = currentMl.coerceAtLeast(0)
        val safeGoal = goalMl.coerceAtLeast(0)
        val percentage = if (safeGoal > 0) (safeCurrent * 100 / safeGoal) else 0
        return ProgressSummary(
            currentMl = safeCurrent,
            goalMl = safeGoal,
            percentage = percentage,
            progressBarValue = percentage.coerceIn(0, 100),
            isGoalMet = safeGoal > 0 && percentage >= 100,
            progressText = "${safeCurrent}ml / ${safeGoal}ml",
            percentageText = "${percentage}%"
        )
    }

    fun formatButtonLabel(amountMl: Int, includeUnit: Boolean): String =
        if (includeUnit) "+${amountMl}ml" else "+${amountMl}"

    fun formatCompactStreak(streakDays: Int): String = "${streakDays.coerceAtLeast(0)}d"
}
