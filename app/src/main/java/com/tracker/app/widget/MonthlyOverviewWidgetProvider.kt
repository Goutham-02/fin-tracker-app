package com.tracker.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MonthlyOverviewWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val snapshot = WidgetUpdater.loadSnapshot(appContext)
                for (appWidgetId in appWidgetIds) {
                    appWidgetManager.updateAppWidget(
                        appWidgetId,
                        WidgetUpdater.buildMonthlyOverviewViews(appContext, appWidgetId, snapshot)
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
