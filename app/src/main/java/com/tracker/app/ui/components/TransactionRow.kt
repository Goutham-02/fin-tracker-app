package com.tracker.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tracker.app.data.local.dao.TransactionWithCategory
import com.tracker.app.data.local.entity.TransactionType
import com.tracker.app.domain.util.DateTimeUtils
import com.tracker.app.domain.util.IndianCurrencyFormatter
import com.tracker.app.ui.theme.LocalTrackerColors
import com.tracker.app.ui.theme.TabularAmountStyle

@Composable
fun TransactionRow(
    item: TransactionWithCategory,
    privacyMode: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showFullDate: Boolean = false
) {
    val tx = item.transaction
    val trackerColors = LocalTrackerColors.current

    val title = tx.merchant.ifBlank { tx.note.ifBlank { "Expense" } }
    val categoryLabel = item.category?.name ?: "Needs category"
    val timeLabel = if (showFullDate) {
        DateTimeUtils.formatFullDateTime(tx.timestamp)
    } else {
        DateTimeUtils.formatTime(tx.timestamp)
    }

    val amountColor = when (tx.type) {
        TransactionType.INCOME, TransactionType.REFUND -> trackerColors.income
        TransactionType.TRANSFER -> MaterialTheme.colorScheme.onSurfaceVariant
        TransactionType.EXPENSE -> trackerColors.expense
    }
    val prefix = when (tx.type) {
        TransactionType.INCOME, TransactionType.REFUND -> "+"
        TransactionType.TRANSFER -> ""
        TransactionType.EXPENSE -> "-"
    }
    val formattedAmount = IndianCurrencyFormatter.format(
        amountPaise = tx.amountPaise,
        showDecimals = tx.amountPaise % 100L != 0L,
        isMasked = privacyMode
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CategoryAvatar(
            category = item.category,
            merchantFallback = title,
            size = 44.dp
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "$categoryLabel · $timeLabel",
                style = MaterialTheme.typography.bodySmall,
                color = if (item.category == null && tx.type == TransactionType.EXPENSE) {
                    trackerColors.warning
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = if (privacyMode) formattedAmount else "$prefix$formattedAmount",
            style = TabularAmountStyle.merge(
                MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            ),
            color = amountColor,
            maxLines = 1
        )
    }
}
