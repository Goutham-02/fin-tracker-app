package com.tracker.app.data.local.dao

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Relation
import androidx.room.Update
import androidx.sqlite.db.SupportSQLiteQuery
import com.tracker.app.data.local.entity.CategoryEntity
import com.tracker.app.data.local.entity.TransactionEntity
import com.tracker.app.data.local.entity.TransactionSplitEntity
import com.tracker.app.data.local.entity.ReimbursementEntity
import com.tracker.app.data.local.entity.ReimbursementPaymentEntity
import com.tracker.app.data.local.entity.DuplicateDecisionEntity
import com.tracker.app.data.local.entity.TransactionSource
import com.tracker.app.data.local.entity.TransactionType
import kotlinx.coroutines.flow.Flow

data class TransactionWithCategory(
    @Embedded val transaction: TransactionEntity,
    @Relation(
        parentColumn = "categoryId",
        entityColumn = "id"
    )
    val category: CategoryEntity?
)

data class CategorySpendSummary(
    val categoryId: Long?,
    val categoryName: String,
    val categoryIcon: String,
    val categoryColorHex: Long,
    val totalPaise: Long,
    val txCount: Int
)

data class MerchantSpendSummary(
    val merchant: String,
    val totalPaise: Long,
    val txCount: Int
)

data class MerchantCategoryHistory(
    val merchant: String,
    val categoryId: Long
)

@Dao
interface TransactionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(transaction: TransactionEntity): Long

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TransactionEntity?

    @androidx.room.Transaction
    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    fun observeWithCategoryById(id: Long): Flow<TransactionWithCategory?>

    @androidx.room.Transaction
    @Query("SELECT * FROM transactions ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int = 20): Flow<List<TransactionWithCategory>>

    @androidx.room.Transaction
    @Query(
        """
        SELECT * FROM transactions
        WHERE timestamp >= :startMs AND timestamp < :endMs
        ORDER BY timestamp DESC
        LIMIT :limit
        """
    )
    fun observeMonthRecent(startMs: Long, endMs: Long, limit: Int = 30): Flow<List<TransactionWithCategory>>

    @androidx.room.Transaction
    @RawQuery(observedEntities = [TransactionEntity::class, CategoryEntity::class])
    fun pagingFiltered(query: SupportSQLiteQuery): PagingSource<Int, TransactionWithCategory>

    @Query("SELECT * FROM transactions ORDER BY timestamp DESC")
    suspend fun getAllOnce(): List<TransactionEntity>

    @Query("SELECT * FROM transactions ORDER BY timestamp DESC")
    fun observeAllTransactions(): Flow<List<TransactionEntity>>

    @Query(
        """
        SELECT * FROM transactions t
        WHERE t.type IN ('EXPENSE', 'INCOME', 'REFUND')
          AND NOT EXISTS (SELECT 1 FROM transaction_splits s WHERE s.transactionId = t.id)
          AND NOT EXISTS (SELECT 1 FROM reimbursements r WHERE r.transactionId = t.id)
          AND NOT EXISTS (SELECT 1 FROM reimbursement_payments p WHERE p.paymentTransactionId = t.id)
        ORDER BY t.timestamp DESC
        """
    )
    fun observePotentialDuplicates(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM duplicate_decisions")
    fun observeDuplicateDecisions(): Flow<List<DuplicateDecisionEntity>>

    @Query("SELECT * FROM duplicate_decisions")
    suspend fun getDuplicateDecisionsOnce(): List<DuplicateDecisionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveDuplicateDecision(decision: DuplicateDecisionEntity)

    @Query("SELECT * FROM duplicate_decisions WHERE firstTransactionId = :firstId AND secondTransactionId = :secondId LIMIT 1")
    suspend fun getDuplicateDecision(firstId: Long, secondId: Long): DuplicateDecisionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSplit(split: TransactionSplitEntity): Long

    @Query("SELECT * FROM transaction_splits WHERE transactionId = :transactionId")
    suspend fun getSplits(transactionId: Long): List<TransactionSplitEntity>

    @Query("SELECT * FROM transaction_splits")
    suspend fun getAllSplitsOnce(): List<TransactionSplitEntity>

    @Query("DELETE FROM transaction_splits WHERE transactionId = :transactionId")
    suspend fun deleteSplits(transactionId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReimbursement(reimbursement: ReimbursementEntity): Long

    @Update
    suspend fun updateReimbursement(reimbursement: ReimbursementEntity)

    @Query("DELETE FROM reimbursements WHERE id = :id")
    suspend fun deleteReimbursementById(id: Long)

    @Query("SELECT * FROM reimbursements WHERE transactionId = :transactionId")
    suspend fun getReimbursements(transactionId: Long): List<ReimbursementEntity>

    @Query("SELECT * FROM reimbursements WHERE id = :id LIMIT 1")
    suspend fun getReimbursementById(id: Long): ReimbursementEntity?

    @Query("SELECT * FROM reimbursements")
    suspend fun getAllReimbursementsOnce(): List<ReimbursementEntity>

    @Query("DELETE FROM reimbursements WHERE transactionId = :transactionId")
    suspend fun deleteReimbursements(transactionId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReimbursementPayment(payment: ReimbursementPaymentEntity)

    @Query("SELECT * FROM reimbursement_payments")
    suspend fun getAllReimbursementPaymentsOnce(): List<ReimbursementPaymentEntity>

    @Query("SELECT COALESCE(SUM(t.amountPaise), 0) FROM reimbursement_payments p JOIN transactions t ON t.id = p.paymentTransactionId WHERE p.reimbursementId = :reimbursementId")
    suspend fun getRepaidAmount(reimbursementId: Long): Long

    @Query("SELECT reimbursementId FROM reimbursement_payments WHERE paymentTransactionId = :transactionId")
    suspend fun getReimbursementForPayment(transactionId: Long): Long?

    @Query(
        """
        SELECT r.id AS id, r.person AS person,
               r.amountOwedPaise - COALESCE(SUM(t.amountPaise), 0) AS outstandingPaise
        FROM reimbursements r
        LEFT JOIN reimbursement_payments p ON p.reimbursementId = r.id
        LEFT JOIN transactions t ON t.id = p.paymentTransactionId
        GROUP BY r.id
        HAVING outstandingPaise > 0
        ORDER BY r.person
        """
    )
    fun observeOutstandingReimbursements(): Flow<List<OutstandingReimbursement>>

    @Query("SELECT EXISTS(SELECT 1 FROM duplicate_decisions WHERE firstTransactionId = :firstId AND secondTransactionId = :secondId)")
    suspend fun hasDuplicateDecision(firstId: Long, secondId: Long): Boolean

    @Query(
        """
        SELECT COALESCE(SUM(spend.amountPaise), 0)
        FROM (
            SELECT CASE
                WHEN t.type = 'EXPENSE' THEN COALESCE(t.mySharePaise, t.amountPaise)
                ELSE -COALESCE(t.mySharePaise, t.amountPaise)
            END AS amountPaise
            FROM transactions t
            LEFT JOIN categories c ON t.categoryId = c.id
            WHERE (t.type = 'EXPENSE' OR t.type = 'REFUND')
              AND (c.id IS NULL OR c.isExcludedFromTotals = 0)
              AND NOT EXISTS (SELECT 1 FROM transaction_splits s WHERE s.transactionId = t.id)
              AND t.timestamp >= :startMs AND t.timestamp < :endMs
            UNION ALL
            SELECT s.mySharePaise AS amountPaise
            FROM transaction_splits s
            JOIN transactions t ON t.id = s.transactionId
            LEFT JOIN categories c ON s.categoryId = c.id
            WHERE t.type = 'EXPENSE'
              AND (c.id IS NULL OR c.isExcludedFromTotals = 0)
              AND t.timestamp >= :startMs AND t.timestamp < :endMs
        ) spend
        """
    )
    fun observeNetSpentBetween(startMs: Long, endMs: Long): Flow<Long>

    @Query(
        """
        SELECT COALESCE(SUM(spend.amountPaise), 0)
        FROM (
            SELECT CASE
                WHEN t.type = 'EXPENSE' THEN COALESCE(t.mySharePaise, t.amountPaise)
                ELSE -COALESCE(t.mySharePaise, t.amountPaise)
            END AS amountPaise
            FROM transactions t
            LEFT JOIN categories c ON t.categoryId = c.id
            WHERE (t.type = 'EXPENSE' OR t.type = 'REFUND')
              AND (c.id IS NULL OR c.isExcludedFromTotals = 0)
              AND NOT EXISTS (SELECT 1 FROM transaction_splits s WHERE s.transactionId = t.id)
              AND t.timestamp >= :startMs AND t.timestamp < :endMs
            UNION ALL
            SELECT s.mySharePaise AS amountPaise
            FROM transaction_splits s
            JOIN transactions t ON t.id = s.transactionId
            LEFT JOIN categories c ON s.categoryId = c.id
            WHERE t.type = 'EXPENSE'
              AND (c.id IS NULL OR c.isExcludedFromTotals = 0)
              AND t.timestamp >= :startMs AND t.timestamp < :endMs
        ) spend
        """
    )
    suspend fun getNetSpentBetweenOnce(startMs: Long, endMs: Long): Long

    @Query(
        """
        SELECT COALESCE(SUM(COALESCE(t.mySharePaise, t.amountPaise)), 0)
        FROM transactions t
        LEFT JOIN categories c ON t.categoryId = c.id
        WHERE t.type = 'INCOME'
          AND NOT EXISTS (SELECT 1 FROM reimbursement_payments p WHERE p.paymentTransactionId = t.id)
          AND (c.id IS NULL OR c.isExcludedFromTotals = 0)
          AND t.timestamp >= :startMs AND t.timestamp < :endMs
        """
    )
    fun observeIncomeBetween(startMs: Long, endMs: Long): Flow<Long>

    @Query(
        """
        SELECT COALESCE(SUM(COALESCE(t.mySharePaise, t.amountPaise)), 0)
        FROM transactions t
        LEFT JOIN categories c ON t.categoryId = c.id
        WHERE t.type = 'INCOME'
          AND NOT EXISTS (SELECT 1 FROM reimbursement_payments p WHERE p.paymentTransactionId = t.id)
          AND (c.id IS NULL OR c.isExcludedFromTotals = 0)
          AND t.timestamp >= :startMs AND t.timestamp < :endMs
        """
    )
    suspend fun getIncomeBetweenOnce(startMs: Long, endMs: Long): Long

    @Query(
        """
        WITH spend_rows AS (
            SELECT t.categoryId AS categoryId,
                   CASE WHEN t.type = 'EXPENSE' THEN COALESCE(t.mySharePaise, t.amountPaise)
                        ELSE -COALESCE(t.mySharePaise, t.amountPaise) END AS amountPaise,
                   t.id AS transactionId
            FROM transactions t
            WHERE (t.type = 'EXPENSE' OR t.type = 'REFUND')
              AND t.timestamp >= :startMs AND t.timestamp < :endMs
              AND NOT EXISTS (SELECT 1 FROM transaction_splits s WHERE s.transactionId = t.id)
            UNION ALL
            SELECT s.categoryId AS categoryId, s.mySharePaise AS amountPaise,
                   t.id AS transactionId
            FROM transactions t
            JOIN transaction_splits s ON s.transactionId = t.id
            WHERE t.type = 'EXPENSE'
              AND t.timestamp >= :startMs AND t.timestamp < :endMs
        )
        SELECT spend_rows.categoryId AS categoryId,
               COALESCE(c.name, 'Uncategorized') AS categoryName,
               COALESCE(c.icon, 'category') AS categoryIcon,
               COALESCE(c.colorHex, 4287669422) AS categoryColorHex,
               COALESCE(SUM(spend_rows.amountPaise), 0) AS totalPaise,
               COUNT(DISTINCT spend_rows.transactionId) AS txCount
        FROM spend_rows
        LEFT JOIN categories c ON spend_rows.categoryId = c.id
        WHERE c.id IS NULL OR c.isExcludedFromTotals = 0
        GROUP BY spend_rows.categoryId
        HAVING totalPaise > 0
        ORDER BY totalPaise DESC
        """
    )
    fun observeCategorySpendBetween(startMs: Long, endMs: Long): Flow<List<CategorySpendSummary>>

    @Query(
        """
        SELECT COALESCE(SUM(spend.amountPaise), 0)
        FROM (
            SELECT CASE WHEN t.type = 'EXPENSE' THEN COALESCE(t.mySharePaise, t.amountPaise)
                        ELSE -COALESCE(t.mySharePaise, t.amountPaise) END AS amountPaise
            FROM transactions t
            WHERE t.categoryId = :categoryId
              AND (t.type = 'EXPENSE' OR t.type = 'REFUND')
              AND NOT EXISTS (SELECT 1 FROM transaction_splits s WHERE s.transactionId = t.id)
              AND t.timestamp >= :startMs AND t.timestamp < :endMs
            UNION ALL
            SELECT s.mySharePaise AS amountPaise
            FROM transaction_splits s
            JOIN transactions t ON t.id = s.transactionId
            WHERE s.categoryId = :categoryId
              AND t.type = 'EXPENSE'
              AND t.timestamp >= :startMs AND t.timestamp < :endMs
        ) spend
        """
    )
    suspend fun getCategorySpentOnce(categoryId: Long, startMs: Long, endMs: Long): Long

    @Query(
        """
        SELECT t.merchant AS merchant,
               COALESCE(SUM(COALESCE(t.mySharePaise, t.amountPaise)), 0) AS totalPaise,
               COUNT(*) AS txCount
        FROM transactions t
        LEFT JOIN categories c ON t.categoryId = c.id
        WHERE t.type = 'EXPENSE'
          AND (c.id IS NULL OR c.isExcludedFromTotals = 0)
          AND t.timestamp >= :startMs AND t.timestamp < :endMs
          AND t.merchant != ''
        GROUP BY LOWER(t.merchant)
        ORDER BY totalPaise DESC
        LIMIT :limit
        """
    )
    fun observeTopMerchantsBetween(startMs: Long, endMs: Long, limit: Int = 5): Flow<List<MerchantSpendSummary>>

    @Query(
        """
        SELECT * FROM transactions
        WHERE type = 'EXPENSE'
          AND timestamp >= :startMs AND timestamp < :endMs
        ORDER BY timestamp ASC
        """
    )
    fun observeExpensesBetween(startMs: Long, endMs: Long): Flow<List<TransactionEntity>>

    @Query(
        """
        SELECT * FROM transactions
        WHERE categoryId IS NULL
          AND isIgnoredFromReview = 0
          AND type IN ('EXPENSE', 'INCOME', 'REFUND')
        ORDER BY timestamp DESC
        """
    )
    fun observeUncategorizedForReview(): Flow<List<TransactionEntity>>

    @Query(
        """
        SELECT COUNT(*) FROM transactions
        WHERE categoryId IS NULL
          AND isIgnoredFromReview = 0
          AND type IN ('EXPENSE', 'INCOME', 'REFUND')
        """
    )
    fun observeUncategorizedCount(): Flow<Int>

    @Query(
        """
        SELECT COUNT(*) FROM transactions
        WHERE categoryId IS NULL
          AND isIgnoredFromReview = 0
          AND type IN ('EXPENSE', 'INCOME', 'REFUND')
        """
    )
    suspend fun getUncategorizedCountOnce(): Int

    @Query(
        """
        SELECT * FROM transactions
        WHERE refNo = :refNo AND refNo IS NOT NULL AND refNo != ''
        LIMIT 1
        """
    )
    suspend fun findByRefNo(refNo: String): TransactionEntity?

    @Query(
        """
        SELECT * FROM transactions
        WHERE refNo = :refNo AND refNo IS NOT NULL AND refNo != '' AND type = 'EXPENSE'
        ORDER BY timestamp DESC
        LIMIT 1
        """
    )
    suspend fun findExpenseByRefNo(refNo: String): TransactionEntity?

    @Query(
        """
        SELECT * FROM transactions
        WHERE amountPaise = :amountPaise
          AND timestamp BETWEEN :minTs AND :maxTs
        ORDER BY ABS(timestamp - :targetTs) ASC
        """
    )
    suspend fun findCandidatesInWindow(
        amountPaise: Long,
        minTs: Long,
        maxTs: Long,
        targetTs: Long
    ): List<TransactionEntity>

    @Query(
        """
        SELECT DISTINCT merchant, categoryId FROM transactions
        WHERE categoryId IS NOT NULL AND merchant != ''
        ORDER BY timestamp DESC
        LIMIT 300
        """
    )
    suspend fun getRecentCategorizedMerchants(): List<MerchantCategoryHistory>

    @Query("UPDATE transactions SET categoryId = :categoryId, confidence = 1.0 WHERE id = :txId")
    suspend fun updateCategory(txId: Long, categoryId: Long?)

    @Query("UPDATE transactions SET isIgnoredFromReview = 1, type = :newType WHERE id = :txId")
    suspend fun markNotExpense(txId: Long, newType: TransactionType = TransactionType.TRANSFER)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}

data class OutstandingReimbursement(
    val id: Long,
    val person: String,
    val outstandingPaise: Long
)
