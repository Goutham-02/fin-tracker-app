package com.tracker.app.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tracker.app.TrackerApplication
import com.tracker.app.notification.NotificationHelper
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

class NightlyReviewWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as TrackerApplication).container
        val uncategorized = container.database.transactionDao().getUncategorizedCountOnce()
        val unparsed = container.database.pendingParseDao().getCountOnce()
        val total = uncategorized + unparsed

        val settings = container.preferencesRepository.getSettingsOnce()
        if (total > 0) {
            NotificationHelper.postNightlyReviewNotification(
                context = applicationContext,
                uncategorizedCount = uncategorized,
                unparsedCount = unparsed,
                userName = settings.userName
            )
        }
        NightlyReviewScheduler.scheduleNext(
            context = applicationContext,
            hour = settings.nightlyReviewHour,
            minute = settings.nightlyReviewMinute
        )
        return Result.success()
    }
}

object NightlyReviewScheduler {
    private const val UNIQUE_WORK_NAME = "tracker_nightly_review"

    fun scheduleNext(context: Context, hour: Int, minute: Int) {
        val delayMs = computeInitialDelayMillis(hour, minute)
        val request = OneTimeWorkRequestBuilder<NightlyReviewWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun computeInitialDelayMillis(
        hour: Int,
        minute: Int,
        now: LocalDateTime = LocalDateTime.now()
    ): Long {
        val targetTime = LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
        var target = now.toLocalDate().atTime(targetTime)
        if (!target.isAfter(now.plusMinutes(1))) {
            target = target.plusDays(1)
        }
        return Duration.between(now, target).toMillis().coerceAtLeast(60_000L)
    }
}
