package com.mathamorim.hidratese.cloud

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure formatting and privacy rules for displaying a friend's daily hydration status.
 *
 * Deliberately exposes only percentage, goal-met flag, streak, and opt-in birthday (day/month only).
 * Never exposes last drink time, exact ml, weight, age, birth year, or sleep schedule.
 */
object FriendStatusFormatter {

    data class RawFriendProfile(
        val publicUuid: String,
        val displayName: String,
        val friendCode: String,
        val todayDate: String,
        val todayPercent: Int,
        val todayGoalMet: Boolean,
        val currentStreak: Int,
        val sharingEnabled: Boolean,
        val shareBirthday: Boolean,
        val birthdayDayMonth: String
    )

    data class DisplayStatus(
        val publicUuid: String,
        val displayName: String,
        val initials: String,
        val effectivePercent: Int,
        val effectiveGoalMet: Boolean,
        val currentStreak: Int,
        val isSharingEnabled: Boolean,
        val isBirthdayToday: Boolean
    )

    fun format(
        profile: RawFriendProfile,
        currentDateDdMmYyyy: String
    ): DisplayStatus {
        val isSameDay = profile.todayDate == currentDateDdMmYyyy
        val effectivePercent = if (profile.sharingEnabled && isSameDay) {
            profile.todayPercent.coerceIn(0, 999)
        } else {
            0
        }
        val effectiveGoalMet = profile.sharingEnabled && isSameDay && (profile.todayGoalMet || effectivePercent >= 100)
        val todayDayMonth = if (currentDateDdMmYyyy.length >= 5) currentDateDdMmYyyy.substring(0, 5) else ""
        val isBirthdayToday = profile.shareBirthday
            && todayDayMonth.isNotBlank()
            && profile.birthdayDayMonth == todayDayMonth

        return DisplayStatus(
            publicUuid = profile.publicUuid,
            displayName = profile.displayName.ifBlank { "Hidrate-se" },
            initials = extractInitials(profile.displayName),
            effectivePercent = effectivePercent,
            effectiveGoalMet = effectiveGoalMet,
            currentStreak = if (profile.sharingEnabled) profile.currentStreak.coerceAtLeast(0) else 0,
            isSharingEnabled = profile.sharingEnabled,
            isBirthdayToday = isBirthdayToday
        )
    }

    fun extractDayMonth(birthDateMillis: Long): String {
        if (birthDateMillis <= 0L) return ""
        return SimpleDateFormat("dd/MM", Locale.US).format(Date(birthDateMillis))
    }

    fun extractInitials(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            parts.isEmpty() -> "?"
            parts.size == 1 -> parts[0].take(2).uppercase(Locale.getDefault())
            else -> "${parts.first().first()}${parts.last().first()}".uppercase(Locale.getDefault())
        }
    }
}
