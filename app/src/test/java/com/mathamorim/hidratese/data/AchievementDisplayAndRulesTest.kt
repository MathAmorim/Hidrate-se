package com.mathamorim.hidratese.data

import com.mathamorim.hidratese.data.model.Achievement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class AchievementDisplayAndRulesTest {

    private val zone = ZoneId.of("America/Sao_Paulo")

    private fun millisAt(hour: Int, minute: Int): Long {
        return LocalDateTime.of(2026, 12, 24, hour, minute)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()
    }

    @Test
    fun `isLastActiveHourTimestamp matches exact 60 minutes before sleepTime`() {
        assertTrue(AchievementRepository.isLastActiveHourTimestamp(millisAt(18, 0), "19:00", zone))
        assertTrue(AchievementRepository.isLastActiveHourTimestamp(millisAt(18, 59), "19:00", zone))
        assertFalse(AchievementRepository.isLastActiveHourTimestamp(millisAt(17, 59), "19:00", zone))
        assertFalse(AchievementRepository.isLastActiveHourTimestamp(millisAt(19, 0), "19:00", zone))
    }

    @Test
    fun `isLastActiveHourTimestamp handles non-zero minutes and midnight wrap`() {
        assertTrue(AchievementRepository.isLastActiveHourTimestamp(millisAt(18, 30), "19:30", zone))
        assertFalse(AchievementRepository.isLastActiveHourTimestamp(millisAt(18, 29), "19:30", zone))
        assertTrue(AchievementRepository.isLastActiveHourTimestamp(millisAt(23, 45), "00:30", zone))
        assertTrue(AchievementRepository.isLastActiveHourTimestamp(millisAt(0, 29), "00:30", zone))
        assertFalse(AchievementRepository.isLastActiveHourTimestamp(millisAt(0, 30), "00:30", zone))
    }

    @Test
    fun `filterVisibleForDisplay keeps all unlocked and only next locked tier per series`() {
        val list = listOf(
            Achievement("unique_1", "U1", "", 0, isUnlocked = false),
            Achievement("streak_3", "S1", "", 0, isUnlocked = true, seriesKey = "streak"),
            Achievement("streak_7", "S2", "", 0, isUnlocked = false, seriesKey = "streak"),
            Achievement("streak_14", "S3", "", 0, isUnlocked = false, seriesKey = "streak"),
            Achievement("volume_10", "V1", "", 0, isUnlocked = false, seriesKey = "volume"),
            Achievement("volume_50", "V2", "", 0, isUnlocked = false, seriesKey = "volume")
        )

        val visible = AchievementRepository.filterVisibleForDisplay(list)
        assertEquals(listOf("unique_1", "streak_3", "streak_7", "volume_10"), visible.map { it.id })
    }
}
