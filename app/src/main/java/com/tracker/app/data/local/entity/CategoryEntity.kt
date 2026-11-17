package com.tracker.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val icon: String,
    val colorHex: Long,
    val isDefault: Boolean = false,
    val isExcludedFromTotals: Boolean = false
)
