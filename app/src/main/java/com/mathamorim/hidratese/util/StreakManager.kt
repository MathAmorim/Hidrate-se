package com.mathamorim.hidratese.util

import com.mathamorim.hidratese.data.model.WaterRecord
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

object StreakManager {

    fun calculateStreak(
        records: List<WaterRecord>,
        dailyGoal: Int,
        zoneId: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zoneId)
    ): Int {
        if (records.isEmpty() || dailyGoal <= 0) return 0

        val dailyTotals = records.groupBy { record ->
            Instant.ofEpochMilli(record.timestamp).atZone(zoneId).toLocalDate()
        }.mapValues { entry ->
            entry.value.sumOf { it.amount }
        }

        val successfulDays = dailyTotals
            .filterValues { it >= dailyGoal }
            .keys

        if (successfulDays.isEmpty()) return 0

        val yesterday = today.minusDays(1)
        var currentCheck = when {
            successfulDays.contains(today) -> today
            successfulDays.contains(yesterday) -> yesterday
            else -> return 0
        }

        var streak = 0
        while (successfulDays.contains(currentCheck)) {
            streak++
            currentCheck = currentCheck.minusDays(1)
        }
        return streak
    }
}
