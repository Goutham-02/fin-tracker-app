package com.tracker.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.tracker.app.TrackerApplication
import com.tracker.app.service.PersistentNotificationService
import com.tracker.app.widget.WidgetUpdater
import com.tracker.app.worker.NightlyReviewScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootAndUpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val container = (appContext as TrackerApplication).container

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = container.preferencesRepository.getSettingsOnce()
                if (settings.persistentNotificationEnabled) {
                    PersistentNotificationService.start(appContext)
                }
                NightlyReviewScheduler.scheduleNext(
                    context = appContext,
                    hour = settings.nightlyReviewHour,
                    minute = settings.nightlyReviewMinute
                )
                WidgetUpdater.refreshAll(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
