package com.tracker.app.ui.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tracker.app.data.local.dao.CategorySpendSummary
import com.tracker.app.data.local.dao.TransactionWithCategory
import com.tracker.app.data.local.entity.CategoryEntity
import com.tracker.app.data.local.entity.TransactionEntity
import com.tracker.app.data.local.entity.TransactionSource
import com.tracker.app.domain.util.DateTimeUtils
import com.tracker.app.domain.util.IndianCurrencyFormatter
import com.tracker.app.ui.add.AddTransactionContent
import com.tracker.app.ui.add.InlinePreview
import com.tracker.app.ui.add.parseInlineQuickPreview
import com.tracker.app.ui.add.quickSuggestCategories
import com.tracker.app.ui.components.CategoryAvatar
import com.tracker.app.ui.components.CategoryIcons
import com.tracker.app.ui.components.EmptyState
import com.tracker.app.ui.components.SkeletonTransactionList
import com.tracker.app.ui.components.TransactionDetailSheet
import com.tracker.app.ui.components.TransactionRow
import com.tracker.app.ui.theme.CardShape
import com.tracker.app.ui.theme.HeroAmountTextStyle
import com.tracker.app.ui.theme.LocalTrackerColors
import com.tracker.app.ui.theme.PillShape
import com.tracker.app.ui.theme.SheetTopShape
import kotlinx.coroutines.launch
import java.time.YearMonth

@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onSelectMonth: (YearMonth) -> Unit,
    onTogglePrivacy: () -> Unit,
    onNavigateToInsights: () -> Unit,
    onNavigateToActivity: (Long?) -> Unit,
    onNavigateToReview: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onSaveNewTransaction: (TransactionEntity, onSaved: (Long) -> Unit) -> Unit,
    onUpdateTransaction: (TransactionEntity) -> Unit,
    onDeleteTransaction: (Long, onDeleted: (TransactionEntity) -> Unit) -> Unit,
    onRestoreTransaction: (TransactionEntity) -> Unit,
    suggestCategories: (String) -> List<CategoryEntity> = { q -> quickSuggestCategories(q, uiState.categories) },
    parseOneLinerPreview: (String) -> InlinePreview? = ::parseInlineQuickPreview,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    var showAddSheet by remember { mutableStateOf(false) }
    var selectedDetailItem by remember { mutableStateOf<TransactionWithCategory?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddSheet = true },
                shape = PillShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(CategoryIcons.Add, contentDescription = null) },
                text = { Text("Add", fontWeight = FontWeight.SemiBold) }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 88.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "header") {
                HomeTopBar(
                    userName = uiState.userName,
                    selectedMonth = uiState.selectedMonth,
                    onSelectMonth = onSelectMonth,
                    onOpenSettings = onNavigateToSettings
                )
            }

            item(key = "hero") {
                HeroSpendCard(
                    monthSpentPaise = uiState.monthSpentPaise,
                    todaySpentPaise = uiState.todaySpentPaise,
                    budgetLimitPaise = uiState.budgetLimitPaise,
                    privacyMode = uiState.privacyMode,
                    onTogglePrivacy = onTogglePrivacy,
                    onClickCard = onNavigateToInsights
                )
            }

            if (uiState.topCategories.isNotEmpty()) {
                item(key = "category_shortcuts") {
                    CategoryShortcutsRow(
                        categories = uiState.topCategories,
                        privacyMode = uiState.privacyMode,
                        onCategoryClick = { catId -> onNavigateToActivity(catId) }
                    )
                }
            }

            if (uiState.cashWalletEnabled && uiState.cashWalletBalancePaise > 0L) {
                item(key = "cash_wallet") {
                    Surface(
                        shape = CardShape,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Cash wallet (from ATM)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = IndianCurrencyFormatter.format(
                                    uiState.cashWalletBalancePaise,
                                    showDecimals = false,
                                    isMasked = uiState.privacyMode
                                ),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }
            }

            if (uiState.pendingReviewCount > 0) {
                item(key = "review_banner") {
                    NeedsCategoryBanner(
                        pendingCount = uiState.pendingReviewCount,
                        onReviewClick = onNavigateToReview
                    )
                }
            }

            item(key = "recent_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Recent activity",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    TextButton(onClick = { onNavigateToActivity(null) }) {
                        Text("See all")
                    }
                }
            }

            if (uiState.isLoading) {
                item(key = "skeleton") {
                    SkeletonTransactionList(count = 5)
                }
            } else if (uiState.recentTransactions.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        icon = CategoryIcons.ReceiptLong,
                        message = "No activity yet this month. Tap + Add to log in under 3 seconds."
                    )
                }
            } else {
                items(
                    items = uiState.recentTransactions,
                    key = { it.transaction.id }
                ) { item ->
                    TransactionRow(
                        item = item,
                        privacyMode = uiState.privacyMode,
                        onClick = { selectedDetailItem = item }
                    )
                }
            }
        }
    }

    if (showAddSheet) {
        AddSheetModal(
            categories = uiState.categories,
            suggestCategories = suggestCategories,
            parseOneLinerPreview = parseOneLinerPreview,
            onDismiss = { showAddSheet = false },
            onSave = { draft ->
                val entity = TransactionEntity(
                    amountPaise = draft.amountPaise,
                    type = draft.type,
                    note = draft.note,
                    merchant = draft.merchant,
                    categoryId = draft.categoryId,
                    timestamp = draft.timestamp,
                    source = TransactionSource.MANUAL,
                    confidence = if (draft.categoryId != null) 1f else 0f
                )
                onSaveNewTransaction(entity) { insertedId ->
                    showAddSheet = false
                    scope.launch {
                        val amtText = IndianCurrencyFormatter.format(
                            draft.amountPaise,
                            showDecimals = draft.amountPaise % 100L != 0L,
                            isMasked = uiState.privacyMode
                        )
                        val result = snackbarHostState.showSnackbar(
                            message = "Saved $amtText · ${draft.merchant}",
                            actionLabel = if (insertedId > 0L) "Undo" else null,
                            duration = SnackbarDuration.Short
                        )
                        if (insertedId > 0L && result == SnackbarResult.ActionPerformed) {
                            onDeleteTransaction(insertedId) {}
                        }
                    }
                }
            }
        )
    }

    selectedDetailItem?.let { detailItem ->
        val acctLabel = detailItem.transaction.accountLast4?.let { uiState.accountTags[it] }
        TransactionDetailSheet(
            item = detailItem,
            categories = uiState.categories,
            accountLabel = acctLabel,
            privacyMode = uiState.privacyMode,
            onSave = { updated ->
                onUpdateTransaction(updated)
                selectedDetailItem = null
            },
            onDelete = { id ->
                selectedDetailItem = null
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onDeleteTransaction(id) { deletedTx ->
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
            },
            onDismiss = { selectedDetailItem = null }
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun AddSheetModal(
    categories: List<CategoryEntity>,
    suggestCategories: (String) -> List<CategoryEntity>,
    parseOneLinerPreview: (String) -> InlinePreview?,
    onDismiss: () -> Unit,
    onSave: (com.tracker.app.ui.add.AddTransactionDraft) -> Unit
) {
    val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var noteQuery by remember { mutableStateOf("") }
    val suggestions = remember(noteQuery, categories) { suggestCategories(noteQuery) }

    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = SheetTopShape,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        AddTransactionContent(
            categories = categories,
            suggestedCategories = suggestions,
            onNoteChanged = { noteQuery = it },
            onExtractInlineAmountAndDate = parseOneLinerPreview,
            onSave = onSave
        )
    }
}

@Composable
private fun HomeTopBar(
    userName: String,
    selectedMonth: YearMonth,
    onSelectMonth: (YearMonth) -> Unit,
    onOpenSettings: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val months = remember {
        val current = DateTimeUtils.currentYearMonth()
        (0L..11L).map { current.minusMonths(it) }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = DateTimeUtils.greeting(userName),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Box {
                Surface(
                    shape = PillShape,
                    color = MaterialTheme.colorScheme.surface,
                    onClick = { menuExpanded = true },
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = DateTimeUtils.formatMonthChip(selectedMonth),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Icon(
                            imageVector = CategoryIcons.ChevronDown,
                            contentDescription = "Select month",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    months.forEach { month ->
                        DropdownMenuItem(
                            text = { Text(DateTimeUtils.formatMonthChip(month)) },
                            onClick = {
                                onSelectMonth(month)
                                menuExpanded = false
                            }
                        )
                    }
                }
            }
        }

        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = CategoryIcons.Settings,
                contentDescription = "Settings",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun HeroSpendCard(
    monthSpentPaise: Long,
    todaySpentPaise: Long,
    budgetLimitPaise: Long?,
    privacyMode: Boolean,
    onTogglePrivacy: () -> Unit,
    onClickCard: () -> Unit
) {
    val trackerColors = LocalTrackerColors.current
    val animatedRupees by animateIntAsState(
        targetValue = (monthSpentPaise / 100L).toInt().coerceAtLeast(0),
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "heroCountUp"
    )
    val displayPaise = if (animatedRupees.toLong() == monthSpentPaise / 100L) {
        monthSpentPaise
    } else {
        animatedRupees * 100L
    }

    val progress = if (budgetLimitPaise != null && budgetLimitPaise > 0L) {
        (monthSpentPaise.toFloat() / budgetLimitPaise.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val progressColor = when {
        budgetLimitPaise == null || budgetLimitPaise <= 0L -> MaterialTheme.colorScheme.primary
        monthSpentPaise >= budgetLimitPaise -> trackerColors.expense
        monthSpentPaise >= (budgetLimitPaise * 0.8f) -> trackerColors.warning
        else -> MaterialTheme.colorScheme.primary
    }

    val cardBrush = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.surface,
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
        )
    )

    Surface(
        shape = CardShape,
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(cardBrush)
            .clickable(onClick = onClickCard)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Spent this month",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                IconButton(
                    onClick = onTogglePrivacy,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = if (privacyMode) CategoryIcons.VisibilityOff else CategoryIcons.Visibility,
                        contentDescription = if (privacyMode) "Show amounts" else "Hide amounts",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Text(
                text = IndianCurrencyFormatter.format(
                    amountPaise = displayPaise,
                    showDecimals = displayPaise % 100L != 0L,
                    isMasked = privacyMode
                ),
                style = HeroAmountTextStyle,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                modifier = Modifier.clickable(onClick = onTogglePrivacy)
            )

            if (budgetLimitPaise != null && budgetLimitPaise > 0L) {
                LinearProgressIndicator(
                    progress = { progress },
                    color = progressColor,
                    trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                )
            }

            val todayFormatted = IndianCurrencyFormatter.format(
                amountPaise = todaySpentPaise,
                showDecimals = false,
                isMasked = privacyMode
            )
            val subtitle = if (budgetLimitPaise != null && budgetLimitPaise > 0L) {
                val left = (budgetLimitPaise - monthSpentPaise).coerceAtLeast(0L)
                val leftFormatted = IndianCurrencyFormatter.format(
                    amountPaise = left,
                    showDecimals = false,
                    isMasked = privacyMode
                )
                if (monthSpentPaise > budgetLimitPaise) {
                    val overFormatted = IndianCurrencyFormatter.format(
                        amountPaise = monthSpentPaise - budgetLimitPaise,
                        showDecimals = false,
                        isMasked = privacyMode
                    )
                    "$todayFormatted today · $overFormatted over budget"
                } else {
                    "$todayFormatted today · $leftFormatted left of budget"
                }
            } else {
                "$todayFormatted today · Tap for insights"
            }

            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CategoryShortcutsRow(
    categories: List<CategorySpendSummary>,
    privacyMode: Boolean,
    onCategoryClick: (Long?) -> Unit
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(horizontal = 4.dp)
    ) {
        items(categories, key = { it.categoryId ?: -1L }) { cat ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(68.dp)
                    .clip(CardShape)
                    .clickable { onCategoryClick(cat.categoryId) }
                    .padding(vertical = 6.dp)
            ) {
                CategoryAvatar(
                    category = CategoryEntity(
                        id = cat.categoryId ?: 0L,
                        name = cat.categoryName,
                        icon = cat.categoryIcon,
                        colorHex = cat.categoryColorHex
                    ),
                    merchantFallback = cat.categoryName,
                    size = 52.dp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = cat.categoryName.substringBefore(" "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = IndianCurrencyFormatter.formatCompact(cat.totalPaise, isMasked = privacyMode),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun NeedsCategoryBanner(
    pendingCount: Int,
    onReviewClick: () -> Unit
) {
    val trackerColors = LocalTrackerColors.current
    Surface(
        shape = CardShape,
        color = trackerColors.warning.copy(alpha = 0.14f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Needs a category",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "$pendingCount ${if (pendingCount == 1) "item" else "items"} waiting",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Button(
                onClick = onReviewClick,
                shape = PillShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = trackerColors.warning,
                    contentColor = Color(0xFF1F1F1F)
                ),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)
            ) {
                Text("Review", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
