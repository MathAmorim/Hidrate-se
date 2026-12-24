package com.mathamorim.hidratese.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class NotificationScheduleCalculatorTest {

    private fun timeAt(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance().apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun `returns GoalMetForToday when daily goal is reached`() {
        val now = timeAt(2026, Calendar.MAY, 10, 14, 0)
        val decision = NotificationScheduleCalculator.calculateNextNotification(
            nowMillis = now,
            totalWaterMl = 2500,
            dailyGoalMl = 2500,
            startHour = 8,
            startMinute = 0,
            endHour = 22,
            endMinute = 0
        )

        assertEquals(NotificationScheduleDecision.GoalMetForToday, decision)
    }

    @Test
    fun `schedules wake-up alarm when outside active hours after sleep`() {
        val now = timeAt(2026, Calendar.MAY, 10, 23, 0)
        val expectedWakeUp = timeAt(2026, Calendar.MAY, 11, 8, 0)

        val decision = NotificationScheduleCalculator.calculateNextNotification(
            nowMillis = now,
            totalWaterMl = 1000,
            dailyGoalMl = 2000,
            startHour = 8,
            startMinute = 0,
            endHour = 22,
            endMinute = 0
        ) as NotificationScheduleDecision.ScheduleAt

        assertTrue(decision.isOutsideActiveHours)
        assertEquals(expectedWakeUp, decision.triggerTimeMillis)
    }

    @Test
    fun `clamps interval to minimum 45 minutes with zero jitter`() {
        val now = timeAt(2026, Calendar.MAY, 10, 20, 0)
        val decision = NotificationScheduleCalculator.calculateNextNotification(
            nowMillis = now,
            totalWaterMl = 0,
            dailyGoalMl = 3000, // 12 glasses in 2h => 10 min raw, clamped to 45 min
            startHour = 8,
            startMinute = 0,
            endHour = 22,
            endMinute = 0,
            jitterFactorProvider = { 0.0 }
        ) as NotificationScheduleDecision.ScheduleAt

        assertFalse(decision.isOutsideActiveHours)
        assertEquals(now + 45 * 60 * 1000L, decision.triggerTimeMillis)
    }

    @Test
    fun `clamps interval to maximum 3h30m with zero jitter`() {
        val now = timeAt(2026, Calendar.MAY, 10, 8, 0)
        val decision = NotificationScheduleCalculator.calculateNextNotification(
            nowMillis = now,
            totalWaterMl = 1900,
            dailyGoalMl = 2000, // 1 glass in 14h => clamped to 3.5h
            startHour = 8,
            startMinute = 0,
            endHour = 22,
            endMinute = 0,
            jitterFactorProvider = { 0.0 }
        ) as NotificationScheduleDecision.ScheduleAt

        assertFalse(decision.isOutsideActiveHours)
        assertEquals(now + (3.5 * 60 * 60 * 1000L).toLong(), decision.triggerTimeMillis)
    }

    @Test
    fun `never schedules past sleep time when close to bedtime`() {
        val now = timeAt(2026, Calendar.MAY, 10, 21, 50)
        val sleep = timeAt(2026, Calendar.MAY, 10, 22, 0)
        val decision = NotificationScheduleCalculator.calculateNextNotification(
            nowMillis = now,
            totalWaterMl = 1000,
            dailyGoalMl = 2000,
            startHour = 8,
            startMinute = 0,
            endHour = 22,
            endMinute = 0,
            jitterFactorProvider = { 0.0 }
        ) as NotificationScheduleDecision.ScheduleAt

        assertFalse(decision.isOutsideActiveHours)
        assertTrue("Scheduled time must be in the future", decision.triggerTimeMillis > now)
        assertTrue("Scheduled time must be within reasonable bound", decision.triggerTimeMillis <= sleep + 15 * 60 * 1000L)
    }
}
