package com.tracker.app.ui.activity

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import com.tracker.app.data.local.dao.TransactionWithCategory
import com.tracker.app.data.local.dao.OutstandingReimbursement
import com.tracker.app.data.local.entity.TransactionEntity
import com.tracker.app.data.local.entity.TransactionSource
import com.tracker.app.data.local.entity.TransactionType
import com.tracker.app.data.repository.ExpenseSplitDetails
import com.tracker.app.data.repository.ReimbursementInput
import com.tracker.app.data.repository.TransactionSplitInput
import com.tracker.app.domain.util.DateTimeUtils
import com.tracker.app.ui.components.CategoryIcons
import com.tracker.app.ui.components.EmptyState
import com.tracker.app.ui.components.SkeletonTransactionList
import com.tracker.app.ui.components.TransactionDetailSheet
import com.tracker.app.ui.components.TransactionRow
import com.tracker.app.ui.theme.LocalTrackerColors
import com.tracker.app.ui.theme.PillShape
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityScreen(
    uiState: ActivityUiState,
    pagedItems: LazyPagingItems<TransactionWithCategory>,
    onSearchQueryChange: (String) -> Unit,
    onSelectType: (TransactionType?) -> Unit,
    onSelectCategory: (Long?) -> Unit,
    onSelectSource: (TransactionSource?) -> Unit,
    onSelectDateRange: (DateRangePreset) -> Unit,
    onUpdateTransaction: (TransactionEntity) -> Unit,
    onDeleteTransaction: (Long, onDeleted: (TransactionEntity) -> Unit) -> Unit,
    onRestoreTransaction: (TransactionEntity) -> Unit,
    onLoadExpenseSplit: (Long) -> Unit,
    onSaveExpenseSplit: (Long, List<TransactionSplitInput>, List<ReimbursementInput>) -> Unit,
    onLinkReimbursementPayment: (Long, Long) -> Unit,
    onClearStatusMessage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    var searchExpanded by remember { mutableStateOf(uiState.searchQuery.isNotEmpty()) }
    var editingItem by remember { mutableStateOf<TransactionWithCategory?>(null) }
    val liveEditingItem = editingItem?.let { current ->
        pagedItems.itemSnapshotList.items.firstOrNull { it.transaction.id == current.transaction.id } ?: current
    }
    var dateMenuExpanded by remember { mutableStateOf(false) }
    var sourceMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(editingItem?.transaction?.id) {
        editingItem?.transaction?.id?.let(onLoadExpenseSplit)
    }
    LaunchedEffect(uiState.statusMessage) {
        val message = uiState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        onClearStatusMessage()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Activity",
                        style = MaterialTheme.typography.headlineMedium
                    )
                },
                actions = {
                    Box {
                        FilterChip(
                            selected = uiState.selectedDateRange != DateRangePreset.ALL,
                            onClick = { dateMenuExpanded = true },
                            label = { Text(uiState.selectedDateRange.label) },
                            shape = PillShape,
                            modifier = Modifier.padding(end = 4.dp)
                        )
                        DropdownMenu(
                            expanded = dateMenuExpanded,
                            onDismissRequest = { dateMenuExpanded = false }
                        ) {
                            DateRangePreset.entries.forEach { preset ->
                                DropdownMenuItem(
                                    text = { Text(preset.label) },
                                    onClick = {
                                        onSelectDateRange(preset)
                                        dateMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = {
                            searchExpanded = !searchExpanded
                            if (!searchExpanded) onSearchQueryChange("")
                        }
                    ) {
                        Icon(
                            imageVector = if (searchExpanded) CategoryIcons.Close else CategoryIcons.Search,
                            contentDescription = "Search transactions"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AnimatedVisibility(visible = searchExpanded) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Search merchant or note") },
                    leadingIcon = { Icon(CategoryIcons.Search, contentDescription = null) },
                    singleLine = true,
                    shape = PillShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            // Filter chips row
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "all") {
                    FilterChip(
                        selected = uiState.selectedType == null && uiState.selectedCategoryId == null,
                        onClick = {
                            onSelectType(null)
                            onSelectCategory(null)
                        },
                        label = { Text("All") },
                        shape = PillShape
                    )
                }
                item(key = "expenses") {
                    FilterChip(
                        selected = uiState.selectedType == TransactionType.EXPENSE,
                        onClick = {
                            onSelectType(
                                if (uiState.selectedType == TransactionType.EXPENSE) null
                                else TransactionType.EXPENSE
                            )
                        },
                        label = { Text("Expenses") },
                        shape = PillShape
                    )
                }
                item(key = "income") {
                    FilterChip(
                        selected = uiState.selectedType == TransactionType.INCOME,
                        onClick = {
                            onSelectType(
                                if (uiState.selectedType == TransactionType.INCOME) null
                                else TransactionType.INCOME
                            )
                        },
                        label = { Text("Income") },
                        shape = PillShape
                    )
                }
                item(key = "source") {
                    Box {
                        FilterChip(
                            selected = uiState.selectedSource != null,
                            onClick = { sourceMenuExpanded = true },
                            label = { Text(uiState.selectedSource?.displayLabel ?: "Source") },
                            shape = PillShape
                        )
                        DropdownMenu(
                            expanded = sourceMenuExpanded,
                            onDismissRequest = { sourceMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("All sources") },
                                onClick = {
                                    onSelectSource(null)
                                    sourceMenuExpanded = false
                                }
                            )
                            TransactionSource.entries.forEach { src ->
                                DropdownMenuItem(
                                    text = { Text(src.displayLabel) },
                                    onClick = {
                                        onSelectSource(src)
                                        sourceMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
                items(uiState.categories, key = { "cat_${it.id}" }) { cat ->
                    FilterChip(
                        selected = uiState.selectedCategoryId == cat.id,
                        onClick = {
                            onSelectCategory(
                                if (uiState.selectedCategoryId == cat.id) null else cat.id
                            )
                        },
                        label = { Text(cat.name) },
                        shape = PillShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            }

            if (pagedItems.loadState.refresh is LoadState.Loading && pagedItems.itemCount == 0) {
                SkeletonTransactionList(
                    count = 7,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            } else if (pagedItems.itemCount == 0) {
                EmptyState(
                    icon = CategoryIcons.ReceiptLong,
                    message = "No matching transactions found."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(
                        count = pagedItems.itemCount,
                        key = { idx -> pagedItems.peek(idx)?.transaction?.id ?: "placeholder_$idx" }
                    ) { index ->
                        val item = pagedItems[index]
                        if (item != null) {
                            val currentDate = DateTimeUtils.localDateOf(item.transaction.timestamp)
                            val prevItem = if (index > 0) pagedItems.peek(index - 1) else null
                            val prevDate = prevItem?.let { DateTimeUtils.localDateOf(it.transaction.timestamp) }

                            if (index == 0 || currentDate != prevDate) {
                                DayGroupHeader(
                                    label = DateTimeUtils.formatDayHeader(item.transaction.timestamp)
                                )
                            }

                            SwipeableTransactionItem(
                                item = item,
                                privacyMode = uiState.privacyMode,
                                onClick = { editingItem = item },
                                onSwipeEdit = { editingItem = item },
                                onSwipeDelete = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onDeleteTransaction(item.transaction.id) { deletedTx ->
                                        scope.launch {
                                            val result = snackbarHostState.showSnackbar(
                                                message = "Deleted ${deletedTx.merchant}",
                                                actionLabel = "Undo",
                                                duration = SnackbarDuration.Short
                                            )
                                            if (result == SnackbarResult.ActionPerformed) {
                                                onRestoreTransaction(deletedTx)
                                            }
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    liveEditingItem?.let { detail ->
        val acctLabel = detail.transaction.accountLast4?.let { uiState.accountTags[it] }
        TransactionDetailSheet(
            item = detail,
            categories = uiState.categories,
            accountLabel = acctLabel,
            privacyMode = uiState.privacyMode,
            splitDetails = uiState.expenseSplitDetails[detail.transaction.id],
            outstandingReimbursements = uiState.outstandingReimbursements,
            onSave = { updated ->
                onUpdateTransaction(updated)
                editingItem = null
            },
            onDelete = { id ->
                editingItem = null
                onDeleteTransaction(id) { deletedTx ->
                    scope.launch {
                        val res = snackbarHostState.showSnackbar(
                            message = "Deleted ${deletedTx.merchant}",
                            actionLabel = "Undo",
                            duration = SnackbarDuration.Short
                        )
                        if (res == SnackbarResult.ActionPerformed) {
                            onRestoreTransaction(deletedTx)
                        }
                    }
                }
            },
            onSaveExpenseSplit = onSaveExpenseSplit,
            onLinkReimbursementPayment = onLinkReimbursementPayment,
            allowSplitAndReimbursements = true,
            onDismiss = { editingItem = null }
        )
    }
}

@Composable
private fun DayGroupHeader(label: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, top = 14.dp, bottom = 6.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableTransactionItem(
    item: TransactionWithCategory,
    privacyMode: Boolean,
    onClick: () -> Unit,
    onSwipeEdit: () -> Unit,
    onSwipeDelete: () -> Unit
) {
    val trackerColors = LocalTrackerColors.current
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.EndToStart -> {
                    onSwipeDelete()
                    true
                }
                SwipeToDismissBoxValue.StartToEnd -> {
                    onSwipeEdit()
                    false
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {
            val dir = dismissState.dismissDirection
            val bgColor = when (dir) {
                SwipeToDismissBoxValue.EndToStart -> trackerColors.expense.copy(alpha = 0.22f)
                SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                SwipeToDismissBoxValue.Settled -> MaterialTheme.colorScheme.background
            }
            val align = if (dir == SwipeToDismissBoxValue.StartToEnd) {
                Alignment.CenterStart
            } else {
                Alignment.CenterEnd
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(18.dp))
                    .background(bgColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = align
            ) {
                if (dir == SwipeToDismissBoxValue.StartToEnd) {
                    Icon(
                        imageVector = CategoryIcons.Edit,
                        contentDescription = "Edit",
                        tint = MaterialTheme.colorScheme.primary
                    )
                } else if (dir == SwipeToDismissBoxValue.EndToStart) {
                    Icon(
                        imageVector = CategoryIcons.Delete,
                        contentDescription = "Delete",
                        tint = trackerColors.expense
                    )
                }
            }
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
        ) {
            TransactionRow(
                item = item,
                privacyMode = privacyMode,
                onClick = onClick
            )
        }
    }
}
