package com.tracker.app.ui.review

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tracker.app.data.local.entity.CategoryEntity
import com.tracker.app.data.local.entity.TransactionType
import com.tracker.app.domain.util.DateTimeUtils
import com.tracker.app.domain.util.IndianCurrencyFormatter
import com.tracker.app.ui.components.CategoryIcons
import com.tracker.app.ui.theme.CardShape
import com.tracker.app.ui.theme.HeroAmountTextStyle
import com.tracker.app.ui.theme.LocalTrackerColors
import com.tracker.app.ui.theme.PillShape

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    uiState: ReviewUiState,
    onAssignCategory: (com.tracker.app.data.local.entity.TransactionEntity, Long) -> Unit,
    onMarkNotExpense: (com.tracker.app.data.local.entity.TransactionEntity) -> Unit,
    onSkip: (String) -> Unit,
    onSelectTransaction: (Long, Boolean) -> Unit,
    onBulkAssignCategory: (Long) -> Unit,
    onBulkIgnoreSelected: () -> Unit,
    onUndoBulkAction: () -> Unit,
    onDecideDuplicate: (ReviewDuplicatePair, Boolean) -> Unit,
    onSavePendingParse: (
        com.tracker.app.data.local.entity.PendingParseEntity,
        Long,
        String,
        TransactionType,
        Long?
    ) -> Unit,
    onIgnorePendingParse: (Long) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val trackerColors = LocalTrackerColors.current

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (uiState.items.isNotEmpty() || uiState.duplicatePairs.isNotEmpty()) {
                            "Review (${uiState.items.size + uiState.duplicatePairs.size} items)"
                        } else {
                            "Review"
                        }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(CategoryIcons.ChevronLeft, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            if (!uiState.isLoading && uiState.items.isEmpty() && uiState.duplicatePairs.isEmpty()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(trackerColors.income.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = CategoryIcons.Check,
                            contentDescription = null,
                            tint = trackerColors.income,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    Text(
                        text = if (uiState.totalInitialCount > 0) "Items skipped" else "All caught up ✓",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (uiState.totalInitialCount > 0) "Skipped items are still waiting for review." else "Every transaction is sorted and ready.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = onBack,
                        shape = PillShape,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Done")
                    }
                    if (uiState.canUndoBulkAction) {
                        TextButton(onClick = onUndoBulkAction) {
                            Text("Undo last bulk action")
                        }
                    }
                }
            } else if (uiState.items.isNotEmpty() || uiState.duplicatePairs.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (uiState.duplicatePairs.isNotEmpty()) {
                        item(key = "duplicate_heading") {
                            Text("Possible duplicates", style = MaterialTheme.typography.titleMedium)
                        }
                        items(uiState.duplicatePairs, key = { "duplicate_${it.stableKey}" }) { pair ->
                            DuplicatePairCard(
                                pair = pair,
                                privacyMode = uiState.privacyMode,
                                onMerge = { onDecideDuplicate(pair, true) },
                                onKeepBoth = { onDecideDuplicate(pair, false) }
                            )
                        }
                    }
                    if (uiState.selectedTransactionIds.isNotEmpty() || uiState.canUndoBulkAction) {
                        item(key = "bulk_actions") {
                            BulkReviewActions(
                                selectedCount = uiState.selectedTransactionIds.size,
                                categories = uiState.categories,
                                canUndo = uiState.canUndoBulkAction,
                                onAssign = onBulkAssignCategory,
                                onIgnore = onBulkIgnoreSelected,
                                onUndo = onUndoBulkAction
                            )
                        }
                    }
                    items(uiState.items, key = { it.stableKey }) { item ->
                        when (item) {
                            is ReviewCardItem.UncategorizedTx -> UncategorizedReviewCard(
                                item = item,
                                categories = uiState.categories,
                                privacyMode = uiState.privacyMode,
                                selected = item.tx.id in uiState.selectedTransactionIds,
                                onSelectionChange = { onSelectTransaction(item.tx.id, it) },
                                onSelectCategory = { catId ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onAssignCategory(item.tx, catId)
                                },
                                onSkip = { onSkip(item.stableKey) },
                                onNotExpense = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onMarkNotExpense(item.tx)
                                }
                            )
                            is ReviewCardItem.UnparsedSms -> UnparsedSmsReviewCard(
                                item = item,
                                categories = uiState.categories,
                                onSave = { amountPaise, merchant, type, catId ->
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onSavePendingParse(item.pending, amountPaise, merchant, type, catId)
                                },
                                onIgnore = { onIgnorePendingParse(item.pending.id) },
                                onSkip = { onSkip(item.stableKey) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BulkReviewActions(
    selectedCount: Int,
    categories: List<CategoryEntity>,
    canUndo: Boolean,
    onAssign: (Long) -> Unit,
    onIgnore: () -> Unit,
    onUndo: () -> Unit
) {
    Surface(shape = CardShape, color = MaterialTheme.colorScheme.surfaceVariant) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (selectedCount > 0) {
                Text("$selectedCount selected", style = MaterialTheme.typography.titleSmall)
                Text("Categorize all selected:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    categories.forEach { category ->
                        FilterChip(
                            selected = false,
                            onClick = { onAssign(category.id) },
                            label = { Text(category.name) },
                            shape = PillShape
                        )
                    }
                }
                OutlinedButton(onClick = onIgnore, modifier = Modifier.fillMaxWidth()) {
                    Text("Ignore selected transactions")
                }
            }
            if (canUndo) {
                TextButton(onClick = onUndo) { Text("Undo last bulk action") }
            }
        }
    }
}

@Composable
private fun DuplicatePairCard(
    pair: ReviewDuplicatePair,
    privacyMode: Boolean,
    onMerge: () -> Unit,
    onKeepBoth: () -> Unit
) {
    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(pair.first, pair.second).forEach { transaction ->
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            transaction.merchant.ifBlank { transaction.note.ifBlank { "Transaction" } },
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 2
                        )
                        Text(
                            IndianCurrencyFormatter.format(
                                transaction.amountPaise,
                                isMasked = privacyMode
                            ),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            "${transaction.source.displayLabel} · ${DateTimeUtils.formatFullDateTime(transaction.timestamp)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onMerge, modifier = Modifier.weight(1f)) { Text("Merge") }
                OutlinedButton(onClick = onKeepBoth, modifier = Modifier.weight(1f)) {
                    Text("Keep both")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UncategorizedReviewCard(
    item: ReviewCardItem.UncategorizedTx,
    categories: List<CategoryEntity>,
    privacyMode: Boolean,
    selected: Boolean,
    onSelectionChange: (Boolean) -> Unit,
    onSelectCategory: (Long) -> Unit,
    onSkip: () -> Unit,
    onNotExpense: () -> Unit
) {
    val tx = item.tx
    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = selected,
                        onCheckedChange = onSelectionChange
                    )
                    Surface(shape = PillShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                        Text(
                            text = tx.source.displayLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Text(
                    text = DateTimeUtils.formatFullDateTime(tx.timestamp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = IndianCurrencyFormatter.format(
                    tx.amountPaise,
                    showDecimals = tx.amountPaise % 100L != 0L,
                    isMasked = privacyMode
                ),
                style = HeroAmountTextStyle,
                color = MaterialTheme.colorScheme.onBackground
            )

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = tx.merchant.ifBlank { tx.note.ifBlank { "Transaction" } },
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (tx.note.isNotBlank() && !tx.note.equals(tx.merchant, ignoreCase = true)) {
                    Text(
                        text = tx.note,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!tx.accountLast4.isNullOrBlank()) {
                    Text(
                        text = "Account ••${tx.accountLast4}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = "Tap a category",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { cat ->
                    FilterChip(
                        selected = false,
                        onClick = { onSelectCategory(cat.id) },
                        label = { Text(cat.name) },
                        leadingIcon = {
                            Icon(
                                imageVector = CategoryIcons.forKey(cat.icon),
                                contentDescription = null,
                                tint = Color(cat.colorHex),
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        shape = PillShape
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (tx.type == TransactionType.EXPENSE) {
                    TextButton(onClick = onNotExpense) {
                        Text("Not an expense")
                    }
                }
                TextButton(onClick = onSkip) {
                    Text("Skip")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnparsedSmsReviewCard(
    item: ReviewCardItem.UnparsedSms,
    categories: List<CategoryEntity>,
    onSave: (Long, String, TransactionType, Long?) -> Unit,
    onIgnore: () -> Unit,
    onSkip: () -> Unit
) {
    val pending = item.pending
    var amountText by remember(pending.id) { mutableStateOf("") }
    var merchantText by remember(pending.id) { mutableStateOf("") }
    var selectedType by remember(pending.id) { mutableStateOf(TransactionType.EXPENSE) }
    var selectedCategoryId by remember(pending.id) { mutableStateOf<Long?>(null) }

    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Couldn't parse SMS · ${pending.sender}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = DateTimeUtils.formatFullDateTime(pending.receivedAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(14.dp)
            ) {
                Text(
                    text = pending.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text("Amount (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = merchantText,
                onValueChange = { merchantText = it },
                label = { Text("Merchant / Description") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    TransactionType.EXPENSE to "Expense",
                    TransactionType.INCOME to "Income",
                    TransactionType.TRANSFER to "Transfer",
                    TransactionType.REFUND to "Refund"
                ).forEach { (t, label) ->
                    FilterChip(
                        selected = selectedType == t,
                        onClick = { selectedType = t },
                        label = { Text(label) },
                        shape = PillShape
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategoryId == cat.id,
                        onClick = { selectedCategoryId = cat.id },
                        label = { Text(cat.name) },
                        shape = PillShape
                    )
                }
            }

            val parsedPaise = IndianCurrencyFormatter.parseRupeesToPaise(amountText)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onIgnore,
                    shape = PillShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Ignore SMS")
                }
                Button(
                    onClick = {
                        if (parsedPaise != null && parsedPaise > 0L) {
                            onSave(parsedPaise, merchantText.trim(), selectedType, selectedCategoryId)
                        }
                    },
                    enabled = parsedPaise != null && parsedPaise > 0L,
                    shape = PillShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Save")
                }
            }

            TextButton(
                onClick = onSkip,
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("Skip")
            }
        }
    }
}
