package com.mathamorim.hidratese.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.mathamorim.hidratese.util.NotificationHelper
import com.mathamorim.hidratese.widget.WaterWidgetProvider
import kotlinx.coroutines.launch

class NotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val notificationHelper = NotificationHelper(context)

        val pendingResult = goAsync()

        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    Intent.ACTION_BOOT_COMPLETED,
                    Intent.ACTION_MY_PACKAGE_REPLACED,
                    NotificationHelper.ACTION_DAILY_RESET,
                    NotificationHelper.ACTION_MIDNIGHT_REFRESH -> {
                        notificationHelper.scheduleDailyNotificationsOptimized()
                        notificationHelper.showPermanentNotification()
                        WaterWidgetProvider.requestWidgetUpdate(context)
                    }
                    NotificationHelper.ACTION_ADD_SLOT_1,
                    NotificationHelper.ACTION_ADD_SLOT_2,
                    NotificationHelper.ACTION_ADD_SLOT_3 -> {
                        val config = com.mathamorim.hidratese.widget.WidgetPrefs.getConfig(context)
                        val amount = when (intent.action) {
                            NotificationHelper.ACTION_ADD_SLOT_2 -> config.slot2Ml
                            NotificationHelper.ACTION_ADD_SLOT_3 -> config.slot3Ml
                            else -> config.slot1Ml
                        }
                        addWater(context, amount)
                        androidx.core.app.NotificationManagerCompat.from(context).cancel(NotificationHelper.NOTIFICATION_ID)
                    }
                    NotificationHelper.ACTION_ADD_200 -> {
                        addWater(context, 200)
                        // Cancel notification after action
                        androidx.core.app.NotificationManagerCompat.from(context).cancel(NotificationHelper.NOTIFICATION_ID)
                    }
                    NotificationHelper.ACTION_ADD_300 -> {
                        addWater(context, 300)
                        androidx.core.app.NotificationManagerCompat.from(context).cancel(NotificationHelper.NOTIFICATION_ID)
                    }
                    NotificationHelper.ACTION_ADD_500 -> {
                        addWater(context, 500)
                        androidx.core.app.NotificationManagerCompat.from(context).cancel(NotificationHelper.NOTIFICATION_ID)
                    }
                    NotificationHelper.ACTION_SHOW_NOTIFICATION -> {
                        notificationHelper.showNotification()
                        notificationHelper.showPermanentNotification()
                        WaterWidgetProvider.requestWidgetUpdate(context)
                        // AGENDAR O PRÓXIMO: mal a notificação surge, reagenda a seguinte 
                        // para não quebrar o loop se a pessoa dispensar a notificação sem interagir
                        notificationHelper.scheduleDailyNotificationsOptimized()
                    }
                    else -> {
                        // Default behavior for simple alarm
                        notificationHelper.showNotification()
                        notificationHelper.showPermanentNotification()
                        WaterWidgetProvider.requestWidgetUpdate(context)
                        notificationHelper.scheduleDailyNotificationsOptimized()
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
    
    private suspend fun addWater(context: Context, amount: Int) {
        com.mathamorim.hidratese.data.HydrationRepository(context)
            .recordWaterIntake(amount, com.mathamorim.hidratese.data.HydrationRepository.SOURCE_NOTIFICATION)
    }
}
