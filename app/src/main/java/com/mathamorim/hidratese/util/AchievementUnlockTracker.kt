package com.mathamorim.hidratese.util

import com.mathamorim.hidratese.data.model.Achievement

/**
 * Pure helper that determines which achievements were genuinely newly unlocked
 * by an action, without re-notifying previously unlocked or already-notified IDs.
 */
object AchievementUnlockTracker {

    data class Result(
        val newlyUnlocked: List<Achievement>,
        val updatedNotifiedIds: Set<String>
    )

    fun findNewlyUnlocked(
        unlockedBeforeIds: Set<String>,
        achievementsAfter: List<Achievement>,
        alreadyNotifiedIds: Set<String>
    ): Result {
        val newlyUnlocked = achievementsAfter.filter { achievement ->
            achievement.isUnlocked &&
                achievement.id !in unlockedBeforeIds &&
                achievement.id !in alreadyNotifiedIds
        }
        val updatedNotified = if (newlyUnlocked.isEmpty()) {
            alreadyNotifiedIds
        } else {
            alreadyNotifiedIds + newlyUnlocked.map { it.id }
        }
        return Result(
            newlyUnlocked = newlyUnlocked,
            updatedNotifiedIds = updatedNotified
        )
    }
}
