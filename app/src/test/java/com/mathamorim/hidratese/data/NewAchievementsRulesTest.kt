package com.mathamorim.hidratese.data

import com.mathamorim.hidratese.data.model.WaterRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class NewAchievementsRulesTest {

    private val zone = ZoneId.of("America/Sao_Paulo")
    private val fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    private fun recordAt(
        date: LocalDate,
        hour: Int,
        minute: Int = 0,
        amount: Int = 2000,
        source: String = HydrationRepository.SOURCE_APP
    ): WaterRecord {
        val ts = LocalDateTime.of(date.year, date.month, date.dayOfMonth, hour, minute)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()
        return WaterRecord(amount = amount, date = date.format(fmt), timestamp = ts, source = source)
    }

    @Test
    fun `hasPerfectWeek requires Monday through Sunday all meeting goal`() {
        val monday = LocalDate.of(2026, 12, 21) // Monday
        val fullWeek = (0L..6L).map { recordAt(monday.plusDays(it), 10, amount = 2000) }
        assertTrue(AchievementRepository.hasPerfectWeek(fullWeek, 2000, zone))

        // Missing Sunday
        val sixDays = (0L..5L).map { recordAt(monday.plusDays(it), 10, amount = 2000) }
        assertFalse(AchievementRepository.hasPerfectWeek(sixDays, 2000, zone))

        // 7 consecutive days starting on Tuesday (not Mon-Sun calendar week)
        val tuesdayRun = (1L..7L).map { recordAt(monday.plusDays(it), 10, amount = 2000) }
        assertFalse(AchievementRepository.hasPerfectWeek(tuesdayRun, 2000, zone))
    }

    @Test
    fun `hasHydratedWeekend requires consecutive Saturday and Sunday`() {
        val saturday = LocalDate.of(2026, 12, 26)
        val sunday = saturday.plusDays(1)

        assertTrue(
            AchievementRepository.hasHydratedWeekend(
                listOf(recordAt(saturday, 10, amount = 2000), recordAt(sunday, 11, amount = 2000)),
                2000,
                zone
            )
        )
        assertFalse(
            AchievementRepository.hasHydratedWeekend(
                listOf(recordAt(saturday, 10, amount = 2000), recordAt(sunday, 11, amount = 1000)),
                2000,
                zone
            )
        )
    }

    @Test
    fun `hasSteadyPaceDay requires at least 6 distinct hours on same day`() {
        val day = LocalDate.of(2026, 12, 24)
        val fiveHours = listOf(8, 10, 12, 14, 16, 16).map { recordAt(day, it, amount = 300) }
        assertFalse(AchievementRepository.hasSteadyPaceDay(fiveHours, 6, zone))

        val sixHours = listOf(8, 10, 12, 14, 16, 19).map { recordAt(day, it, amount = 300) }
        assertTrue(AchievementRepository.hasSteadyPaceDay(sixHours, 6, zone))
    }

    @Test
    fun `hasHalfwayByNoon requires at least 50 percent before 12h00`() {
        val day = LocalDate.of(2026, 12, 24)
        val beforeNoon = listOf(
            recordAt(day, 9, 0, amount = 500),
            recordAt(day, 11, 59, amount = 500)
        )
        assertTrue(AchievementRepository.hasHalfwayByNoon(beforeNoon, 2000, zone))

        val atNoon = listOf(
            recordAt(day, 9, 0, amount = 500),
            recordAt(day, 12, 0, amount = 1500)
        )
        assertFalse(AchievementRepository.hasHalfwayByNoon(atNoon, 2000, zone))
    }

    @Test
    fun `hasComebackAfterGap triggers only after 2 or more missed days`() {
        val d1 = LocalDate.of(2026, 12, 10)
        // Only 1 missed day (d1+1)
        val oneMissed = listOf(recordAt(d1, 10), recordAt(d1.plusDays(2), 10))
        assertFalse(AchievementRepository.hasComebackAfterGap(oneMissed, 2000, 2, zone))

        // 2 missed days (d1+1, d1+2)
        val twoMissed = listOf(recordAt(d1, 10), recordAt(d1.plusDays(3), 10))
        assertTrue(AchievementRepository.hasComebackAfterGap(twoMissed, 2000, 2, zone))
    }

    @Test
    fun `hasAllSourcesInSingleDay requires APP NOTIFICATION and WIDGET on same date`() {
        val d1 = LocalDate.of(2026, 12, 24)
        val d2 = d1.plusDays(1)

        val splitDays = listOf(
            recordAt(d1, 9, amount = 200, source = HydrationRepository.SOURCE_APP),
            recordAt(d1, 11, amount = 200, source = HydrationRepository.SOURCE_NOTIFICATION),
            recordAt(d2, 14, amount = 200, source = HydrationRepository.SOURCE_WIDGET)
        )
        assertFalse(AchievementRepository.hasAllSourcesInSingleDay(splitDays, zone))

        val sameDay = listOf(
            recordAt(d1, 9, amount = 200, source = HydrationRepository.SOURCE_APP),
            recordAt(d1, 11, amount = 200, source = HydrationRepository.SOURCE_NOTIFICATION),
            recordAt(d1, 14, amount = 200, source = HydrationRepository.SOURCE_WIDGET)
        )
        assertTrue(AchievementRepository.hasAllSourcesInSingleDay(sameDay, zone))
    }

    @Test
    fun `countEarlyBirdDays counts distinct days not multiple sips on same morning`() {
        val d1 = LocalDate.of(2026, 12, 24)
        val d2 = LocalDate.of(2026, 12, 25)
        val records = listOf(
            recordAt(d1, 6, 0, amount = 200),
            recordAt(d1, 7, 30, amount = 300),
            recordAt(d2, 8, 15, amount = 200),
            recordAt(d2, 3, 30, amount = 200) // late night, excluded
        )
        assertEquals(2, AchievementRepository.countEarlyBirdDays(records, zone))
    }
}
