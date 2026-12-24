package com.mathamorim.hidratese.data

import android.content.Context
import android.content.Intent
import com.mathamorim.hidratese.data.model.WaterRecord
import com.mathamorim.hidratese.util.DateUtils
import com.mathamorim.hidratese.util.NotificationHelper
import com.mathamorim.hidratese.widget.WaterWidgetProvider

class HydrationRepository(context: Context) {

    private val appContext = context.applicationContext
    private val db = AppDatabase.getDatabase(appContext)
    private val notificationHelper = NotificationHelper(appContext)

    suspend fun recordWaterIntake(
        amountMl: Int,
        source: String,
        broadcastWidgetUpdate: Boolean = true
    ) {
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
    }
}
