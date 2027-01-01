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
 * Circular progress home screen widget:
 * - 2x2: compact vertical ring + 1 quick-add button + discrete undo
 * - 3x2: 2-column horizontal layout (ring left, stats + 2 quick-add buttons right)
 * - 4x2 / 5x2: 2-column horizontal layout with up to 3 quick-add buttons (matching WidgetPrefs)
 */
class WaterCompactWidgetProvider : AppWidgetProvider() {

    companion object {
        private const val COLOR_GOAL_MET = 0xFF10B981.toInt()

        private val REFRESH_ACTIONS = setOf(
            WaterWidgetProvider.ACTION_UPDATE_WIDGET,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED
        )

        internal suspend fun refreshAllWidgetsDirect(context: Context) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val componentName = ComponentName(context, WaterCompactWidgetProvider::class.java)
            val appWidgetIds = appWidgetManager.getAppWidgetIds(componentName)
            appWidgetIds.forEach { appWidgetId ->
                updateAppWidget(context, appWidgetManager, appWidgetId)
            }
        }

        private suspend fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val db = AppDatabase.getDatabase(context)
            val todayRecords = db.waterRecordDao().getRecordsForDay(
                DateUtils.getStartOfDay(),
                DateUtils.getEndOfDay()
            )
            val current = todayRecords.sumOf { it.amount }
            val user = db.userDao().getUser()
            val goal = user?.dailyGoal ?: 2000
            val dailyTotals = db.waterRecordDao().getDailyTotals()
            val streak = StreakManager.calculateStreakFromDailyTotals(dailyTotals, goal)

            val summary = WidgetUiFormatter.formatProgress(current, goal)
            val config = WidgetPrefs.getConfig(context)
            val accent = ThemeManager.getAccentPalette(context)
            val activeColor = if (summary.isGoalMet) COLOR_GOAL_MET else accent.primaryColor

            val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
            val minWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 120)
            val layoutMode = WidgetUiFormatter.chooseCircularLayoutMode(minWidthDp)
            val isWide = layoutMode == WidgetUiFormatter.CircularLayoutMode.WIDE_HORIZONTAL
            val visibleButtons = WidgetUiFormatter.chooseCircularButtonSlots(minWidthDp, config.buttonCount)
            val includeUnit = !isWide ||
                (visibleButtons <= 2 && minWidthDp >= WidgetUiFormatter.CIRCULAR_THREE_BUTTONS_MIN_WIDTH_DP) ||
                minWidthDp >= WidgetUiFormatter.WIDE_BAR_MIN_WIDTH_DP

            val layoutRes = if (isWide) R.layout.widget_circular_wide else R.layout.widget_circular
            val views = RemoteViews(context.packageName, layoutRes)

            val bgRes = if (summary.isGoalMet) {
                R.drawable.widget_card_background_goal_met
            } else {
                R.drawable.widget_card_background
            }
            views.setInt(R.id.widget_root, "setBackgroundResource", bgRes)

            views.setTextViewText(R.id.widget_tv_streak, "🔥 ${WidgetUiFormatter.formatCompactStreak(streak)}")
            views.setTextViewText(R.id.widget_tv_percentage, summary.percentageText)
            views.setTextColor(R.id.widget_tv_percentage, activeColor)
            views.setTextViewText(R.id.widget_tv_progress, "${summary.currentMl}ml")

            if (isWide) {
                views.setTextViewText(R.id.widget_tv_progress_full, summary.progressText)
                views.setTextViewText(R.id.widget_tv_incentive, MotivationManager.getPhrase(context, summary.percentage))
                val prefs = context.getSharedPreferences("hidrate_prefs", Context.MODE_PRIVATE)
                val nextTime = prefs.getString("next_alarm_time_str", "---") ?: "---"
                views.setTextViewText(R.id.widget_tv_next_alarm, "🔔 $nextTime")
                views.setViewVisibility(R.id.widget_badge_goal_met, if (summary.isGoalMet) View.VISIBLE else View.GONE)
            }

            views.setProgressBar(R.id.widget_progress_bar, 100, summary.progressBarValue, false)
            views.setColorStateList(
                R.id.widget_progress_bar,
                "setProgressTintList",
                ColorStateList.valueOf(activeColor)
            )

            val buttonTint = ColorStateList.valueOf(accent.primaryColor)
            views.setTextViewText(
                R.id.widget_btn_slot_1,
                WidgetUiFormatter.formatButtonLabel(config.slot1Ml, includeUnit)
            )
            views.setTextViewText(
                R.id.widget_btn_slot_2,
                WidgetUiFormatter.formatButtonLabel(config.slot2Ml, includeUnit)
            )
            views.setTextViewText(
                R.id.widget_btn_slot_3,
                WidgetUiFormatter.formatButtonLabel(config.slot3Ml, includeUnit)
            )

            views.setColorStateList(R.id.widget_btn_slot_1, "setBackgroundTintList", buttonTint)
            views.setColorStateList(R.id.widget_btn_slot_2, "setBackgroundTintList", buttonTint)
            views.setColorStateList(R.id.widget_btn_slot_3, "setBackgroundTintList", buttonTint)

            views.setViewVisibility(R.id.widget_btn_slot_2, if (visibleButtons >= 2) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.widget_btn_slot_3, if (visibleButtons >= 3) View.VISIBLE else View.GONE)

            views.setOnClickPendingIntent(
                R.id.widget_btn_slot_1,
                getPendingIntent(context, WaterWidgetProvider.ACTION_ADD_SLOT_1, 201)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_slot_2,
                getPendingIntent(context, WaterWidgetProvider.ACTION_ADD_SLOT_2, 203)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_slot_3,
                getPendingIntent(context, WaterWidgetProvider.ACTION_ADD_SLOT_3, 204)
            )

            views.setViewVisibility(R.id.widget_btn_undo, if (todayRecords.isNotEmpty()) View.VISIBLE else View.GONE)
            views.setOnClickPendingIntent(
                R.id.widget_btn_undo,
                getPendingIntent(context, WaterWidgetProvider.ACTION_UNDO_LAST, 202)
            )

            val appIntent = Intent(context, MainActivity::class.java)
            val appPendingIntent = PendingIntent.getActivity(
                context,
                200,
                appIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, appPendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun getPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
            val appContext = context.applicationContext
            val intent = Intent(appContext, WaterCompactWidgetProvider::class.java).apply {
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
                    updateAppWidget(appContext, appWidgetManager, appWidgetId)
                }
            } catch (e: Exception) {
                android.util.Log.e("WaterCompactWidget", "Failed onUpdate", e)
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
                updateAppWidget(appContext, appWidgetManager, appWidgetId)
            } catch (e: Exception) {
                android.util.Log.e("WaterCompactWidget", "Failed onAppWidgetOptionsChanged", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val appContext = context.applicationContext

        when (intent.action) {
            WaterWidgetProvider.ACTION_ADD_SLOT_1,
            WaterWidgetProvider.ACTION_ADD_SLOT_2,
            WaterWidgetProvider.ACTION_ADD_SLOT_3 -> {
                val config = WidgetPrefs.getConfig(appContext)
                val amount = when (intent.action) {
                    WaterWidgetProvider.ACTION_ADD_SLOT_2 -> config.slot2Ml
                    WaterWidgetProvider.ACTION_ADD_SLOT_3 -> config.slot3Ml
                    else -> config.slot1Ml
                }
                val pendingResult = goAsync()
                CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        HydrationRepository(appContext).recordWaterIntake(
                            amountMl = amount,
                            source = HydrationRepository.SOURCE_WIDGET,
                            broadcastWidgetUpdate = false,
                            trackAchievements = false
                        )
                        WaterWidgetProvider.refreshAllWidgetsDirect(appContext)
                    } catch (e: Exception) {
                        android.util.Log.e("WaterCompactWidget", "Failed widget intake action=${intent.action}", e)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
            WaterWidgetProvider.ACTION_UNDO_LAST -> {
                val pendingResult = goAsync()
                CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        val db = AppDatabase.getDatabase(appContext)
                        val lastRecord = db.waterRecordDao().getRecordsForDay(
                            DateUtils.getStartOfDay(),
                            DateUtils.getEndOfDay()
                        ).firstOrNull()
                        if (lastRecord != null) {
                            HydrationRepository(appContext).deleteWaterRecord(
                                record = lastRecord,
                                broadcastWidgetUpdate = false
                            )
                        }
                        WaterWidgetProvider.refreshAllWidgetsDirect(appContext)
                    } catch (e: Exception) {
                        android.util.Log.e("WaterCompactWidget", "Failed widget undo action", e)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
            in REFRESH_ACTIONS -> {
                val pendingResult = goAsync()
                CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        refreshAllWidgetsDirect(appContext)
                    } catch (e: Exception) {
                        android.util.Log.e("WaterCompactWidget", "Failed widget refresh action=${intent.action}", e)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }
}
