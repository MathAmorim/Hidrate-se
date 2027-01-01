package com.mathamorim.hidratese.util

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.mathamorim.hidratese.MainActivity
import com.mathamorim.hidratese.R
import com.mathamorim.hidratese.StatisticsActivity
import com.mathamorim.hidratese.receiver.NotificationReceiver
import com.mathamorim.hidratese.widget.WidgetPrefs

class NotificationHelper(context: Context) {

    private val context: Context = context.applicationContext

    companion object {
        const val CHANNEL_ID = "water_reminder_channel"
        const val PERMANENT_CHANNEL_ID = "water_permanent_channel"
        const val FRIEND_NUDGE_CHANNEL_ID = "friend_nudge_channel"
        const val NOTIFICATION_ID = 1001
        const val PERMANENT_NOTIFICATION_ID = 2002
        const val FRIEND_NUDGE_NOTIFICATION_ID = 3003
        private const val GROUP_KEY_HYDRATION = "com.mathamorim.hidratese.HYDRATION_GROUP"
        private const val GROUP_SUMMARY_NOTIFICATION_ID = 1000

        const val ACTION_ADD_200 = "com.mathamorim.hidratese.ACTION_ADD_200"
        const val ACTION_ADD_300 = "com.mathamorim.hidratese.ACTION_ADD_300"
        const val ACTION_ADD_500 = "com.mathamorim.hidratese.ACTION_ADD_500"
        const val ACTION_ADD_SLOT_1 = "com.mathamorim.hidratese.ACTION_ADD_SLOT_1"
        const val ACTION_ADD_SLOT_2 = "com.mathamorim.hidratese.ACTION_ADD_SLOT_2"
        const val ACTION_ADD_SLOT_3 = "com.mathamorim.hidratese.ACTION_ADD_SLOT_3"
        const val ACTION_SHOW_NOTIFICATION = "com.mathamorim.hidratese.ACTION_SHOW_NOTIFICATION"
        const val ACTION_DAILY_RESET = "com.mathamorim.hidratese.ACTION_DAILY_RESET"
        const val ACTION_MIDNIGHT_REFRESH = "com.mathamorim.hidratese.ACTION_MIDNIGHT_REFRESH"

        private const val COLOR_GOAL_MET = 0xFF10B981.toInt()
        private const val REMINDER_ACTION_REQUEST_OFFSET = 210
        private const val PERMANENT_ACTION_REQUEST_OFFSET = 220
        private const val FRIEND_NUDGE_ACTION_REQUEST_OFFSET = 230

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
            val name = context.getString(R.string.notif_channel_reminder_name)
            val descriptionText = context.getString(R.string.notif_channel_reminder_desc)
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }

            val permName = context.getString(R.string.notif_channel_permanent_name)
            val permDesc = context.getString(R.string.notif_channel_permanent_desc)
            val permImportance = NotificationManager.IMPORTANCE_LOW // Silencioso
            val permChannel = NotificationChannel(PERMANENT_CHANNEL_ID, permName, permImportance).apply {
                description = permDesc
                setShowBadge(false)
            }

            val friendName = context.getString(R.string.notif_channel_friends_name)
            val friendDesc = context.getString(R.string.notif_channel_friends_desc)
            val friendChannel = NotificationChannel(
                FRIEND_NUDGE_CHANNEL_ID,
                friendName,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = friendDesc
            }

            val notificationManager: NotificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
            notificationManager.createNotificationChannel(permChannel)
            notificationManager.createNotificationChannel(friendChannel)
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

    private fun scheduleRtcWakeupAlarm(
        alarmManager: AlarmManager,
        triggerTime: Long,
        pendingIntent: PendingIntent
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (alarmManager.canScheduleExactAlarms()) {
                try {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerTime,
                        pendingIntent
                    )
                    return
                } catch (_: SecurityException) {
                    // Fallback to inexact alarm on OEMs that revoke exact alarm access mid-flight
                }
            }
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerTime,
                pendingIntent
            )
        } else {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerTime,
                pendingIntent
            )
        }
    }

    // Modified to use fixed IDs for scheduling to allow cancellation
    private fun scheduleAlarmWithId(triggerTime: Long, alarmManager: AlarmManager, id: Int) {
        val intent = Intent(context, NotificationReceiver::class.java).apply {
            action = ACTION_SHOW_NOTIFICATION
            addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        scheduleRtcWakeupAlarm(alarmManager, triggerTime, pendingIntent)
    }

    // Schedule next notification dynamically based on remaining water and wake/sleep times
    suspend fun scheduleDailyNotificationsOptimized() {
        val database = com.mathamorim.hidratese.data.AppDatabase.getDatabase(context)
        val user = database.userDao().getUser() ?: return

        cancelNotifications() // Sempre limpar pendentes para agendar apenas O PRÓXIMO alvo

        val today = DateUtils.getCurrentDate()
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
                prefs.edit().putString("next_alarm_time_str", context.getString(R.string.notif_next_tomorrow)).apply()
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
            addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            998, // Dedicated ID for midnight widget + permanent notification rollover
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        scheduleRtcWakeupAlarm(alarmManager, triggerAt, pendingIntent)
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
            addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            999, // Special ID for daily planner
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        scheduleRtcWakeupAlarm(alarmManager, nextDay.timeInMillis, pendingIntent)
    }

    suspend fun showNotification() {
        val database = com.mathamorim.hidratese.data.AppDatabase.getDatabase(context)

        val today = DateUtils.getCurrentDate()
        val history = database.waterRecordDao().getRecordsByDate(today)
        val totalWater = history.sumOf { it.amount }
        val user = database.userDao().getUser()

        if (user != null && totalWater >= user.dailyGoal) {
            return // Goal met, don't notify
        }

        val goal = user?.dailyGoal ?: 2000
        val dailyTotals = database.waterRecordDao().getDailyTotals()
        val streak = StreakManager.calculateStreakFromDailyTotals(dailyTotals, goal)
        postReminderNotification(totalWater, goal, streak)
    }

    private fun postReminderNotification(totalWater: Int, goal: Int, streak: Int) {
        val percentage = if (goal > 0) (totalWater * 100 / goal) else 0
        val motivationPhrase = MotivationManager.getPhrase(context, percentage)
        val content = NotificationUiFormatter.formatReminderContent(
            currentMl = totalWater,
            goalMl = goal,
            streakDays = streak,
            motivationPhrase = motivationPhrase,
            labels = NotificationUiFormatter.Labels.fromContext(context)
        )
        val accent = ThemeManager.getAccentPalette(context)

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_droplet)
            .setColor(accent.primaryColor)
            .setLargeIcon(renderVectorToBitmap(R.drawable.ic_bell_express_colored))
            .setSubText(content.subText)
            .setContentTitle(content.title)
            .setContentText(content.shortText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content.expandedText))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setGroup(GROUP_KEY_HYDRATION)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setContentIntent(createOpenMainPendingIntent())
            .setAutoCancel(true)

        addConfiguredQuickActions(builder, REMINDER_ACTION_REQUEST_OFFSET)

        try {
            with(NotificationManagerCompat.from(context)) {
                notify(NOTIFICATION_ID, builder.build())
            }
            postGroupSummaryNotification(accent.primaryColor)
        } catch (e: SecurityException) {
            e.printStackTrace()
        }
    }

    fun checkPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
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

        val today = DateUtils.getCurrentDate()
        val history = database.waterRecordDao().getRecordsByDate(today)
        val totalWater = history.sumOf { it.amount }

        // Only notify if goal is reached or exceeded
        if (totalWater >= user.dailyGoal) {
            // Dismiss any pending reminder notification since the goal is already met
            try {
                NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
            } catch (e: SecurityException) {
                e.printStackTrace()
            }

            // Check if it was JUST reached (i.e., without the last entry, it was below)
            // This prevents spamming if they drink more after reaching the goal
            val lastEntry = history.maxByOrNull { it.timestamp }
            val previousTotal = totalWater - (lastEntry?.amount ?: 0)

            if (previousTotal < user.dailyGoal) {
                val dailyTotals = database.waterRecordDao().getDailyTotals()
                val streak = StreakManager.calculateStreakFromDailyTotals(dailyTotals, user.dailyGoal)
                postGoalReachedNotification(totalWater, user.dailyGoal, streak)
            }
        }

        // Sempre que o ecrã atualiza ou bate meta, se o painel fixo estiver ON, atualiza-o
        if (user.isPermanentNotificationEnabled) {
            showPermanentNotification()
        }
    }

    private fun postGoalReachedNotification(totalWater: Int, goal: Int, streak: Int) {
        val phrase = MotivationManager.getPhrase(context, 100)
        val content = NotificationUiFormatter.formatGoalReachedContent(
            currentMl = totalWater,
            goalMl = goal,
            streakDays = streak,
            motivationPhrase = phrase,
            labels = NotificationUiFormatter.Labels.fromContext(context)
        )

        val statsIntent = Intent(context, StatisticsActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val statsPendingIntent = PendingIntent.getActivity(
            context,
            220,
            statsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_trophy_new)
            .setColor(COLOR_GOAL_MET)
            .setLargeIcon(renderVectorToBitmap(R.drawable.ic_trophy_colored))
            .setSubText(content.subText)
            .setContentTitle(content.title)
            .setContentText(content.shortText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content.expandedText))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setGroup(GROUP_KEY_HYDRATION)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setContentIntent(createOpenMainPendingIntent())
            .setAutoCancel(true)
            .addAction(0, context.getString(R.string.notif_action_view_stats), statsPendingIntent)

        try {
            with(NotificationManagerCompat.from(context)) {
                notify(NOTIFICATION_ID + 1, builder.build()) // Different ID
            }
            postGroupSummaryNotification(COLOR_GOAL_MET)
        } catch (e: SecurityException) {
            e.printStackTrace()
        }
    }

    suspend fun showPermanentNotification() {
        val database = com.mathamorim.hidratese.data.AppDatabase.getDatabase(context)
        val user = database.userDao().getUser()
        if (user == null || !user.isPermanentNotificationEnabled) return

        val today = DateUtils.getCurrentDate()
        val history = database.waterRecordDao().getRecordsByDate(today)
        val totalWater = history.sumOf { it.amount }
        val goal = user.dailyGoal
        val dailyTotals = database.waterRecordDao().getDailyTotals()
        val streak = StreakManager.calculateStreakFromDailyTotals(dailyTotals, goal)

        val prefs = context.getSharedPreferences("hidrate_prefs", Context.MODE_PRIVATE)
        val nextAlarm = prefs.getString("next_alarm_time_str", "---") ?: "---"
        val percentage = if (goal > 0) (totalWater * 100 / goal) else 0
        val motivationPhrase = MotivationManager.getPhrase(context, percentage)

        val content = NotificationUiFormatter.formatPermanentContent(
            currentMl = totalWater,
            goalMl = goal,
            streakDays = streak,
            nextAlarmTime = nextAlarm,
            motivationPhrase = motivationPhrase,
            labels = NotificationUiFormatter.Labels.fromContext(context)
        )

        val accent = ThemeManager.getAccentPalette(context)
        val activeColor = if (content.isGoalMet) COLOR_GOAL_MET else accent.primaryColor
        val progressTint = ColorStateList.valueOf(activeColor)

        val collapsedViews = RemoteViews(context.packageName, R.layout.notification_permanent_collapsed).apply {
            setTextViewText(R.id.notif_tv_progress, content.progressText)
            setTextViewText(R.id.notif_tv_streak, content.streakText)
            setTextViewText(R.id.notif_tv_percentage, content.percentageText)
            setTextColor(R.id.notif_tv_percentage, activeColor)
            setProgressBar(R.id.notif_progress_bar, 100, content.progressBarValue, false)
            setColorStateList(R.id.notif_progress_bar, "setProgressTintList", progressTint)
        }

        val expandedViews = RemoteViews(context.packageName, R.layout.notification_permanent_expanded).apply {
            setTextViewText(R.id.notif_tv_progress, content.progressText)
            setTextViewText(R.id.notif_tv_percentage, content.percentageText)
            setTextColor(R.id.notif_tv_percentage, activeColor)
            setTextViewText(R.id.notif_tv_streak, content.streakText)
            setTextViewText(R.id.notif_tv_next_alarm, content.nextAlarmText)
            setViewVisibility(R.id.notif_badge_goal_met, if (content.isGoalMet) View.VISIBLE else View.GONE)
            setProgressBar(R.id.notif_progress_bar, 100, content.progressBarValue, false)
            setColorStateList(R.id.notif_progress_bar, "setProgressTintList", progressTint)
            setTextViewText(R.id.notif_tv_status, content.statusLine)
        }

        val builder = NotificationCompat.Builder(context, PERMANENT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_droplet)
            .setColor(activeColor)
            .setContentTitle(content.fallbackTitle)
            .setContentText(content.statusLine)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(collapsedViews)
            .setCustomBigContentView(expandedViews)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW) // Silencioso
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setOngoing(true) // Assinala como trabalho contínuo
            .setContentIntent(createOpenMainPendingIntent())

        // Always keep configured quick-add buttons available (even after 100%)
        addConfiguredQuickActions(builder, PERMANENT_ACTION_REQUEST_OFFSET)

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

    private fun postGroupSummaryNotification(accentColor: Int) {
        val summaryBuilder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_droplet)
            .setColor(accentColor)
            .setContentTitle(context.getString(R.string.app_name))
            .setGroup(GROUP_KEY_HYDRATION)
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setAutoCancel(true)
            .setContentIntent(createOpenMainPendingIntent())

        try {
            with(NotificationManagerCompat.from(context)) {
                notify(GROUP_SUMMARY_NOTIFICATION_ID, summaryBuilder.build())
            }
        } catch (e: SecurityException) {
            e.printStackTrace()
        }
    }

    private fun createOpenMainPendingIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun addConfiguredQuickActions(
        builder: NotificationCompat.Builder,
        requestCodeOffset: Int
    ) {
        val config = WidgetPrefs.getConfig(context)
        builder.addAction(
            0,
            "+${config.slot1Ml}ml",
            createBroadcastActionPendingIntent(ACTION_ADD_SLOT_1, requestCodeOffset + 1)
        )
        builder.addAction(
            0,
            "+${config.slot2Ml}ml",
            createBroadcastActionPendingIntent(ACTION_ADD_SLOT_2, requestCodeOffset + 2)
        )
        if (config.buttonCount >= 3) {
            builder.addAction(
                0,
                "+${config.slot3Ml}ml",
                createBroadcastActionPendingIntent(ACTION_ADD_SLOT_3, requestCodeOffset + 3)
            )
        }
    }

    private fun createBroadcastActionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, NotificationReceiver::class.java).apply {
            this.action = action
            addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun showFriendNudgeNotification(fromName: String, reason: String) {
        if (!hasNotificationPermission()) return
        val accentColor = ThemeManager.getAccentPalette(context).primaryColor
        val title = if (reason == "inactive") {
            context.getString(R.string.notif_amigo_inativo_titulo, fromName)
        } else {
            context.getString(R.string.notif_amigo_calor_titulo, fromName)
        }
        val body = if (reason == "inactive") {
            context.getString(R.string.notif_amigo_inativo_texto)
        } else {
            context.getString(R.string.notif_amigo_calor_texto)
        }

        val builder = NotificationCompat.Builder(context, FRIEND_NUDGE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_droplet)
            .setColor(accentColor)
            .setLargeIcon(renderVectorToBitmap(R.drawable.ic_friends_colored))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setGroup(GROUP_KEY_HYDRATION)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setContentIntent(createOpenMainPendingIntent())
            .setAutoCancel(true)

        addConfiguredQuickActions(builder, FRIEND_NUDGE_ACTION_REQUEST_OFFSET)

        try {
            with(NotificationManagerCompat.from(context)) {
                notify(FRIEND_NUDGE_NOTIFICATION_ID, builder.build())
            }
            postGroupSummaryNotification(accentColor)
        } catch (e: SecurityException) {
            e.printStackTrace()
        }
    }

    private fun renderVectorToBitmap(@DrawableRes drawableRes: Int, sizeDp: Int = 48): Bitmap? {
        val drawable = ContextCompat.getDrawable(context, drawableRes) ?: return null
        val density = context.resources.displayMetrics.density
        val sizePx = (sizeDp * density).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }
}
