package com.mathamorim.hidratese.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.mathamorim.hidratese.MainActivity
import com.mathamorim.hidratese.R
import com.mathamorim.hidratese.data.AppDatabase
import com.mathamorim.hidratese.data.HydrationRepository
import com.mathamorim.hidratese.util.DateUtils
import com.mathamorim.hidratese.util.MotivationManager
import com.mathamorim.hidratese.util.StreakManager
import com.mathamorim.hidratese.util.ThemeManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 1-row bar widget (4x1 / 5x1, locked to Y=1 via resizeMode="horizontal").
 * Shares rendering and action handlers with [WaterExpandedWidgetProvider] (4x2 / 5x2).
 */
class WaterWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_ADD_200 = "com.mathamorim.hidratese.widget.ACTION_ADD_200"
        const val ACTION_ADD_500 = "com.mathamorim.hidratese.widget.ACTION_ADD_500"
        const val ACTION_ADD_SLOT_1 = "com.mathamorim.hidratese.widget.ACTION_ADD_SLOT_1"
        const val ACTION_ADD_SLOT_2 = "com.mathamorim.hidratese.widget.ACTION_ADD_SLOT_2"
        const val ACTION_ADD_SLOT_3 = "com.mathamorim.hidratese.widget.ACTION_ADD_SLOT_3"
        const val ACTION_UNDO_LAST = "com.mathamorim.hidratese.widget.ACTION_UNDO_LAST"
        const val ACTION_UPDATE_WIDGET = "com.mathamorim.hidratese.widget.ACTION_UPDATE_WIDGET"

        private const val COLOR_GOAL_MET = 0xFF10B981.toInt()

        internal val REFRESH_ACTIONS = setOf(
            ACTION_UPDATE_WIDGET,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED
        )

        fun requestWidgetUpdate(context: Context) {
            val appContext = context.applicationContext
            listOf(
                WaterWidgetProvider::class.java,
                WaterExpandedWidgetProvider::class.java,
                WaterCompactWidgetProvider::class.java
            ).forEach { providerClass ->
                appContext.sendBroadcast(
                    Intent(appContext, providerClass).apply {
                        action = ACTION_UPDATE_WIDGET
                        addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                    }
                )
            }
        }

        internal suspend fun refreshAllWidgetsDirect(context: Context) {
            val appContext = context.applicationContext
            refreshProviderWidgets(
                context = appContext,
                providerClass = WaterWidgetProvider::class.java,
                requestCodeOffset = 100,
                forceExpanded = false
            )
            refreshProviderWidgets(
                context = appContext,
                providerClass = WaterExpandedWidgetProvider::class.java,
                requestCodeOffset = 300,
                forceExpanded = true
            )
            WaterCompactWidgetProvider.refreshAllWidgetsDirect(appContext)
        }

        internal suspend fun refreshProviderWidgets(
            context: Context,
            providerClass: Class<out AppWidgetProvider>,
            requestCodeOffset: Int,
            forceExpanded: Boolean
        ) {
            val appContext = context.applicationContext
            val appWidgetManager = AppWidgetManager.getInstance(appContext)
            val componentName = ComponentName(appContext, providerClass)
            val appWidgetIds = appWidgetManager.getAppWidgetIds(componentName)
            appWidgetIds.forEach { appWidgetId ->
                updateBarWidget(
                    context = appContext,
                    appWidgetManager = appWidgetManager,
                    appWidgetId = appWidgetId,
                    providerClass = providerClass,
                    requestCodeOffset = requestCodeOffset,
                    forceExpanded = forceExpanded
                )
            }
        }

        internal fun handleReceiveAction(
            provider: AppWidgetProvider,
            context: Context,
            intent: Intent,
            providerClass: Class<out AppWidgetProvider>,
            requestCodeOffset: Int,
            forceExpanded: Boolean
        ) {
            val action = intent.action ?: return
            val appContext = context.applicationContext
            when (action) {
                ACTION_ADD_SLOT_1, ACTION_ADD_SLOT_2, ACTION_ADD_SLOT_3, ACTION_ADD_200, ACTION_ADD_500 -> {
                    val config = WidgetPrefs.getConfig(appContext)
                    val amount = when (action) {
                        ACTION_ADD_SLOT_1 -> config.slot1Ml
                        ACTION_ADD_SLOT_2 -> config.slot2Ml
                        ACTION_ADD_SLOT_3 -> config.slot3Ml
                        ACTION_ADD_200 -> 200
                        else -> 500
                    }
                    val pendingResult = provider.goAsync()
                    CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO).launch {
                        try {
                            HydrationRepository(appContext).recordWaterIntake(
                                amountMl = amount,
                                source = HydrationRepository.SOURCE_WIDGET,
                                broadcastWidgetUpdate = false,
                                trackAchievements = false
                            )
                            refreshAllWidgetsDirect(appContext)
                        } catch (e: Exception) {
                            android.util.Log.e("WaterWidgetProvider", "Failed widget intake action=$action", e)
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }
                ACTION_UNDO_LAST -> {
                    val pendingResult = provider.goAsync()
                    CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO).launch {
                        try {
                            val db = AppDatabase.getDatabase(appContext)
                            val todayRecords = db.waterRecordDao().getRecordsForDay(
                                DateUtils.getStartOfDay(),
                                DateUtils.getEndOfDay()
                            )
                            val lastRecord = todayRecords.firstOrNull()
                            if (lastRecord != null) {
                                HydrationRepository(appContext).deleteWaterRecord(
                                    record = lastRecord,
                                    broadcastWidgetUpdate = false
                                )
                            }
                            refreshAllWidgetsDirect(appContext)
                        } catch (e: Exception) {
                            android.util.Log.e("WaterWidgetProvider", "Failed widget undo action", e)
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }
                in REFRESH_ACTIONS -> {
                    val pendingResult = provider.goAsync()
                    CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO).launch {
                        try {
                            refreshProviderWidgets(
                                context = appContext,
                                providerClass = providerClass,
                                requestCodeOffset = requestCodeOffset,
                                forceExpanded = forceExpanded
                            )
                        } catch (e: Exception) {
                            android.util.Log.e("WaterWidgetProvider", "Failed widget refresh action=$action", e)
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }
            }
        }

        internal suspend fun updateBarWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            providerClass: Class<out AppWidgetProvider>,
            requestCodeOffset: Int,
            forceExpanded: Boolean
        ) {
            val db = AppDatabase.getDatabase(context)
            val todayStart = DateUtils.getStartOfDay()
            val todayEnd = DateUtils.getEndOfDay()

            val todayRecords = db.waterRecordDao().getRecordsForDay(todayStart, todayEnd)
            val current = todayRecords.sumOf { it.amount }
            val user = db.userDao().getUser()
            val goal = user?.dailyGoal ?: 2000
            val dailyTotals = db.waterRecordDao().getDailyTotals()
            val streak = StreakManager.calculateStreakFromDailyTotals(dailyTotals, goal)

            val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
            val minWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
            val minHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 60)
            val layoutMode = if (forceExpanded) {
                WidgetUiFormatter.LayoutMode.EXPANDED_4X2
            } else {
                WidgetUiFormatter.chooseLayoutMode(minWidthDp, minHeightDp)
            }
            val isExpanded = layoutMode == WidgetUiFormatter.LayoutMode.EXPANDED_4X2

            val layoutRes = when (layoutMode) {
                WidgetUiFormatter.LayoutMode.EXPANDED_4X2 -> R.layout.widget_medium
                WidgetUiFormatter.LayoutMode.WIDE_5X1 -> R.layout.widget_small_wide
                WidgetUiFormatter.LayoutMode.COMPACT_4X1 -> R.layout.widget_small
            }
            val views = RemoteViews(context.packageName, layoutRes)

            val summary = WidgetUiFormatter.formatProgress(current, goal)
            val config = WidgetPrefs.getConfig(context)
            val accent = ThemeManager.getAccentPalette(context)
            val activeColor = if (summary.isGoalMet) COLOR_GOAL_MET else accent.primaryColor

            val bgRes = if (summary.isGoalMet) {
                R.drawable.widget_card_background_goal_met
            } else {
                R.drawable.widget_card_background
            }
            views.setInt(R.id.widget_root, "setBackgroundResource", bgRes)

            views.setTextViewText(R.id.widget_tv_progress, summary.progressText)
            views.setTextViewText(R.id.widget_tv_percentage, summary.percentageText)
            views.setTextColor(R.id.widget_tv_percentage, activeColor)
            views.setTextViewText(R.id.widget_tv_streak, "🔥 ${WidgetUiFormatter.formatCompactStreak(streak)}")
            if (layoutMode != WidgetUiFormatter.LayoutMode.COMPACT_4X1) {
                views.setViewVisibility(R.id.widget_badge_goal_met, if (summary.isGoalMet) View.VISIBLE else View.GONE)
            }

            views.setProgressBar(R.id.widget_progress_bar, 100, summary.progressBarValue, false)
            views.setColorStateList(
                R.id.widget_progress_bar,
                "setProgressTintList",
                ColorStateList.valueOf(activeColor)
            )

            if (isExpanded) {
                views.setTextViewText(R.id.widget_tv_incentive, MotivationManager.getPhrase(context, summary.percentage))
                val prefs = context.getSharedPreferences("hidrate_prefs", Context.MODE_PRIVATE)
                val nextTime = prefs.getString("next_alarm_time_str", "---") ?: "---"
                views.setTextViewText(R.id.widget_tv_next_alarm, "🔔 $nextTime")
            }

            val buttonTint = ColorStateList.valueOf(accent.primaryColor)
            views.setTextViewText(R.id.widget_btn_slot_1, WidgetUiFormatter.formatButtonLabel(config.slot1Ml, isExpanded))
            views.setTextViewText(R.id.widget_btn_slot_2, WidgetUiFormatter.formatButtonLabel(config.slot2Ml, isExpanded))
            views.setTextViewText(R.id.widget_btn_slot_3, WidgetUiFormatter.formatButtonLabel(config.slot3Ml, isExpanded))

            views.setColorStateList(R.id.widget_btn_slot_1, "setBackgroundTintList", buttonTint)
            views.setColorStateList(R.id.widget_btn_slot_2, "setBackgroundTintList", buttonTint)
            views.setColorStateList(R.id.widget_btn_slot_3, "setBackgroundTintList", buttonTint)
            views.setViewVisibility(R.id.widget_btn_slot_3, if (config.buttonCount >= 3) View.VISIBLE else View.GONE)

            views.setOnClickPendingIntent(
                R.id.widget_btn_slot_1,
                getPendingIntent(context, providerClass, ACTION_ADD_SLOT_1, requestCodeOffset + 1)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_slot_2,
                getPendingIntent(context, providerClass, ACTION_ADD_SLOT_2, requestCodeOffset + 2)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_slot_3,
                getPendingIntent(context, providerClass, ACTION_ADD_SLOT_3, requestCodeOffset + 3)
            )

            views.setViewVisibility(R.id.widget_btn_undo, if (todayRecords.isNotEmpty()) View.VISIBLE else View.GONE)
            views.setOnClickPendingIntent(
                R.id.widget_btn_undo,
                getPendingIntent(context, providerClass, ACTION_UNDO_LAST, requestCodeOffset + 4)
            )

            val appIntent = Intent(context, MainActivity::class.java)
            val appPendingIntent = PendingIntent.getActivity(
                context,
                requestCodeOffset,
                appIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, appPendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun getPendingIntent(
            context: Context,
            providerClass: Class<out AppWidgetProvider>,
            action: String,
            requestCode: Int
        ): PendingIntent {
            val appContext = context.applicationContext
            val intent = Intent(appContext, providerClass).apply {
                this.action = action
                addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            }
            return PendingIntent.getBroadcast(
                appContext,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO).launch {
            try {
                appWidgetIds.forEach { appWidgetId ->
                    updateBarWidget(
                        context = appContext,
                        appWidgetManager = appWidgetManager,
                        appWidgetId = appWidgetId,
                        providerClass = WaterWidgetProvider::class.java,
                        requestCodeOffset = 100,
                        forceExpanded = false
                    )
                }
            } catch (e: Exception) {
                android.util.Log.e("WaterWidgetProvider", "Failed onUpdate", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO).launch {
            try {
                updateBarWidget(
                    context = appContext,
                    appWidgetManager = appWidgetManager,
                    appWidgetId = appWidgetId,
                    providerClass = WaterWidgetProvider::class.java,
                    requestCodeOffset = 100,
                    forceExpanded = false
                )
            } catch (e: Exception) {
                android.util.Log.e("WaterWidgetProvider", "Failed onAppWidgetOptionsChanged", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        handleReceiveAction(
            provider = this,
            context = context,
            intent = intent,
            providerClass = WaterWidgetProvider::class.java,
            requestCodeOffset = 100,
            forceExpanded = false
        )
    }
}
