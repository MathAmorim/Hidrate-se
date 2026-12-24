package com.mathamorim.hidratese.data

import com.mathamorim.hidratese.R
import com.mathamorim.hidratese.data.dao.UserDao
import com.mathamorim.hidratese.data.dao.WaterRecordDao
import com.mathamorim.hidratese.data.model.Achievement
import com.mathamorim.hidratese.data.model.WaterRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Calendar

class AchievementRepository(
    private val waterRecordDao: WaterRecordDao,
    private val userDao: UserDao
) {

    suspend fun getAchievements(): List<Achievement> = withContext(Dispatchers.IO) {
        val records = waterRecordDao.getAllRecords()
        val user = userDao.getUser()
        
        val achievements = mutableListOf<Achievement>()

        // --- Unique Achievements ---

        // 1. O Primeiro Gole (First Sip)
        achievements.add(
            Achievement(
                id = "first_sip",
                title = "O Primeiro Gole",
                description = "Registrou o primeiro consumo de água no aplicativo.",
                iconResId = R.drawable.ic_droplet,
                isUnlocked = records.isNotEmpty(),
                progress = if (records.isNotEmpty()) 1 else 0,
                maxProgress = 1
            )
        )

        // 2. Hidratação Expressa (Express Hydration - Notification)
        val hasNotificationSource = records.any { it.source == "NOTIFICATION" }
        achievements.add(
            Achievement(
                id = "express_hydration",
                title = "Hidratação Expressa",
                description = "Adicionou água diretamente pela Notificação.",
                iconResId = R.drawable.ic_bell,
                isUnlocked = hasNotificationSource,
                progress = if (hasNotificationSource) 1 else 0,
                maxProgress = 1
            )
        )

        // 3. Sempre à Mão (Always Handy - Widget)
        val hasWidgetSource = records.any { it.source == "WIDGET" }
        achievements.add(
            Achievement(
                id = "always_handy",
                title = "Sempre à Mão",
                description = "Adicionou água utilizando o Widget.",
                iconResId = R.drawable.ic_star, // Placeholder if no widget icon
                isUnlocked = hasWidgetSource,
                progress = if (hasWidgetSource) 1 else 0,
                maxProgress = 1
            )
        )

        // 4. Madrugador (Early Bird - Between 05:00 and 08:59)
        val hasEarlyDrink = records.any { isEarlyBirdTimestamp(it.timestamp) }
        achievements.add(
            Achievement(
                id = "early_bird",
                title = "Madrugador",
                description = "Bebeu água pela manhã (entre 05:00 e 09:00).",
                iconResId = R.drawable.ic_day_forecast,
                isUnlocked = hasEarlyDrink,
                progress = if (hasEarlyDrink) 1 else 0,
                maxProgress = 1
            )
        )

        // 5. Até a Última Gota (Last Drop - Last hour of active time)
        // Need user sleep time. Assuming format "HH:mm"
        var hasLastHourDrink = false
        if (user != null) {
            val sleepHour = user.sleepTime.split(":")[0].toIntOrNull() ?: 22
            hasLastHourDrink = records.any {
                val calendar = Calendar.getInstance()
                calendar.timeInMillis = it.timestamp
                val hour = calendar.get(Calendar.HOUR_OF_DAY)
                hour == (sleepHour - 1 + 24) % 24 // Simple check for previous hour
            }
        }
        achievements.add(
            Achievement(
                id = "last_drop",
                title = "Até a Última Gota",
                description = "Registrou consumo na última hora do seu horário ativo.",
                iconResId = R.drawable.ic_night_moon,
                isUnlocked = hasLastHourDrink,
                progress = if (hasLastHourDrink) 1 else 0,
                maxProgress = 1
            )
        )

        // 6. Super-Hidratado (200% goal)
        var hasSuperHydrated = false
        if (user != null && user.dailyGoal > 0) {
            val dailyTotals = records.groupBy { it.date }
                .mapValues { entry -> entry.value.sumOf { it.amount } }
            hasSuperHydrated = dailyTotals.any { it.value >= user.dailyGoal * 2 }
        }
        achievements.add(
            Achievement(
                id = "super_hydrated",
                title = "Super-Hidratado",
                description = "Atingiu 200% da meta diária em um único dia.",
                iconResId = R.drawable.ic_water_tank,
                isUnlocked = hasSuperHydrated,
                progress = if (hasSuperHydrated) 1 else 0,
                maxProgress = 1
            )
        )

        // --- Repetitive Achievements ---

        val maxStreak = if (user != null && user.dailyGoal > 0) {
            calculateMaxStreak(records, user.dailyGoal)
        } else {
            0
        }

        val streakLevels = listOf(3, 7, 14, 30, 100)
        streakLevels.forEachIndexed { index, target ->
            achievements.add(
                Achievement(
                    id = "streak_$target",
                    title = "Chama da Consistência Nível ${index + 1}",
                    description = "$target dias seguidos batendo a meta.",
                    iconResId = R.drawable.ic_fire,
                    isUnlocked = maxStreak >= target,
                    progress = minOf(maxStreak, target),
                    maxProgress = target,
                    progressUnit = "dias"
                )
            )
        }

        // Volume Calculation
        val totalVolume = records.sumOf { it.amount.toLong() } / 1000 // Liters
        val volumeLevels = listOf(10, 50, 100, 250)
        volumeLevels.forEachIndexed { index, target ->
            achievements.add(
                Achievement(
                    id = "volume_$target",
                    title = "Oceano Interior Nível ${index + 1}",
                    description = "Bebeu $target Litros no total.",
                    iconResId = R.drawable.ic_glass_water_full,
                    isUnlocked = totalVolume >= target,
                    progress = minOf(totalVolume.toInt(), target),
                    maxProgress = target,
                    progressUnit = "L"
                )
            )
        }

        // Goals Met Calculation
        var goalsMetCount = 0
        if (user != null && user.dailyGoal > 0) {
            val dailyTotals = records.groupBy { it.date }
                .mapValues { entry -> entry.value.sumOf { it.amount } }
            goalsMetCount = dailyTotals.count { it.value >= user.dailyGoal }
        }

        val goalLevels = listOf(10, 50, 365)
        goalLevels.forEachIndexed { index, target ->
            achievements.add(
                Achievement(
                    id = "goals_met_$target",
                    title = "Na Mosca Nível ${index + 1}",
                    description = "Bateu a meta $target vezes.",
                    iconResId = R.drawable.ic_target,
                    isUnlocked = goalsMetCount >= target,
                    progress = minOf(goalsMetCount, target),
                    maxProgress = target,
                    progressUnit = "metas"
                )
            )
        }

        achievements
    }

    companion object {
        private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

        internal fun isEarlyBirdTimestamp(
            timestamp: Long,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): Boolean {
            val hour = Instant.ofEpochMilli(timestamp).atZone(zoneId).hour
            return hour in 5..8
        }

        internal fun calculateMaxStreak(
            records: List<WaterRecord>,
            dailyGoal: Int,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): Int {
            if (records.isEmpty() || dailyGoal <= 0) return 0

            val dailyTotals = records.groupBy { record ->
                parseRecordDate(record, zoneId)
            }.mapValues { entry ->
                entry.value.sumOf { it.amount }
            }

            val successfulDates = dailyTotals
                .filterValues { it >= dailyGoal }
                .keys
                .sorted()

            if (successfulDates.isEmpty()) return 0

            var maxStreak = 1
            var currentStreak = 1
            for (i in 1 until successfulDates.size) {
                if (successfulDates[i] == successfulDates[i - 1].plusDays(1)) {
                    currentStreak++
                    if (currentStreak > maxStreak) maxStreak = currentStreak
                } else {
                    currentStreak = 1
                }
            }
            return maxStreak
        }

        private fun parseRecordDate(record: WaterRecord, zoneId: ZoneId): LocalDate {
            return runCatching { LocalDate.parse(record.date, DATE_FORMATTER) }
                .getOrElse {
                    Instant.ofEpochMilli(record.timestamp).atZone(zoneId).toLocalDate()
                }
        }
    }
}
