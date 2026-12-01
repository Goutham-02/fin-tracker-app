package com.tracker.app.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.tracker.app.MainActivity
import com.tracker.app.R
import com.tracker.app.data.local.entity.TransactionEntity
import com.tracker.app.domain.util.IndianCurrencyFormatter
import com.tracker.app.receiver.NotificationReplyReceiver
import com.tracker.app.receiver.TransactionActionReceiver
import com.tracker.app.ui.add.QuickAddActivity

object NotificationHelper {
    const val CHANNEL_PERSISTENT = "tracker_persistent_quick_add_v4"
    private const val LEGACY_CHANNEL_PERSISTENT_V1 = "tracker_persistent_quick_add"
    private const val LEGACY_CHANNEL_PERSISTENT_V2 = "tracker_persistent_quick_add_v2"
    private const val LEGACY_CHANNEL_PERSISTENT_V3 = "tracker_persistent_quick_add_v3"
    const val CHANNEL_CAPTURE = "tracker_auto_capture"
    const val CHANNEL_REVIEW = "tracker_nightly_review"
    const val CHANNEL_ALERTS = "tracker_budget_alerts"

    const val NOTIF_ID_PERSISTENT = 1001
    const val NOTIF_ID_REVIEW = 1002
    const val NOTIF_ID_WEEKLY = 1003

    const val KEY_QUICK_ADD_REPLY = "key_quick_add_reply"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.deleteNotificationChannel(LEGACY_CHANNEL_PERSISTENT_V1)
        manager.deleteNotificationChannel(LEGACY_CHANNEL_PERSISTENT_V2)
        manager.deleteNotificationChannel(LEGACY_CHANNEL_PERSISTENT_V3)
        val channels = listOf(
            NotificationChannel(
                CHANNEL_PERSISTENT,
                context.getString(R.string.notif_channel_persistent),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notif_channel_persistent_desc)
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            },
            NotificationChannel(
                CHANNEL_CAPTURE,
                context.getString(R.string.notif_channel_capture),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notif_channel_capture_desc)
            },
            NotificationChannel(
                CHANNEL_REVIEW,
                context.getString(R.string.notif_channel_review),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_channel_review_desc)
            },
            NotificationChannel(
                CHANNEL_ALERTS,
                context.getString(R.string.notif_channel_alerts),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_channel_alerts_desc)
            }
        )
        manager.createNotificationChannels(channels)
    }

    fun hasPostNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun buildPersistentNotification(
        context: Context,
        todaySpentPaise: Long,
        privacyMode: Boolean,
        lastQuickReplyConfirmation: String? = null
    ): Notification {
        ensureChannels(context)

        val todayText = IndianCurrencyFormatter.format(
            amountPaise = todaySpentPaise,
            showDecimals = todaySpentPaise % 100L != 0L,
            isMasked = privacyMode
        )

        val quickAddIntent = Intent(context, QuickAddActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val quickAddPendingIntent = PendingIntent.getActivity(
            context,
            101,
            quickAddIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val remoteInput = RemoteInput.Builder(KEY_QUICK_ADD_REPLY)
            .setLabel("e.g. coffee 120")
            .build()

        val replyIntent = Intent(context, NotificationReplyReceiver::class.java).apply {
            action = NotificationReplyReceiver.ACTION_INLINE_QUICK_ADD
        }
        val replyPendingIntent = PendingIntent.getBroadcast(
            context,
            102,
            replyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )

        val replyAction = NotificationCompat.Action.Builder(
            R.drawable.ic_notification,
            "Quick add",
            replyPendingIntent
        )
            .addRemoteInput(remoteInput)
            .setAllowGeneratedReplies(false)
            .setShowsUserInterface(false)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .build()

        val addAction = NotificationCompat.Action.Builder(
            R.drawable.ic_notification,
            "Keypad",
            quickAddPendingIntent
        ).build()

        val contentText = lastQuickReplyConfirmation ?: "Tap to add · expand to type"

        val builder = NotificationCompat.Builder(context, CHANNEL_PERSISTENT)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Today $todayText spent")
            .setContentText(contentText)
            .setContentIntent(quickAddPendingIntent)
            .setShowWhen(false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .addAction(replyAction)
            .addAction(addAction)

        return builder.build()
    }

    fun notifySafe(context: Context, id: Int, notification: Notification) {
        if (!hasPostNotificationPermission(context)) return
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    fun postAutoCapturedNotification(
        context: Context,
        transaction: TransactionEntity,
        categoryName: String,
        privacyMode: Boolean
    ) {
        if (!hasPostNotificationPermission(context)) return
        ensureChannels(context)

        val amountStr = IndianCurrencyFormatter.format(
            amountPaise = transaction.amountPaise,
            showDecimals = transaction.amountPaise % 100L != 0L,
            isMasked = privacyMode
        )
        val merchantStr = transaction.merchant.ifBlank { "Transaction" }
        val title = "$amountStr · $merchantStr · $categoryName"

        val notifId = 2000 + (transaction.id % 1000).toInt()

        val openDetailIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TRANSACTION_ID, transaction.id)
        }
        val openDetailPi = PendingIntent.getActivity(
            context,
            notifId * 10 + 1,
            openDetailIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val undoIntent = Intent(context, TransactionActionReceiver::class.java).apply {
            action = TransactionActionReceiver.ACTION_UNDO_TX
            putExtra(TransactionActionReceiver.EXTRA_TX_ID, transaction.id)
            putExtra(TransactionActionReceiver.EXTRA_NOTIF_ID, notifId)
        }
        val undoPi = PendingIntent.getBroadcast(
            context,
            notifId * 10 + 2,
            undoIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_CAPTURE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText("Captured from ${transaction.source.displayLabel}")
            .setContentIntent(openDetailPi)
            .setAutoCancel(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(R.drawable.ic_notification, "Undo", undoPi)
            .addAction(R.drawable.ic_notification, "Change category", openDetailPi)
            .build()

        NotificationManagerCompat.from(context).notify(notifId, notification)
    }

    fun postNightlyReviewNotification(
        context: Context,
        uncategorizedCount: Int,
        unparsedCount: Int,
        userName: String = ""
    ) {
        if (!hasPostNotificationPermission(context)) return
        ensureChannels(context)

        val total = uncategorizedCount + unparsedCount
        if (total <= 0) return

        val title = when {
            unparsedCount == 0 && uncategorizedCount == 1 -> "1 expense needs a category"
            unparsedCount == 0 -> "$uncategorizedCount expenses need a category"
            uncategorizedCount == 0 && unparsedCount == 1 -> "1 SMS couldn't be parsed"
            uncategorizedCount == 0 -> "$unparsedCount SMS need review"
            else -> "$total expenses need a category"
        }
        val cleanName = userName.trim()
        val body = if (cleanName.isNotEmpty()) {
            "$cleanName, tap to sort in a few seconds"
        } else {
            "Tap to sort in a few seconds"
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_REVIEW, true)
        }
        val pi = PendingIntent.getActivity(
            context,
            401,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_REVIEW)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIF_ID_REVIEW, notification)
    }

    fun postAlertNotification(
        context: Context,
        notifId: Int,
        title: String,
        body: String
    ) {
        if (!hasPostNotificationPermission(context)) return
        ensureChannels(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        NotificationManagerCompat.from(context).notify(notifId, notification)
    }

    const val EXTRA_TRANSACTION_ID = "extra_transaction_id"
    const val EXTRA_OPEN_REVIEW = "extra_open_review"
}
