package com.mathamorim.hidratese.util

/**
 * Pure JVM-testable formatting helpers for all app notifications:
 * - Permanent hydration panel (collapsed + expanded)
 * - Hydration reminder notification
 * - Daily goal reached notification
 */
object NotificationUiFormatter {

    const val CLOSE_TO_GOAL_THRESHOLD_ML = 500

    data class PermanentContent(
        val progressText: String,
        val percentage: Int,
        val percentageText: String,
        val progressBarValue: Int,
        val isGoalMet: Boolean,
        val streakText: String,
        val nextAlarmText: String,
        val statusLine: String,
        val fallbackTitle: String
    )

    data class ReminderContent(
        val title: String,
        val shortText: String,
        val expandedText: String,
        val subText: String
    )

    data class GoalReachedContent(
        val title: String,
        val shortText: String,
        val expandedText: String,
        val subText: String
    )

    fun formatSubText(percentage: Int, streakDays: Int): String =
        "${percentage.coerceAtLeast(0)}% • 🔥 ${streakDays.coerceAtLeast(0)}d"

    fun formatPermanentContent(
        currentMl: Int,
        goalMl: Int,
        streakDays: Int,
        nextAlarmTime: String,
        motivationPhrase: String
    ): PermanentContent {
        val safeCurrent = currentMl.coerceAtLeast(0)
        val safeGoal = goalMl.coerceAtLeast(0)
        val percentage = if (safeGoal > 0) (safeCurrent * 100 / safeGoal) else 0
        val isGoalMet = safeGoal > 0 && percentage >= 100
        val remaining = (safeGoal - safeCurrent).coerceAtLeast(0)
        val progressText = "${safeCurrent}ml / ${safeGoal}ml"
        val cleanAlarm = nextAlarmTime.ifBlank { "---" }
        val statusLine = if (isGoalMet) {
            motivationPhrase
        } else {
            "Faltam ${remaining}ml para a meta"
        }

        return PermanentContent(
            progressText = progressText,
            percentage = percentage,
            percentageText = "${percentage}%",
            progressBarValue = percentage.coerceIn(0, 100),
            isGoalMet = isGoalMet,
            streakText = "🔥 ${streakDays.coerceAtLeast(0)}d",
            nextAlarmText = "🔔 $cleanAlarm",
            statusLine = statusLine,
            fallbackTitle = "$progressText (${percentage}%)"
        )
    }

    fun formatReminderContent(
        currentMl: Int,
        goalMl: Int,
        streakDays: Int,
        motivationPhrase: String
    ): ReminderContent {
        val safeCurrent = currentMl.coerceAtLeast(0)
        val safeGoal = goalMl.coerceAtLeast(0)
        val percentage = if (safeGoal > 0) (safeCurrent * 100 / safeGoal) else 0
        val remaining = (safeGoal - safeCurrent).coerceAtLeast(0)

        val title = if (remaining in 1..CLOSE_TO_GOAL_THRESHOLD_ML) {
            "Faltam só ${remaining}ml para a meta! 🎯"
        } else {
            "Hora de se hidratar! 💧"
        }

        val summaryLine = if (remaining > 0) {
            "Hoje: ${safeCurrent}ml / ${safeGoal}ml (${percentage}%) • Faltam ${remaining}ml"
        } else {
            "Hoje: ${safeCurrent}ml / ${safeGoal}ml (${percentage}%)"
        }

        return ReminderContent(
            title = title,
            shortText = motivationPhrase,
            expandedText = "$motivationPhrase\n$summaryLine",
            subText = formatSubText(percentage, streakDays)
        )
    }

    fun formatGoalReachedContent(
        currentMl: Int,
        goalMl: Int,
        streakDays: Int,
        motivationPhrase: String
    ): GoalReachedContent {
        val safeCurrent = currentMl.coerceAtLeast(0)
        val safeGoal = goalMl.coerceAtLeast(0)
        val percentage = if (safeGoal > 0) (safeCurrent * 100 / safeGoal) else 100
        val safeStreak = streakDays.coerceAtLeast(0)
        val streakSuffix = if (safeStreak > 0) " • Sequência de ${safeStreak}d 🔥" else ""

        return GoalReachedContent(
            title = "Meta Batida! 🎉",
            shortText = "Você atingiu ${safeCurrent}ml hoje! $motivationPhrase",
            expandedText = "Você atingiu ${safeCurrent}ml / ${safeGoal}ml hoje$streakSuffix\n$motivationPhrase",
            subText = formatSubText(percentage, safeStreak)
        )
    }
}
