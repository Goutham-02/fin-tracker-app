package com.tracker.app.ui.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tracker.app.data.local.dao.CategorySpendSummary
import com.tracker.app.data.local.dao.MerchantSpendSummary
import com.tracker.app.data.preferences.UserPreferencesRepository
import com.tracker.app.data.repository.TransactionRepository
import com.tracker.app.domain.insights.RecurringDetector
import com.tracker.app.domain.insights.RecurringSubscription
import com.tracker.app.domain.util.DateTimeUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.YearMonth
import kotlin.math.roundToInt

data class CategoryInsightItem(
    val summary: CategorySpendSummary,
    val percentage: Float,
    val deltaPercentVsLastMonth: Int?
)

data class DailySpendPoint(
    val dayOfMonth: Int,
    val amountPaise: Long
)

data class InsightsUiState(
    val selectedMonth: YearMonth = DateTimeUtils.currentYearMonth(),
    val totalSpentPaise: Long = 0L,
    val totalIncomePaise: Long = 0L,
    val prevMonthSpentPaise: Long = 0L,
    val monthDeltaPercent: Int? = null,
    val categoryBreakdown: List<CategoryInsightItem> = emptyList(),
    val dailySpend: List<DailySpendPoint> = emptyList(),
    val topMerchants: List<MerchantSpendSummary> = emptyList(),
    val recurringBills: List<RecurringSubscription> = emptyList(),
    val privacyMode: Boolean = false,
    val isLoading: Boolean = true
)

@OptIn(ExperimentalCoroutinesApi::class)
class InsightsViewModel(
    private val repository: TransactionRepository,
    private val preferences: UserPreferencesRepository
) : ViewModel() {

    private val selectedMonth = MutableStateFlow(DateTimeUtils.currentYearMonth())

    val uiState: StateFlow<InsightsUiState> = selectedMonth.flatMapLatest { month ->
        val prevMonth = month.minusMonths(1)
        val lookbackStart = DateTimeUtils.monthBoundsMillis(month.minusMonths(3)).first
        val lookbackEnd = DateTimeUtils.monthBoundsMillis(month).second
        combine(
            repository.observeNetSpent(month),
            repository.observeIncome(month),
            repository.observeNetSpent(prevMonth),
            repository.observeCategorySpend(month),
            repository.observeCategorySpend(prevMonth),
            repository.observeExpenses(month),
            repository.observeTopMerchants(month, limit = 5),
            preferences.settings
        ) { arr ->
            val totalSpent = arr[0] as Long
            val totalIncome = arr[1] as Long
            val prevSpent = arr[2] as Long
            @Suppress("UNCHECKED_CAST")
            val currentCats = arr[3] as List<CategorySpendSummary>
            @Suppress("UNCHECKED_CAST")
            val prevCats = arr[4] as List<CategorySpendSummary>
            @Suppress("UNCHECKED_CAST")
            val monthExpenses = arr[5] as List<com.tracker.app.data.local.entity.TransactionEntity>
            @Suppress("UNCHECKED_CAST")
            val topMerchants = arr[6] as List<MerchantSpendSummary>
            val settings = arr[7] as com.tracker.app.data.preferences.UserSettings

            val prevByCatId = prevCats.associateBy { it.categoryId }
            val catInsights = currentCats.map { summary ->
                val pct = if (totalSpent > 0L) {
                    (summary.totalPaise.toFloat() / totalSpent.toFloat()) * 100f
                } else 0f
                val prevTotal = prevByCatId[summary.categoryId]?.totalPaise
                val delta = if (prevTotal != null && prevTotal > 0L) {
                    (((summary.totalPaise - prevTotal).toDouble() / prevTotal.toDouble()) * 100.0).roundToInt()
                } else null
                CategoryInsightItem(
                    summary = summary,
                    percentage = pct,
                    deltaPercentVsLastMonth = delta
                )
            }

            val daysInMonth = month.lengthOfMonth()
            val dailyMap = LongArray(daysInMonth + 1)
            for (tx in monthExpenses) {
                val day = DateTimeUtils.localDateOf(tx.timestamp).dayOfMonth
                if (day in 1..daysInMonth) {
                    dailyMap[day] += tx.mySharePaise ?: tx.amountPaise
                }
            }
            val dailyPoints = (1..daysInMonth).map { day ->
                DailySpendPoint(dayOfMonth = day, amountPaise = dailyMap[day])
            }

            val overallDelta = if (prevSpent > 0L) {
                (((totalSpent - prevSpent).toDouble() / prevSpent.toDouble()) * 100.0).roundToInt()
            } else null

            val allRecentForRecurring = repository.getAllTransactionsOnceForAnalysis()
                .filter { it.timestamp in lookbackStart until lookbackEnd }
                .map { it.copy(amountPaise = it.mySharePaise ?: it.amountPaise) }
            val recurring = RecurringDetector.detect(allRecentForRecurring)

            InsightsUiState(
                selectedMonth = month,
                totalSpentPaise = totalSpent,
                totalIncomePaise = totalIncome,
                prevMonthSpentPaise = prevSpent,
                monthDeltaPercent = overallDelta,
                categoryBreakdown = catInsights,
                dailySpend = dailyPoints,
                topMerchants = topMerchants,
                recurringBills = recurring,
                privacyMode = settings.privacyMode,
                isLoading = false
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = InsightsUiState()
    )

    fun selectMonth(month: YearMonth) {
        selectedMonth.value = month
    }

    fun shiftMonth(delta: Long) {
        selectedMonth.value = selectedMonth.value.plusMonths(delta)
    }

    class Factory(
        private val repository: TransactionRepository,
        private val preferences: UserPreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return InsightsViewModel(repository, preferences) as T
        }
    }
}
