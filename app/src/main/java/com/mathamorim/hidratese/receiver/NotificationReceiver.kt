package com.mathamorim.hidratese.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.mathamorim.hidratese.util.NotificationHelper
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
                    NotificationHelper.ACTION_DAILY_RESET -> {
                        notificationHelper.scheduleDailyNotificationsOptimized()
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
                        // AGENDAR O PRÓXIMO: mal a notificação surge, reagenda a seguinte 
                        // para não quebrar o loop se a pessoa dispensar a notificação sem interagir
                        notificationHelper.scheduleDailyNotificationsOptimized()
                    }
                    else -> {
                        // Default behavior for simple alarm
                        notificationHelper.showNotification()
                        notificationHelper.scheduleDailyNotificationsOptimized()
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
    
    private suspend fun addWater(context: Context, amount: Int) {
        val database = com.mathamorim.hidratese.data.AppDatabase.getDatabase(context)
        val record = com.mathamorim.hidratese.data.model.WaterRecord(
            amount = amount,
            date = com.mathamorim.hidratese.util.DateUtils.getCurrentDate(),
            timestamp = System.currentTimeMillis(),
            source = "NOTIFICATION"
        )
        database.waterRecordDao().insert(record)
        
        // Check for goal reached notification
        NotificationHelper(context).showGoalReachedNotification()
        
        // Update Widget
        val intent = Intent(context, com.mathamorim.hidratese.widget.WaterWidgetProvider::class.java)
        intent.action = com.mathamorim.hidratese.widget.WaterWidgetProvider.ACTION_UPDATE_WIDGET
        context.sendBroadcast(intent)
        
        // RECALCULAR O PRÓXIMO ALARME: Se bebeu água da notificação, remonta o agendamento
        NotificationHelper(context).scheduleDailyNotificationsOptimized()
    }
}
