package com.tracker.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.tracker.app.MainActivity
import com.tracker.app.R
import com.tracker.app.TrackerApplication
import com.tracker.app.domain.util.DateTimeUtils
import com.tracker.app.domain.util.IndianCurrencyFormatter
import com.tracker.app.notification.NotificationHelper
import com.tracker.app.ui.add.QuickAddActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

data class WidgetSnapshot(
    val monthLabel: String,
    val todaySpentPaise: Long,
    val monthSpentPaise: Long,
    val budgetLimitPaise: Long?,
    val pendingReviewCount: Int,
    val privacyMode: Boolean
)

object WidgetUpdater {

    private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun refreshAllAsync(context: Context) {
        val appContext = context.applicationContext
        widgetScope.launch {
            refreshAll(appContext)
        }
    }

    suspend fun refreshAll(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)

        val quickIds = manager.getAppWidgetIds(
            ComponentName(appContext, QuickAddWidgetProvider::class.java)
        )
        val todayIds = manager.getAppWidgetIds(
            ComponentName(appContext, TodaySpendWidgetProvider::class.java)
        )
        val monthlyIds = manager.getAppWidgetIds(
            ComponentName(appContext, MonthlyOverviewWidgetProvider::class.java)
        )

        if (quickIds.isEmpty() && todayIds.isEmpty() && monthlyIds.isEmpty()) return

        if (quickIds.isNotEmpty()) {
            for (id in quickIds) {
                manager.updateAppWidget(id, buildQuickAddViews(appContext, id))
            }
        }

        if (todayIds.isEmpty() && monthlyIds.isEmpty()) return

        val snapshot = loadSnapshot(appContext)
        for (id in todayIds) {
            manager.updateAppWidget(id, buildTodaySpendViews(appContext, id, snapshot))
        }
        for (id in monthlyIds) {
            manager.updateAppWidget(id, buildMonthlyOverviewViews(appContext, id, snapshot))
        }
    }

    suspend fun loadSnapshot(context: Context): WidgetSnapshot {
        val container = (context.applicationContext as TrackerApplication).container
        val db = container.database
        val currentMonth = DateTimeUtils.currentYearMonth()
        val (todayStart, todayEnd) = DateTimeUtils.todayBoundsMillis()
        val (monthStart, monthEnd) = DateTimeUtils.monthBoundsMillis(currentMonth)

        val todaySpent = db.transactionDao().getNetSpentBetweenOnce(todayStart, todayEnd)
        val monthSpent = db.transactionDao().getNetSpentBetweenOnce(monthStart, monthEnd)
        val budget = db.budgetDao().getOverallBudgetOnce(DateTimeUtils.monthKey(currentMonth))
        val uncatCount = db.transactionDao().getUncategorizedCountOnce()
        val pendingCount = db.pendingParseDao().getCountOnce()
        val settings = container.preferencesRepository.getSettingsOnce()

        return WidgetSnapshot(
            monthLabel = DateTimeUtils.formatMonthChip(currentMonth),
            todaySpentPaise = todaySpent,
            monthSpentPaise = monthSpent,
            budgetLimitPaise = budget?.limitPaise,
            pendingReviewCount = uncatCount + pendingCount,
            privacyMode = settings.privacyMode
        )
    }

    fun buildQuickAddViews(context: Context, appWidgetId: Int): RemoteViews {
        val quickAddPi = quickAddPendingIntent(context, 300 + appWidgetId)
        return RemoteViews(context.packageName, R.layout.widget_quick_add).apply {
            setOnClickPendingIntent(R.id.widget_root, quickAddPi)
        }
    }

    fun buildTodaySpendViews(
        context: Context,
        appWidgetId: Int,
        snapshot: WidgetSnapshot
    ): RemoteViews {
        val todayStr = IndianCurrencyFormatter.format(
            amountPaise = snapshot.todaySpentPaise,
            showDecimals = snapshot.todaySpentPaise % 100L != 0L,
            isMasked = snapshot.privacyMode
        )
        val monthStr = IndianCurrencyFormatter.format(
            amountPaise = snapshot.monthSpentPaise,
            showDecimals = false,
            isMasked = snapshot.privacyMode
        )
        val subtitle = buildString {
            append("${snapshot.monthLabel} $monthStr")
            val limit = snapshot.budgetLimitPaise
            if (limit != null && limit > 0L) {
                val left = (limit - snapshot.monthSpentPaise).coerceAtLeast(0L)
                val leftStr = IndianCurrencyFormatter.format(
                    amountPaise = left,
                    showDecimals = false,
                    isMasked = snapshot.privacyMode
                )
                if (snapshot.monthSpentPaise > limit) {
                    append(" · Over budget")
                } else {
                    append(" · $leftStr left")
                }
            }
        }

        val openHomePi = openMainPendingIntent(context, 400 + appWidgetId, openReview = false)
        val quickAddPi = quickAddPendingIntent(context, 500 + appWidgetId)

        return RemoteViews(context.packageName, R.layout.widget_today_spend).apply {
            setTextViewText(R.id.widget_today_amount, todayStr)
            setTextViewText(R.id.widget_today_subtitle, subtitle)
            setOnClickPendingIntent(R.id.widget_today_root, openHomePi)
            setOnClickPendingIntent(R.id.widget_today_info, openHomePi)
            setOnClickPendingIntent(R.id.widget_today_add_btn, quickAddPi)
        }
    }

    fun buildMonthlyOverviewViews(
        context: Context,
        appWidgetId: Int,
        snapshot: WidgetSnapshot
    ): RemoteViews {
        val monthStr = IndianCurrencyFormatter.format(
            amountPaise = snapshot.monthSpentPaise,
            showDecimals = false,
            isMasked = snapshot.privacyMode
        )
        val todayStr = IndianCurrencyFormatter.format(
            amountPaise = snapshot.todaySpentPaise,
            showDecimals = false,
            isMasked = snapshot.privacyMode
        )

        val openHomePi = openMainPendingIntent(context, 600 + appWidgetId, openReview = false)
        val quickAddPi = quickAddPendingIntent(context, 700 + appWidgetId)
        val openReviewPi = openMainPendingIntent(context, 800 + appWidgetId, openReview = true)

        val views = RemoteViews(context.packageName, R.layout.widget_monthly_overview)
        views.setTextViewText(R.id.widget_monthly_title, "Spent in ${snapshot.monthLabel}")
        views.setTextViewText(R.id.widget_monthly_amount, monthStr)
        views.setTextViewText(R.id.widget_monthly_today, "Today $todayStr")

        if (snapshot.pendingReviewCount > 0) {
            views.setViewVisibility(R.id.widget_monthly_review_pill, View.VISIBLE)
            views.setTextViewText(
                R.id.widget_monthly_review_pill,
                "${snapshot.pendingReviewCount} to review"
            )
            views.setOnClickPendingIntent(R.id.widget_monthly_review_pill, openReviewPi)
        } else {
            views.setViewVisibility(R.id.widget_monthly_review_pill, View.GONE)
        }

        val limit = snapshot.budgetLimitPaise
        if (limit != null && limit > 0L) {
            val pct = ((snapshot.monthSpentPaise.toDouble() / limit.toDouble()) * 100.0)
                .toInt()
                .coerceIn(0, 100)
            views.setViewVisibility(R.id.widget_monthly_progress, View.VISIBLE)
            views.setProgressBar(R.id.widget_monthly_progress, 100, pct, false)

            if (snapshot.monthSpentPaise > limit) {
                val overStr = IndianCurrencyFormatter.format(
                    amountPaise = snapshot.monthSpentPaise - limit,
                    showDecimals = false,
                    isMasked = snapshot.privacyMode
                )
                views.setTextViewText(R.id.widget_monthly_budget_status, "$overStr over budget")
            } else {
                val leftStr = IndianCurrencyFormatter.format(
                    amountPaise = limit - snapshot.monthSpentPaise,
                    showDecimals = false,
                    isMasked = snapshot.privacyMode
                )
                views.setTextViewText(R.id.widget_monthly_budget_status, "$leftStr left")
            }
        } else {
            views.setViewVisibility(R.id.widget_monthly_progress, View.GONE)
            views.setTextViewText(R.id.widget_monthly_budget_status, "Tap to view")
        }

        views.setOnClickPendingIntent(R.id.widget_monthly_root, openHomePi)
        views.setOnClickPendingIntent(R.id.widget_monthly_add_btn, quickAddPi)
        return views
    }

    private fun quickAddPendingIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, QuickAddActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun openMainPendingIntent(
        context: Context,
        requestCode: Int,
        openReview: Boolean
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (openReview) {
                putExtra(NotificationHelper.EXTRA_OPEN_REVIEW, true)
            }
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
