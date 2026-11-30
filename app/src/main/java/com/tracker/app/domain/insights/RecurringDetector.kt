package com.tracker.app.domain.insights

import com.tracker.app.data.local.entity.TransactionEntity
import com.tracker.app.data.local.entity.TransactionType
import com.tracker.app.domain.categorizer.MerchantCleaner
import kotlin.math.abs

data class RecurringSubscription(
    val merchant: String,
    val estimatedAmountPaise: Long,
    val lastChargedAtMs: Long,
    val nextExpectedAtMs: Long,
    val occurrences: Int
)

/**
 * Detects monthly recurring expenses / subscriptions:
 * same cleaned merchant, similar amount (±5%), 25-35 day cadence across >= 2 occurrences.
 */
object RecurringDetector {

    private const val MIN_INTERVAL_DAYS = 25L
    private const val MAX_INTERVAL_DAYS = 35L
    private const val MS_PER_DAY = 86_400_000L

    fun detect(
        transactions: List<TransactionEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): List<RecurringSubscription> {
        val expenses = transactions
            .filter { it.type == TransactionType.EXPENSE && it.merchant.isNotBlank() }
            .groupBy { MerchantCleaner.normalizeForMatch(it.merchant) }

        val detected = mutableListOf<RecurringSubscription>()
        for ((normKey, group) in expenses) {
            if (normKey.isEmpty() || group.size < 2) continue
            val sorted = group.sortedBy { it.timestamp }

            var matchingIntervals = 0
            var totalDays = 0L
            for (i in 1 until sorted.size) {
                val prev = sorted[i - 1]
                val curr = sorted[i]
                val days = (curr.timestamp - prev.timestamp) / MS_PER_DAY
                val maxAmt = maxOf(prev.amountPaise, curr.amountPaise).coerceAtLeast(1L)
                val diffRatio = abs(curr.amountPaise - prev.amountPaise).toDouble() / maxAmt.toDouble()

                if (days in MIN_INTERVAL_DAYS..MAX_INTERVAL_DAYS && diffRatio <= 0.05) {
                    matchingIntervals++
                    totalDays += days
                }
            }

            if (matchingIntervals >= 1) {
                val latest = sorted.last()
                val avgIntervalDays = (totalDays / matchingIntervals).coerceIn(28L, 31L)
                val nextExpected = latest.timestamp + avgIntervalDays * MS_PER_DAY
                if (nextExpected >= nowMs - 7 * MS_PER_DAY) {
                    detected += RecurringSubscription(
                        merchant = MerchantCleaner.clean(latest.merchant).ifBlank { latest.merchant },
                        estimatedAmountPaise = latest.amountPaise,
                        lastChargedAtMs = latest.timestamp,
                        nextExpectedAtMs = nextExpected,
                        occurrences = sorted.size
                    )
                }
            }
        }

        return detected.sortedBy { it.nextExpectedAtMs }
    }
}
