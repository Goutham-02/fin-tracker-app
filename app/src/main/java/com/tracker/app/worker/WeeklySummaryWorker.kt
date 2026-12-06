package com.tracker.app.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tracker.app.TrackerApplication
import com.tracker.app.data.preferences.UserSettings
import com.tracker.app.domain.insights.RecurringDetector
import com.tracker.app.domain.util.DateTimeUtils
import com.tracker.app.notification.NotificationHelper
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first

class WeeklySummaryWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as TrackerApplication).container
        val settings = container.preferencesRepository.getSettingsOnce()
        if (settings.weeklySummaryEnabled) {
            SummaryNotification.send(applicationContext, settings, monthly = false)
        }
        return Result.success()
    }
}

class MonthlySummaryWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as TrackerApplication).container
        val settings = container.preferencesRepository.getSettingsOnce()
        if (settings.monthlySummaryEnabled) {
            SummaryNotification.send(applicationContext, settings, monthly = true)
            if (container.preferencesRepository.getSettingsOnce().monthlySummaryEnabled) {
                MonthlySummaryScheduler.scheduleNext(applicationContext)
            }
        }
        return Result.success()
    }
}

private object SummaryNotification {
    suspend fun send(context: Context, settings: UserSettings, monthly: Boolean) {
        val container = (context.applicationContext as TrackerApplication).container
        val (currentStart, currentEnd, previousStart, previousEnd) = if (monthly) {
            val currentMonth = DateTimeUtils.currentYearMonth()
            val previousMonth = currentMonth.minusMonths(1)
            val beforePreviousMonth = previousMonth.minusMonths(1)
            val monthStart = DateTimeUtils.monthBoundsMillis(currentMonth).first
            val previousStart = DateTimeUtils.monthBoundsMillis(previousMonth).first
            val beforePreviousStart = DateTimeUtils.monthBoundsMillis(beforePreviousMonth).first
            listOf(previousStart, monthStart, beforePreviousStart, previousStart)
        } else {
            val zone = java.time.ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val end = today.atStartOfDay(zone).toInstant().toEpochMilli()
            val currentStart = today.minusDays(7).atStartOfDay(zone).toInstant().toEpochMilli()
            val previousStart = today.minusDays(14).atStartOfDay(zone).toInstant().toEpochMilli()
            listOf(currentStart, end, previousStart, currentStart)
        }
        val dao = container.database.transactionDao()
        val currentSpent = dao.getNetSpentBetweenOnce(currentStart, currentEnd)
        val previousSpent = dao.getNetSpentBetweenOnce(previousStart, previousEnd)
        val currentIncome = dao.getIncomeBetweenOnce(currentStart, currentEnd)
        val previousIncome = dao.getIncomeBetweenOnce(previousStart, previousEnd)

        val body = buildList {
            add("Spent ${com.tracker.app.domain.util.IndianCurrencyFormatter.formatCompact(currentSpent)}")
            add(comparison(currentSpent, previousSpent))
            if (settings.summaryIncomeEnabled) {
                add("Income ${com.tracker.app.domain.util.IndianCurrencyFormatter.formatCompact(currentIncome)}")
                if (previousIncome > 0L) {
                    add("Income ${comparison(currentIncome, previousIncome).lowercase()}")
                }
            }
            if (settings.summaryCategoryChangesEnabled) {
                val currentCategories = dao.observeCategorySpendBetween(currentStart, currentEnd).first()
                val previousCategories = dao.observeCategorySpendBetween(previousStart, previousEnd).first()
                val previousById = previousCategories.associateBy { it.categoryId }
                val biggestChange = currentCategories.mapNotNull { current ->
                    val before = previousById[current.categoryId]?.totalPaise ?: return@mapNotNull null
                    if (before == 0L) return@mapNotNull null
                    val percent = (((current.totalPaise - before).toDouble() / before) * 100).roundToInt()
                    current.categoryName to percent
                }.maxByOrNull { abs(it.second) }
                if (biggestChange != null && abs(biggestChange.second) >= 10) {
                    add("${biggestChange.first} ${if (biggestChange.second > 0) "up" else "down"} ${abs(biggestChange.second)}%")
                }
            }
            if (settings.summaryUpcomingBillsEnabled) {
                val lookbackStart = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(95)
                val recurring = RecurringDetector.detect(
                    container.transactionRepository.getAllTransactionsOnceForAnalysis()
                        .filter { it.timestamp >= lookbackStart }
                        .map { it.copy(amountPaise = it.mySharePaise ?: it.amountPaise) }
                ).filter { it.nextExpectedAtMs in System.currentTimeMillis()..System.currentTimeMillis() + TimeUnit.DAYS.toMillis(7) }
                recurring.take(2).forEach { add("Upcoming: ${it.merchant}") }
            }
            if (settings.summaryReviewCountsEnabled) {
                val reviews = dao.getUncategorizedCountOnce() + container.database.pendingParseDao().getCountOnce()
                add("$reviews item${if (reviews == 1) "" else "s"} need review")
            }
        }

        val title = if (monthly) "Monthly summary" else "Weekly summary"
        val safeBody = SummaryPrivacyFormatter.body(settings.privacyMode, body.joinToString(" · "))
        NotificationHelper.postAlertNotification(
            context = context,
            notifId = if (monthly) NotificationHelper.NOTIF_ID_MONTHLY else NotificationHelper.NOTIF_ID_WEEKLY,
            title = title,
            body = safeBody
        )
    }

    private fun comparison(current: Long, previous: Long): String {
        if (previous <= 0L) return "No previous-period comparison"
        val percent = (((current - previous).toDouble() / previous) * 100.0).roundToInt()
        return "${if (percent > 0) "+" else ""}$percent% vs previous period"
    }
}

internal object SummaryPrivacyFormatter {
    fun body(privacyMode: Boolean, fullBody: String): String =
        if (privacyMode) "Your summary is ready. Open Tracker to view private details." else fullBody
}

object WeeklySummaryScheduler {
    private const val WORK_NAME = "tracker_weekly_summary"

    fun schedule(context: Context) {
        val now = ZonedDateTime.now()
        var next = now.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
            .withHour(9).withMinute(0).withSecond(0).withNano(0)
        if (!next.isAfter(now)) next = next.plusWeeks(1)
        val request = PeriodicWorkRequestBuilder<WeeklySummaryWorker>(7, TimeUnit.DAYS)
            .setInitialDelay(Duration.between(now, next).toMillis(), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}

object MonthlySummaryScheduler {
    private const val WORK_NAME = "tracker_monthly_summary"

    fun scheduleNext(context: Context) {
        val now = ZonedDateTime.now()
        val next = now.toLocalDate().with(TemporalAdjusters.firstDayOfNextMonth())
            .atTime(9, 0).atZone(now.zone)
        val request = OneTimeWorkRequestBuilder<MonthlySummaryWorker>()
            .setInitialDelay(Duration.between(now, next).toMillis(), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            WORK_NAME,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request
        )
    }

    fun schedule(context: Context) {
        val now = ZonedDateTime.now()
        val next = now.toLocalDate().with(TemporalAdjusters.firstDayOfNextMonth())
            .atTime(9, 0).atZone(now.zone)
        val request = OneTimeWorkRequestBuilder<MonthlySummaryWorker>()
            .setInitialDelay(Duration.between(now, next).toMillis(), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}
