package com.mathamorim.hidratese.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import com.mathamorim.hidratese.data.HydrationRepository
import com.mathamorim.hidratese.util.NotificationHelper
import com.mathamorim.hidratese.widget.WaterWidgetProvider
import com.mathamorim.hidratese.widget.WidgetPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class NotificationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val notificationHelper = NotificationHelper(appContext)
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    Intent.ACTION_BOOT_COMPLETED,
                    Intent.ACTION_MY_PACKAGE_REPLACED,
                    NotificationHelper.ACTION_DAILY_RESET,
                    NotificationHelper.ACTION_MIDNIGHT_REFRESH -> {
                        runCatching { notificationHelper.scheduleDailyNotificationsOptimized() }
                            .onFailure { Log.e(TAG, "Failed to schedule notifications on ${intent.action}", it) }
                        runCatching { notificationHelper.showPermanentNotification() }
                            .onFailure { Log.e(TAG, "Failed to show permanent notification on ${intent.action}", it) }
                        runCatching { WaterWidgetProvider.refreshAllWidgetsDirect(appContext) }
                            .onFailure { Log.e(TAG, "Failed to refresh widgets on ${intent.action}", it) }
                    }
                    NotificationHelper.ACTION_ADD_SLOT_1,
                    NotificationHelper.ACTION_ADD_SLOT_2,
                    NotificationHelper.ACTION_ADD_SLOT_3 -> {
                        val config = WidgetPrefs.getConfig(appContext)
                        val amount = when (intent.action) {
                            NotificationHelper.ACTION_ADD_SLOT_2 -> config.slot2Ml
                            NotificationHelper.ACTION_ADD_SLOT_3 -> config.slot3Ml
                            else -> config.slot1Ml
                        }
                        addWaterAndRefresh(appContext, amount)
                    }
                    NotificationHelper.ACTION_ADD_200 -> addWaterAndRefresh(appContext, 200)
                    NotificationHelper.ACTION_ADD_300 -> addWaterAndRefresh(appContext, 300)
                    NotificationHelper.ACTION_ADD_500 -> addWaterAndRefresh(appContext, 500)
                    NotificationHelper.ACTION_SHOW_NOTIFICATION -> {
                        runCatching { notificationHelper.showNotification() }
                            .onFailure { Log.e(TAG, "Failed to show reminder notification", it) }
                        // Schedule the next alarm immediately so dismissing the notification never breaks the loop
                        runCatching { notificationHelper.scheduleDailyNotificationsOptimized() }
                            .onFailure { Log.e(TAG, "Failed to reschedule next notification", it) }
                        runCatching { notificationHelper.showPermanentNotification() }
                            .onFailure { Log.e(TAG, "Failed to update permanent notification", it) }
                        runCatching { WaterWidgetProvider.refreshAllWidgetsDirect(appContext) }
                            .onFailure { Log.e(TAG, "Failed to refresh widgets on reminder", it) }
                    }
                    else -> {
                        runCatching { notificationHelper.showNotification() }
                            .onFailure { Log.e(TAG, "Failed to show default notification", it) }
                        runCatching { notificationHelper.scheduleDailyNotificationsOptimized() }
                            .onFailure { Log.e(TAG, "Failed to reschedule default notification", it) }
                        runCatching { notificationHelper.showPermanentNotification() }
                            .onFailure { Log.e(TAG, "Failed to update permanent notification", it) }
                        runCatching { WaterWidgetProvider.refreshAllWidgetsDirect(appContext) }
                            .onFailure { Log.e(TAG, "Failed to refresh widgets on default action", it) }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Unhandled error in NotificationReceiver for action=${intent.action}", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun addWaterAndRefresh(appContext: Context, amount: Int) {
        HydrationRepository(appContext).recordWaterIntake(
            amountMl = amount,
            source = HydrationRepository.SOURCE_NOTIFICATION,
            broadcastWidgetUpdate = false,
            trackAchievements = false
        )
        runCatching {
            NotificationManagerCompat.from(appContext).cancel(NotificationHelper.NOTIFICATION_ID)
        }.onFailure { Log.e(TAG, "Failed to dismiss reminder notification", it) }
        runCatching {
            WaterWidgetProvider.refreshAllWidgetsDirect(appContext)
        }.onFailure { Log.e(TAG, "Failed to refresh widgets after notification intake", it) }
    }

    companion object {
        private const val TAG = "NotificationReceiver"
    }
}
