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

    @Query(
        """
        SELECT COALESCE(SUM(
            CASE
                WHEN t.type = 'EXPENSE' AND (c.id IS NULL OR c.isExcludedFromTotals = 0) THEN t.amountPaise
                WHEN t.type = 'REFUND' AND (c.id IS NULL OR c.isExcludedFromTotals = 0) THEN -t.amountPaise
                ELSE 0
            END
        ), 0)
        FROM transactions t
        LEFT JOIN categories c ON t.categoryId = c.id
        WHERE t.timestamp >= :startMs AND t.timestamp < :endMs
        """
    )
    fun observeNetSpentBetween(startMs: Long, endMs: Long): Flow<Long>

    @Query(
        """
        SELECT COALESCE(SUM(
            CASE
                WHEN t.type = 'EXPENSE' AND (c.id IS NULL OR c.isExcludedFromTotals = 0) THEN t.amountPaise
                WHEN t.type = 'REFUND' AND (c.id IS NULL OR c.isExcludedFromTotals = 0) THEN -t.amountPaise
                ELSE 0
            END
        ), 0)
        FROM transactions t
        LEFT JOIN categories c ON t.categoryId = c.id
        WHERE t.timestamp >= :startMs AND t.timestamp < :endMs
        """
    )
    suspend fun getNetSpentBetweenOnce(startMs: Long, endMs: Long): Long

    @Query(
        """
        SELECT COALESCE(SUM(t.amountPaise), 0)
        FROM transactions t
        LEFT JOIN categories c ON t.categoryId = c.id
        WHERE t.type = 'INCOME'
          AND (c.id IS NULL OR c.isExcludedFromTotals = 0)
          AND t.timestamp >= :startMs AND t.timestamp < :endMs
        """
    )
    fun observeIncomeBetween(startMs: Long, endMs: Long): Flow<Long>

    @Query(
        """
        SELECT t.categoryId AS categoryId,
               COALESCE(c.name, 'Uncategorized') AS categoryName,
               COALESCE(c.icon, 'category') AS categoryIcon,
               COALESCE(c.colorHex, 4287669422) AS categoryColorHex,
               COALESCE(SUM(CASE WHEN t.type = 'EXPENSE' THEN t.amountPaise WHEN t.type = 'REFUND' THEN -t.amountPaise ELSE 0 END), 0) AS totalPaise,
               COUNT(*) AS txCount
        FROM transactions t
        LEFT JOIN categories c ON t.categoryId = c.id
        WHERE (t.type = 'EXPENSE' OR t.type = 'REFUND')
          AND (c.id IS NULL OR c.isExcludedFromTotals = 0)
          AND t.timestamp >= :startMs AND t.timestamp < :endMs
        GROUP BY t.categoryId
        HAVING totalPaise > 0
        ORDER BY totalPaise DESC
        """
    )
    fun observeCategorySpendBetween(startMs: Long, endMs: Long): Flow<List<CategorySpendSummary>>

    @Query(
        """
        SELECT COALESCE(SUM(CASE WHEN t.type = 'EXPENSE' THEN t.amountPaise WHEN t.type = 'REFUND' THEN -t.amountPaise ELSE 0 END), 0)
        FROM transactions t
        WHERE t.categoryId = :categoryId
          AND (t.type = 'EXPENSE' OR t.type = 'REFUND')
          AND t.timestamp >= :startMs AND t.timestamp < :endMs
        """
    )
    suspend fun getCategorySpentOnce(categoryId: Long, startMs: Long, endMs: Long): Long

    @Query(
        """
        SELECT t.merchant AS merchant,
               COALESCE(SUM(t.amountPaise), 0) AS totalPaise,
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
