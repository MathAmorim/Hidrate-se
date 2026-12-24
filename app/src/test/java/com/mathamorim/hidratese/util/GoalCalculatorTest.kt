package com.mathamorim.hidratese.util

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class GoalCalculatorTest {

    private val zone = ZoneId.of("UTC")

    @Test
    fun `age calculation handles birthday before and after today`() {
        val today = LocalDate.of(2026, 6, 15)
        val birthBefore = LocalDate.of(2000, 6, 14).atStartOfDay(zone).toInstant().toEpochMilli()
        val birthAfter = LocalDate.of(2000, 6, 16).atStartOfDay(zone).toInstant().toEpochMilli()

        assertEquals(26, GoalCalculator.calculateAge(birthBefore, zone, today))
        assertEquals(25, GoalCalculator.calculateAge(birthAfter, zone, today))
    }

    @Test
    fun `multiplier boundaries match medical table`() {
        assertEquals(40, GoalCalculator.getMultiplier(17))
        assertEquals(35, GoalCalculator.getMultiplier(18))
        assertEquals(35, GoalCalculator.getMultiplier(55))
        assertEquals(30, GoalCalculator.getMultiplier(56))
        assertEquals(30, GoalCalculator.getMultiplier(65))
        assertEquals(25, GoalCalculator.getMultiplier(66))
    }

    @Test
    fun `non-positive weight returns zero goal`() {
        assertEquals(0, GoalCalculator.calculateDailyGoal(0f, 25))
        assertEquals(0, GoalCalculator.calculateDailyGoal(-10f, 25))
    }
}
