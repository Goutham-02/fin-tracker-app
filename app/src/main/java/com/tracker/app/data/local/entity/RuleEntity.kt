package com.tracker.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "rules",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["categoryId"])]
)
data class RuleEntity(
    @PrimaryKey
    val keyword: String,
    val categoryId: Long,
    val hitCount: Int = 1,
    val updatedAt: Long = System.currentTimeMillis()
)
