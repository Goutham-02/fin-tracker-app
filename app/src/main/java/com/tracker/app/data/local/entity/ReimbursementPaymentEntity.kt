package com.tracker.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(
    tableName = "reimbursement_payments",
    primaryKeys = ["reimbursementId", "paymentTransactionId"],
    foreignKeys = [
        ForeignKey(
            entity = ReimbursementEntity::class,
            parentColumns = ["id"],
            childColumns = ["reimbursementId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["paymentTransactionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("paymentTransactionId")]
)
data class ReimbursementPaymentEntity(
    val reimbursementId: Long,
    val paymentTransactionId: Long
)
