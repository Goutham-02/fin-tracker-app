package com.tracker.app.data.backup

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.tracker.app.data.local.TrackerDatabase
import com.tracker.app.data.local.entity.PendingParseEntity
import com.tracker.app.data.local.entity.TransactionEntity
import com.tracker.app.data.local.entity.TransactionSource
import com.tracker.app.data.local.entity.TransactionType
import com.tracker.app.data.preferences.UserPreferencesRepository
import com.tracker.app.data.repository.ReimbursementInput
import com.tracker.app.data.repository.TransactionRepository
import com.tracker.app.data.repository.TransactionSplitInput
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EncryptedBackupTest {
    private lateinit var source: TrackerDatabase
    private lateinit var destination: TrackerDatabase
    private lateinit var preferences: UserPreferencesRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        source = Room.inMemoryDatabaseBuilder(context, TrackerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        destination = Room.inMemoryDatabaseBuilder(context, TrackerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        preferences = UserPreferencesRepository(context)
    }

    @After
    fun tearDown() {
        source.close()
        destination.close()
    }

    @Test
    fun encryptedBackupPreviewsAndRestoresSplitsReimbursementsReviewsAndPreferences() = runTest {
        val repository = TransactionRepository(source)
        val categoryId = repository.getCategoriesOnce().first().id
        val expenseId = repository.insertDirect(
            transaction(10_000L, TransactionType.EXPENSE, TransactionSource.MANUAL, 10_000L)
        )
        repository.saveExpenseSplit(
            expenseId,
            listOf(TransactionSplitInput(categoryId, 10_000L, 7_000L)),
            listOf(ReimbursementInput("Taylor", 3_000L))
        )
        val debtId = source.transactionDao().getReimbursements(expenseId).single().id
        val repaymentId = repository.insertDirect(
            transaction(1_000L, TransactionType.INCOME, TransactionSource.SMS, 20_000L)
        )
        repository.linkReimbursementPayment(debtId, repaymentId)
        repository.recordDuplicateDecision(expenseId, repaymentId, "KEEP_BOTH")
        source.pendingParseDao().insert(PendingParseEntity(sender = "BANK", body = "private SMS body", receivedAt = 30_000L))
        preferences.setUserName("Taylor")
        preferences.setPrivacyMode(true)

        val encrypted = ByteArrayOutputStream()
        val sourceManager = BackupExportManager(source, preferences)
        sourceManager.exportEncryptedBackup(encrypted, "correct horse".toCharArray())
        val payload = encrypted.toByteArray()
        assertThat(String(payload, Charsets.ISO_8859_1)).doesNotContain("private SMS body")

        val preview = sourceManager.previewEncryptedBackup(
            ByteArrayInputStream(payload),
            "correct horse".toCharArray()
        )
        assertThat(preview.transactionsCount).isEqualTo(2)
        assertThat(preview.pendingReviewsCount).isEqualTo(1)
        assertThat(preview.splitCount).isEqualTo(1)

        preferences.setUserName("Changed after backup")
        assertThat(
            runCatching {
                sourceManager.previewEncryptedBackup(
                    ByteArrayInputStream(payload),
                    "incorrect password".toCharArray()
                )
            }.isFailure
        ).isTrue()

        val summary = BackupExportManager(destination, preferences).restoreEncryptedBackup(
            ByteArrayInputStream(payload),
            "correct horse".toCharArray()
        )
        assertThat(summary.transactionsCount).isEqualTo(2)
        assertThat(destination.transactionDao().getAllSplitsOnce().single().mySharePaise).isEqualTo(7_000L)
        assertThat(destination.transactionDao().getAllReimbursementsOnce().single().person).isEqualTo("Taylor")
        assertThat(destination.transactionDao().getAllReimbursementPaymentsOnce()).hasSize(1)
        assertThat(destination.pendingParseDao().getAllOnce()).hasSize(1)
        assertThat(destination.transactionDao().getDuplicateDecisionsOnce()).hasSize(1)
        assertThat(preferences.getSettingsOnce().userName).isEqualTo("Taylor")
        assertThat(preferences.getSettingsOnce().privacyMode).isTrue()
    }

    @Test
    fun oldJsonBackupsWithoutSplitFieldsRemainRestorable() = runTest {
        val oldJson = """
            {
              "version": 1,
              "categories": [],
              "transactions": [{
                "id": 41,
                "amountPaise": 1250,
                "type": "EXPENSE",
                "note": "",
                "merchant": "Legacy",
                "categoryId": null,
                "timestamp": 1000,
                "source": "MANUAL"
              }],
              "rules": [],
              "budgets": [],
              "accountTags": []
            }
        """.trimIndent()

        val restored = BackupExportManager(destination, preferences).restoreJsonBackup(
            ByteArrayInputStream(oldJson.toByteArray())
        )

        assertThat(restored.transactionsCount).isEqualTo(1)
        assertThat(destination.transactionDao().getAllOnce().single().amountPaise).isEqualTo(1_250L)
        assertThat(destination.transactionDao().getAllOnce().single().mySharePaise).isNull()
    }

    private fun transaction(
        amount: Long,
        type: TransactionType,
        source: TransactionSource,
        timestamp: Long
    ) = TransactionEntity(
        amountPaise = amount,
        type = type,
        note = "",
        merchant = "Private merchant",
        timestamp = timestamp,
        source = source
    )
}
