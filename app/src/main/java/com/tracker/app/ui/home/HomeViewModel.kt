package com.tracker.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tracker.app.data.local.dao.CategorySpendSummary
import com.tracker.app.data.local.dao.TransactionWithCategory
import com.tracker.app.data.local.entity.AccountTagEntity
import com.tracker.app.data.local.entity.CategoryEntity
import com.tracker.app.data.local.entity.RuleEntity
import com.tracker.app.data.local.entity.TransactionEntity
import com.tracker.app.data.local.entity.TransactionType
import com.tracker.app.data.preferences.UserPreferencesRepository
import com.tracker.app.data.preferences.UserSettings
import com.tracker.app.data.repository.TransactionRepository
import com.tracker.app.domain.categorizer.AutoCategorizer
import com.tracker.app.domain.categorizer.MerchantCleaner
import com.tracker.app.domain.util.DateTimeUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth

data class HomeUiState(
    val userName: String = "",
    val selectedMonth: YearMonth = DateTimeUtils.currentYearMonth(),
    val monthSpentPaise: Long = 0L,
    val todaySpentPaise: Long = 0L,
    val budgetLimitPaise: Long? = null,
    val topCategories: List<CategorySpendSummary> = emptyList(),
    val recentTransactions: List<TransactionWithCategory> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val rules: List<RuleEntity> = emptyList(),
    val accountTags: Map<String, String> = emptyMap(),
    val pendingReviewCount: Int = 0,
    val privacyMode: Boolean = false,
    val cashWalletEnabled: Boolean = true,
    val cashWalletBalancePaise: Long = 0L,
    val isLoading: Boolean = true
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val repository: TransactionRepository,
    private val preferences: UserPreferencesRepository,
    private val capturePipeline: com.tracker.app.domain.dedupe.TransactionCapturePipeline? = null
) : ViewModel() {

    private val selectedMonth = MutableStateFlow(DateTimeUtils.currentYearMonth())

    private val monthFlow = selectedMonth.flatMapLatest { month ->
        combine(
            repository.observeNetSpent(month),
            repository.observeOverallBudget(month),
            repository.observeCategorySpend(month),
            repository.observeMonthRecent(month, limit = 20)
        ) { monthSpent, budget, catSpend, recent ->
            MonthAggregate(month, monthSpent, budget?.limitPaise, catSpend, recent)
        }
    }

    private val globalFlow = combine(
        repository.observeTodaySpent(),
        repository.observeCategories(),
        repository.observeUncategorizedCount(),
        repository.observePendingParseCount(),
        repository.observeAccountTags(),
        preferences.settings,
        repository.observeRules()
    ) { arr ->
        val todaySpent = arr[0] as Long
        @Suppress("UNCHECKED_CAST")
        val categories = arr[1] as List<CategoryEntity>
        val uncatCount = arr[2] as Int
        val pendingCount = arr[3] as Int
        @Suppress("UNCHECKED_CAST")
        val accountTags = arr[4] as List<AccountTagEntity>
        val settings = arr[5] as UserSettings
        @Suppress("UNCHECKED_CAST")
        val rules = arr[6] as List<RuleEntity>
        GlobalAggregate(
            userName = settings.userName,
            todaySpentPaise = todaySpent,
            categories = categories,
            rules = rules,
            pendingReviewCount = uncatCount + pendingCount,
            accountTags = accountTags.associate { it.last4 to it.label },
            privacyMode = settings.privacyMode,
            cashWalletEnabled = settings.cashWalletEnabled,
            cashWalletBalancePaise = settings.cashWalletBalancePaise
        )
    }

    val uiState: StateFlow<HomeUiState> = combine(monthFlow, globalFlow) { m, g ->
        HomeUiState(
            userName = g.userName,
            selectedMonth = m.month,
            monthSpentPaise = m.monthSpentPaise,
            todaySpentPaise = g.todaySpentPaise,
            budgetLimitPaise = m.budgetLimitPaise,
            topCategories = m.topCategories.take(5),
            recentTransactions = m.recentTransactions,
            categories = g.categories,
            rules = g.rules,
            accountTags = g.accountTags,
            pendingReviewCount = g.pendingReviewCount,
            privacyMode = g.privacyMode,
            cashWalletEnabled = g.cashWalletEnabled,
            cashWalletBalancePaise = g.cashWalletBalancePaise,
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    fun selectMonth(month: YearMonth) {
        selectedMonth.value = month
    }

    fun shiftMonth(delta: Long) {
        selectedMonth.value = selectedMonth.value.plusMonths(delta)
    }

    fun togglePrivacyMode() {
        viewModelScope.launch {
            preferences.togglePrivacyMode()
        }
    }

    fun saveTransaction(tx: TransactionEntity, onSaved: (Long) -> Unit = {}) {
        viewModelScope.launch {
            if (capturePipeline != null) {
                val res = capturePipeline.ingest(
                    amountPaise = tx.amountPaise,
                    type = tx.type,
                    merchant = tx.merchant,
                    note = tx.note,
                    timestampMs = tx.timestamp,
                    source = tx.source,
                    explicitCategoryId = tx.categoryId,
                    postCaptureNotification = false
                )
                onSaved(if (res.wasMerged) -res.transactionId else res.transactionId)
            } else {
                val cleanedMerchant = MerchantCleaner.clean(tx.merchant).ifBlank { tx.merchant }
                val normalizedTx = tx.copy(merchant = cleanedMerchant)
                val id = repository.insertDirect(normalizedTx)
                if (normalizedTx.categoryId != null && normalizedTx.merchant.isNotBlank()) {
                    repository.upsertRule(normalizedTx.merchant, normalizedTx.categoryId)
                }
                onSaved(id)
            }
        }
    }

    fun updateTransaction(tx: TransactionEntity) {
        viewModelScope.launch {
            repository.updateTransaction(tx)
            if (tx.categoryId != null && tx.merchant.isNotBlank()) {
                repository.upsertRule(tx.merchant, tx.categoryId)
            }
        }
    }

    fun deleteTransaction(id: Long, onDeleted: (TransactionEntity) -> Unit) {
        viewModelScope.launch {
            val deleted = repository.deleteTransaction(id)
            if (deleted != null) {
                onDeleted(deleted)
            }
        }
    }

    fun restoreTransaction(tx: TransactionEntity) {
        viewModelScope.launch {
            repository.insertDirect(tx)
        }
    }

    private data class MonthAggregate(
        val month: YearMonth,
        val monthSpentPaise: Long,
        val budgetLimitPaise: Long?,
        val topCategories: List<CategorySpendSummary>,
        val recentTransactions: List<TransactionWithCategory>
    )

    private data class GlobalAggregate(
        val userName: String,
        val todaySpentPaise: Long,
        val categories: List<CategoryEntity>,
        val rules: List<RuleEntity>,
        val pendingReviewCount: Int,
        val accountTags: Map<String, String>,
        val privacyMode: Boolean,
        val cashWalletEnabled: Boolean,
        val cashWalletBalancePaise: Long
    )

    class Factory(
        private val repository: TransactionRepository,
        private val preferences: UserPreferencesRepository,
        private val capturePipeline: com.tracker.app.domain.dedupe.TransactionCapturePipeline? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(repository, preferences, capturePipeline) as T
        }
    }
}
