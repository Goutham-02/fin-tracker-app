package com.tracker.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.tracker.app.data.local.TrackerDatabase
import com.tracker.app.data.local.entity.TransactionEntity
import com.tracker.app.data.local.entity.TransactionSource
import com.tracker.app.data.local.entity.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TransactionSplitRepositoryTest {
    private lateinit var database: TrackerDatabase
    private lateinit var repository: TransactionRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TrackerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = TransactionRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun savingSplitUsesOnlyMyShareInSpendTotals() = runTest {
        val categoryId = repository.getCategoriesOnce().first().id
        val transactionId = repository.insertDirect(expense(10_000L, categoryId))

        repository.saveExpenseSplit(
            transactionId,
            listOf(TransactionSplitInput(categoryId, 6_000L, 2_500L), TransactionSplitInput(null, 4_000L, 2_500L)),
            listOf(ReimbursementInput("Alex", 5_000L))
        )

        val (start, end) = 0L to Long.MAX_VALUE
        assertThat(database.transactionDao().getNetSpentBetweenOnce(start, end)).isEqualTo(5_000L)
        assertThat(database.transactionDao().getSplits(transactionId).sumOf { it.amountPaise }).isEqualTo(10_000L)
        assertThat(database.transactionDao().getSplits(transactionId).sumOf { it.mySharePaise }).isEqualTo(5_000L)
        val categoryRows = database.transactionDao().observeCategorySpendBetween(start, end).first()
        assertThat(categoryRows.sumOf { it.totalPaise }).isEqualTo(5_000L)
        assertThat(database.transactionDao().getCategorySpentOnce(categoryId, start, end)).isEqualTo(2_500L)
    }

    @Test
    fun keepBothDecisionIsPersistedForCanonicalPair() = runTest {
        val firstId = repository.insertDirect(expense(1_000L))
        val secondId = repository.insertDirect(
            expense(1_000L).copy(timestamp = 2_000L, source = TransactionSource.SMS)
        )

        repository.recordDuplicateDecision(firstId, secondId, "KEEP_BOTH")

        assertThat(database.transactionDao().hasDuplicateDecision(firstId, secondId)).isTrue()
        assertThat(database.transactionDao().getAllOnce()).hasSize(2)
    }

    @Test
    fun splitRejectsPortionsThatDoNotEqualPaymentWithoutChangingTransaction() = runTest {
        val transactionId = repository.insertDirect(expense(10_000L))

        val error = runCatching {
            repository.saveExpenseSplit(
                transactionId,
                listOf(TransactionSplitInput(null, 9_999L, 5_000L)),
                listOf(ReimbursementInput("Alex", 5_000L))
            )
        }.exceptionOrNull()

        assertThat(error).isInstanceOf(IllegalArgumentException::class.java)
        assertThat(database.transactionDao().getById(transactionId)?.mySharePaise).isNull()
        assertThat(database.transactionDao().getSplits(transactionId)).isEmpty()
    }

    @Test
    fun partialRepaymentsLinkIncomingTransactionsAndAreExcludedFromIncome() = runTest {
        val categoryId = repository.getCategoriesOnce().first().id
        val expenseId = repository.insertDirect(expense(10_000L, categoryId))
        repository.saveExpenseSplit(
            expenseId,
            listOf(TransactionSplitInput(categoryId, 10_000L, 4_000L)),
            listOf(ReimbursementInput("Alex", 6_000L))
        )
        val reimbursementId = database.transactionDao().getReimbursements(expenseId).single().id
        val firstPayment = repository.insertDirect(income(2_500L))
        val finalPayment = repository.insertDirect(income(3_500L))
        repository.linkReimbursementPayment(reimbursementId, firstPayment)
        repository.linkReimbursementPayment(reimbursementId, finalPayment)

        assertThat(database.transactionDao().getRepaidAmount(reimbursementId)).isEqualTo(6_000L)
        assertThat(database.transactionDao().observeIncomeBetween(0L, Long.MAX_VALUE).first()).isEqualTo(0L)

        val extraPayment = repository.insertDirect(income(1L))
        assertThat(
            runCatching { repository.linkReimbursementPayment(reimbursementId, extraPayment) }.isFailure
        ).isTrue()
    }

    private fun expense(amount: Long, categoryId: Long? = null) = TransactionEntity(
        amountPaise = amount,
        type = TransactionType.EXPENSE,
        note = "",
        merchant = "Shared meal",
        categoryId = categoryId,
        timestamp = 1_000L,
        source = TransactionSource.MANUAL
    )

    private fun income(amount: Long) = TransactionEntity(
        amountPaise = amount,
        type = TransactionType.INCOME,
        note = "",
        merchant = "Repayment",
        timestamp = 2_000L,
        source = TransactionSource.MANUAL
    )
}
