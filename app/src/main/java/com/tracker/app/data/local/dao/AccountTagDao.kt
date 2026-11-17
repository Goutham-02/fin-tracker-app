package com.tracker.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.tracker.app.data.local.entity.AccountTagEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountTagDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(tag: AccountTagEntity)

    @Query("SELECT * FROM account_tags ORDER BY last4 ASC")
    fun observeAll(): Flow<List<AccountTagEntity>>

    @Query("SELECT * FROM account_tags WHERE last4 = :last4 LIMIT 1")
    suspend fun getByLast4(last4: String): AccountTagEntity?

    @Query("DELETE FROM account_tags WHERE last4 = :last4")
    suspend fun deleteByLast4(last4: String)
}
