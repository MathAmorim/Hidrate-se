package com.mathamorim.hidratese.util

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.mathamorim.hidratese.MainActivity
import com.mathamorim.hidratese.R
import com.mathamorim.hidratese.receiver.NotificationReceiver
import com.mathamorim.hidratese.util.MotivationManager

class NotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_ID = "water_reminder_channel"
        const val PERMANENT_CHANNEL_ID = "water_permanent_channel"
        const val NOTIFICATION_ID = 1001
        const val PERMANENT_NOTIFICATION_ID = 2002
        
        const val ACTION_ADD_200 = "com.mathamorim.hidratese.ACTION_ADD_200"
        const val ACTION_ADD_300 = "com.mathamorim.hidratese.ACTION_ADD_300"
        const val ACTION_ADD_500 = "com.mathamorim.hidratese.ACTION_ADD_500"
        const val ACTION_SHOW_NOTIFICATION = "com.mathamorim.hidratese.ACTION_SHOW_NOTIFICATION"
        const val ACTION_DAILY_RESET = "com.mathamorim.hidratese.ACTION_DAILY_RESET"
        const val ACTION_MIDNIGHT_REFRESH = "com.mathamorim.hidratese.ACTION_MIDNIGHT_REFRESH"

        internal fun resolveActiveWindow(
            nowMillis: Long,
            startHour: Int,
            startMinute: Int,
            endHour: Int,
            endMinute: Int
        ): Pair<Long, Long> = NotificationScheduleCalculator.resolveActiveWindow(
            nowMillis = nowMillis,
            startHour = startHour,
            startMinute = startMinute,
            endHour = endHour,
            endMinute = endMinute
        )
    }

    fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Lembretes de Água"
            val descriptionText = "Notificações para beber água"
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            
            val permName = "Painel Fixo de Hidratação"
            val permDesc = "Atalhos contínuos para água"
            val permImportance = NotificationManager.IMPORTANCE_LOW // Silencioso
            val permChannel = NotificationChannel(PERMANENT_CHANNEL_ID, permName, permImportance).apply {
                description = permDesc
                setShowBadge(false)
            }
            
            val notificationManager: NotificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
            notificationManager.createNotificationChannel(permChannel)
        }
    }


    fun cancelNotifications() {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, NotificationReceiver::class.java).apply {
             action = ACTION_SHOW_NOTIFICATION
        }

        for (i in 0..10) { // Cancel up to 10 slots
             val pendingIntent = PendingIntent.getBroadcast(
                context,
                i,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE
            )
            if (pendingIntent != null) {
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
        }
    }
    
    // Modified to use fixed IDs for scheduling to allow cancellation
    private fun scheduleAlarmWithId(triggerTime: Long, alarmManager: AlarmManager, id: Int) {
         val intent = Intent(context, NotificationReceiver::class.java).apply {
            action = ACTION_SHOW_NOTIFICATION
        }
        
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            id, 
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        // ... (same alarm setting logic)
         if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerTime,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerTime,
                    pendingIntent
                )
            }
        } else {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerTime,
                pendingIntent
            )
        }
    }
    
    // Schedule next notification dynamically based on remaining water and wake/sleep times
    suspend fun scheduleDailyNotificationsOptimized() {
        val database = com.mathamorim.hidratese.data.AppDatabase.getDatabase(context)
        val user = database.userDao().getUser() ?: return
        
        cancelNotifications() // Sempre limpar pendentes para agendar apenas O PRÓXIMO alvo

        val today = com.mathamorim.hidratese.util.DateUtils.getCurrentDate()
        val history = database.waterRecordDao().getRecordsByDate(today)
        val totalWater = history.sumOf { it.amount }
        
        val wakeUpParts = user.wakeUpTime.split(":").mapNotNull { it.toIntOrNull() }
        val sleepParts = user.sleepTime.split(":").mapNotNull { it.toIntOrNull() }
        
        val startHour = if (wakeUpParts.size == 2) wakeUpParts[0] else 8
        val startMinute = if (wakeUpParts.size == 2) wakeUpParts[1] else 0
        val endHour = if (sleepParts.size == 2) sleepParts[0] else 22
        val endMinute = if (sleepParts.size == 2) sleepParts[1] else 0
        
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val decision = NotificationScheduleCalculator.calculateNextNotification(
            nowMillis = System.currentTimeMillis(),
            totalWaterMl = totalWater,
            dailyGoalMl = user.dailyGoal,
            startHour = startHour,
            startMinute = startMinute,
            endHour = endHour,
            endMinute = endMinute
        )

        when (decision) {
            is NotificationScheduleDecision.GoalMetForToday -> {
                scheduleNextDayPlanning(startHour, startMinute, alarmManager = alarmManager)
                val prefs = context.getSharedPreferences("hidrate_prefs", Context.MODE_PRIVATE)
                prefs.edit().putString("next_alarm_time_str", "Amanhã").apply()
            }
            is NotificationScheduleDecision.ScheduleAt -> {
                scheduleAlarmWithId(decision.triggerTimeMillis, alarmManager, 0)
                saveAlarmTimeForUI(decision.triggerTimeMillis)
                if (!decision.isOutsideActiveHours) {
                    scheduleNextDayPlanning(startHour, startMinute, alarmManager)
                }
            }
        }
        scheduleMidnightRefresh(alarmManager)
    }

    private fun saveAlarmTimeForUI(timeInMillis: Long) {
        val prefs = context.getSharedPreferences("hidrate_prefs", Context.MODE_PRIVATE)
        val sdf = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
        prefs.edit().putString("next_alarm_time_str", sdf.format(timeInMillis)).apply()
    }

    private fun scheduleMidnightRefresh(alarmManager: AlarmManager) {
        val triggerAt = NotificationScheduleCalculator.calculateNextMidnightMillis(System.currentTimeMillis())
        val intent = Intent(context, NotificationReceiver::class.java).apply {
            action = ACTION_MIDNIGHT_REFRESH
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            998, // Dedicated ID for midnight widget + permanent notification rollover
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
        } else {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    private fun scheduleNextDayPlanning(startHour: Int, startMinute: Int, alarmManager: AlarmManager) {
        val nextDay = java.util.Calendar.getInstance().apply {
            add(java.util.Calendar.DAY_OF_YEAR, 1)
            set(java.util.Calendar.HOUR_OF_DAY, startHour)
            set(java.util.Calendar.MINUTE, startMinute)
            set(java.util.Calendar.SECOND, 0)
        }

        
        val intent = Intent(context, NotificationReceiver::class.java).apply {
            action = ACTION_DAILY_RESET
        }
        
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            999, // Special ID for daily planner
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    nextDay.timeInMillis,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    nextDay.timeInMillis,
                    pendingIntent
                )
            }
        } else {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                nextDay.timeInMillis,
                pendingIntent
            )
        }
    }

    suspend fun showNotification() {
        val database = com.mathamorim.hidratese.data.AppDatabase.getDatabase(context)
        
        // Check if goal is met
        val today = com.mathamorim.hidratese.util.DateUtils.getCurrentDate()
        val history = database.waterRecordDao().getRecordsByDate(today)
        val totalWater = history.sumOf { it.amount }
        val user = database.userDao().getUser()
        
        if (user != null && totalWater >= user.dailyGoal) {
            return // Goal met, don't notify
        }

        val goal = user?.dailyGoal ?: 2000
        val percentage = if (goal > 0) (totalWater * 100 / goal) else 0
        val motivationPhrase = MotivationManager.getPhrase(percentage)

        // Create an explicit intent for an Activity in your app
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent: PendingIntent = PendingIntent.getActivity(
            context, 0, intent, PendingIntent.FLAG_IMMUTABLE
        )
        
        // Action Intents
        val add200Intent = Intent(context, NotificationReceiver::class.java).apply { action = ACTION_ADD_200 }
        val add200Pending = PendingIntent.getBroadcast(context, 200, add200Intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        
        val add300Intent = Intent(context, NotificationReceiver::class.java).apply { action = ACTION_ADD_300 }
        val add300Pending = PendingIntent.getBroadcast(context, 300, add300Intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        
        val add500Intent = Intent(context, NotificationReceiver::class.java).apply { action = ACTION_ADD_500 }
        val add500Pending = PendingIntent.getBroadcast(context, 500, add500Intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_droplet)
            .setContentTitle("Hora de se hidratar!")
            .setContentText(motivationPhrase)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .addAction(0, "+200ml", add200Pending)
            .addAction(0, "+300ml", add300Pending)
            .addAction(0, "+500ml", add500Pending)

        try {
            with(NotificationManagerCompat.from(context)) {
                notify(NOTIFICATION_ID, builder.build())
            }
        } catch (e: SecurityException) {
            e.printStackTrace()
        }
    }
    
    fun checkPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    suspend fun showGoalReachedNotification() {
        val database = com.mathamorim.hidratese.data.AppDatabase.getDatabase(context)
        val user = database.userDao().getUser() ?: return
        
        val today = com.mathamorim.hidratese.util.DateUtils.getCurrentDate()
        val history = database.waterRecordDao().getRecordsByDate(today)
        val totalWater = history.sumOf { it.amount }
        
        // Only notify if goal is reached or exceeded
        if (totalWater >= user.dailyGoal) {
            // Check if it was JUST reached (i.e., without the last entry, it was below)
            // This prevents spamming if they drink more after reaching the goal
            val lastEntry = history.maxByOrNull { it.timestamp }
            val previousTotal = totalWater - (lastEntry?.amount ?: 0)
            
            if (previousTotal < user.dailyGoal) {
                val phrase = MotivationManager.getPhrase(100)
                
                val intent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                }
                val pendingIntent: PendingIntent = PendingIntent.getActivity(
                    context, 0, intent, PendingIntent.FLAG_IMMUTABLE
                )

                val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_trophy_new)
                    .setContentTitle("Meta Batida! 🎉")
                    .setContentText(phrase)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setContentIntent(pendingIntent)
                    .setAutoCancel(true)

                try {
                    with(NotificationManagerCompat.from(context)) {
                        notify(NOTIFICATION_ID + 1, builder.build()) // Different ID
                    }
                } catch (e: SecurityException) {
                    e.printStackTrace()
                }
            }
        }
        
        // Sempre que o ecrã atualiza ou bate meta, se o widget fixo estiver ON, atualiza-o
        if (user.isPermanentNotificationEnabled) {
            showPermanentNotification()
        }
    }
    
    suspend fun showPermanentNotification() {
         val database = com.mathamorim.hidratese.data.AppDatabase.getDatabase(context)
         val user = database.userDao().getUser()
         if (user == null || !user.isPermanentNotificationEnabled) return
         
         val today = com.mathamorim.hidratese.util.DateUtils.getCurrentDate()
         val history = database.waterRecordDao().getRecordsByDate(today)
         val totalWater = history.sumOf { it.amount }
         val goal = user.dailyGoal
         
         val percentage = if (goal > 0) (totalWater * 100 / goal) else 0
         val displayPhrase = "${totalWater}ml / ${goal}ml"
         
         val motivationText = if (percentage >= 100) {
             MotivationManager.getPhrase(percentage)
         } else {
             "Faltam ${goal - totalWater}ml para a meta"
         }
         
         val intent = Intent(context, MainActivity::class.java).apply {
             flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
         }
         val pendingIntent: PendingIntent = PendingIntent.getActivity(
             context, 0, intent, PendingIntent.FLAG_IMMUTABLE
         )
         
         // Action Intents
         val add200Intent = Intent(context, NotificationReceiver::class.java).apply { action = ACTION_ADD_200 }
         val add200Pending = PendingIntent.getBroadcast(context, 200, add200Intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
         
         val add300Intent = Intent(context, NotificationReceiver::class.java).apply { action = ACTION_ADD_300 }
         val add300Pending = PendingIntent.getBroadcast(context, 300, add300Intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
         
         val add500Intent = Intent(context, NotificationReceiver::class.java).apply { action = ACTION_ADD_500 }
         val add500Pending = PendingIntent.getBroadcast(context, 500, add500Intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
 
         val builder = NotificationCompat.Builder(context, PERMANENT_CHANNEL_ID)
             .setSmallIcon(R.drawable.ic_droplet)
             .setContentTitle("Hidrate-se: $displayPhrase")
             .setContentText(motivationText)
             .setPriority(NotificationCompat.PRIORITY_LOW) // Silencioso
             .setOngoing(true) // Assinala como trabalho contínuo
             .setContentIntent(pendingIntent)
             
         if (percentage < 100) {
             builder.addAction(0, "+200ml", add200Pending)
                    .addAction(0, "+300ml", add300Pending)
                    .addAction(0, "+500ml", add500Pending)
         }
 
         try {
             val notification = builder.build()
             // Forçar inamovibilidade no Android
             notification.flags = notification.flags or NotificationCompat.FLAG_ONGOING_EVENT or NotificationCompat.FLAG_NO_CLEAR
             
             with(NotificationManagerCompat.from(context)) {
                 notify(PERMANENT_NOTIFICATION_ID, notification)
             }
         } catch (e: SecurityException) {
             e.printStackTrace()
         }
    }
    
    fun hidePermanentNotification() {
         try {
             with(NotificationManagerCompat.from(context)) {
                 cancel(PERMANENT_NOTIFICATION_ID)
             }
         } catch (e: SecurityException) {
             e.printStackTrace()
         }
    }
}
