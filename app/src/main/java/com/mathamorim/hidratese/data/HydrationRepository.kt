package com.mathamorim.hidratese.data

import android.content.Context
import android.content.Intent
import com.mathamorim.hidratese.data.model.Achievement
import com.mathamorim.hidratese.data.model.WaterRecord
import com.mathamorim.hidratese.util.AchievementUnlockTracker
import com.mathamorim.hidratese.util.DateUtils
import com.mathamorim.hidratese.util.NotificationHelper
import com.mathamorim.hidratese.widget.WaterWidgetProvider

class HydrationRepository(context: Context) {

    private val appContext = context.applicationContext
    private val db = AppDatabase.getDatabase(appContext)
    private val notificationHelper = NotificationHelper(appContext)
    private val achievementRepository = AchievementRepository(db.waterRecordDao(), db.userDao(), appContext)
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    suspend fun recordWaterIntake(
        amountMl: Int,
        source: String,
        broadcastWidgetUpdate: Boolean = true,
        trackAchievements: Boolean = true
    ): List<Achievement> {
        val unlockedBeforeIds = if (trackAchievements) {
            runCatching {
                achievementRepository.getAchievements()
                    .asSequence()
                    .filter { it.isUnlocked }
                    .map { it.id }
                    .toSet()
            }.getOrDefault(emptySet())
        } else {
            emptySet()
        }

        val now = System.currentTimeMillis()
        val record = WaterRecord(
            amount = amountMl,
            date = DateUtils.getCurrentDate(),
            timestamp = now,
            source = source,
            updatedAt = now,
            deletedAt = null,
            pendingSync = true
        )
        db.waterRecordDao().insert(record)

        runCatching { com.mathamorim.hidratese.cloud.CloudSyncManager.scheduleBackgroundSync(appContext) }
            .onFailure { android.util.Log.e(TAG, "Failed to schedule cloud sync after intake", it) }

        runCatching { notificationHelper.scheduleDailyNotificationsOptimized() }
            .onFailure { android.util.Log.e(TAG, "Failed to reschedule notifications after intake", it) }

        runCatching { notificationHelper.showGoalReachedNotification() }
            .onFailure { android.util.Log.e(TAG, "Failed to update notifications after intake", it) }

        if (broadcastWidgetUpdate) {
            runCatching { requestWidgetUpdate() }
                .onFailure { android.util.Log.e(TAG, "Failed to request widget update after intake", it) }
        }

        if (!trackAchievements) {
            return emptyList()
        }

        return runCatching {
            val afterAchievements = achievementRepository.getAchievements()
            val alreadyNotified = prefs.getStringSet(KEY_NOTIFIED_ACHIEVEMENTS, emptySet())?.toSet() ?: emptySet()
            val tracking = AchievementUnlockTracker.findNewlyUnlocked(
                unlockedBeforeIds = unlockedBeforeIds,
                achievementsAfter = afterAchievements,
                alreadyNotifiedIds = alreadyNotified
            )
            if (tracking.newlyUnlocked.isNotEmpty()) {
                prefs.edit().putStringSet(KEY_NOTIFIED_ACHIEVEMENTS, tracking.updatedNotifiedIds).apply()
            }
            tracking.newlyUnlocked
        }.getOrElse {
            android.util.Log.e(TAG, "Failed to evaluate unlocked achievements after intake", it)
            emptyList()
        }
    }

    suspend fun deleteWaterRecord(record: WaterRecord, broadcastWidgetUpdate: Boolean = true) {
        val now = System.currentTimeMillis()
        db.waterRecordDao().markAsDeleted(record.id, deletedAt = now, updatedAt = now)
        runCatching { com.mathamorim.hidratese.cloud.CloudSyncManager.scheduleBackgroundSync(appContext) }
            .onFailure { android.util.Log.e(TAG, "Failed to schedule cloud sync after delete", it) }
        runCatching { notificationHelper.scheduleDailyNotificationsOptimized() }
            .onFailure { android.util.Log.e(TAG, "Failed to reschedule notifications after delete", it) }
        runCatching { notificationHelper.showPermanentNotification() }
            .onFailure { android.util.Log.e(TAG, "Failed to refresh permanent notification after delete", it) }
        if (broadcastWidgetUpdate) {
            runCatching { requestWidgetUpdate() }
                .onFailure { android.util.Log.e(TAG, "Failed to request widget update after delete", it) }
        }
    }

    suspend fun restoreWaterRecord(record: WaterRecord, broadcastWidgetUpdate: Boolean = true) {
        val now = System.currentTimeMillis()
        db.waterRecordDao().insertOrReplace(
            record.copy(
                deletedAt = null,
                updatedAt = now,
                pendingSync = true
            )
        )
        runCatching { com.mathamorim.hidratese.cloud.CloudSyncManager.scheduleBackgroundSync(appContext) }
            .onFailure { android.util.Log.e(TAG, "Failed to schedule cloud sync after restore", it) }
        runCatching { notificationHelper.scheduleDailyNotificationsOptimized() }
            .onFailure { android.util.Log.e(TAG, "Failed to reschedule notifications after restore", it) }
        runCatching { notificationHelper.showPermanentNotification() }
            .onFailure { android.util.Log.e(TAG, "Failed to refresh permanent notification after restore", it) }
        if (broadcastWidgetUpdate) {
            runCatching { requestWidgetUpdate() }
                .onFailure { android.util.Log.e(TAG, "Failed to request widget update after restore", it) }
        }
    }

    fun requestWidgetUpdate() {
        WaterWidgetProvider.requestWidgetUpdate(appContext)
    }

    companion object {
        private const val TAG = "HydrationRepository"
        const val SOURCE_APP = "APP"
        const val SOURCE_NOTIFICATION = "NOTIFICATION"
        const val SOURCE_WIDGET = "WIDGET"
        private const val PREFS_NAME = "hidrate_prefs"
        private const val KEY_NOTIFIED_ACHIEVEMENTS = "notified_achievements"
    }
}
