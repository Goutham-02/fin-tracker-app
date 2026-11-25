package com.tracker.app.domain.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.tracker.app.data.local.entity.TransactionSource
import com.tracker.app.data.preferences.UserPreferencesRepository
import com.tracker.app.data.repository.TransactionRepository
import com.tracker.app.domain.dedupe.TransactionCapturePipeline
import com.tracker.app.domain.parser.SmsParseOutcome
import com.tracker.app.domain.parser.SmsParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

data class SmsImportProgress(
    val processed: Int = 0,
    val total: Int = 0,
    val importedCount: Int = 0,
    val unparsedCount: Int = 0,
    val isDone: Boolean = false
)

class SmsHistoricalImporter(
    private val context: Context,
    private val repository: TransactionRepository,
    private val capturePipeline: TransactionCapturePipeline,
    private val preferences: UserPreferencesRepository
) {

    fun importLast90Days(): Flow<SmsImportProgress> = flow {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) {
            emit(SmsImportProgress(isDone = true))
            return@flow
        }

        val ninetyDaysAgoMs = System.currentTimeMillis() - (90L * 24L * 60L * 60L * 1000L)
        val settings = preferences.getSettingsOnce()

        val projection = arrayOf(
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE
        )
        val selection = "${Telephony.Sms.DATE} >= ?"
        val selectionArgs = arrayOf(ninetyDaysAgoMs.toString())
        val sortOrder = "${Telephony.Sms.DATE} ASC"

        val messages = mutableListOf<Triple<String, String, Long>>()
        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            sortOrder
        )?.use { cursor ->
            val addrIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
            val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
            val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)
            while (cursor.moveToNext()) {
                val sender = if (addrIdx >= 0) cursor.getString(addrIdx) ?: "" else ""
                val body = if (bodyIdx >= 0) cursor.getString(bodyIdx) ?: "" else ""
                val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else System.currentTimeMillis()
                if (sender.isNotBlank() && body.isNotBlank()) {
                    messages += Triple(sender, body, date)
                }
            }
        }

        val total = messages.size
        var processed = 0
        var imported = 0
        var unparsed = 0
        emit(SmsImportProgress(processed = 0, total = total))

        for ((sender, body, date) in messages) {
            processed++
            when (
                val outcome = SmsParser.parse(
                    sender = sender,
                    body = body,
                    receivedAtMs = date,
                    customBankCodes = settings.customBankSenders
                )
            ) {
                is SmsParseOutcome.Parsed -> {
                    val res = capturePipeline.ingest(
                        amountPaise = outcome.amountPaise,
                        type = outcome.type,
                        merchant = outcome.merchant,
                        timestampMs = outcome.timestampMs,
                        source = TransactionSource.SMS,
                        accountLast4 = outcome.accountLast4,
                        refNo = outcome.refNo,
                        rawSmsBody = body,
                        isAtmWithdrawal = outcome.isAtmWithdrawal,
                        postCaptureNotification = false
                    )
                    if (!res.wasMerged) imported++
                }
                is SmsParseOutcome.Unparsed -> {
                    repository.insertPendingParse(outcome.sender, outcome.body, outcome.receivedAt)
                    unparsed++
                }
                SmsParseOutcome.Ignored -> Unit
            }

            if (processed % 20 == 0 || processed == total) {
                emit(
                    SmsImportProgress(
                        processed = processed,
                        total = total,
                        importedCount = imported,
                        unparsedCount = unparsed,
                        isDone = false
                    )
                )
            }
        }

        emit(
            SmsImportProgress(
                processed = total,
                total = total,
                importedCount = imported,
                unparsedCount = unparsed,
                isDone = true
            )
        )
    }.flowOn(Dispatchers.IO)
}
