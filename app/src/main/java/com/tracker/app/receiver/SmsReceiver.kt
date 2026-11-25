package com.tracker.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.tracker.app.TrackerApplication
import com.tracker.app.data.local.entity.TransactionSource
import com.tracker.app.domain.parser.SmsParseOutcome
import com.tracker.app.domain.parser.SmsParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (messages.isEmpty()) return

        // Group multi-part SMS segments by originating address
        val grouped = linkedMapOf<String, Pair<StringBuilder, Long>>()
        for (sms in messages) {
            val sender = sms.displayOriginatingAddress ?: sms.originatingAddress ?: continue
            val entry = grouped.getOrPut(sender) {
                StringBuilder() to sms.timestampMillis.takeIf { it > 0L }
                    .let { it ?: System.currentTimeMillis() }
            }
            entry.first.append(sms.messageBody ?: "")
        }

        if (grouped.isEmpty()) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val container = (appContext as TrackerApplication).container

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = container.preferencesRepository.getSettingsOnce()
                for ((sender, pair) in grouped) {
                    val body = pair.first.toString()
                    val timestamp = pair.second
                    when (
                        val outcome = SmsParser.parse(
                            sender = sender,
                            body = body,
                            receivedAtMs = timestamp,
                            customBankCodes = settings.customBankSenders
                        )
                    ) {
                        is SmsParseOutcome.Parsed -> {
                            container.capturePipeline.ingest(
                                amountPaise = outcome.amountPaise,
                                type = outcome.type,
                                merchant = outcome.merchant,
                                timestampMs = outcome.timestampMs,
                                source = TransactionSource.SMS,
                                accountLast4 = outcome.accountLast4,
                                refNo = outcome.refNo,
                                rawSmsBody = body,
                                isAtmWithdrawal = outcome.isAtmWithdrawal,
                                postCaptureNotification = true
                            )
                        }
                        is SmsParseOutcome.Unparsed -> {
                            container.transactionRepository.insertPendingParse(
                                sender = outcome.sender,
                                body = outcome.body,
                                receivedAt = outcome.receivedAt
                            )
                        }
                        SmsParseOutcome.Ignored -> Unit
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
