package com.mathamorim.hidratese.data

import com.mathamorim.hidratese.R
import com.mathamorim.hidratese.data.dao.UserDao
import com.mathamorim.hidratese.data.dao.WaterRecordDao
import com.mathamorim.hidratese.data.model.Achievement
import com.mathamorim.hidratese.data.model.WaterRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

class AchievementRepository(
    private val waterRecordDao: WaterRecordDao,
    private val userDao: UserDao
) {

    suspend fun getAchievements(): List<Achievement> = withContext(Dispatchers.IO) {
        val records = waterRecordDao.getAllRecords()
        val user = userDao.getUser()
        val dailyGoal = user?.dailyGoal ?: 0
        val sleepTime = user?.sleepTime ?: "22:00"
        val zoneId = ZoneId.systemDefault()

        val achievements = mutableListOf<Achievement>()

        // --- Unique Achievements ---

        // 1. O Primeiro Gole
        achievements.add(
            Achievement(
                id = "first_sip",
                title = "O Primeiro Gole",
                description = "Registrou o primeiro consumo de água no aplicativo.",
                iconResId = R.drawable.ic_first_sip_colored,
                accentColor = COLOR_FIRST_SIP,
                preserveIconColors = true,
                isUnlocked = records.isNotEmpty(),
                progress = if (records.isNotEmpty()) 1 else 0,
                maxProgress = 1
            )
        )

        // 2. Semana Perfeita (Seg-Dom)
        val hasPerfectWeek = dailyGoal > 0 && hasPerfectWeek(records, dailyGoal, zoneId)
        achievements.add(
            Achievement(
                id = "perfect_week",
                title = "Semana Perfeita",
                description = "Bateu 100% da meta em todos os 7 dias de uma semana (Seg–Dom).",
                iconResId = R.drawable.ic_crown_colored,
                accentColor = COLOR_PERFECT_WEEK,
                preserveIconColors = true,
                isUnlocked = hasPerfectWeek,
                progress = if (hasPerfectWeek) 1 else 0,
                maxProgress = 1
            )
        )

        // 3. Fim de Semana Hidratado (Sábado + Domingo)
        val hasWeekend = dailyGoal > 0 && hasHydratedWeekend(records, dailyGoal, zoneId)
        achievements.add(
            Achievement(
                id = "weekend_warrior",
                title = "Fim de Semana Hidratado",
                description = "Bateu 100% da meta no sábado e no domingo consecutivos.",
                iconResId = R.drawable.ic_weekend_sun,
                accentColor = COLOR_WEEKEND,
                preserveIconColors = true,
                isUnlocked = hasWeekend,
                progress = if (hasWeekend) 1 else 0,
                maxProgress = 1
            )
        )

        // 4. Ritmo Constante (6 horas distintas no mesmo dia)
        val hasSteadyPace = hasSteadyPaceDay(records, minDistinctHours = 6, zoneId = zoneId)
        achievements.add(
            Achievement(
                id = "steady_pace",
                title = "Ritmo Constante",
                description = "Registrou consumo em pelo menos 6 horas diferentes no mesmo dia.",
                iconResId = R.drawable.ic_clock_rhythm,
                accentColor = COLOR_STEADY_PACE,
                preserveIconColors = true,
                isUnlocked = hasSteadyPace,
                progress = if (hasSteadyPace) 1 else 0,
                maxProgress = 1
            )
        )

        // 5. Meio-Dia no Alvo (>= 50% antes das 12:00)
        val hasHalfwayNoon = dailyGoal > 0 && hasHalfwayByNoon(records, dailyGoal, zoneId)
        achievements.add(
            Achievement(
                id = "halfway_noon",
                title = "Meio-Dia no Alvo",
                description = "Atingiu pelo menos 50% da meta diária antes das 12:00.",
                iconResId = R.drawable.ic_noon_sun,
                accentColor = COLOR_HALFWAY_NOON,
                preserveIconColors = true,
                isUnlocked = hasHalfwayNoon,
                progress = if (hasHalfwayNoon) 1 else 0,
                maxProgress = 1
            )
        )

        // 6. Volta por Cima (retomou a meta após 2+ dias sem bater)
        val hasComeback = dailyGoal > 0 && hasComebackAfterGap(records, dailyGoal, minGapDays = 2, zoneId = zoneId)
        achievements.add(
            Achievement(
                id = "comeback_phoenix",
                title = "Volta por Cima",
                description = "Voltou a bater a meta após ficar 2 ou mais dias sem atingir o objetivo.",
                iconResId = R.drawable.ic_bolt_comeback,
                accentColor = COLOR_COMEBACK,
                preserveIconColors = true,
                isUnlocked = hasComeback,
                progress = if (hasComeback) 1 else 0,
                maxProgress = 1
            )
        )

        // 7. Trifecta Completa (App + Notificação + Widget no mesmo dia)
        val hasTrifecta = hasAllSourcesInSingleDay(records, zoneId)
        achievements.add(
            Achievement(
                id = "all_sources_day",
                title = "Trifecta Completa",
                description = "Registrou água pelo App, Notificação e Widget no mesmo dia.",
                iconResId = R.drawable.ic_gem_trifecta,
                accentColor = COLOR_TRIFECTA,
                preserveIconColors = true,
                isUnlocked = hasTrifecta,
                progress = if (hasTrifecta) 1 else 0,
                maxProgress = 1
            )
        )

        // --- Progressive Series (Evolved Existing + New) ---

        // Hidratação Expressa (Notificação: 1 / 15 / 50 / 150 vezes)
        val notificationCount = records.count { it.source == HydrationRepository.SOURCE_NOTIFICATION }
        listOf(1, 15, 50, 150).forEachIndexed { index, target ->
            val label = if (target == 1) "vez" else "vezes"
            achievements.add(
                Achievement(
                    id = if (target == 1) "express_hydration" else "express_hydration_$target",
                    title = "Hidratação Expressa Nível ${index + 1}",
                    description = "Adicionou água pela Notificação $target $label.",
                    iconResId = R.drawable.ic_bell_express_colored,
                    accentColor = COLOR_NOTIFICATION,
                    preserveIconColors = true,
                    isUnlocked = notificationCount >= target,
                    progress = minOf(notificationCount, target),
                    maxProgress = target,
                    progressUnit = "vezes",
                    seriesKey = SERIES_NOTIFICATION
                )
            )
        }

        // Sempre à Mão (Widget: 1 / 15 / 50 / 150 vezes)
        val widgetCount = records.count { it.source == HydrationRepository.SOURCE_WIDGET }
        listOf(1, 15, 50, 150).forEachIndexed { index, target ->
            val label = if (target == 1) "vez" else "vezes"
            achievements.add(
                Achievement(
                    id = if (target == 1) "always_handy" else "always_handy_$target",
                    title = "Sempre à Mão Nível ${index + 1}",
                    description = "Adicionou água pelo Widget $target $label.",
                    iconResId = R.drawable.ic_widget_star_colored,
                    accentColor = COLOR_WIDGET,
                    preserveIconColors = true,
                    isUnlocked = widgetCount >= target,
                    progress = minOf(widgetCount, target),
                    maxProgress = target,
                    progressUnit = "vezes",
                    seriesKey = SERIES_WIDGET
                )
            )
        }

        // Madrugador (Dias distintos com consumo entre 05:00 e 08:59: 1 / 7 / 30 / 100 dias)
        val earlyBirdDays = countEarlyBirdDays(records, zoneId)
        listOf(1, 7, 30, 100).forEachIndexed { index, target ->
            val label = if (target == 1) "dia" else "dias"
            achievements.add(
                Achievement(
                    id = if (target == 1) "early_bird" else "early_bird_$target",
                    title = "Madrugador Nível ${index + 1}",
                    description = "Bebeu água pela manhã (05:00–09:00) em $target $label.",
                    iconResId = R.drawable.ic_day_forecast,
                    accentColor = COLOR_EARLY_BIRD,
                    preserveIconColors = true,
                    isUnlocked = earlyBirdDays >= target,
                    progress = minOf(earlyBirdDays, target),
                    maxProgress = target,
                    progressUnit = "dias",
                    seriesKey = SERIES_EARLY_BIRD
                )
            )
        }

        // Até a Última Gota (Dias distintos na última hora ativa: 1 / 7 / 30 dias)
        val lastDropDays = if (user != null) countLastActiveHourDays(records, sleepTime, zoneId) else 0
        listOf(1, 7, 30).forEachIndexed { index, target ->
            val label = if (target == 1) "dia" else "dias"
            achievements.add(
                Achievement(
                    id = if (target == 1) "last_drop" else "last_drop_$target",
                    title = "Até a Última Gota Nível ${index + 1}",
                    description = "Registrou consumo na última hora antes de dormir em $target $label.",
                    iconResId = R.drawable.ic_night_moon,
                    accentColor = COLOR_LAST_DROP,
                    preserveIconColors = true,
                    isUnlocked = lastDropDays >= target,
                    progress = minOf(lastDropDays, target),
                    maxProgress = target,
                    progressUnit = "dias",
                    seriesKey = SERIES_LAST_DROP
                )
            )
        }

        // Super-Hidratado (Dias >= 200% da meta: 1 / 5 / 15 dias)
        val superHydratedDays = if (dailyGoal > 0) countDaysAtLeastPercent(records, dailyGoal, 200, zoneId) else 0
        listOf(1, 5, 15).forEachIndexed { index, target ->
            val label = if (target == 1) "dia" else "dias"
            achievements.add(
                Achievement(
                    id = if (target == 1) "super_hydrated" else "super_hydrated_$target",
                    title = "Super-Hidratado Nível ${index + 1}",
                    description = "Atingiu 200% da meta diária em $target $label.",
                    iconResId = R.drawable.ic_super_hydrated_colored,
                    accentColor = COLOR_SUPER_HYDRATED,
                    preserveIconColors = true,
                    isUnlocked = superHydratedDays >= target,
                    progress = minOf(superHydratedDays, target),
                    maxProgress = target,
                    progressUnit = "dias",
                    seriesKey = SERIES_SUPER_HYDRATED
                )
            )
        }

        // Chama da Consistência (Streak: 3 / 7 / 14 / 30 / 100 dias seguidos)
        val maxStreak = if (dailyGoal > 0) calculateMaxStreak(records, dailyGoal, zoneId) else 0
        listOf(3, 7, 14, 30, 100).forEachIndexed { index, target ->
            achievements.add(
                Achievement(
                    id = "streak_$target",
                    title = "Chama da Consistência Nível ${index + 1}",
                    description = "$target dias seguidos batendo a meta.",
                    iconResId = R.drawable.ic_streak_fire_colored,
                    accentColor = if (target >= 100) COLOR_LEGENDARY_STREAK else COLOR_STREAK,
                    preserveIconColors = true,
                    isUnlocked = maxStreak >= target,
                    progress = minOf(maxStreak, target),
                    maxProgress = target,
                    progressUnit = "dias",
                    seriesKey = SERIES_STREAK
                )
            )
        }

        // Oceano Interior (Volume total: 10 / 50 / 100 / 250 L)
        val totalVolume = records.sumOf { it.amount.toLong() } / 1000
        listOf(10, 50, 100, 250).forEachIndexed { index, target ->
            achievements.add(
                Achievement(
                    id = "volume_$target",
                    title = "Oceano Interior Nível ${index + 1}",
                    description = "Bebeu $target Litros no total.",
                    iconResId = R.drawable.ic_ocean_glass_colored,
                    accentColor = COLOR_VOLUME,
                    preserveIconColors = true,
                    isUnlocked = totalVolume >= target,
                    progress = minOf(totalVolume.toInt(), target),
                    maxProgress = target,
                    progressUnit = "L",
                    seriesKey = SERIES_VOLUME
                )
            )
        }

        // Na Mosca (Metas batidas: 10 / 50 / 365 vezes)
        val goalsMetCount = if (dailyGoal > 0) countDaysAtLeastPercent(records, dailyGoal, 100, zoneId) else 0
        listOf(10, 50, 365).forEachIndexed { index, target ->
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

        // Colecionador de Goles (Total de registros: 50 / 250 / 1000)
        val totalRecords = records.size
        listOf(50, 250, 1000).forEachIndexed { index, target ->
            achievements.add(
                Achievement(
                    id = "records_count_$target",
                    title = "Colecionador de Goles Nível ${index + 1}",
                    description = "Registrou $target consumos de água no aplicativo.",
                    iconResId = R.drawable.ic_bottle_colored,
                    accentColor = COLOR_RECORDS_COUNT,
                    preserveIconColors = true,
                    isUnlocked = totalRecords >= target,
                    progress = minOf(totalRecords, target),
                    maxProgress = target,
                    progressUnit = "registros",
                    seriesKey = SERIES_RECORDS_COUNT
                )
            )
        }

        achievements
    }

    companion object {
        private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

        private const val MINUTES_PER_DAY = 24 * 60
        private const val SERIES_NOTIFICATION = "express_hydration"
        private const val SERIES_WIDGET = "always_handy"
        private const val SERIES_EARLY_BIRD = "early_bird"
        private const val SERIES_LAST_DROP = "last_drop"
        private const val SERIES_SUPER_HYDRATED = "super_hydrated"
        private const val SERIES_STREAK = "streak"
        private const val SERIES_VOLUME = "volume"
        private const val SERIES_GOALS_MET = "goals_met"
        private const val SERIES_RECORDS_COUNT = "records_count"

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
        internal const val COLOR_PERFECT_WEEK = 0xFFF59E0B.toInt()      // Golden crown
        internal const val COLOR_WEEKEND = 0xFF10B981.toInt()           // Tropical green
        internal const val COLOR_STEADY_PACE = 0xFF38BDF8.toInt()       // Sky blue clock
        internal const val COLOR_HALFWAY_NOON = 0xFFFACC15.toInt()      // Zenith yellow sun
        internal const val COLOR_COMEBACK = 0xFFFB923C.toInt()          // Comeback orange bolt
        internal const val COLOR_TRIFECTA = 0xFFA855F7.toInt()          // Violet gem
        internal const val COLOR_RECORDS_COUNT = 0xFF06B6D4.toInt()     // Sport bottle cyan

        internal fun isEarlyBirdTimestamp(
            timestamp: Long,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): Boolean {
            val hour = Instant.ofEpochMilli(timestamp).atZone(zoneId).hour
            return hour in 5..8
        }

        internal fun countEarlyBirdDays(
            records: List<WaterRecord>,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): Int {
            return records
                .filter { isEarlyBirdTimestamp(it.timestamp, zoneId) }
                .map { parseRecordDate(it, zoneId) }
                .toSet()
                .size
        }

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

        internal fun countLastActiveHourDays(
            records: List<WaterRecord>,
            sleepTime: String,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): Int {
            return records
                .filter { isLastActiveHourTimestamp(it.timestamp, sleepTime, zoneId) }
                .map { parseRecordDate(it, zoneId) }
                .toSet()
                .size
        }

        internal fun countDaysAtLeastPercent(
            records: List<WaterRecord>,
            dailyGoal: Int,
            percent: Int,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): Int {
            if (records.isEmpty() || dailyGoal <= 0) return 0
            val threshold = (dailyGoal.toLong() * percent) / 100L
            return groupDailyTotals(records, zoneId).count { it.value >= threshold }
        }

        internal fun hasPerfectWeek(
            records: List<WaterRecord>,
            dailyGoal: Int,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): Boolean {
            if (records.isEmpty() || dailyGoal <= 0) return false
            val goalDays = groupDailyTotals(records, zoneId)
                .filterValues { it >= dailyGoal }
                .keys
            return goalDays.any { date ->
                date.dayOfWeek == DayOfWeek.MONDAY &&
                    (1L..6L).all { offset -> goalDays.contains(date.plusDays(offset)) }
            }
        }

        internal fun hasHydratedWeekend(
            records: List<WaterRecord>,
            dailyGoal: Int,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): Boolean {
            if (records.isEmpty() || dailyGoal <= 0) return false
            val goalDays = groupDailyTotals(records, zoneId)
                .filterValues { it >= dailyGoal }
                .keys
            return goalDays.any { date ->
                date.dayOfWeek == DayOfWeek.SATURDAY && goalDays.contains(date.plusDays(1))
            }
        }

        internal fun hasSteadyPaceDay(
            records: List<WaterRecord>,
            minDistinctHours: Int = 6,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): Boolean {
            if (records.isEmpty()) return false
            return records
                .groupBy { parseRecordDate(it, zoneId) }
                .values
                .any { dayRecords ->
                    dayRecords
                        .map { Instant.ofEpochMilli(it.timestamp).atZone(zoneId).hour }
                        .toSet()
                        .size >= minDistinctHours
                }
        }

        internal fun hasHalfwayByNoon(
            records: List<WaterRecord>,
            dailyGoal: Int,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): Boolean {
            if (records.isEmpty() || dailyGoal <= 0) return false
            val halfGoal = (dailyGoal + 1) / 2 // ceil(dailyGoal / 2)
            return records
                .filter { Instant.ofEpochMilli(it.timestamp).atZone(zoneId).hour < 12 }
                .groupBy { parseRecordDate(it, zoneId) }
                .values
                .any { morningRecords -> morningRecords.sumOf { it.amount } >= halfGoal }
        }

        internal fun hasComebackAfterGap(
            records: List<WaterRecord>,
            dailyGoal: Int,
            minGapDays: Int = 2,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): Boolean {
            if (records.isEmpty() || dailyGoal <= 0) return false
            val goalDays = groupDailyTotals(records, zoneId)
                .filterValues { it >= dailyGoal }
                .keys
                .sorted()
            if (goalDays.size < 2) return false
            for (i in 1 until goalDays.size) {
                val missedDays = ChronoUnit.DAYS.between(goalDays[i - 1], goalDays[i]) - 1
                if (missedDays >= minGapDays) return true
            }
            return false
        }

        internal fun hasAllSourcesInSingleDay(
            records: List<WaterRecord>,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): Boolean {
            if (records.isEmpty()) return false
            val required = setOf(
                HydrationRepository.SOURCE_APP,
                HydrationRepository.SOURCE_NOTIFICATION,
                HydrationRepository.SOURCE_WIDGET
            )
            return records
                .groupBy { parseRecordDate(it, zoneId) }
                .values
                .any { dayRecords ->
                    dayRecords.map { it.source }.toSet().containsAll(required)
                }
        }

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

            val successfulDates = groupDailyTotals(records, zoneId)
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

        private fun groupDailyTotals(
            records: List<WaterRecord>,
            zoneId: ZoneId
        ): Map<LocalDate, Int> {
            return records.groupBy { record ->
                parseRecordDate(record, zoneId)
            }.mapValues { entry ->
                entry.value.sumOf { it.amount }
            }
        }

        private fun parseRecordDate(record: WaterRecord, zoneId: ZoneId): LocalDate {
            return runCatching { LocalDate.parse(record.date, DATE_FORMATTER) }
                .getOrElse {
                    Instant.ofEpochMilli(record.timestamp).atZone(zoneId).toLocalDate()
                }
        }
    }
}
