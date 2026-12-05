package com.tracker.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.tracker.app.TrackerApplication
import com.tracker.app.data.local.entity.TransactionEntity
import com.tracker.app.data.local.entity.TransactionSource
import com.tracker.app.data.local.entity.TransactionType
import com.tracker.app.domain.parser.OneLinerParser
import com.tracker.app.domain.util.IndianCurrencyFormatter
import com.tracker.app.notification.NotificationHelper
import com.tracker.app.service.PersistentNotificationService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

class NotificationReplyReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INLINE_QUICK_ADD) return
        val results = RemoteInput.getResultsFromIntent(intent) ?: return
        val replyText = results.getCharSequence(NotificationHelper.KEY_QUICK_ADD_REPLY)
            ?.toString()
            ?.trim()
            ?: return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val container = (appContext as TrackerApplication).container

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val parsed = OneLinerParser.parse(replyText)
                if (parsed == null) {
                    val todaySpent = container.transactionRepository.getTodaySpentOnce()
                    val settings = container.preferencesRepository.getSettingsOnce()
                    val refreshed = NotificationHelper.buildPersistentNotification(
                        context = appContext,
                        todaySpentPaise = todaySpent,
                        privacyMode = settings.privacyMode,
                        lastQuickReplyConfirmation = "Couldn't read \"$replyText\" · try \"coffee 120\""
                    )
                    NotificationHelper.notifySafe(
                        appContext,
                        NotificationHelper.NOTIF_ID_PERSISTENT,
                        refreshed
                    )
                    return@launch
                }

                val merchant = com.tracker.app.domain.categorizer.MerchantCleaner.clean(
                    parsed.text.ifBlank { "Expense" }
                ).ifBlank { "Expense" }

                val result = container.capturePipeline.ingest(
                    amountPaise = parsed.amountPaise,
                    type = TransactionType.EXPENSE,
                    merchant = merchant,
                    note = replyText,
                    timestampMs = parsed.timestampMs,
                    source = TransactionSource.MANUAL,
                    postCaptureNotification = false
                )

                val todaySpent = container.transactionRepository.getTodaySpentOnce()
                val settings = container.preferencesRepository.getSettingsOnce()
                val categories = container.transactionRepository.getCategoriesOnce()
                val catLabel = result.savedEntity.categoryId?.let { id ->
                    categories.firstOrNull { it.id == id }?.name
                }
                val amtStr = IndianCurrencyFormatter.format(
                    parsed.amountPaise,
                    showDecimals = parsed.amountPaise % 100L != 0L,
                    isMasked = settings.privacyMode
                )
                val suffix = if (catLabel != null) " ($catLabel)" else " (Needs review)"
                val confirmation = "Added $amtStr · $merchant$suffix"
                container.lastQuickReplyConfirmation.value = confirmation
                val updated = NotificationHelper.buildPersistentNotification(
                    context = appContext,
                    todaySpentPaise = todaySpent,
                    privacyMode = settings.privacyMode,
                    lastQuickReplyConfirmation = confirmation
                )
                NotificationHelper.notifySafe(
                    appContext,
                    NotificationHelper.NOTIF_ID_PERSISTENT,
                    updated
                )
                delay(5_000)
                if (container.lastQuickReplyConfirmation.value == confirmation) {
                    container.lastQuickReplyConfirmation.value = null
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_INLINE_QUICK_ADD = "com.tracker.app.action.INLINE_QUICK_ADD"
    }
}
