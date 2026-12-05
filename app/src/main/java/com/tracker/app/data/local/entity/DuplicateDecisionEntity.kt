package com.tracker.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(
    tableName = "duplicate_decisions",
    primaryKeys = ["firstTransactionId", "secondTransactionId"],
    foreignKeys = [
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["firstTransactionId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["secondTransactionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("secondTransactionId")]
)
data class DuplicateDecisionEntity(
    val firstTransactionId: Long,
    val secondTransactionId: Long,
    val decision: String,
    val decidedAt: Long
)
