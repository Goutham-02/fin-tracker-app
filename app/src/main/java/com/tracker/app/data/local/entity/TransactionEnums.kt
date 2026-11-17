package com.tracker.app.data.local.entity

enum class TransactionType {
    EXPENSE,
    INCOME,
    REFUND,
    TRANSFER
}

enum class TransactionSource(val displayLabel: String) {
    MANUAL("Manual"),
    SMS("SMS"),
    NOTIFICATION("UPI Notification"),
    SMS_NOTIFICATION("SMS + Notification"),
    SMS_MANUAL("SMS + Manual")
}
