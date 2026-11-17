package com.tracker.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.tracker.app.data.local.entity.RuleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RuleDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: RuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rules: List<RuleEntity>)

    @Query("SELECT * FROM rules ORDER BY hitCount DESC, LENGTH(keyword) DESC")
    suspend fun getAllOnce(): List<RuleEntity>

    @Query("SELECT * FROM rules ORDER BY hitCount DESC, updatedAt DESC")
    fun observeAll(): Flow<List<RuleEntity>>

    @Query("SELECT * FROM rules WHERE keyword = :keyword LIMIT 1")
    suspend fun getByKeyword(keyword: String): RuleEntity?

    @Query("DELETE FROM rules WHERE keyword = :keyword")
    suspend fun deleteByKeyword(keyword: String)

    @Query("DELETE FROM rules")
    suspend fun deleteAll()
}
