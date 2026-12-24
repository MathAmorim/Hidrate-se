package com.mathamorim.hidratese.util

import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId

object GoalCalculator {

    fun calculateAge(
        birthDateMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zoneId)
    ): Int {
        val birthDate = Instant.ofEpochMilli(birthDateMillis).atZone(zoneId).toLocalDate()
        return Period.between(birthDate, today).years.coerceAtLeast(0)
    }

    fun getMultiplier(age: Int): Int {
        return when {
            age <= 17 -> 40
            age in 18..55 -> 35
            age in 56..65 -> 30
            else -> 25
        }
    }

    fun calculateDailyGoal(weightKg: Float, age: Int): Int {
        if (weightKg <= 0f) return 0
        return (weightKg * getMultiplier(age)).toInt()
    }
}
