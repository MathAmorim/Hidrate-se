package com.mathamorim.hidratese.util

import com.mathamorim.hidratese.data.model.Achievement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AchievementUnlockTrackerTest {

    private fun achievement(id: String, unlocked: Boolean) = Achievement(
        id = id,
        title = "Title $id",
        description = "Desc $id",
        iconResId = 0,
        isUnlocked = unlocked
    )

    @Test
    fun emitsNewlyUnlockedAchievementAndRecordsId() {
        val result = AchievementUnlockTracker.findNewlyUnlocked(
            unlockedBeforeIds = emptySet(),
            achievementsAfter = listOf(
                achievement("first_sip", true),
                achievement("streak_7", false)
            ),
            alreadyNotifiedIds = emptySet()
        )

        assertEquals(listOf("first_sip"), result.newlyUnlocked.map { it.id })
        assertEquals(setOf("first_sip"), result.updatedNotifiedIds)
    }

    @Test
    fun doesNotEmitPreviouslyUnlockedAchievements() {
        val result = AchievementUnlockTracker.findNewlyUnlocked(
            unlockedBeforeIds = setOf("first_sip"),
            achievementsAfter = listOf(
                achievement("first_sip", true),
                achievement("halfway_noon", true)
            ),
            alreadyNotifiedIds = emptySet()
        )

        assertEquals(listOf("halfway_noon"), result.newlyUnlocked.map { it.id })
        assertEquals(setOf("halfway_noon"), result.updatedNotifiedIds)
    }

    @Test
    fun doesNotReEmitAlreadyNotifiedAfterDeleteAndReAdd() {
        val result = AchievementUnlockTracker.findNewlyUnlocked(
            unlockedBeforeIds = emptySet(),
            achievementsAfter = listOf(achievement("first_sip", true)),
            alreadyNotifiedIds = setOf("first_sip")
        )

        assertTrue(result.newlyUnlocked.isEmpty())
        assertEquals(setOf("first_sip"), result.updatedNotifiedIds)
    }
}
