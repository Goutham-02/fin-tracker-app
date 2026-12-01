package com.tracker.app.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tracker.app.TrackerApplication
import com.tracker.app.domain.util.DateTimeUtils
import com.tracker.app.notification.NotificationHelper
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

class WeeklySummaryWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as TrackerApplication).container
        val settings = container.preferencesRepository.getSettingsOnce()
        if (!settings.weeklySummaryEnabled) return Result.success()

        val thisMonth = DateTimeUtils.currentYearMonth()
        val lastMonth = thisMonth.minusMonths(1)
        val (curStart, curEnd) = DateTimeUtils.monthBoundsMillis(thisMonth)
        val (prevStart, prevEnd) = DateTimeUtils.monthBoundsMillis(lastMonth)

        val categories = container.database.categoryDao().getAllOnce()
            .filter { !it.isExcludedFromTotals }

        var bestMessage: String? = null
        var bestMagnitude = 0

        for (cat in categories) {
            val curSpent = container.database.transactionDao().getCategorySpentOnce(cat.id, curStart, curEnd)
            val prevSpent = container.database.transactionDao().getCategorySpentOnce(cat.id, prevStart, prevEnd)
            if (prevSpent > 0L && curSpent > 0L) {
                val pct = (((curSpent - prevSpent).toDouble() / prevSpent.toDouble()) * 100.0).roundToInt()
                if (abs(pct) >= 15 && abs(pct) > bestMagnitude) {
                    bestMagnitude = abs(pct)
                    val dir = if (pct > 0) "up" else "down"
                    bestMessage = "${cat.name} is $dir ${abs(pct)}% vs last month"
                }
            }
        }

        if (bestMessage != null) {
            val cleanName = settings.userName.trim()
            val title = if (cleanName.isNotEmpty()) "$cleanName's weekly insight" else "Weekly spending insight"
            NotificationHelper.postAlertNotification(
                context = applicationContext,
                notifId = NotificationHelper.NOTIF_ID_WEEKLY,
                title = title,
                body = bestMessage
            )
        }

        return Result.success()
    }
}

object WeeklySummaryScheduler {
    private const val WORK_NAME = "tracker_weekly_summary"

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<WeeklySummaryWorker>(7, TimeUnit.DAYS)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
