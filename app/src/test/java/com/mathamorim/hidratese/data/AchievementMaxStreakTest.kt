package com.mathamorim.hidratese.data

import com.mathamorim.hidratese.data.model.WaterRecord
import org.junit.Assert.assertEquals
import org.junit.Test

class AchievementMaxStreakTest {

    @Test
    fun `maxStreak handles month boundary correctly`() {
        val records = listOf(
            WaterRecord(amount = 2000, date = "30/01/2026", timestamp = 1L),
            WaterRecord(amount = 2000, date = "31/01/2026", timestamp = 2L),
            WaterRecord(amount = 2000, date = "01/02/2026", timestamp = 3L),
            WaterRecord(amount = 2000, date = "02/02/2026", timestamp = 4L)
        )

        assertEquals(4, AchievementRepository.calculateMaxStreak(records, dailyGoal = 2000))
    }

    @Test
    fun `maxStreak handles year boundary and picks longest historical run`() {
        val records = listOf(
            // 3-day streak across New Year
            WaterRecord(amount = 1000, date = "30/12/2025", timestamp = 1L),
            WaterRecord(amount = 1000, date = "30/12/2025", timestamp = 2L),
            WaterRecord(amount = 2000, date = "31/12/2025", timestamp = 3L),
            WaterRecord(amount = 2500, date = "01/01/2026", timestamp = 4L),
            // Gap on 02/01/2026
            // 2-day streak later
            WaterRecord(amount = 2000, date = "03/01/2026", timestamp = 5L),
            WaterRecord(amount = 2000, date = "04/01/2026", timestamp = 6L)
        )

        assertEquals(3, AchievementRepository.calculateMaxStreak(records, dailyGoal = 2000))
    }

    @Test
    fun `maxStreak returns 0 when goal is never met`() {
        val records = listOf(
            WaterRecord(amount = 500, date = "10/03/2026", timestamp = 1L),
            WaterRecord(amount = 800, date = "11/03/2026", timestamp = 2L)
        )

        assertEquals(0, AchievementRepository.calculateMaxStreak(records, dailyGoal = 2000))
    }
}
