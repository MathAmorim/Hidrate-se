package com.mathamorim.hidratese.util

import java.util.Calendar

sealed class NotificationScheduleDecision {
    data object GoalMetForToday : NotificationScheduleDecision()
    data class ScheduleAt(val triggerTimeMillis: Long, val isOutsideActiveHours: Boolean) : NotificationScheduleDecision()
}

object NotificationScheduleCalculator {

    private const val STANDARD_GLASS_ML = 250f
    private const val MIN_INTERVAL_MILLIS = 45 * 60 * 1000L
    private const val MAX_INTERVAL_MILLIS = (3.5 * 60 * 60 * 1000L).toLong()
    private const val SAFE_MARGIN_MILLIS = 15 * 60 * 1000L

    fun resolveActiveWindow(
        nowMillis: Long,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int
    ): Pair<Long, Long> {
        val wakeUp = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, startHour)
            set(Calendar.MINUTE, startMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val sleep = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, endHour)
            set(Calendar.MINUTE, endMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        if (sleep.timeInMillis <= wakeUp.timeInMillis) {
            if (nowMillis < sleep.timeInMillis) {
                wakeUp.add(Calendar.DAY_OF_YEAR, -1)
            } else {
                sleep.add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        return wakeUp.timeInMillis to sleep.timeInMillis
    }

    fun calculateNextNotification(
        nowMillis: Long,
        totalWaterMl: Int,
        dailyGoalMl: Int,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        jitterFactorProvider: () -> Double = { (-20..20).random() / 100.0 }
    ): NotificationScheduleDecision {
        if (dailyGoalMl <= 0 || totalWaterMl >= dailyGoalMl) {
            return NotificationScheduleDecision.GoalMetForToday
        }

        val (wakeUpMillis, sleepMillis) = resolveActiveWindow(
            nowMillis = nowMillis,
            startHour = startHour,
            startMinute = startMinute,
            endHour = endHour,
            endMinute = endMinute
        )

        if (nowMillis < wakeUpMillis || nowMillis >= sleepMillis) {
            val nextWakeUp = if (nowMillis >= sleepMillis) {
                Calendar.getInstance().apply {
                    timeInMillis = wakeUpMillis
                    add(Calendar.DAY_OF_YEAR, 1)
                }.timeInMillis
            } else {
                wakeUpMillis
            }
            return NotificationScheduleDecision.ScheduleAt(
                triggerTimeMillis = nextWakeUp,
                isOutsideActiveHours = true
            )
        }

        val remainingWater = dailyGoalMl - totalWaterMl
        val glassesRemaining = (remainingWater.toFloat() / STANDARD_GLASS_ML).coerceAtLeast(1f)
        val timeRemainingMillis = sleepMillis - nowMillis

        val baseIntervalMillis = (timeRemainingMillis / glassesRemaining)
            .toLong()
            .coerceIn(MIN_INTERVAL_MILLIS, MAX_INTERVAL_MILLIS)

        val jitterMillis = (baseIntervalMillis * jitterFactorProvider()).toLong()
        var nextAlarmTime = nowMillis + baseIntervalMillis + jitterMillis

        if (nextAlarmTime > sleepMillis) {
            nextAlarmTime = sleepMillis - SAFE_MARGIN_MILLIS
        }
        if (nextAlarmTime <= nowMillis) {
            nextAlarmTime = nowMillis + SAFE_MARGIN_MILLIS
        }

        return NotificationScheduleDecision.ScheduleAt(
            triggerTimeMillis = nextAlarmTime,
            isOutsideActiveHours = false
        )
    }

    /**
     * Returns the epoch millis for 00:00:05 of the next calendar day in [zoneId],
     * guaranteeing that midnight rollover refreshes run strictly inside the new day.
     */
    fun calculateNextMidnightMillis(
        nowMillis: Long,
        zoneId: java.time.ZoneId = java.time.ZoneId.systemDefault()
    ): Long {
        val nextDay = java.time.Instant.ofEpochMilli(nowMillis)
            .atZone(zoneId)
            .toLocalDate()
            .plusDays(1)
        return nextDay.atStartOfDay(zoneId)
            .plusSeconds(5)
            .toInstant()
            .toEpochMilli()
    }
}
