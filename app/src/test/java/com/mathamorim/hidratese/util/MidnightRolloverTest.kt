package com.mathamorim.hidratese.util

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class MidnightRolloverTest {

    private val zone = ZoneId.of("America/Sao_Paulo")

    @Test
    fun nextMidnightPointsToFiveSecondsPastNextDayStart() {
        val now = LocalDateTime.of(2026, 12, 25, 14, 30, 0).atZone(zone).toInstant().toEpochMilli()
        val nextMidnight = NotificationScheduleCalculator.calculateNextMidnightMillis(now, zone)
        val expected = LocalDateTime.of(2026, 12, 26, 0, 0, 5).atZone(zone).toInstant().toEpochMilli()

        assertEquals(expected, nextMidnight)
    }

    @Test
    fun nextMidnightHandlesEndOfYearAndLateNightCorrectly() {
        val lateDec31 = LocalDateTime.of(2026, 12, 31, 23, 59, 59).atZone(zone).toInstant().toEpochMilli()
        val nextMidnight = NotificationScheduleCalculator.calculateNextMidnightMillis(lateDec31, zone)
        val actualDateTime = Instant.ofEpochMilli(nextMidnight).atZone(zone).toLocalDateTime()

        assertEquals(LocalDateTime.of(2027, 1, 1, 0, 0, 5), actualDateTime)
    }
}
