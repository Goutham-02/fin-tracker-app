package com.tracker.app.ui.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tracker.app.data.local.entity.CategoryEntity
import com.tracker.app.data.local.entity.PendingParseEntity
import com.tracker.app.data.local.entity.TransactionEntity
import com.tracker.app.data.local.entity.TransactionSource
import com.tracker.app.data.local.entity.TransactionType
import com.tracker.app.data.preferences.UserPreferencesRepository
import com.tracker.app.data.repository.TransactionRepository
import com.tracker.app.domain.dedupe.TransactionCapturePipeline
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ReviewCardItem {
    val stableKey: String

    data class UncategorizedTx(val tx: TransactionEntity) : ReviewCardItem {
        override val stableKey: String = "tx_${tx.id}"
    }

    data class UnparsedSms(val pending: PendingParseEntity) : ReviewCardItem {
        override val stableKey: String = "sms_${pending.id}"
    }
}

data class ReviewUiState(
    val items: List<ReviewCardItem> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val privacyMode: Boolean = false,
    val totalInitialCount: Int = 0,
    val isLoading: Boolean = true
)

class ReviewViewModel(
    private val repository: TransactionRepository,
    private val capturePipeline: TransactionCapturePipeline,
    private val preferences: UserPreferencesRepository
) : ViewModel() {

    private val skippedKeys = MutableStateFlow<Set<String>>(emptySet())

    val uiState: StateFlow<ReviewUiState> = combine(
        repository.observeUncategorizedForReview(),
        repository.observePendingParses(),
        repository.observeCategories(),
        preferences.settings,
        skippedKeys
    ) { uncatTxs, pendingParses, categories, settings, skipped ->
        val allItems = uncatTxs.map { ReviewCardItem.UncategorizedTx(it) } +
            pendingParses.map { ReviewCardItem.UnparsedSms(it) }
        val active = allItems.filter { it.stableKey !in skipped }
        ReviewUiState(
            items = active,
            categories = categories,
            privacyMode = settings.privacyMode,
            totalInitialCount = allItems.size,
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ReviewUiState()
    )

    fun assignCategory(tx: TransactionEntity, categoryId: Long) {
        viewModelScope.launch {
            repository.assignCategory(
                txId = tx.id,
                categoryId = categoryId,
                merchantOrNote = tx.merchant.ifBlank { tx.note }
            )
        }
    }

    fun markNotAnExpense(tx: TransactionEntity) {
        viewModelScope.launch {
            repository.markNotExpense(tx.id, TransactionType.TRANSFER)
        }
    }

    fun skipItem(key: String) {
        skippedKeys.value = skippedKeys.value + key
    }

    fun savePendingParse(
        pending: PendingParseEntity,
        amountPaise: Long,
        merchant: String,
        type: TransactionType,
        categoryId: Long?
    ) {
        viewModelScope.launch {
            capturePipeline.ingest(
                amountPaise = amountPaise,
                type = type,
                merchant = merchant.ifBlank { pending.sender },
                timestampMs = pending.receivedAt,
                source = TransactionSource.SMS,
                rawSmsBody = pending.body,
                explicitCategoryId = categoryId,
                postCaptureNotification = false
            )
            repository.deletePendingParse(pending.id)
        }
    }

    fun ignorePendingParse(pendingId: Long) {
        viewModelScope.launch {
            repository.deletePendingParse(pendingId)
        }
    }

    class Factory(
        private val repository: TransactionRepository,
        private val capturePipeline: TransactionCapturePipeline,
        private val preferences: UserPreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ReviewViewModel(repository, capturePipeline, preferences) as T
        }
    }
}
