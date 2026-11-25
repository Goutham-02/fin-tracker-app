package com.tracker.app.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.tracker.app.TrackerApplication
import com.tracker.app.data.local.entity.TransactionSource
import com.tracker.app.domain.parser.UpiNotificationParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class UpiNotificationListenerService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val pkg = sbn.packageName ?: return
        if (pkg !in UpiNotificationParser.SUPPORTED_PACKAGES) return

        val notification = sbn.notification ?: return
        // Skip ongoing or group summary notifications to avoid duplicate processing
        if ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()

        val parsed = UpiNotificationParser.parse(
            packageName = pkg,
            title = title,
            text = text,
            bigText = bigText
        ) ?: return

        val container = (application as TrackerApplication).container
        val postedAt = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()

        scope.launch {
            container.capturePipeline.ingest(
                amountPaise = parsed.amountPaise,
                type = parsed.type,
                merchant = parsed.payeeName,
                timestampMs = postedAt,
                source = TransactionSource.NOTIFICATION,
                refNo = parsed.refNo,
                postCaptureNotification = true
            )
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
