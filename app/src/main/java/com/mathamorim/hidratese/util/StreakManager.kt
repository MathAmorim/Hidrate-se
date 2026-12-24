package com.mathamorim.hidratese.util

import com.mathamorim.hidratese.data.model.DailyTotal
import com.mathamorim.hidratese.data.model.WaterRecord
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object StreakManager {

    private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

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

        return calculateStreakFromMap(dailyTotals, dailyGoal, today)
    }

    fun calculateStreakFromDailyTotals(
        dailyTotals: List<DailyTotal>,
        dailyGoal: Int,
        zoneId: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zoneId)
    ): Int {
        if (dailyTotals.isEmpty() || dailyGoal <= 0) return 0

        val totalsByDate = buildMap<LocalDate, Int> {
            dailyTotals.forEach { item ->
                val date = runCatching { LocalDate.parse(item.date, DATE_FORMATTER) }.getOrNull()
                    ?: return@forEach
                put(date, (get(date) ?: 0) + item.totalAmount)
            }
        }

        return calculateStreakFromMap(totalsByDate, dailyGoal, today)
    }

    private fun calculateStreakFromMap(
        dailyTotals: Map<LocalDate, Int>,
        dailyGoal: Int,
        today: LocalDate
    ): Int {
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
