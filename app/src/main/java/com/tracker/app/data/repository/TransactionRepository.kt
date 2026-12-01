package com.tracker.app.data.repository

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.room.withTransaction
import androidx.sqlite.db.SimpleSQLiteQuery
import com.tracker.app.data.local.SeedData
import com.tracker.app.data.local.TrackerDatabase
import com.tracker.app.data.local.dao.CategorySpendSummary
import com.tracker.app.data.local.dao.MerchantSpendSummary
import com.tracker.app.data.local.dao.TransactionWithCategory
import com.tracker.app.data.local.entity.BudgetEntity
import com.tracker.app.data.local.entity.CategoryEntity
import com.tracker.app.data.local.entity.PendingParseEntity
import com.tracker.app.data.local.entity.RuleEntity
import com.tracker.app.data.local.entity.TransactionEntity
import com.tracker.app.data.local.entity.TransactionSource
import com.tracker.app.data.local.entity.TransactionType
import com.tracker.app.domain.util.DateTimeUtils
import kotlinx.coroutines.flow.Flow
import java.time.YearMonth

data class ActivityFilter(
    val searchQuery: String = "",
    val type: TransactionType? = null,
    val categoryId: Long? = null,
    val source: TransactionSource? = null,
    val startMs: Long? = null,
    val endMs: Long? = null,
    val minAmountPaise: Long? = null,
    val maxAmountPaise: Long? = null
)

class TransactionRepository(
    private val database: TrackerDatabase,
    private val onDataChanged: () -> Unit = {}
) {
    private val transactionDao = database.transactionDao()
    private val categoryDao = database.categoryDao()
    private val ruleDao = database.ruleDao()
    private val budgetDao = database.budgetDao()
    private val pendingParseDao = database.pendingParseDao()
    private val accountTagDao = database.accountTagDao()

    suspend fun ensureSeeded() {
        if (categoryDao.count() == 0) {
            categoryDao.insertAll(SeedData.defaultCategories)
        }
    }

    fun observeCategories(): Flow<List<CategoryEntity>> = categoryDao.observeAll()

    fun observeRules(): Flow<List<RuleEntity>> = ruleDao.observeAll()

    suspend fun getCategoriesOnce(): List<CategoryEntity> {
        ensureSeeded()
        return categoryDao.getAllOnce()
    }

    suspend fun saveCategory(category: CategoryEntity): Long {
        return if (category.id == 0L) {
            categoryDao.insert(category)
        } else {
            categoryDao.update(category)
            category.id
        }
    }

    suspend fun deleteCategory(id: Long) = categoryDao.deleteById(id)

    fun observeMonthRecent(yearMonth: YearMonth, limit: Int = 25): Flow<List<TransactionWithCategory>> {
        val (start, end) = DateTimeUtils.monthBoundsMillis(yearMonth)
        return transactionDao.observeMonthRecent(start, end, limit)
    }

    fun observeNetSpent(yearMonth: YearMonth): Flow<Long> {
        val (start, end) = DateTimeUtils.monthBoundsMillis(yearMonth)
        return transactionDao.observeNetSpentBetween(start, end)
    }

    fun observeTodaySpent(): Flow<Long> {
        val (start, end) = DateTimeUtils.todayBoundsMillis()
        return transactionDao.observeNetSpentBetween(start, end)
    }

    suspend fun getTodaySpentOnce(): Long {
        val (start, end) = DateTimeUtils.todayBoundsMillis()
        return transactionDao.getNetSpentBetweenOnce(start, end)
    }

    fun observeIncome(yearMonth: YearMonth): Flow<Long> {
        val (start, end) = DateTimeUtils.monthBoundsMillis(yearMonth)
        return transactionDao.observeIncomeBetween(start, end)
    }

    fun observeCategorySpend(yearMonth: YearMonth): Flow<List<CategorySpendSummary>> {
        val (start, end) = DateTimeUtils.monthBoundsMillis(yearMonth)
        return transactionDao.observeCategorySpendBetween(start, end)
    }

    fun observeTopMerchants(yearMonth: YearMonth, limit: Int = 5): Flow<List<MerchantSpendSummary>> {
        val (start, end) = DateTimeUtils.monthBoundsMillis(yearMonth)
        return transactionDao.observeTopMerchantsBetween(start, end, limit)
    }

    fun observeExpenses(yearMonth: YearMonth): Flow<List<TransactionEntity>> {
        val (start, end) = DateTimeUtils.monthBoundsMillis(yearMonth)
        return transactionDao.observeExpensesBetween(start, end)
    }

    suspend fun getAllTransactionsOnceForAnalysis(): List<TransactionEntity> =
        transactionDao.getAllOnce()

    fun observeTransaction(id: Long): Flow<TransactionWithCategory?> =
        transactionDao.observeWithCategoryById(id)

    fun observeOverallBudget(yearMonth: YearMonth): Flow<BudgetEntity?> =
        budgetDao.observeOverallBudget(DateTimeUtils.monthKey(yearMonth))

    fun observeBudgetsForMonth(yearMonth: YearMonth): Flow<List<BudgetEntity>> =
        budgetDao.observeBudgetsForMonth(DateTimeUtils.monthKey(yearMonth))

    suspend fun saveBudget(month: String, categoryId: Long?, limitPaise: Long) {
        if (limitPaise <= 0L) {
            if (categoryId == null) budgetDao.clearOverallBudget(month)
            else budgetDao.clearCategoryBudget(month, categoryId)
            onDataChanged()
            return
        }
        val existing = if (categoryId == null) {
            budgetDao.getOverallBudgetOnce(month)
        } else {
            budgetDao.getCategoryBudgetOnce(month, categoryId)
        }
        budgetDao.upsert(
            BudgetEntity(
                id = existing?.id ?: 0L,
                month = month,
                categoryId = categoryId,
                limitPaise = limitPaise
            )
        )
        onDataChanged()
    }

    fun observeUncategorizedCount(): Flow<Int> = transactionDao.observeUncategorizedCount()

    fun observePendingParseCount(): Flow<Int> = pendingParseDao.observeCount()

    fun observeUncategorizedForReview(): Flow<List<TransactionEntity>> =
        transactionDao.observeUncategorizedForReview()

    fun observePendingParses(): Flow<List<PendingParseEntity>> = pendingParseDao.observeAll()

    suspend fun insertPendingParse(sender: String, body: String, receivedAt: Long): Long {
        return pendingParseDao.insert(
            PendingParseEntity(sender = sender, body = body, receivedAt = receivedAt)
        ).also { onDataChanged() }
    }

    suspend fun deletePendingParse(id: Long) {
        pendingParseDao.deleteById(id)
        onDataChanged()
    }

    suspend fun insertDirect(transaction: TransactionEntity): Long {
        return database.withTransaction {
            transactionDao.insert(transaction)
        }.also { onDataChanged() }
    }

    suspend fun updateTransaction(transaction: TransactionEntity) {
        database.withTransaction {
            transactionDao.update(transaction)
        }
        onDataChanged()
    }

    suspend fun assignCategory(txId: Long, categoryId: Long?, merchantOrNote: String? = null) {
        database.withTransaction {
            transactionDao.updateCategory(txId, categoryId)
            if (categoryId != null && !merchantOrNote.isNullOrBlank()) {
                upsertRuleInternal(merchantOrNote, categoryId)
            }
        }
        onDataChanged()
    }

    suspend fun markNotExpense(txId: Long, newType: TransactionType = TransactionType.TRANSFER) {
        transactionDao.markNotExpense(txId, newType)
        onDataChanged()
    }

    suspend fun deleteTransaction(id: Long): TransactionEntity? {
        return database.withTransaction {
            val existing = transactionDao.getById(id)
            if (existing != null) {
                transactionDao.deleteById(id)
            }
            existing
        }.also { if (it != null) onDataChanged() }
    }

    suspend fun upsertRule(keyword: String, categoryId: Long) {
        database.withTransaction {
            upsertRuleInternal(keyword, categoryId)
        }
    }

    private suspend fun upsertRuleInternal(rawKeyword: String, categoryId: Long) {
        val normalized = com.tracker.app.domain.categorizer.MerchantCleaner.normalizeForMatch(rawKeyword)
        if (normalized.length < 2) return
        val existing = ruleDao.getByKeyword(normalized)
        val hitCount = if (existing != null && existing.categoryId == categoryId) {
            existing.hitCount + 1
        } else {
            1
        }
        ruleDao.upsert(
            RuleEntity(
                keyword = normalized,
                categoryId = categoryId,
                hitCount = hitCount,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    fun pagedTransactions(filter: ActivityFilter): Flow<PagingData<TransactionWithCategory>> {
        val whereClauses = mutableListOf<String>()
        val args = mutableListOf<Any>()

        if (filter.searchQuery.isNotBlank()) {
            val pattern = "%${filter.searchQuery.trim()}%"
            whereClauses += "(LOWER(t.merchant) LIKE LOWER(?) OR LOWER(t.note) LIKE LOWER(?))"
            args += pattern
            args += pattern
        }
        if (filter.type != null) {
            whereClauses += "t.type = ?"
            args += filter.type.name
        }
        if (filter.categoryId != null) {
            whereClauses += "t.categoryId = ?"
            args += filter.categoryId
        }
        if (filter.source != null) {
            whereClauses += "t.source = ?"
            args += filter.source.name
        }
        if (filter.startMs != null) {
            whereClauses += "t.timestamp >= ?"
            args += filter.startMs
        }
        if (filter.endMs != null) {
            whereClauses += "t.timestamp < ?"
            args += filter.endMs
        }
        if (filter.minAmountPaise != null) {
            whereClauses += "t.amountPaise >= ?"
            args += filter.minAmountPaise
        }
        if (filter.maxAmountPaise != null) {
            whereClauses += "t.amountPaise <= ?"
            args += filter.maxAmountPaise
        }

        val sql = buildString {
            append("SELECT t.* FROM transactions t ")
            if (whereClauses.isNotEmpty()) {
                append("WHERE ")
                append(whereClauses.joinToString(" AND "))
                append(" ")
            }
            append("ORDER BY t.timestamp DESC")
        }

        val query = SimpleSQLiteQuery(sql, args.toTypedArray())
        return Pager(
            config = PagingConfig(
                pageSize = 40,
                prefetchDistance = 20,
                enablePlaceholders = false
            ),
            pagingSourceFactory = { transactionDao.pagingFiltered(query) }
        ).flow
    }

    fun observeAccountTags() = accountTagDao.observeAll()

    suspend fun saveAccountTag(last4: String, label: String) {
        val cleanLast4 = last4.trim()
        val cleanLabel = label.trim()
        if (cleanLast4.length == 4 && cleanLabel.isNotEmpty()) {
            accountTagDao.upsert(com.tracker.app.data.local.entity.AccountTagEntity(cleanLast4, cleanLabel))
        }
    }

    suspend fun deleteAccountTag(last4: String) = accountTagDao.deleteByLast4(last4)
}
