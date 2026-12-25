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
    private val achievementRepository = AchievementRepository(db.waterRecordDao(), db.userDao())
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    suspend fun recordWaterIntake(
        amountMl: Int,
        source: String,
        broadcastWidgetUpdate: Boolean = true
    ): List<Achievement> {
        val unlockedBeforeIds = achievementRepository.getAchievements()
            .asSequence()
            .filter { it.isUnlocked }
            .map { it.id }
            .toSet()

        val record = WaterRecord(
            amount = amountMl,
            date = DateUtils.getCurrentDate(),
            timestamp = System.currentTimeMillis(),
            source = source
        )
        db.waterRecordDao().insert(record)

        notificationHelper.showGoalReachedNotification()
        notificationHelper.scheduleDailyNotificationsOptimized()

        if (broadcastWidgetUpdate) {
            requestWidgetUpdate()
        }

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
        return tracking.newlyUnlocked
    }

    suspend fun deleteWaterRecord(record: WaterRecord, broadcastWidgetUpdate: Boolean = true) {
        db.waterRecordDao().delete(record)
        notificationHelper.showPermanentNotification()
        notificationHelper.scheduleDailyNotificationsOptimized()
        if (broadcastWidgetUpdate) {
            requestWidgetUpdate()
        }
    }

    suspend fun restoreWaterRecord(record: WaterRecord, broadcastWidgetUpdate: Boolean = true) {
        db.waterRecordDao().insertOrReplace(record)
        notificationHelper.showPermanentNotification()
        notificationHelper.scheduleDailyNotificationsOptimized()
        if (broadcastWidgetUpdate) {
            requestWidgetUpdate()
        }
    }

    fun requestWidgetUpdate() {
        val intent = Intent(appContext, WaterWidgetProvider::class.java).apply {
            action = WaterWidgetProvider.ACTION_UPDATE_WIDGET
        }
        appContext.sendBroadcast(intent)
    }

    companion object {
        const val SOURCE_APP = "APP"
        const val SOURCE_NOTIFICATION = "NOTIFICATION"
        const val SOURCE_WIDGET = "WIDGET"
        private const val PREFS_NAME = "hidrate_prefs"
        private const val KEY_NOTIFIED_ACHIEVEMENTS = "notified_achievements"
    }
}
