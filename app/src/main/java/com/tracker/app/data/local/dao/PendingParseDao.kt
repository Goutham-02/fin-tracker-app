package com.tracker.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.tracker.app.data.local.entity.PendingParseEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PendingParseDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: PendingParseEntity): Long

    @Query("SELECT * FROM pending_parses ORDER BY receivedAt DESC")
    fun observeAll(): Flow<List<PendingParseEntity>>

    @Query("SELECT COUNT(*) FROM pending_parses")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM pending_parses")
    suspend fun getCountOnce(): Int

    @Query("SELECT * FROM pending_parses ORDER BY receivedAt DESC")
    suspend fun getAllOnce(): List<PendingParseEntity>

    @Query("DELETE FROM pending_parses WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM pending_parses")
    suspend fun deleteAll()
}
