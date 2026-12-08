package com.tracker.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.tracker.app.data.local.dao.TransactionWithCategory
import com.tracker.app.data.local.dao.OutstandingReimbursement
import com.tracker.app.data.local.entity.CategoryEntity
import com.tracker.app.data.local.entity.TransactionEntity
import com.tracker.app.data.local.entity.TransactionType
import com.tracker.app.data.repository.ExpenseSplitDetails
import com.tracker.app.data.repository.ReimbursementInput
import com.tracker.app.data.repository.TransactionSplitInput
import com.tracker.app.domain.util.DateTimeUtils
import com.tracker.app.domain.util.IndianCurrencyFormatter
import com.tracker.app.ui.theme.LocalTrackerColors
import com.tracker.app.ui.theme.PillShape
import com.tracker.app.ui.theme.SheetTopShape
import com.tracker.app.ui.theme.TabularAmountStyle

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionDetailSheet(
    item: TransactionWithCategory,
    categories: List<CategoryEntity>,
    splitDetails: ExpenseSplitDetails? = null,
    outstandingReimbursements: List<OutstandingReimbursement> = emptyList(),
    accountLabel: String? = null,
    privacyMode: Boolean,
    onSave: (TransactionEntity) -> Unit,
    onDelete: (Long) -> Unit,
    onSaveExpenseSplit: (Long, List<TransactionSplitInput>, List<ReimbursementInput>) -> Unit = { _, _, _ -> },
    onLinkReimbursementPayment: (Long, Long) -> Unit = { _, _ -> },
    allowSplitAndReimbursements: Boolean = false,
    onDismiss: () -> Unit
) {
    val tx = item.transaction
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val trackerColors = LocalTrackerColors.current

    var amountText by remember(tx.id) {
        val rupees = tx.amountPaise / 100.0
        mutableStateOf(
            if (tx.amountPaise % 100L == 0L) (tx.amountPaise / 100L).toString()
            else String.format(java.util.Locale.US, "%.2f", rupees)
        )
    }
    var merchantText by remember(tx.id) { mutableStateOf(tx.merchant) }
    var noteText by remember(tx.id) { mutableStateOf(tx.note) }
    var selectedType by remember(tx.id) { mutableStateOf(tx.type) }
    var selectedCategoryId by remember(tx.id) { mutableStateOf(tx.categoryId) }
    var selectedTimestamp by remember(tx.id) { mutableStateOf(tx.timestamp) }
    var showRawSms by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = SheetTopShape,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = DateTimeUtils.formatFullDateTime(selectedTimestamp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = PillShape,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = buildString {
                                append(tx.source.displayLabel)
                                if (!tx.accountLast4.isNullOrBlank()) {
                                    append(" · ")
                                    append(accountLabel ?: "••${tx.accountLast4}")
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Text(
                    text = IndianCurrencyFormatter.format(tx.amountPaise, isMasked = privacyMode),
                    style = TabularAmountStyle.merge(
                        MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold)
                    ),
                    color = when (selectedType) {
                        TransactionType.INCOME, TransactionType.REFUND -> trackerColors.income
                        TransactionType.TRANSFER -> MaterialTheme.colorScheme.onSurfaceVariant
                        TransactionType.EXPENSE -> trackerColors.expense
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    TransactionType.EXPENSE to "Expense",
                    TransactionType.INCOME to "Income",
                    TransactionType.TRANSFER to "Transfer",
                    TransactionType.REFUND to "Refund"
                ).forEach { (type, label) ->
                    FilterChip(
                        selected = selectedType == type,
                        onClick = { selectedType = type },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        shape = PillShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            }

            DateTimePickerRow(
                timestampMs = selectedTimestamp,
                onTimestampChange = { selectedTimestamp = it },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text("Amount (₹)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = merchantText,
                onValueChange = { merchantText = it },
                label = { Text("Merchant / Payee") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text("Note") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = "Category",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { cat ->
                    val isSelected = selectedCategoryId == cat.id
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedCategoryId = cat.id },
                        label = { Text(cat.name) },
                        leadingIcon = {
                            Icon(
                                imageVector = CategoryIcons.forKey(cat.icon),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        shape = PillShape
                    )
                }
            }

            if (!tx.refNo.isNullOrBlank()) {
                Text(
                    text = "Ref: ${tx.refNo}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (allowSplitAndReimbursements && tx.type == TransactionType.EXPENSE) {
                ExpenseSplitEditor(
                    transaction = tx,
                    categories = categories,
                    splitDetails = splitDetails,
                    privacyMode = privacyMode,
                    onSave = onSaveExpenseSplit
                )
            }

            if (allowSplitAndReimbursements && tx.type == TransactionType.INCOME) {
                val eligible = outstandingReimbursements.filter {
                    tx.amountPaise <= it.outstandingPaise
                }
                if (eligible.isNotEmpty()) {
                    Text("Link this income as a reimbursement")
                    eligible.forEach { reimbursement ->
                        OutlinedButton(
                            onClick = {
                                onLinkReimbursementPayment(reimbursement.id, tx.id)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "${reimbursement.person} · outstanding " +
                                    IndianCurrencyFormatter.format(
                                        reimbursement.outstandingPaise,
                                        isMasked = privacyMode
                                    )
                            )
                        }
                    }
                }
            }

            if (!tx.rawSmsBody.isNullOrBlank()) {
                TextButton(onClick = { showRawSms = !showRawSms }) {
                    Text(if (showRawSms) "Hide original SMS" else "View original SMS")
                }

                AnimatedVisibility(visible = showRawSms) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(12.dp)
                    ) {
                        Text(
                            text = tx.rawSmsBody,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { onDelete(tx.id) },
                    shape = PillShape,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = trackerColors.expense),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(CategoryIcons.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Delete")
                }
                Button(
                    onClick = {
                        val parsedPaise = IndianCurrencyFormatter.parseRupeesToPaise(amountText)
                            ?: tx.amountPaise
                        val updatedMerchant = merchantText.trim().ifBlank { noteText.trim().ifBlank { "Expense" } }
                        onSave(
                            tx.copy(
                                amountPaise = parsedPaise,
                                type = selectedType,
                                merchant = updatedMerchant,
                                note = noteText.trim(),
                                categoryId = selectedCategoryId,
                                timestamp = selectedTimestamp,
                                confidence = if (selectedCategoryId != null) 1f else 0f
                            )
                        )
                    },
                    shape = PillShape,
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                ) {
                    Text("Save changes")
                }
            }
        }
    }
}
