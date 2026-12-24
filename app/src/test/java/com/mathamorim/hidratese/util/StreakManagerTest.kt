package com.mathamorim.hidratese.util

import com.mathamorim.hidratese.data.model.WaterRecord
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class StreakManagerTest {

    private val zone = ZoneId.of("America/New_York") // Has DST transitions

    private fun recordOn(date: LocalDate, amount: Int): WaterRecord {
        val ts = date.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        return WaterRecord(amount = amount, date = "", timestamp = ts)
    }

    @Test
    fun `counts consecutive days across spring DST transition`() {
        // US spring-forward DST in 2026 is March 8 (23-hour day)
        val today = LocalDate.of(2026, 3, 9)
        val records = listOf(
            recordOn(LocalDate.of(2026, 3, 7), 2000),
            recordOn(LocalDate.of(2026, 3, 8), 2000),
            recordOn(LocalDate.of(2026, 3, 9), 2000)
        )

        assertEquals(3, StreakManager.calculateStreak(records, 2000, zone, today))
    }

    @Test
    fun `preserves active streak from yesterday when today is not yet completed`() {
        val today = LocalDate.of(2026, 5, 10)
        val records = listOf(
            recordOn(LocalDate.of(2026, 5, 8), 2000),
            recordOn(LocalDate.of(2026, 5, 9), 2500),
            recordOn(LocalDate.of(2026, 5, 10), 500)
        )

        assertEquals(2, StreakManager.calculateStreak(records, 2000, zone, today))
    }

    @Test
    fun `resets streak to zero when both today and yesterday missed goal`() {
        val today = LocalDate.of(2026, 5, 10)
        val records = listOf(
            recordOn(LocalDate.of(2026, 5, 7), 2000),
            recordOn(LocalDate.of(2026, 5, 8), 2000)
        )

        assertEquals(0, StreakManager.calculateStreak(records, 2000, zone, today))
    }

    @Test
    fun `calculateStreakFromDailyTotals handles month boundaries and ignores invalid dates`() {
        val today = LocalDate.of(2026, 2, 2)
        val totals = listOf(
            com.mathamorim.hidratese.data.model.DailyTotal("31/01/2026", 2000),
            com.mathamorim.hidratese.data.model.DailyTotal("01/02/2026", 2100),
            com.mathamorim.hidratese.data.model.DailyTotal("02/02/2026", 2000),
            com.mathamorim.hidratese.data.model.DailyTotal("invalid-date", 5000)
        )

        assertEquals(3, StreakManager.calculateStreakFromDailyTotals(totals, 2000, zone, today))
    }
}
