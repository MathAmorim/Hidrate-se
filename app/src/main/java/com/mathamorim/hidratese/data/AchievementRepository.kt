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
                accentColor = COLOR_FIRST_SIP,
                isUnlocked = records.isNotEmpty(),
                progress = if (records.isNotEmpty()) 1 else 0,
                maxProgress = 1
            )
        )

        // 2. Hidratação Expressa (Express Hydration - Notification)
        val hasNotificationSource = records.any { it.source == HydrationRepository.SOURCE_NOTIFICATION }
        achievements.add(
            Achievement(
                id = "express_hydration",
                title = "Hidratação Expressa",
                description = "Adicionou água diretamente pela Notificação.",
                iconResId = R.drawable.ic_bell_colored,
                accentColor = COLOR_NOTIFICATION,
                preserveIconColors = true,
                isUnlocked = hasNotificationSource,
                progress = if (hasNotificationSource) 1 else 0,
                maxProgress = 1
            )
        )

        // 3. Sempre à Mão (Always Handy - Widget)
        val hasWidgetSource = records.any { it.source == HydrationRepository.SOURCE_WIDGET }
        achievements.add(
            Achievement(
                id = "always_handy",
                title = "Sempre à Mão",
                description = "Adicionou água utilizando o Widget.",
                iconResId = R.drawable.ic_star,
                accentColor = COLOR_WIDGET,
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
                accentColor = COLOR_EARLY_BIRD,
                preserveIconColors = true,
                isUnlocked = hasEarlyDrink,
                progress = if (hasEarlyDrink) 1 else 0,
                maxProgress = 1
            )
        )

        // 5. Até a Última Gota (Last Drop - Exact last 60 minutes before sleepTime)
        val hasLastHourDrink = if (user != null) {
            records.any { isLastActiveHourTimestamp(it.timestamp, user.sleepTime) }
        } else {
            false
        }
        achievements.add(
            Achievement(
                id = "last_drop",
                title = "Até a Última Gota",
                description = "Registrou consumo na última hora antes do seu horário de dormir.",
                iconResId = R.drawable.ic_night_moon,
                accentColor = COLOR_LAST_DROP,
                preserveIconColors = true,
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
                accentColor = COLOR_SUPER_HYDRATED,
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
                    accentColor = if (target >= 100) COLOR_LEGENDARY_STREAK else COLOR_STREAK,
                    isUnlocked = maxStreak >= target,
                    progress = minOf(maxStreak, target),
                    maxProgress = target,
                    progressUnit = "dias",
                    seriesKey = SERIES_STREAK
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
                    accentColor = COLOR_VOLUME,
                    isUnlocked = totalVolume >= target,
                    progress = minOf(totalVolume.toInt(), target),
                    maxProgress = target,
                    progressUnit = "L",
                    seriesKey = SERIES_VOLUME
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
                    accentColor = COLOR_GOALS_MET,
                    preserveIconColors = true,
                    isUnlocked = goalsMetCount >= target,
                    progress = minOf(goalsMetCount, target),
                    maxProgress = target,
                    progressUnit = "metas",
                    seriesKey = SERIES_GOALS_MET
                )
            )
        }

        achievements
    }

    companion object {
        private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

        private const val MINUTES_PER_DAY = 24 * 60
        private const val SERIES_STREAK = "streak"
        private const val SERIES_VOLUME = "volume"
        private const val SERIES_GOALS_MET = "goals_met"

        // Distinct per-achievement color identities
        internal const val COLOR_FIRST_SIP = 0xFF06B6D4.toInt()         // Cyan droplet
        internal const val COLOR_NOTIFICATION = 0xFFF59E0B.toInt()      // Amber bell
        internal const val COLOR_WIDGET = 0xFFEAB308.toInt()            // Gold star
        internal const val COLOR_EARLY_BIRD = 0xFFFB923C.toInt()        // Sunrise orange sun
        internal const val COLOR_LAST_DROP = 0xFF818CF8.toInt()         // Night indigo moon
        internal const val COLOR_SUPER_HYDRATED = 0xFF3B82F6.toInt()    // Royal blue water tank
        internal const val COLOR_STREAK = 0xFFEF4444.toInt()            // Fire red-orange
        internal const val COLOR_LEGENDARY_STREAK = 0xFF22D3EE.toInt()  // Legendary cyan flame
        internal const val COLOR_VOLUME = 0xFF14B8A6.toInt()            // Ocean teal
        internal const val COLOR_GOALS_MET = 0xFF10B981.toInt()         // Emerald target

        internal fun isEarlyBirdTimestamp(
            timestamp: Long,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): Boolean {
            val hour = Instant.ofEpochMilli(timestamp).atZone(zoneId).hour
            return hour in 5..8
        }

        /**
         * Returns true when [timestamp] falls strictly in the last 60 minutes before [sleepTime]
         * (e.g., sleepTime = "22:30" -> 21:30..22:29; sleepTime = "00:30" -> 23:30..00:29).
         */
        internal fun isLastActiveHourTimestamp(
            timestamp: Long,
            sleepTime: String,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): Boolean {
            val parts = sleepTime.split(":")
            val sleepHour = parts.getOrNull(0)?.toIntOrNull() ?: 22
            val sleepMinute = parts.getOrNull(1)?.toIntOrNull() ?: 0
            val sleepTotalMinutes = (sleepHour * 60 + sleepMinute) % MINUTES_PER_DAY

            val zoned = Instant.ofEpochMilli(timestamp).atZone(zoneId)
            val recordMinutes = zoned.hour * 60 + zoned.minute

            val diff = (sleepTotalMinutes - recordMinutes + MINUTES_PER_DAY) % MINUTES_PER_DAY
            return diff in 1..60
        }

        /**
         * Keeps all unlocked achievements plus only the next locked milestone per progressive series,
         * avoiding visual clutter from future locked tiers while preserving the real total count.
         */
        internal fun filterVisibleForDisplay(achievements: List<Achievement>): List<Achievement> {
            val seenLockedSeries = mutableSetOf<String>()
            return achievements.filter { item ->
                val series = item.seriesKey
                if (series == null || item.isUnlocked) {
                    true
                } else {
                    seenLockedSeries.add(series)
                }
            }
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
