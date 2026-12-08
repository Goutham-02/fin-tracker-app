package com.tracker.app.ui.add

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tracker.app.data.local.entity.CategoryEntity
import com.tracker.app.data.local.entity.TransactionType
import com.tracker.app.domain.util.IndianCurrencyFormatter
import com.tracker.app.ui.components.CategoryIcons
import com.tracker.app.ui.components.DateTimePickerRow
import com.tracker.app.ui.theme.HeroAmountTextStyle
import com.tracker.app.ui.theme.PillShape

data class AddTransactionDraft(
    val amountPaise: Long,
    val note: String,
    val merchant: String,
    val type: TransactionType,
    val categoryId: Long?,
    val timestamp: Long
)

@Composable
fun AddTransactionContent(
    categories: List<CategoryEntity>,
    suggestedCategories: List<CategoryEntity>,
    onNoteChanged: (String) -> Unit,
    onExtractInlineAmountAndDate: (String) -> InlinePreview?,
    onSave: (AddTransactionDraft) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current

    var keypadString by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var overriddenCategoryId by remember { mutableStateOf<Long?>(null) }
    var amountEditedManually by remember { mutableStateOf(false) }
    var selectedTimestamp by remember { mutableStateOf(System.currentTimeMillis()) }
    var dateTimeEditedManually by remember { mutableStateOf(false) }

    val inlinePreview = remember(noteText) { onExtractInlineAmountAndDate(noteText) }
    val effectiveTimestamp = if (dateTimeEditedManually) {
        selectedTimestamp
    } else {
        inlinePreview?.timestamp ?: selectedTimestamp
    }

    val effectiveAmountPaise: Long = remember(keypadString, inlinePreview, amountEditedManually) {
        val manualPaise = if (keypadString.isNotEmpty()) {
            IndianCurrencyFormatter.parseRupeesToPaise(keypadString) ?: 0L
        } else 0L
        if (manualPaise > 0L) manualPaise else (inlinePreview?.amountPaise ?: 0L)
    }

    val displayAmountText = remember(keypadString, inlinePreview, amountEditedManually) {
        when {
            keypadString.isNotEmpty() -> {
                val parts = keypadString.split('.')
                val whole = parts[0].toLongOrNull()?.let {
                    IndianCurrencyFormatter.formatIndianGrouping(it)
                } ?: parts[0].ifEmpty { "0" }
                if (parts.size > 1) "₹$whole.${parts[1]}" else "₹$whole"
            }
            inlinePreview != null && inlinePreview.amountPaise > 0L -> {
                IndianCurrencyFormatter.format(
                    amountPaise = inlinePreview.amountPaise,
                    showDecimals = inlinePreview.amountPaise % 100L != 0L
                )
            }
            else -> "₹0"
        }
    }

    val chipsToShow = remember(suggestedCategories, categories, selectedType) {
        if (suggestedCategories.isNotEmpty()) {
            suggestedCategories.take(3)
        } else {
            val defaultNames = when (selectedType) {
                TransactionType.INCOME -> listOf("Income", "Other")
                TransactionType.TRANSFER -> listOf("Transfers")
                else -> listOf("Food & Dining", "Groceries", "Transport")
            }
            categories.filter { it.name in defaultNames }.ifEmpty { categories.take(3) }
        }
    }

    val effectiveCategoryId = overriddenCategoryId ?: chipsToShow.firstOrNull()?.id

    fun submit() {
        if (effectiveAmountPaise <= 0L) return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val cleanText = inlinePreview?.cleanText?.ifBlank { noteText.trim() } ?: noteText.trim()
        val merchantName = cleanText.ifBlank {
            when (selectedType) {
                TransactionType.INCOME -> "Income"
                TransactionType.TRANSFER -> "Transfer"
                TransactionType.REFUND -> "Refund"
                TransactionType.EXPENSE -> "Expense"
            }
        }
        onSave(
            AddTransactionDraft(
                amountPaise = effectiveAmountPaise,
                note = noteText.trim(),
                merchant = merchantName,
                type = selectedType,
                categoryId = effectiveCategoryId,
                timestamp = effectiveTimestamp
            )
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Type selector pills
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                TransactionType.EXPENSE to "Expense",
                TransactionType.INCOME to "Income",
                TransactionType.TRANSFER to "Transfer"
            ).forEach { (type, label) ->
                FilterChip(
                    selected = selectedType == type,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedType = type
                        overriddenCategoryId = null
                    },
                    label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                    shape = PillShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                        selectedLabelColor = MaterialTheme.colorScheme.primary
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Big centered ₹ amount
        Text(
            text = displayAmountText,
            style = HeroAmountTextStyle.copy(fontSize = 46.sp, lineHeight = 52.sp),
            color = if (effectiveAmountPaise > 0L) {
                MaterialTheme.colorScheme.onBackground
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
            },
            textAlign = TextAlign.Center,
            maxLines = 1
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Single-line note / one-liner field
        OutlinedTextField(
            value = noteText,
            onValueChange = { updated ->
                noteText = updated
                onNoteChanged(updated)
            },
            placeholder = {
                Text(
                    text = "What was it for? (e.g. coffee 120)",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(20.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = Color.Transparent
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))

        DateTimePickerRow(
            timestampMs = effectiveTimestamp,
            onTimestampChange = { updatedTs ->
                selectedTimestamp = updatedTs
                dateTimeEditedManually = true
            },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Live top-3 category suggestion chips
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(chipsToShow, key = { it.id }) { cat ->
                val isSelected = effectiveCategoryId == cat.id
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        overriddenCategoryId = cat.id
                    },
                    label = { Text(cat.name) },
                    leadingIcon = {
                        Icon(
                            imageVector = CategoryIcons.forKey(cat.icon),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    shape = PillShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(cat.colorHex).copy(alpha = 0.22f),
                        selectedLabelColor = MaterialTheme.colorScheme.onBackground,
                        selectedLeadingIconColor = Color(cat.colorHex)
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Custom numeric keypad
        NumericKeypad(
            onKeyPress = { key ->
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                amountEditedManually = true
                when (key) {
                    "BACK" -> {
                        if (keypadString.isNotEmpty()) {
                            keypadString = keypadString.dropLast(1)
                        }
                        if (keypadString.isEmpty()) {
                            amountEditedManually = false
                        }
                    }
                    "." -> {
                        if (!keypadString.contains('.')) {
                            keypadString = if (keypadString.isEmpty()) "0." else "$keypadString."
                        }
                    }
                    else -> {
                        val dotIndex = keypadString.indexOf('.')
                        val canAppend = when {
                            dotIndex >= 0 && keypadString.length - dotIndex > 2 -> false
                            keypadString.length >= 9 -> false
                            keypadString == "0" -> {
                                keypadString = key
                                false
                            }
                            else -> true
                        }
                        if (canAppend) {
                            keypadString += key
                        }
                    }
                }
            }
        )

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = { submit() },
            enabled = effectiveAmountPaise > 0L,
            shape = PillShape,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text(
                text = "Save",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

data class InlinePreview(
    val amountPaise: Long,
    val cleanText: String,
    val timestamp: Long
)

@Composable
private fun NumericKeypad(
    onKeyPress: (String) -> Unit
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf(".", "0", "BACK")
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { key ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .clickable { onKeyPress(key) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (key == "BACK") {
                            Icon(
                                imageVector = CategoryIcons.Backspace,
                                contentDescription = "Backspace",
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(22.dp)
                            )
                        } else {
                            Text(
                                text = key,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.Medium
                                ),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }
            }
        }
    }
}
