package com.tracker.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.tracker.app.data.local.entity.CategoryEntity
import com.tracker.app.data.local.entity.TransactionEntity
import com.tracker.app.data.repository.ExpenseSplitDetails
import com.tracker.app.data.repository.ReimbursementInput
import com.tracker.app.data.repository.TransactionSplitInput
import com.tracker.app.domain.util.IndianCurrencyFormatter
import com.tracker.app.ui.theme.PillShape

private data class SplitDraft(
    val categoryId: Long?,
    val amount: String,
    val myShare: String
)

private data class ReimbursementDraft(
    val id: Long?,
    val person: String,
    val amount: String
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExpenseSplitEditor(
    transaction: TransactionEntity,
    categories: List<CategoryEntity>,
    splitDetails: ExpenseSplitDetails?,
    privacyMode: Boolean,
    onSave: (Long, List<TransactionSplitInput>, List<ReimbursementInput>) -> Unit
) {
    val initialSplits = splitDetails?.splits?.takeIf { it.isNotEmpty() }
        ?: listOf(
            TransactionSplitInput(
                categoryId = transaction.categoryId,
                amountPaise = transaction.amountPaise,
                mySharePaise = transaction.mySharePaise ?: transaction.amountPaise
            )
        )
    var splits by remember(transaction.id, splitDetails) {
        mutableStateOf(initialSplits.map {
            SplitDraft(it.categoryId, it.amountPaise.toRupees(), it.mySharePaise.toRupees())
        })
    }
    val initialReimbursements = splitDetails?.reimbursements.orEmpty()
    var reimbursements by remember(transaction.id, splitDetails) {
        mutableStateOf(initialReimbursements.map {
            ReimbursementDraft(it.id, it.person, it.amountOwedPaise.toRupees())
        })
    }

    val parsedAmounts = splits.map { IndianCurrencyFormatter.parseRupeesToPaise(it.amount) }
    val parsedShares = splits.map { IndianCurrencyFormatter.parseRupeesToPaise(it.myShare) }
    val parsedOwed = reimbursements.map { IndianCurrencyFormatter.parseRupeesToPaise(it.amount) }
    val valuesValid = parsedAmounts.all { it != null && it > 0L } &&
        parsedShares.all { it != null && it >= 0L } &&
        parsedOwed.all { it != null && it > 0L } &&
        reimbursements.all { it.person.isNotBlank() }
    val totalParts = parsedAmounts.filterNotNull().sum()
    val myShare = parsedShares.filterNotNull().sum()
    val totalOwed = parsedOwed.filterNotNull().sum()
    val canSave = valuesValid &&
        totalParts == transaction.amountPaise &&
        parsedAmounts.indices.all { parsedShares[it]!! <= parsedAmounts[it]!! } &&
        myShare + totalOwed == transaction.amountPaise

    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Split & reimburse", style = MaterialTheme.typography.titleSmall)
            splits.forEachIndexed { index, split ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Portion ${index + 1}", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        categories.forEach { category ->
                            FilterChip(
                                selected = split.categoryId == category.id,
                                onClick = {
                                    splits = splits.mapIndexed { current, value ->
                                        if (current == index) value.copy(categoryId = category.id) else value
                                    }
                                },
                                label = { Text(category.name) },
                                shape = PillShape
                            )
                        }
                    }
                    OutlinedTextField(
                        value = split.amount,
                        onValueChange = { value ->
                            splits = splits.mapIndexed { current, item ->
                                if (current == index) item.copy(amount = value) else item
                            }
                        },
                        label = { Text("Payment portion (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = split.myShare,
                        onValueChange = { value ->
                            splits = splits.mapIndexed { current, item ->
                                if (current == index) item.copy(myShare = value) else item
                            }
                        },
                        label = { Text("Your share (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (splits.size > 1) {
                        TextButton(onClick = { splits = splits.filterIndexed { i, _ -> i != index } }) {
                            Text("Remove portion")
                        }
                    }
                }
            }
            TextButton(onClick = { splits = splits + SplitDraft(null, "", "") }) {
                Text("Add category portion")
            }

            reimbursements.forEachIndexed { index, debt ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = debt.person,
                        onValueChange = { person ->
                            reimbursements = reimbursements.mapIndexed { current, value ->
                                if (current == index) value.copy(person = person) else value
                            }
                        },
                        label = { Text("Person") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = debt.amount,
                        onValueChange = { amount ->
                            reimbursements = reimbursements.mapIndexed { current, value ->
                                if (current == index) value.copy(amount = amount) else value
                            }
                        },
                        label = { Text("Owes (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                TextButton(onClick = {
                    reimbursements = reimbursements.filterIndexed { i, _ -> i != index }
                }) { Text("Remove person") }
            }
            TextButton(onClick = {
                reimbursements = reimbursements + ReimbursementDraft(null, "", "")
            }) { Text("Add person who owes you") }

            Text(
                text = if (canSave) {
                    "Your share: ${IndianCurrencyFormatter.format(myShare, isMasked = privacyMode)}"
                } else {
                    "Category portions must equal the payment; your share plus amounts owed must also match."
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (canSave) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
            )
            Button(
                onClick = {
                    onSave(
                        transaction.id,
                        splits.mapIndexed { index, split ->
                            TransactionSplitInput(
                                split.categoryId,
                                parsedAmounts[index]!!,
                                parsedShares[index]!!
                            )
                        },
                        reimbursements.mapIndexed { index, reimbursement ->
                            ReimbursementInput(
                                reimbursement.person,
                                parsedOwed[index]!!,
                                reimbursement.id
                            )
                        }
                    )
                },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save split")
            }
        }
    }
}

private fun Long.toRupees(): String =
    if (this % 100L == 0L) (this / 100L).toString()
    else String.format(java.util.Locale.US, "%.2f", this / 100.0)
