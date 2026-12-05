package com.tracker.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["timestamp"]),
        Index(value = ["categoryId"]),
        Index(value = ["refNo"])
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val amountPaise: Long,
    val type: TransactionType,
    val note: String,
    val merchant: String,
    val categoryId: Long? = null,
    val timestamp: Long,
    val source: TransactionSource,
    val confidence: Float = 0f,
    val accountLast4: String? = null,
    val refNo: String? = null,
    val linkedTransactionId: Long? = null,
    val rawSmsBody: String? = null,
    val isIgnoredFromReview: Boolean = false,
    val mySharePaise: Long? = null
)
