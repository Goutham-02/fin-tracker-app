package com.tracker.app.domain.dedupe

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.tracker.app.data.local.SeedData
import com.tracker.app.data.local.TrackerDatabase
import com.tracker.app.data.local.entity.TransactionEntity
import com.tracker.app.data.local.entity.TransactionSource
import com.tracker.app.data.local.entity.TransactionType
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TransactionDeduplicatorTest {

    private lateinit var db: TrackerDatabase
    private lateinit var deduplicator: TransactionDeduplicator

    @Before
    fun setup() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, TrackerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        db.categoryDao().insertAll(SeedData.defaultCategories)
        deduplicator = TransactionDeduplicator(db)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun mergesNotificationAndSmsWithin5MinutesPreferringNotificationPayeeAndSmsMetadata() = runTest {
        val t0 = 1764595200000L
        val notifTx = TransactionEntity(
            amountPaise = 34_000L,
            type = TransactionType.EXPENSE,
            note = "",
            merchant = "Swiggy",
            categoryId = 1L,
            timestamp = t0,
            source = TransactionSource.NOTIFICATION,
            confidence = 0.85f
        )
        val first = deduplicator.saveOrMerge(notifTx)
        assertThat(first.wasMerged).isFalse()

        val smsTx = TransactionEntity(
            amountPaise = 34_000L,
            type = TransactionType.EXPENSE,
            note = "",
            merchant = "Swiggy Blr",
            categoryId = 1L,
            timestamp = t0 + 90_000L,
            source = TransactionSource.SMS,
            confidence = 0.85f,
            accountLast4 = "1234",
            refNo = "634512890123",
            rawSmsBody = "Sent Rs.340.00..."
        )
        val second = deduplicator.saveOrMerge(smsTx)
        assertThat(second.wasMerged).isTrue()
        assertThat(second.transactionId).isEqualTo(first.transactionId)
        assertThat(second.savedEntity.source).isEqualTo(TransactionSource.SMS_NOTIFICATION)
        assertThat(second.savedEntity.merchant).isEqualTo("Swiggy")
        assertThat(second.savedEntity.accountLast4).isEqualTo("1234")
        assertThat(second.savedEntity.refNo).isEqualTo("634512890123")
        assertThat(db.transactionDao().getAllOnce()).hasSize(1)
    }

    @Test
    fun mergesByMatchingRefNoEvenOutsideTimeWindow() = runTest {
        val t0 = 1764595200000L
        val first = deduplicator.saveOrMerge(
            TransactionEntity(
                amountPaise = 50_000L,
                type = TransactionType.EXPENSE,
                note = "",
                merchant = "Uber",
                timestamp = t0,
                source = TransactionSource.NOTIFICATION,
                refNo = "UTR99887766"
            )
        )
        val second = deduplicator.saveOrMerge(
            TransactionEntity(
                amountPaise = 50_000L,
                type = TransactionType.EXPENSE,
                note = "",
                merchant = "Card / Bank Spend",
                timestamp = t0 + 45 * 60_000L,
                source = TransactionSource.SMS,
                accountLast4 = "4321",
                refNo = "UTR99887766"
            )
        )
        assertThat(second.wasMerged).isTrue()
        assertThat(second.transactionId).isEqualTo(first.transactionId)
        assertThat(second.savedEntity.source).isEqualTo(TransactionSource.SMS_NOTIFICATION)
        assertThat(second.savedEntity.merchant).isEqualTo("Uber")
    }

    @Test
    fun mergesManualAndSmsWithin10Minutes() = runTest {
        val t0 = 1764595200000L
        deduplicator.saveOrMerge(
            TransactionEntity(
                amountPaise = 12_000L,
                type = TransactionType.EXPENSE,
                note = "coffee 120",
                merchant = "Coffee",
                categoryId = 1L,
                timestamp = t0,
                source = TransactionSource.MANUAL,
                confidence = 1.0f
            )
        )
        val merged = deduplicator.saveOrMerge(
            TransactionEntity(
                amountPaise = 12_000L,
                type = TransactionType.EXPENSE,
                note = "",
                merchant = "Blue Tokai",
                timestamp = t0 + 7 * 60_000L,
                source = TransactionSource.SMS,
                accountLast4 = "1234",
                refNo = "1234567890"
            )
        )
        assertThat(merged.wasMerged).isTrue()
        assertThat(merged.savedEntity.source).isEqualTo(TransactionSource.SMS_MANUAL)
        assertThat(merged.savedEntity.categoryId).isEqualTo(1L)
    }

    @Test
    fun doesNotMergeTransactionsOutside10MinutesWithDifferentRef() = runTest {
        val t0 = 1764595200000L
        deduplicator.saveOrMerge(
            TransactionEntity(
                amountPaise = 12_000L,
                type = TransactionType.EXPENSE,
                note = "",
                merchant = "Coffee",
                timestamp = t0,
                source = TransactionSource.MANUAL
            )
        )
        val second = deduplicator.saveOrMerge(
            TransactionEntity(
                amountPaise = 12_000L,
                type = TransactionType.EXPENSE,
                note = "",
                merchant = "Chai",
                timestamp = t0 + 15 * 60_000L,
                source = TransactionSource.SMS,
                refNo = "999888777"
            )
        )
        assertThat(second.wasMerged).isFalse()
        assertThat(db.transactionDao().getAllOnce()).hasSize(2)
    }

    @Test
    fun linksRefundToOriginalExpenseByRefNo() = runTest {
        val t0 = 1764595200000L
        val expense = deduplicator.saveOrMerge(
            TransactionEntity(
                amountPaise = 34_000L,
                type = TransactionType.EXPENSE,
                note = "",
                merchant = "Swiggy",
                timestamp = t0,
                source = TransactionSource.SMS,
                refNo = "REF634512"
            )
        )
        val refund = deduplicator.saveOrMerge(
            TransactionEntity(
                amountPaise = 34_000L,
                type = TransactionType.REFUND,
                note = "",
                merchant = "Swiggy",
                timestamp = t0 + 3600_000L,
                source = TransactionSource.SMS,
                refNo = "REF634512"
            )
        )
        assertThat(refund.wasMerged).isFalse()
        assertThat(refund.savedEntity.linkedTransactionId).isEqualTo(expense.transactionId)
    }
}
