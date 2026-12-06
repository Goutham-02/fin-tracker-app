package com.tracker.app.ui.activity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.tracker.app.data.local.dao.TransactionWithCategory
import com.tracker.app.data.local.dao.OutstandingReimbursement
import com.tracker.app.data.local.entity.AccountTagEntity
import com.tracker.app.data.local.entity.CategoryEntity
import com.tracker.app.data.local.entity.TransactionEntity
import com.tracker.app.data.local.entity.TransactionSource
import com.tracker.app.data.local.entity.TransactionType
import com.tracker.app.data.preferences.UserPreferencesRepository
import com.tracker.app.data.preferences.UserSettings
import com.tracker.app.data.repository.ActivityFilter
import com.tracker.app.data.repository.ExpenseSplitDetails
import com.tracker.app.data.repository.ReimbursementInput
import com.tracker.app.data.repository.TransactionRepository
import com.tracker.app.data.repository.TransactionSplitInput
import com.tracker.app.domain.util.DateTimeUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class DateRangePreset(val label: String) {
    ALL("All time"),
    THIS_MONTH("This month"),
    LAST_30("Last 30 days"),
    LAST_90("Last 90 days")
}

data class ActivityUiState(
    val searchQuery: String = "",
    val selectedType: TransactionType? = null,
    val selectedCategoryId: Long? = null,
    val selectedSource: TransactionSource? = null,
    val selectedDateRange: DateRangePreset = DateRangePreset.ALL,
    val minAmountPaise: Long? = null,
    val categories: List<CategoryEntity> = emptyList(),
    val accountTags: Map<String, String> = emptyMap(),
    val expenseSplitDetails: Map<Long, ExpenseSplitDetails> = emptyMap(),
    val outstandingReimbursements: List<OutstandingReimbursement> = emptyList(),
    val statusMessage: String? = null,
    val privacyMode: Boolean = false
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class ActivityViewModel(
    private val repository: TransactionRepository,
    private val preferences: UserPreferencesRepository,
    initialCategoryId: Long? = null
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedType = MutableStateFlow<TransactionType?>(null)
    private val selectedCategoryId = MutableStateFlow(initialCategoryId)
    private val selectedSource = MutableStateFlow<TransactionSource?>(null)
    private val selectedDateRange = MutableStateFlow(DateRangePreset.ALL)
    private val minAmountPaise = MutableStateFlow<Long?>(null)
    private val expenseSplitDetails = MutableStateFlow<Map<Long, ExpenseSplitDetails>>(emptyMap())
    private val statusMessage = MutableStateFlow<String?>(null)

    private val filterFlow = combine<Any?, ActivityFilter>(
        searchQuery.debounce(180),
        selectedType,
        selectedCategoryId,
        selectedSource,
        selectedDateRange,
        minAmountPaise
    ) { arr ->
        val query = arr[0] as String
        val type = arr[1] as TransactionType?
        val catId = arr[2] as Long?
        val source = arr[3] as TransactionSource?
        val range = arr[4] as DateRangePreset
        val minAmt = arr[5] as Long?

        val (startMs, endMs) = when (range) {
            DateRangePreset.ALL -> null to null
            DateRangePreset.THIS_MONTH -> DateTimeUtils.monthBoundsMillis(DateTimeUtils.currentYearMonth())
            DateRangePreset.LAST_30 -> (System.currentTimeMillis() - 30L * 86_400_000L) to null
            DateRangePreset.LAST_90 -> (System.currentTimeMillis() - 90L * 86_400_000L) to null
        }

        ActivityFilter(
            searchQuery = query,
            type = type,
            categoryId = catId,
            source = source,
            startMs = startMs,
            endMs = endMs,
            minAmountPaise = minAmt
        )
    }

    val pagedTransactions: Flow<PagingData<TransactionWithCategory>> = filterFlow
        .flatMapLatest { filter -> repository.pagedTransactions(filter) }
        .cachedIn(viewModelScope)

    val uiState: StateFlow<ActivityUiState> = combine(
        searchQuery,
        selectedType,
        selectedCategoryId,
        selectedSource,
        selectedDateRange,
        minAmountPaise,
        repository.observeCategories(),
        repository.observeAccountTags(),
        preferences.settings,
        expenseSplitDetails,
        repository.observeOutstandingReimbursements(),
        statusMessage
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        val categories = arr[6] as List<CategoryEntity>
        @Suppress("UNCHECKED_CAST")
        val tags = arr[7] as List<AccountTagEntity>
        val settings = arr[8] as UserSettings
        @Suppress("UNCHECKED_CAST")
        val splitDetails = arr[9] as Map<Long, ExpenseSplitDetails>
        @Suppress("UNCHECKED_CAST")
        val reimbursements = arr[10] as List<OutstandingReimbursement>
        val message = arr[11] as String?
        ActivityUiState(
            searchQuery = arr[0] as String,
            selectedType = arr[1] as TransactionType?,
            selectedCategoryId = arr[2] as Long?,
            selectedSource = arr[3] as TransactionSource?,
            selectedDateRange = arr[4] as DateRangePreset,
            minAmountPaise = arr[5] as Long?,
            categories = categories,
            accountTags = tags.associate { it.last4 to it.label },
            expenseSplitDetails = splitDetails,
            outstandingReimbursements = reimbursements,
            statusMessage = message,
            privacyMode = settings.privacyMode
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ActivityUiState()
    )

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun setTypeFilter(type: TransactionType?) {
        selectedType.value = type
    }

    fun setCategoryFilter(categoryId: Long?) {
        selectedCategoryId.value = categoryId
    }

    fun setSourceFilter(source: TransactionSource?) {
        selectedSource.value = source
    }

    fun setDateRangePreset(preset: DateRangePreset) {
        selectedDateRange.value = preset
    }

    fun setMinAmountFilter(paise: Long?) {
        minAmountPaise.value = paise
    }

    fun clearAllFilters() {
        searchQuery.value = ""
        selectedType.value = null
        selectedCategoryId.value = null
        selectedSource.value = null
        selectedDateRange.value = DateRangePreset.ALL
        minAmountPaise.value = null
    }

    fun updateTransaction(tx: TransactionEntity) {
        viewModelScope.launch {
            runCatching {
                repository.updateTransaction(tx)
                if (tx.categoryId != null && tx.merchant.isNotBlank()) {
                    repository.upsertRule(tx.merchant, tx.categoryId)
                }
            }.onFailure { error ->
                statusMessage.value = "Could not update transaction: ${error.message}"
            }
        }
    }

    fun loadExpenseSplitDetails(transactionId: Long) {
        if (transactionId in expenseSplitDetails.value) return
        viewModelScope.launch {
            val details = repository.getExpenseSplitDetails(transactionId)
            expenseSplitDetails.value = expenseSplitDetails.value + (transactionId to details)
        }
    }

    fun saveExpenseSplit(
        transactionId: Long,
        splits: List<TransactionSplitInput>,
        reimbursements: List<ReimbursementInput>
    ) {
        viewModelScope.launch {
            runCatching {
                repository.saveExpenseSplit(transactionId, splits, reimbursements)
                repository.getExpenseSplitDetails(transactionId)
            }.onSuccess { details ->
                expenseSplitDetails.value = expenseSplitDetails.value + (transactionId to details)
                statusMessage.value = "Split saved"
            }.onFailure { error ->
                statusMessage.value = "Could not save split: ${error.message}"
            }
        }
    }

    fun linkReimbursementPayment(reimbursementId: Long, transactionId: Long) {
        viewModelScope.launch {
            runCatching {
                repository.linkReimbursementPayment(reimbursementId, transactionId)
            }.onSuccess {
                statusMessage.value = "Reimbursement payment linked"
            }.onFailure { error ->
                statusMessage.value = "Could not link repayment: ${error.message}"
            }
        }
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    fun deleteTransaction(id: Long, onDeleted: (TransactionEntity) -> Unit) {
        viewModelScope.launch {
            val deleted = repository.deleteTransaction(id)
            if (deleted != null) {
                expenseSplitDetails.value = expenseSplitDetails.value - id
                onDeleted(deleted)
            }
        }
    }

    fun restoreTransaction(tx: TransactionEntity) {
        viewModelScope.launch {
            expenseSplitDetails.value = expenseSplitDetails.value - tx.id
            repository.insertDirect(tx.copy(mySharePaise = null))
        }
    }

    class Factory(
        private val repository: TransactionRepository,
        private val preferences: UserPreferencesRepository,
        private val initialCategoryId: Long? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ActivityViewModel(repository, preferences, initialCategoryId) as T
        }
    }
}
