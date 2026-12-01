package com.tracker.app.domain.dedupe

import android.content.Context
import com.tracker.app.data.local.entity.TransactionEntity
import com.tracker.app.data.local.entity.TransactionSource
import com.tracker.app.data.local.entity.TransactionType
import com.tracker.app.data.preferences.UserPreferencesRepository
import com.tracker.app.data.repository.TransactionRepository
import com.tracker.app.domain.categorizer.AutoCategorizer
import com.tracker.app.domain.categorizer.MerchantCleaner
import com.tracker.app.domain.insights.BudgetAlertEvaluator
import com.tracker.app.notification.NotificationHelper
import com.tracker.app.widget.WidgetUpdater
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Unified on-device capture pipeline for Manual, SMS, and UPI Notification sources.
 */
class TransactionCapturePipeline(
    private val context: Context,
    private val repository: TransactionRepository,
    private val autoCategorizer: AutoCategorizer,
    private val deduplicator: TransactionDeduplicator,
    private val preferences: UserPreferencesRepository,
    private val budgetAlertEvaluator: BudgetAlertEvaluator? = null
) {
    private val mutex = Mutex()

    suspend fun ingest(
        amountPaise: Long,
        type: TransactionType,
        merchant: String,
        note: String = "",
        timestampMs: Long,
        source: TransactionSource,
        accountLast4: String? = null,
        refNo: String? = null,
        rawSmsBody: String? = null,
        explicitCategoryId: Long? = null,
        isAtmWithdrawal: Boolean = false,
        postCaptureNotification: Boolean = true
    ): SaveTransactionResult = mutex.withLock {
        repository.ensureSeeded()
        val cleanedMerchant = MerchantCleaner.clean(merchant).ifBlank { merchant.trim() }

        val catResult = if (explicitCategoryId != null) {
            null
        } else {
            autoCategorizer.categorize(cleanedMerchant.ifBlank { note }, type)
        }

        val entity = TransactionEntity(
            amountPaise = amountPaise,
            type = type,
            note = note,
            merchant = cleanedMerchant,
            categoryId = explicitCategoryId ?: catResult?.categoryId,
            timestamp = timestampMs,
            source = source,
            confidence = if (explicitCategoryId != null) 1.0f else (catResult?.confidence ?: 0f),
            accountLast4 = accountLast4,
            refNo = refNo,
            rawSmsBody = rawSmsBody
        )

        val saveResult = deduplicator.saveOrMerge(entity)

        if (explicitCategoryId != null && cleanedMerchant.isNotBlank()) {
            autoCategorizer.learnRule(cleanedMerchant, explicitCategoryId)
        }

        if (isAtmWithdrawal && !saveResult.wasMerged) {
            val settings = preferences.getSettingsOnce()
            if (settings.cashWalletEnabled) {
                preferences.adjustCashWallet(amountPaise)
            }
        }

        if (postCaptureNotification &&
            (source == TransactionSource.SMS || source == TransactionSource.NOTIFICATION) &&
            !saveResult.wasMerged
        ) {
            val settings = preferences.getSettingsOnce()
            val categories = repository.getCategoriesOnce()
            val categoryName = categories.firstOrNull { it.id == saveResult.savedEntity.categoryId }?.name
                ?: "Uncategorized"
            NotificationHelper.postAutoCapturedNotification(
                context = context,
                transaction = saveResult.savedEntity,
                categoryName = categoryName,
                privacyMode = settings.privacyMode
            )
        }

        budgetAlertEvaluator?.evaluateAfterSave(saveResult.savedEntity)
        WidgetUpdater.refreshAll(context)

        saveResult
    }
}
