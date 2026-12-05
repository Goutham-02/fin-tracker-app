package com.tracker.app.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import com.tracker.app.TrackerApplication
import com.tracker.app.notification.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class PersistentNotificationService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!NotificationHelper.hasPostNotificationPermission(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        val replyConfirmation = intent?.getStringExtra(EXTRA_CONFIRMATION)
        val container = (application as TrackerApplication).container

        val initialNotif = NotificationHelper.buildPersistentNotification(
            context = this,
            todaySpentPaise = 0L,
            privacyMode = false,
            lastQuickReplyConfirmation = replyConfirmation
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NotificationHelper.NOTIF_ID_PERSISTENT,
                initialNotif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NotificationHelper.NOTIF_ID_PERSISTENT, initialNotif)
        }

        observerJob?.cancel()
        observerJob = serviceScope.launch {
            combine(
                container.transactionRepository.observeTodaySpent(),
                container.preferencesRepository.settings,
                container.lastQuickReplyConfirmation
            ) { todaySpent, settings, lastReply ->
                Triple(todaySpent, settings, lastReply)
            }.collect { (todaySpent, settings, lastReply) ->
                if (!settings.persistentNotificationEnabled) {
                    stopSelf()
                    return@collect
                }
                val updated = NotificationHelper.buildPersistentNotification(
                    context = this@PersistentNotificationService,
                    todaySpentPaise = todaySpent,
                    privacyMode = settings.privacyMode,
                    lastQuickReplyConfirmation = if (settings.privacyMode) null else lastReply
                )
                NotificationHelper.notifySafe(
                    this@PersistentNotificationService,
                    NotificationHelper.NOTIF_ID_PERSISTENT,
                    updated
                )
            }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        observerJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.tracker.app.action.STOP_PERSISTENT_NOTIF"
        const val EXTRA_CONFIRMATION = "extra_confirmation"

        fun start(context: Context, confirmation: String? = null) {
            if (!NotificationHelper.hasPostNotificationPermission(context)) return
            val intent = Intent(context, PersistentNotificationService::class.java).apply {
                if (confirmation != null) putExtra(EXTRA_CONFIRMATION, confirmation)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, PersistentNotificationService::class.java))
        }
    }
}
