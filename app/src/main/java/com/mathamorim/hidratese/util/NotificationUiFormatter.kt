package com.mathamorim.hidratese.util

import android.content.Context
import com.mathamorim.hidratese.R

/**
 * Pure JVM-testable formatting helpers for all app notifications:
 * - Permanent hydration panel (collapsed + expanded)
 * - Hydration reminder notification
 * - Daily goal reached notification
 */
object NotificationUiFormatter {

    const val CLOSE_TO_GOAL_THRESHOLD_ML = 500

    data class Labels(
        val reminderTitleDefault: String = "Hora de se hidratar! 💧",
        val reminderTitleCloseFormat: String = "Faltam só %1\$dml para a meta! 🎯",
        val reminderSummaryRemainingFormat: String = "Hoje: %1\$dml / %2\$dml (%3\$d%%) • Faltam %4\$dml",
        val reminderSummaryDoneFormat: String = "Hoje: %1\$dml / %2\$dml (%3\$d%%)",
        val permanentRemainingFormat: String = "Faltam %1\$dml para a meta",
        val goalTitle: String = "Meta Batida! 🎉",
        val goalShortFormat: String = "Você atingiu %1\$dml hoje! %2\$s",
        val goalExpandedFormat: String = "Você atingiu %1\$dml / %2\$dml hoje%3\$s\n%4\$s",
        val goalStreakSuffixFormat: String = " • Sequência de %1\$dd 🔥"
    ) {
        companion object {
            fun fromContext(context: Context): Labels = Labels(
                reminderTitleDefault = context.getString(R.string.notif_reminder_title_default),
                reminderTitleCloseFormat = context.getString(R.string.notif_reminder_title_close_format),
                reminderSummaryRemainingFormat = context.getString(R.string.notif_reminder_summary_remaining_format),
                reminderSummaryDoneFormat = context.getString(R.string.notif_reminder_summary_done_format),
                permanentRemainingFormat = context.getString(R.string.notif_permanent_remaining_format),
                goalTitle = context.getString(R.string.notif_goal_title),
                goalShortFormat = context.getString(R.string.notif_goal_short_format),
                goalExpandedFormat = context.getString(R.string.notif_goal_expanded_format),
                goalStreakSuffixFormat = context.getString(R.string.notif_goal_streak_suffix_format)
            )
        }
    }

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
        motivationPhrase: String,
        labels: Labels = Labels()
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
            String.format(labels.permanentRemainingFormat, remaining)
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
        motivationPhrase: String,
        labels: Labels = Labels()
    ): ReminderContent {
        val safeCurrent = currentMl.coerceAtLeast(0)
        val safeGoal = goalMl.coerceAtLeast(0)
        val percentage = if (safeGoal > 0) (safeCurrent * 100 / safeGoal) else 0
        val remaining = (safeGoal - safeCurrent).coerceAtLeast(0)

        val title = if (remaining in 1..CLOSE_TO_GOAL_THRESHOLD_ML) {
            String.format(labels.reminderTitleCloseFormat, remaining)
        } else {
            labels.reminderTitleDefault
        }

        val summaryLine = if (remaining > 0) {
            String.format(labels.reminderSummaryRemainingFormat, safeCurrent, safeGoal, percentage, remaining)
        } else {
            String.format(labels.reminderSummaryDoneFormat, safeCurrent, safeGoal, percentage)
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
        motivationPhrase: String,
        labels: Labels = Labels()
    ): GoalReachedContent {
        val safeCurrent = currentMl.coerceAtLeast(0)
        val safeGoal = goalMl.coerceAtLeast(0)
        val percentage = if (safeGoal > 0) (safeCurrent * 100 / safeGoal) else 100
        val safeStreak = streakDays.coerceAtLeast(0)
        val streakSuffix = if (safeStreak > 0) {
            String.format(labels.goalStreakSuffixFormat, safeStreak)
        } else {
            ""
        }

        return GoalReachedContent(
            title = labels.goalTitle,
            shortText = String.format(labels.goalShortFormat, safeCurrent, motivationPhrase),
            expandedText = String.format(labels.goalExpandedFormat, safeCurrent, safeGoal, streakSuffix, motivationPhrase),
            subText = formatSubText(percentage, safeStreak)
        )
    }
}
