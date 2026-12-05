package com.tracker.app.domain.dedupe

import androidx.room.withTransaction
import com.tracker.app.data.local.TrackerDatabase
import com.tracker.app.data.local.entity.TransactionEntity
import com.tracker.app.data.local.entity.TransactionSource
import com.tracker.app.data.local.entity.TransactionType
import com.tracker.app.domain.categorizer.MerchantCleaner
import kotlin.math.abs

data class SaveTransactionResult(
    val transactionId: Long,
    val wasMerged: Boolean,
    val savedEntity: TransactionEntity
)

/**
 * Atomic deduplication and merging across Manual, SMS, and UPI Notification sources.
 * - Matches on identical non-blank refNo OR same amountPaise within window:
 *   - 5 minutes prioritized for SMS + NOTIFICATION merge
 *   - 10 minutes across all sources
 * - Links REFUND to original EXPENSE when refNo matches.
 */
class TransactionDeduplicator(
    private val database: TrackerDatabase
) {
    private val transactionDao = database.transactionDao()

    suspend fun saveOrMerge(incoming: TransactionEntity): SaveTransactionResult {
        return database.withTransaction {
            val candidate = findDuplicateCandidate(incoming)
            if (candidate != null) {
                val merged = mergeTransactions(existing = candidate, incoming = incoming)
                transactionDao.update(merged)
                SaveTransactionResult(
                    transactionId = merged.id,
                    wasMerged = true,
                    savedEntity = merged
                )
            } else {
                val linkedExpenseId = if (incoming.type == TransactionType.REFUND && !incoming.refNo.isNullOrBlank()) {
                    transactionDao.findExpenseByRefNo(incoming.refNo)?.id
                } else {
                    null
                }
                val toInsert = incoming.copy(
                    id = 0L,
                    linkedTransactionId = incoming.linkedTransactionId ?: linkedExpenseId
                )
                val id = transactionDao.insert(toInsert)
                SaveTransactionResult(
                    transactionId = id,
                    wasMerged = false,
                    savedEntity = toInsert.copy(id = id)
                )
            }
        }
    }

    private suspend fun findDuplicateCandidate(incoming: TransactionEntity): TransactionEntity? {
        if (!incoming.refNo.isNullOrBlank()) {
            val byRef = transactionDao.findByRefNo(incoming.refNo)
            if (byRef != null && isTypeCompatible(byRef.type, incoming.type)) {
                return byRef
            }
        }

        val minTs = incoming.timestamp - TEN_MINUTES_MS
        val maxTs = incoming.timestamp + TEN_MINUTES_MS
        val candidates = transactionDao.findCandidatesInWindow(
            amountPaise = incoming.amountPaise,
            minTs = minTs,
            maxTs = maxTs,
            targetTs = incoming.timestamp
        ).filter {
            isTypeCompatible(it.type, incoming.type) &&
                it.source != incoming.source &&
                (it.refNo.isNullOrBlank() || incoming.refNo.isNullOrBlank() || it.refNo == incoming.refNo)
        }

        if (candidates.isEmpty()) return null

        // Prioritize 5-minute window match when pairing SMS <-> NOTIFICATION
        val smsNotifMatch = candidates.firstOrNull { existing ->
            val diff = abs(existing.timestamp - incoming.timestamp)
            diff <= FIVE_MINUTES_MS && isSmsAndNotificationPair(existing.source, incoming.source)
        }
        return smsNotifMatch ?: candidates.firstOrNull()
    }

    private fun mergeTransactions(
        existing: TransactionEntity,
        incoming: TransactionEntity
    ): TransactionEntity {
        val mergedSource = combineSources(existing.source, incoming.source)

        // Prefer Notification or Manual readable payee name over generic SMS merchant
        val preferredMerchant = pickReadableMerchant(existing, incoming)
        val preferredNote = existing.note.ifBlank { incoming.note }

        val preferredCategoryId: Long?
        val preferredConfidence: Float
        if (existing.categoryId != null && incoming.categoryId != null) {
            if (incoming.confidence > existing.confidence) {
                preferredCategoryId = incoming.categoryId
                preferredConfidence = incoming.confidence
            } else {
                preferredCategoryId = existing.categoryId
                preferredConfidence = existing.confidence
            }
        } else if (existing.categoryId != null) {
            preferredCategoryId = existing.categoryId
            preferredConfidence = existing.confidence
        } else {
            preferredCategoryId = incoming.categoryId
            preferredConfidence = incoming.confidence
        }

        val preferredAccountLast4 = when {
            incoming.source == TransactionSource.SMS && !incoming.accountLast4.isNullOrBlank() -> incoming.accountLast4
            !existing.accountLast4.isNullOrBlank() -> existing.accountLast4
            else -> incoming.accountLast4
        }

        val preferredRefNo = when {
            incoming.source == TransactionSource.SMS && !incoming.refNo.isNullOrBlank() -> incoming.refNo
            !existing.refNo.isNullOrBlank() -> existing.refNo
            else -> incoming.refNo
        }

        val preferredRawSms = existing.rawSmsBody ?: incoming.rawSmsBody

        // Prefer Transfer if either side identified it as a Transfer (e.g. CC bill / wallet load)
        val preferredType = when {
            existing.type == TransactionType.TRANSFER || incoming.type == TransactionType.TRANSFER -> TransactionType.TRANSFER
            existing.type == TransactionType.REFUND || incoming.type == TransactionType.REFUND -> TransactionType.REFUND
            else -> existing.type
        }

        return existing.copy(
            type = preferredType,
            merchant = preferredMerchant,
            note = preferredNote,
            categoryId = preferredCategoryId,
            confidence = preferredConfidence,
            source = mergedSource,
            accountLast4 = preferredAccountLast4,
            refNo = preferredRefNo,
            rawSmsBody = preferredRawSms,
            linkedTransactionId = existing.linkedTransactionId ?: incoming.linkedTransactionId
        )
    }

    private fun pickReadableMerchant(existing: TransactionEntity, incoming: TransactionEntity): String {
        val existingIsReadableSource = existing.source == TransactionSource.NOTIFICATION ||
            existing.source == TransactionSource.MANUAL ||
            existing.source == TransactionSource.SMS_NOTIFICATION ||
            existing.source == TransactionSource.SMS_MANUAL
        val incomingIsReadableSource = incoming.source == TransactionSource.NOTIFICATION ||
            incoming.source == TransactionSource.MANUAL

        val chosen = when {
            incomingIsReadableSource && incoming.merchant.isNotBlank() && !isGenericLabel(incoming.merchant) ->
                incoming.merchant
            existingIsReadableSource && existing.merchant.isNotBlank() && !isGenericLabel(existing.merchant) ->
                existing.merchant
            existing.merchant.isNotBlank() && !isGenericLabel(existing.merchant) -> existing.merchant
            incoming.merchant.isNotBlank() -> incoming.merchant
            else -> existing.merchant
        }
        return MerchantCleaner.clean(chosen).ifBlank { chosen }
    }

    private fun isGenericLabel(merchant: String): Boolean {
        return merchant in setOf("Card / Bank Spend", "Bank Credit", "Expense", "Transfer", "Refund")
    }

    private fun isTypeCompatible(a: TransactionType, b: TransactionType): Boolean {
        if (a == b) return true
        // Transfer & Expense for the same payment amount/time should still dedupe
        return (a == TransactionType.EXPENSE && b == TransactionType.TRANSFER) ||
            (a == TransactionType.TRANSFER && b == TransactionType.EXPENSE)
    }

    private fun isSmsAndNotificationPair(a: TransactionSource, b: TransactionSource): Boolean {
        return (a == TransactionSource.SMS && b == TransactionSource.NOTIFICATION) ||
            (a == TransactionSource.NOTIFICATION && b == TransactionSource.SMS)
    }

    private fun combineSources(a: TransactionSource, b: TransactionSource): TransactionSource {
        if (a == b) return a
        val set = setOf(a, b)
        return when {
            TransactionSource.SMS_NOTIFICATION in set -> TransactionSource.SMS_NOTIFICATION
            TransactionSource.SMS_MANUAL in set -> TransactionSource.SMS_MANUAL
            set == setOf(TransactionSource.SMS, TransactionSource.NOTIFICATION) -> TransactionSource.SMS_NOTIFICATION
            set == setOf(TransactionSource.SMS, TransactionSource.MANUAL) -> TransactionSource.SMS_MANUAL
            else -> a
        }
    }

    companion object {
        const val FIVE_MINUTES_MS = 5 * 60 * 1000L
        const val TEN_MINUTES_MS = 10 * 60 * 1000L
    }
}
