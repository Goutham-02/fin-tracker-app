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

data class ReviewDuplicatePair(
    val first: TransactionEntity,
    val second: TransactionEntity
) {
    val stableKey = "${minOf(first.id, second.id)}_${maxOf(first.id, second.id)}"
}

data class ReviewUiState(
    val items: List<ReviewCardItem> = emptyList(),
    val duplicatePairs: List<ReviewDuplicatePair> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val selectedTransactionIds: Set<Long> = emptySet(),
    val canUndoBulkAction: Boolean = false,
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
    private val selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    private val lastBulkUndo = MutableStateFlow<List<TransactionEntity>?>(null)

    val uiState: StateFlow<ReviewUiState> = combine(
        repository.observeUncategorizedForReview(),
        repository.observePendingParses(),
        repository.observeAllTransactionsForReview(),
        repository.observeDuplicateDecisions(),
        repository.observeCategories(),
        preferences.settings,
        skippedKeys,
        selectedIds,
        lastBulkUndo
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val uncatTxs = values[0] as List<TransactionEntity>
        @Suppress("UNCHECKED_CAST")
        val pendingParses = values[1] as List<PendingParseEntity>
        @Suppress("UNCHECKED_CAST")
        val allTransactions = values[2] as List<TransactionEntity>
        @Suppress("UNCHECKED_CAST")
        val decisions = values[3] as List<com.tracker.app.data.local.entity.DuplicateDecisionEntity>
        @Suppress("UNCHECKED_CAST")
        val categories = values[4] as List<CategoryEntity>
        val settings = values[5] as com.tracker.app.data.preferences.UserSettings
        @Suppress("UNCHECKED_CAST")
        val skipped = values[6] as Set<String>
        @Suppress("UNCHECKED_CAST")
        val selected = values[7] as Set<Long>
        @Suppress("UNCHECKED_CAST")
        val undo = values[8] as List<TransactionEntity>?
        val allItems = uncatTxs.map { ReviewCardItem.UncategorizedTx(it) } +
            pendingParses.map { ReviewCardItem.UnparsedSms(it) }
        val active = allItems.filter { it.stableKey !in skipped }
        val decidedPairs = decisions.map { "${it.firstTransactionId}_${it.secondTransactionId}" }.toSet()
        val candidates = allTransactions
            .filter {
                it.type in setOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.REFUND) &&
                    !it.isIgnoredFromReview
            }
            .sortedBy { it.timestamp }
        val duplicatePairs = buildList {
            for (i in candidates.indices) {
                for (j in i + 1 until candidates.size) {
                    val first = candidates[i]
                    val second = candidates[j]
                    if (second.timestamp - first.timestamp > 10 * 60 * 1000L) break
                    if (first.type != second.type ||
                        first.amountPaise != second.amountPaise ||
                        first.source == second.source ||
                        (!first.refNo.isNullOrBlank() && !second.refNo.isNullOrBlank() && first.refNo != second.refNo)
                    ) continue
                    val key = "${minOf(first.id, second.id)}_${maxOf(first.id, second.id)}"
                    if (key !in decidedPairs) add(ReviewDuplicatePair(first, second))
                }
            }
        }
        val activeTxIds = active
            .filterIsInstance<ReviewCardItem.UncategorizedTx>()
            .map { it.tx.id }
            .toSet()
        ReviewUiState(
            items = active,
            duplicatePairs = duplicatePairs,
            categories = categories,
            selectedTransactionIds = selected.intersect(activeTxIds),
            canUndoBulkAction = undo != null,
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
        selectedIds.value = selectedIds.value - tx.id
        viewModelScope.launch {
            repository.assignCategory(
                txId = tx.id,
                categoryId = categoryId,
                merchantOrNote = tx.merchant.ifBlank { tx.note }
            )
        }
    }

    fun markNotAnExpense(tx: TransactionEntity) {
        selectedIds.value = selectedIds.value - tx.id
        viewModelScope.launch {
            repository.markNotExpense(tx.id, TransactionType.TRANSFER)
        }
    }

    fun skipItem(key: String) {
        key.removePrefix("tx_").toLongOrNull()?.let { id ->
            selectedIds.value = selectedIds.value - id
        }
        skippedKeys.value = skippedKeys.value + key
    }

    fun setTransactionSelected(transactionId: Long, selected: Boolean) {
        selectedIds.value = if (selected) selectedIds.value + transactionId else selectedIds.value - transactionId
    }

    fun bulkAssignCategory(categoryId: Long) {
        val txs = uiState.value.items
            .filterIsInstance<ReviewCardItem.UncategorizedTx>()
            .map { it.tx }
            .filter { it.id in selectedIds.value }
        if (txs.isEmpty()) return
        lastBulkUndo.value = txs
        viewModelScope.launch {
            txs.forEach { tx ->
                repository.assignCategory(tx.id, categoryId, tx.merchant.ifBlank { tx.note })
            }
            selectedIds.value = emptySet()
        }
    }

    fun bulkIgnoreSelected() {
        val txs = uiState.value.items
            .filterIsInstance<ReviewCardItem.UncategorizedTx>()
            .map { it.tx }
            .filter { it.id in selectedIds.value }
        if (txs.isEmpty()) return
        lastBulkUndo.value = txs
        viewModelScope.launch {
            txs.forEach { repository.updateTransaction(it.copy(isIgnoredFromReview = true)) }
            selectedIds.value = emptySet()
        }
    }

    fun undoBulkAction() {
        val previous = lastBulkUndo.value ?: return
        lastBulkUndo.value = null
        viewModelScope.launch {
            previous.forEach { tx ->
                runCatching { repository.updateTransaction(tx) }
            }
        }
    }

    fun decideDuplicate(pair: ReviewDuplicatePair, merge: Boolean) {
        if (merge) {
            selectedIds.value = selectedIds.value - pair.second.id
        }
        viewModelScope.launch {
            repository.recordDuplicateDecision(
                pair.first.id,
                pair.second.id,
                if (merge) "MERGE" else "KEEP_BOTH"
            )
        }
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
