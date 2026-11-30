package com.tracker.app.domain.insights

import com.google.common.truth.Truth.assertThat
import com.tracker.app.data.local.entity.TransactionEntity
import com.tracker.app.data.local.entity.TransactionSource
import com.tracker.app.data.local.entity.TransactionType
import org.junit.Test

class RecurringDetectorTest {

    @Test
    fun detectsMonthlySubscriptionWithSimilarAmount() {
        val dayMs = 86_400_000L
        val t1 = 1_760_000_000_000L
        val t2 = t1 + 30L * dayMs
        val t3 = t2 + 31L * dayMs

        val txs = listOf(
            TransactionEntity(
                id = 1,
                amountPaise = 64_900L,
                type = TransactionType.EXPENSE,
                note = "",
                merchant = "Netflix",
                timestamp = t1,
                source = TransactionSource.SMS
            ),
            TransactionEntity(
                id = 2,
                amountPaise = 64_900L,
                type = TransactionType.EXPENSE,
                note = "",
                merchant = "NETFLIX*MUMBAI",
                timestamp = t2,
                source = TransactionSource.SMS
            ),
            TransactionEntity(
                id = 3,
                amountPaise = 64_900L,
                type = TransactionType.EXPENSE,
                note = "",
                merchant = "Netflix",
                timestamp = t3,
                source = TransactionSource.NOTIFICATION
            ),
            // Non-recurring one-off spend
            TransactionEntity(
                id = 4,
                amountPaise = 34_000L,
                type = TransactionType.EXPENSE,
                note = "",
                merchant = "Swiggy",
                timestamp = t3,
                source = TransactionSource.SMS
            )
        )

        val subs = RecurringDetector.detect(txs, nowMs = t3 + 5L * dayMs)
        assertThat(subs).hasSize(1)
        assertThat(subs[0].merchant).isEqualTo("Netflix")
        assertThat(subs[0].occurrences).isEqualTo(3)
        assertThat(subs[0].estimatedAmountPaise).isEqualTo(64_900L)
    }
}
