package com.mathamorim.hidratese.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 2-row expanded bar widget (4x2 / 5x2, locked to Y=2 via resizeMode="horizontal").
 * Reuses [WaterWidgetProvider] rendering and action handling with [forceExpanded] = true.
 */
class WaterExpandedWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO).launch {
            try {
                appWidgetIds.forEach { appWidgetId ->
                    WaterWidgetProvider.updateBarWidget(
                        context = appContext,
                        appWidgetManager = appWidgetManager,
                        appWidgetId = appWidgetId,
                        providerClass = WaterExpandedWidgetProvider::class.java,
                        requestCodeOffset = 300,
                        forceExpanded = true
                    )
                }
            } catch (e: Exception) {
                android.util.Log.e("WaterExpandedWidget", "Failed onUpdate", e)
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
                WaterWidgetProvider.updateBarWidget(
                    context = appContext,
                    appWidgetManager = appWidgetManager,
                    appWidgetId = appWidgetId,
                    providerClass = WaterExpandedWidgetProvider::class.java,
                    requestCodeOffset = 300,
                    forceExpanded = true
                )
            } catch (e: Exception) {
                android.util.Log.e("WaterExpandedWidget", "Failed onAppWidgetOptionsChanged", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        WaterWidgetProvider.handleReceiveAction(
            provider = this,
            context = context,
            intent = intent,
            providerClass = WaterExpandedWidgetProvider::class.java,
            requestCodeOffset = 300,
            forceExpanded = true
        )
    }
}
