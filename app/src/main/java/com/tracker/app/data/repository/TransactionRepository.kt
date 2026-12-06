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
import com.tracker.app.data.local.entity.TransactionSplitEntity
import com.tracker.app.data.local.entity.ReimbursementEntity
import com.tracker.app.data.local.entity.ReimbursementPaymentEntity
import com.tracker.app.data.local.entity.DuplicateDecisionEntity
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

data class TransactionSplitInput(
    val categoryId: Long?,
    val amountPaise: Long,
    val mySharePaise: Long
)

data class ReimbursementInput(
    val person: String,
    val amountOwedPaise: Long,
    val id: Long? = null
)

data class ExpenseSplitDetails(
    val splits: List<TransactionSplitInput>,
    val reimbursements: List<ReimbursementInput>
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

    fun observeAllTransactionsForReview(): Flow<List<TransactionEntity>> =
        transactionDao.observePotentialDuplicates()

    fun observeDuplicateDecisions(): Flow<List<DuplicateDecisionEntity>> =
        transactionDao.observeDuplicateDecisions()

    suspend fun getExpenseSplitDetails(transactionId: Long): ExpenseSplitDetails {
        val splits = transactionDao.getSplits(transactionId).map {
            TransactionSplitInput(it.categoryId, it.amountPaise, it.mySharePaise)
        }
        val reimbursements = transactionDao.getReimbursements(transactionId).map {
            ReimbursementInput(it.person, it.amountOwedPaise, it.id)
        }
        return ExpenseSplitDetails(splits, reimbursements)
    }

    fun observeOutstandingReimbursements() = transactionDao.observeOutstandingReimbursements()

    suspend fun recordDuplicateDecision(firstId: Long, secondId: Long, decision: String) {
        require(firstId != secondId)
        require(decision == "KEEP_BOTH" || decision == "MERGE") { "Unsupported duplicate decision" }
        val first = minOf(firstId, secondId)
        val second = maxOf(firstId, secondId)
        database.withTransaction {
            if (decision == "MERGE") {
                val a = transactionDao.getById(first) ?: return@withTransaction
                val b = transactionDao.getById(second) ?: return@withTransaction
                val keep = when {
                    a.categoryId != null && b.categoryId == null -> a
                    b.categoryId != null && a.categoryId == null -> b
                    a.confidence >= b.confidence -> a
                    else -> b
                }
                val drop = if (keep.id == a.id) b else a
                transactionDao.update(
                    keep.copy(
                        note = keep.note.ifBlank { drop.note },
                        merchant = keep.merchant.ifBlank { drop.merchant },
                        categoryId = keep.categoryId ?: drop.categoryId,
                        refNo = keep.refNo ?: drop.refNo,
                        rawSmsBody = keep.rawSmsBody ?: drop.rawSmsBody,
                        accountLast4 = keep.accountLast4 ?: drop.accountLast4
                    )
                )
                transactionDao.deleteById(drop.id)
            } else {
                transactionDao.saveDuplicateDecision(
                    DuplicateDecisionEntity(
                        firstTransactionId = first,
                        secondTransactionId = second,
                        decision = decision,
                        decidedAt = System.currentTimeMillis()
                    )
                )
            }
        }
        onDataChanged()
    }

    suspend fun saveExpenseSplit(
        transactionId: Long,
        splits: List<TransactionSplitInput>,
        reimbursements: List<ReimbursementInput>
    ) {
        val transaction = transactionDao.getById(transactionId)
            ?: throw IllegalArgumentException("Transaction not found")
        require(transaction.type == TransactionType.EXPENSE) { "Only expenses can be split" }
        require(splits.isNotEmpty()) { "Add at least one category portion" }
        require(splits.all { it.amountPaise > 0L && it.mySharePaise in 0L..it.amountPaise }) {
            "Split portions must be positive and your share must be within each portion"
        }
        require(splits.sumOf { it.amountPaise } == transaction.amountPaise) {
            "Category portions must add up to the payment"
        }
        val myShare = splits.sumOf { it.mySharePaise }
        require(reimbursements.all { it.person.isNotBlank() && it.amountOwedPaise > 0L }) {
            "Each reimbursement needs a person and a positive amount"
        }
        require(reimbursements.sumOf { it.amountOwedPaise } == transaction.amountPaise - myShare) {
            "Amounts owed must equal the portion paid by others"
        }

        database.withTransaction {
            val existingReimbursements = transactionDao.getReimbursements(transactionId)
            val existingIds = existingReimbursements.map { it.id }.toSet()
            require(reimbursements.all { it.id == null || it.id in existingIds }) {
                "A reimbursement does not belong to this transaction"
            }
            for (old in existingReimbursements) {
                val paid = transactionDao.getRepaidAmount(old.id)
                val retained = reimbursements.firstOrNull { it.id == old.id }
                require(paid == 0L || retained?.let {
                    it.person.trim() == old.person && it.amountOwedPaise == old.amountOwedPaise
                } == true) {
                    "A reimbursement with repayments cannot be removed or changed"
                }
                if (retained == null) transactionDao.deleteReimbursementById(old.id)
            }
            transactionDao.deleteSplits(transactionId)
            transactionDao.update(transaction.copy(mySharePaise = myShare))
            splits.forEach { split ->
                transactionDao.insertSplit(
                    TransactionSplitEntity(
                        transactionId = transactionId,
                        categoryId = split.categoryId,
                        amountPaise = split.amountPaise,
                        mySharePaise = split.mySharePaise
                    )
                )
            }
            reimbursements.forEach { reimbursement ->
                val entity = ReimbursementEntity(
                    id = reimbursement.id ?: 0L,
                    transactionId = transactionId,
                    person = reimbursement.person.trim(),
                    amountOwedPaise = reimbursement.amountOwedPaise
                )
                if (reimbursement.id == null) {
                    transactionDao.insertReimbursement(entity)
                } else {
                    transactionDao.updateReimbursement(entity)
                }
            }
        }
        onDataChanged()
    }

    suspend fun linkReimbursementPayment(reimbursementId: Long, paymentTransactionId: Long) {
        database.withTransaction {
            val payment = transactionDao.getById(paymentTransactionId)
                ?: throw IllegalArgumentException("Payment transaction not found")
            require(payment.type == TransactionType.INCOME) { "A reimbursement payment must be incoming" }
            require(transactionDao.getReimbursementForPayment(paymentTransactionId) == null) {
                "This incoming transaction is already linked"
            }
            val reimbursement = transactionDao.getReimbursementById(reimbursementId)
                ?: throw IllegalArgumentException("Reimbursement not found")
            val paid = transactionDao.getRepaidAmount(reimbursementId)
            require(payment.amountPaise > 0L && paid + payment.amountPaise <= reimbursement.amountOwedPaise) {
                "Repayment exceeds the outstanding amount"
            }
            transactionDao.insertReimbursementPayment(
                ReimbursementPaymentEntity(reimbursementId, paymentTransactionId)
            )
        }
        onDataChanged()
    }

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
            val existing = transactionDao.getById(transaction.id)
                ?: throw IllegalArgumentException("Transaction not found")
            val hasSplitData = transactionDao.getSplits(transaction.id).isNotEmpty() ||
                transactionDao.getReimbursements(transaction.id).isNotEmpty()
            require(!hasSplitData || (
                transaction.amountPaise == existing.amountPaise &&
                    transaction.type == existing.type
                )
            ) { "Save changes to the split before changing this transaction's amount or type" }

            val reimbursementId = transactionDao.getReimbursementForPayment(transaction.id)
            if (reimbursementId != null) {
                require(transaction.type == TransactionType.INCOME) {
                    "A linked repayment must remain an income transaction"
                }
                val paidWithoutThis = transactionDao.getRepaidAmount(reimbursementId) - existing.amountPaise
                val owed = transactionDao.getReimbursementById(reimbursementId)?.amountOwedPaise
                    ?: throw IllegalStateException("Linked reimbursement was not found")
                require(paidWithoutThis + transaction.amountPaise <= owed) {
                    "Updated amount exceeds the reimbursement balance"
                }
            }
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
