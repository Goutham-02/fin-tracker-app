package com.tracker.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "account_tags")
data class AccountTagEntity(
    @PrimaryKey
    val last4: String,
    val label: String
)
