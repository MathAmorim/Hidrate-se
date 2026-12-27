package com.mathamorim.hidratese.data

import android.content.Context
import androidx.annotation.StringRes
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
    private val userDao: UserDao,
    private val context: Context? = null
) {

    private fun str(@StringRes resId: Int, fallback: String): String =
        context?.getString(resId) ?: fallback

    private fun str(@StringRes resId: Int, fallback: String, vararg args: Any): String =
        context?.getString(resId, *args) ?: String.format(fallback, *args)

    private fun levelTitle(@StringRes baseResId: Int, fallbackBase: String, level: Int): String {
        val base = str(baseResId, fallbackBase)
        return str(R.string.ach_level_format, "%1\$s Level %2\$d", base, level)
    }

    suspend fun getAchievements(): List<Achievement> = withContext(Dispatchers.IO) {
        val records = waterRecordDao.getAllRecords()
        val user = userDao.getUser()
        val dailyGoal = user?.dailyGoal ?: 0
        val sleepTime = user?.sleepTime ?: "22:00"
        val zoneId = ZoneId.systemDefault()

        val achievements = mutableListOf<Achievement>()
        val unitTimes = str(R.string.ach_unit_times, "times")
        val unitDays = str(R.string.ach_unit_days, "days")
        val unitLiters = str(R.string.ach_unit_liters, "L")
        val unitGoals = str(R.string.ach_unit_goals, "goals")
        val unitRecords = str(R.string.ach_unit_records, "entries")

        // --- Unique Achievements ---

        // 1. First Sip
        achievements.add(
            Achievement(
                id = "first_sip",
                title = str(R.string.ach_first_sip_title, "The First Sip"),
                description = str(R.string.ach_first_sip_desc, "Logged your very first water intake in the app."),
                iconResId = R.drawable.ic_first_sip_colored,
                accentColor = COLOR_FIRST_SIP,
                preserveIconColors = true,
                isUnlocked = records.isNotEmpty(),
                progress = if (records.isNotEmpty()) 1 else 0,
                maxProgress = 1
            )
        )

        // 2. Perfect Week (Mon-Sun)
        val hasPerfectWeek = dailyGoal > 0 && hasPerfectWeek(records, dailyGoal, zoneId)
        achievements.add(
            Achievement(
                id = "perfect_week",
                title = str(R.string.ach_perfect_week_title, "Perfect Week"),
                description = str(R.string.ach_perfect_week_desc, "Reached 100% of your goal on all 7 days of a week (Mon–Sun)."),
                iconResId = R.drawable.ic_crown_colored,
                accentColor = COLOR_PERFECT_WEEK,
                preserveIconColors = true,
                isUnlocked = hasPerfectWeek,
                progress = if (hasPerfectWeek) 1 else 0,
                maxProgress = 1
            )
        )

        // 3. Hydrated Weekend (Saturday + Sunday)
        val hasWeekend = dailyGoal > 0 && hasHydratedWeekend(records, dailyGoal, zoneId)
        achievements.add(
            Achievement(
                id = "weekend_warrior",
                title = str(R.string.ach_weekend_title, "Hydrated Weekend"),
                description = str(R.string.ach_weekend_desc, "Reached 100% of your goal on consecutive Saturday and Sunday."),
                iconResId = R.drawable.ic_weekend_sun,
                accentColor = COLOR_WEEKEND,
                preserveIconColors = true,
                isUnlocked = hasWeekend,
                progress = if (hasWeekend) 1 else 0,
                maxProgress = 1
            )
        )

        // 4. Steady Pace (6 distinct hours in the same day)
        val hasSteadyPace = hasSteadyPaceDay(records, minDistinctHours = 6, zoneId = zoneId)
        achievements.add(
            Achievement(
                id = "steady_pace",
                title = str(R.string.ach_steady_pace_title, "Steady Pace"),
                description = str(R.string.ach_steady_pace_desc, "Logged water intake in at least 6 different hours on the same day."),
                iconResId = R.drawable.ic_clock_rhythm,
                accentColor = COLOR_STEADY_PACE,
                preserveIconColors = true,
                isUnlocked = hasSteadyPace,
                progress = if (hasSteadyPace) 1 else 0,
                maxProgress = 1
            )
        )

        // 5. Noon Target (>= 50% before 12:00)
        val hasHalfwayNoon = dailyGoal > 0 && hasHalfwayByNoon(records, dailyGoal, zoneId)
        achievements.add(
            Achievement(
                id = "halfway_noon",
                title = str(R.string.ach_halfway_noon_title, "Noon Target"),
                description = str(R.string.ach_halfway_noon_desc, "Reached at least 50% of your daily goal before 12:00 PM."),
                iconResId = R.drawable.ic_noon_sun,
                accentColor = COLOR_HALFWAY_NOON,
                preserveIconColors = true,
                isUnlocked = hasHalfwayNoon,
                progress = if (hasHalfwayNoon) 1 else 0,
                maxProgress = 1
            )
        )

        // 6. Strong Comeback (resumed goal after 2+ missed days)
        val hasComeback = dailyGoal > 0 && hasComebackAfterGap(records, dailyGoal, minGapDays = 2, zoneId = zoneId)
        achievements.add(
            Achievement(
                id = "comeback_phoenix",
                title = str(R.string.ach_comeback_title, "Strong Comeback"),
                description = str(R.string.ach_comeback_desc, "Reached your goal again after missing it for 2 or more days."),
                iconResId = R.drawable.ic_bolt_comeback,
                accentColor = COLOR_COMEBACK,
                preserveIconColors = true,
                isUnlocked = hasComeback,
                progress = if (hasComeback) 1 else 0,
                maxProgress = 1
            )
        )

        // 7. Complete Trifecta (App + Notification + Widget in the same day)
        val hasTrifecta = hasAllSourcesInSingleDay(records, zoneId)
        achievements.add(
            Achievement(
                id = "all_sources_day",
                title = str(R.string.ach_trifecta_title, "Complete Trifecta"),
                description = str(R.string.ach_trifecta_desc, "Logged water via App, Notification, and Widget on the same day."),
                iconResId = R.drawable.ic_gem_trifecta,
                accentColor = COLOR_TRIFECTA,
                preserveIconColors = true,
                isUnlocked = hasTrifecta,
                progress = if (hasTrifecta) 1 else 0,
                maxProgress = 1
            )
        )

        // --- Progressive Series ---

        // Express Hydration (Notification: 1 / 15 / 50 / 150 times)
        val notificationCount = records.count { it.source == HydrationRepository.SOURCE_NOTIFICATION }
        listOf(1, 15, 50, 150).forEachIndexed { index, target ->
            val desc = if (target == 1) {
                str(R.string.ach_express_desc_one, "Added water via Notification %1\$d time.", target)
            } else {
                str(R.string.ach_express_desc_other, "Added water via Notification %1\$d times.", target)
            }
            achievements.add(
                Achievement(
                    id = if (target == 1) "express_hydration" else "express_hydration_$target",
                    title = levelTitle(R.string.ach_express_base_title, "Express Hydration", index + 1),
                    description = desc,
                    iconResId = R.drawable.ic_bell_express_colored,
                    accentColor = COLOR_NOTIFICATION,
                    preserveIconColors = true,
                    isUnlocked = notificationCount >= target,
                    progress = minOf(notificationCount, target),
                    maxProgress = target,
                    progressUnit = unitTimes,
                    seriesKey = SERIES_NOTIFICATION
                )
            )
        }

        // Always Handy (Widget: 1 / 15 / 50 / 150 times)
        val widgetCount = records.count { it.source == HydrationRepository.SOURCE_WIDGET }
        listOf(1, 15, 50, 150).forEachIndexed { index, target ->
            val desc = if (target == 1) {
                str(R.string.ach_handy_desc_one, "Added water via Widget %1\$d time.", target)
            } else {
                str(R.string.ach_handy_desc_other, "Added water via Widget %1\$d times.", target)
            }
            achievements.add(
                Achievement(
                    id = if (target == 1) "always_handy" else "always_handy_$target",
                    title = levelTitle(R.string.ach_handy_base_title, "Always Handy", index + 1),
                    description = desc,
                    iconResId = R.drawable.ic_widget_star_colored,
                    accentColor = COLOR_WIDGET,
                    preserveIconColors = true,
                    isUnlocked = widgetCount >= target,
                    progress = minOf(widgetCount, target),
                    maxProgress = target,
                    progressUnit = unitTimes,
                    seriesKey = SERIES_WIDGET
                )
            )
        }

        // Early Bird (Distinct days 05:00-08:59: 1 / 7 / 30 / 100 days)
        val earlyBirdDays = countEarlyBirdDays(records, zoneId)
        listOf(1, 7, 30, 100).forEachIndexed { index, target ->
            val desc = if (target == 1) {
                str(R.string.ach_early_bird_desc_one, "Drank water in the morning (05:00–09:00) on %1\$d day.", target)
            } else {
                str(R.string.ach_early_bird_desc_other, "Drank water in the morning (05:00–09:00) on %1\$d days.", target)
            }
            achievements.add(
                Achievement(
                    id = if (target == 1) "early_bird" else "early_bird_$target",
                    title = levelTitle(R.string.ach_early_bird_base_title, "Early Bird", index + 1),
                    description = desc,
                    iconResId = R.drawable.ic_day_forecast,
                    accentColor = COLOR_EARLY_BIRD,
                    preserveIconColors = true,
                    isUnlocked = earlyBirdDays >= target,
                    progress = minOf(earlyBirdDays, target),
                    maxProgress = target,
                    progressUnit = unitDays,
                    seriesKey = SERIES_EARLY_BIRD
                )
            )
        }

        // To the Last Drop (Distinct days in last active hour: 1 / 7 / 30 days)
        val lastDropDays = if (user != null) countLastActiveHourDays(records, sleepTime, zoneId) else 0
        listOf(1, 7, 30).forEachIndexed { index, target ->
            val desc = if (target == 1) {
                str(R.string.ach_last_drop_desc_one, "Logged water in the last hour before bed on %1\$d day.", target)
            } else {
                str(R.string.ach_last_drop_desc_other, "Logged water in the last hour before bed on %1\$d days.", target)
            }
            achievements.add(
                Achievement(
                    id = if (target == 1) "last_drop" else "last_drop_$target",
                    title = levelTitle(R.string.ach_last_drop_base_title, "To the Last Drop", index + 1),
                    description = desc,
                    iconResId = R.drawable.ic_night_moon,
                    accentColor = COLOR_LAST_DROP,
                    preserveIconColors = true,
                    isUnlocked = lastDropDays >= target,
                    progress = minOf(lastDropDays, target),
                    maxProgress = target,
                    progressUnit = unitDays,
                    seriesKey = SERIES_LAST_DROP
                )
            )
        }

        // Super Hydrated (Days >= 200% of goal: 1 / 5 / 15 days)
        val superHydratedDays = if (dailyGoal > 0) countDaysAtLeastPercent(records, dailyGoal, 200, zoneId) else 0
        listOf(1, 5, 15).forEachIndexed { index, target ->
            val desc = if (target == 1) {
                str(R.string.ach_super_hydrated_desc_one, "Reached 200%% of your daily goal on %1\$d day.", target)
            } else {
                str(R.string.ach_super_hydrated_desc_other, "Reached 200%% of your daily goal on %1\$d days.", target)
            }
            achievements.add(
                Achievement(
                    id = if (target == 1) "super_hydrated" else "super_hydrated_$target",
                    title = levelTitle(R.string.ach_super_hydrated_base_title, "Super Hydrated", index + 1),
                    description = desc,
                    iconResId = R.drawable.ic_super_hydrated_colored,
                    accentColor = COLOR_SUPER_HYDRATED,
                    preserveIconColors = true,
                    isUnlocked = superHydratedDays >= target,
                    progress = minOf(superHydratedDays, target),
                    maxProgress = target,
                    progressUnit = unitDays,
                    seriesKey = SERIES_SUPER_HYDRATED
                )
            )
        }

        // Flame of Consistency (Streak: 3 / 7 / 14 / 30 / 100 consecutive days)
        val maxStreak = if (dailyGoal > 0) calculateMaxStreak(records, dailyGoal, zoneId) else 0
        listOf(3, 7, 14, 30, 100).forEachIndexed { index, target ->
            achievements.add(
                Achievement(
                    id = "streak_$target",
                    title = levelTitle(R.string.ach_streak_base_title, "Flame of Consistency", index + 1),
                    description = str(R.string.ach_streak_desc, "%1\$d consecutive days reaching your goal.", target),
                    iconResId = R.drawable.ic_streak_fire_colored,
                    accentColor = if (target >= 100) COLOR_LEGENDARY_STREAK else COLOR_STREAK,
                    preserveIconColors = true,
                    isUnlocked = maxStreak >= target,
                    progress = minOf(maxStreak, target),
                    maxProgress = target,
                    progressUnit = unitDays,
                    seriesKey = SERIES_STREAK
                )
            )
        }

        // Inner Ocean (Total volume: 10 / 50 / 100 / 250 L)
        val totalVolume = records.sumOf { it.amount.toLong() } / 1000
        listOf(10, 50, 100, 250).forEachIndexed { index, target ->
            achievements.add(
                Achievement(
                    id = "volume_$target",
                    title = levelTitle(R.string.ach_volume_base_title, "Inner Ocean", index + 1),
                    description = str(R.string.ach_volume_desc, "Drank %1\$d Liters in total.", target),
                    iconResId = R.drawable.ic_ocean_glass_colored,
                    accentColor = COLOR_VOLUME,
                    preserveIconColors = true,
                    isUnlocked = totalVolume >= target,
                    progress = minOf(totalVolume.toInt(), target),
                    maxProgress = target,
                    progressUnit = unitLiters,
                    seriesKey = SERIES_VOLUME
                )
            )
        }

        // Bullseye (Goals met: 10 / 50 / 365 times)
        val goalsMetCount = if (dailyGoal > 0) countDaysAtLeastPercent(records, dailyGoal, 100, zoneId) else 0
        listOf(10, 50, 365).forEachIndexed { index, target ->
            achievements.add(
                Achievement(
                    id = "goals_met_$target",
                    title = levelTitle(R.string.ach_goals_met_base_title, "Bullseye", index + 1),
                    description = str(R.string.ach_goals_met_desc, "Reached your daily goal %1\$d times.", target),
                    iconResId = R.drawable.ic_target,
                    accentColor = COLOR_GOALS_MET,
                    preserveIconColors = true,
                    isUnlocked = goalsMetCount >= target,
                    progress = minOf(goalsMetCount, target),
                    maxProgress = target,
                    progressUnit = unitGoals,
                    seriesKey = SERIES_GOALS_MET
                )
            )
        }

        // Sip Collector (Total entries: 50 / 250 / 1000)
        val totalRecords = records.size
        listOf(50, 250, 1000).forEachIndexed { index, target ->
            achievements.add(
                Achievement(
                    id = "records_count_$target",
                    title = levelTitle(R.string.ach_records_base_title, "Sip Collector", index + 1),
                    description = str(R.string.ach_records_desc, "Logged %1\$d water entries in the app.", target),
                    iconResId = R.drawable.ic_bottle_colored,
                    accentColor = COLOR_RECORDS_COUNT,
                    preserveIconColors = true,
                    isUnlocked = totalRecords >= target,
                    progress = minOf(totalRecords, target),
                    maxProgress = target,
                    progressUnit = unitRecords,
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
