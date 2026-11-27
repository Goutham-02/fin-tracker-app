package com.tracker.app.ui.insights

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tracker.app.data.local.dao.MerchantSpendSummary
import com.tracker.app.data.local.entity.CategoryEntity
import com.tracker.app.domain.util.DateTimeUtils
import com.tracker.app.domain.util.IndianCurrencyFormatter
import com.tracker.app.ui.components.CategoryAvatar
import com.tracker.app.ui.components.CategoryIcons
import com.tracker.app.ui.components.EmptyState
import com.tracker.app.ui.theme.CardShape
import com.tracker.app.ui.theme.LocalTrackerColors
import com.tracker.app.ui.theme.PillShape
import com.tracker.app.ui.theme.TabularAmountStyle
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsightsScreen(
    uiState: InsightsUiState,
    onShiftMonth: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val trackerColors = LocalTrackerColors.current

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Insights", style = MaterialTheme.typography.headlineMedium) },
                actions = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onShiftMonth(-1) }) {
                            Icon(CategoryIcons.ChevronLeft, contentDescription = "Previous month")
                        }
                        Text(
                            text = DateTimeUtils.formatMonthChip(uiState.selectedMonth),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        IconButton(onClick = { onShiftMonth(1) }) {
                            Icon(CategoryIcons.ChevronRight, contentDescription = "Next month")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        if (!uiState.isLoading && uiState.totalSpentPaise <= 0L && uiState.categoryBreakdown.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                EmptyState(
                    icon = CategoryIcons.Insights,
                    message = "No spending data for ${DateTimeUtils.formatMonthChip(uiState.selectedMonth)}."
                )
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "donut_card") {
                Surface(
                    shape = CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Category breakdown",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                            uiState.monthDeltaPercent?.let { delta ->
                                DeltaChip(deltaPercent = delta)
                            }
                        }

                        DonutChartWithTotal(
                            items = uiState.categoryBreakdown,
                            totalPaise = uiState.totalSpentPaise,
                            privacyMode = uiState.privacyMode
                        )

                        if (uiState.totalIncomePaise > 0L) {
                            Text(
                                text = "Income: ${
                                    IndianCurrencyFormatter.format(
                                        uiState.totalIncomePaise,
                                        showDecimals = false,
                                        isMasked = uiState.privacyMode
                                    )
                                }",
                                style = MaterialTheme.typography.bodyMedium,
                                color = trackerColors.income
                            )
                        }
                    }
                }
            }

            if (uiState.categoryBreakdown.isNotEmpty()) {
                item(key = "categories_card") {
                    Surface(
                        shape = CardShape,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            uiState.categoryBreakdown.forEach { item ->
                                CategoryBreakdownRow(
                                    item = item,
                                    privacyMode = uiState.privacyMode
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.dailySpend.any { it.amountPaise > 0L }) {
                item(key = "daily_chart") {
                    Surface(
                        shape = CardShape,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = "Daily spend",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                            DailyBarChart(points = uiState.dailySpend)
                        }
                    }
                }
            }

            if (uiState.topMerchants.isNotEmpty()) {
                item(key = "top_merchants_header") {
                    Text(
                        text = "Top merchants",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
                items(
                    items = uiState.topMerchants,
                    key = { "merchant_${it.merchant}" }
                ) { merchant ->
                    TopMerchantRow(
                        merchant = merchant,
                        privacyMode = uiState.privacyMode
                    )
                }
            }

            if (uiState.recurringBills.isNotEmpty()) {
                item(key = "recurring_header") {
                    Text(
                        text = "Recurring & subscriptions",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
                items(
                    items = uiState.recurringBills,
                    key = { "rec_${it.merchant}" }
                ) { sub ->
                    Surface(
                        shape = CardShape,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sub.merchant,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    text = "Next expected: ${DateTimeUtils.formatDayHeader(sub.nextExpectedAtMs)} · ${sub.occurrences}x",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = IndianCurrencyFormatter.format(
                                    sub.estimatedAmountPaise,
                                    showDecimals = false,
                                    isMasked = uiState.privacyMode
                                ),
                                style = TabularAmountStyle.merge(
                                    MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DonutChartWithTotal(
    items: List<CategoryInsightItem>,
    totalPaise: Long,
    privacyMode: Boolean
) {
    val sweepFraction by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "donutSweep"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Box(
        modifier = Modifier.size(200.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 24.dp.toPx()
            val inset = strokeWidth / 2f
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            val topLeft = Offset(inset, inset)

            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth)
            )

            if (totalPaise > 0L && items.isNotEmpty()) {
                var startAngle = -90f
                val gapDegrees = if (items.size > 1) 2.5f else 0f
                items.forEach { item ->
                    val rawSweep = (item.summary.totalPaise.toFloat() / totalPaise.toFloat()) * 360f * sweepFraction
                    val sweep = (rawSweep - gapDegrees).coerceAtLeast(1f)
                    drawArc(
                        color = Color(item.summary.categoryColorHex),
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                    startAngle += rawSweep
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "Total spent",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = IndianCurrencyFormatter.format(
                    totalPaise,
                    showDecimals = false,
                    isMasked = privacyMode
                ),
                style = TabularAmountStyle.merge(
                    MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold)
                ),
                color = MaterialTheme.colorScheme.onBackground
            )
        }
    }
}

@Composable
private fun CategoryBreakdownRow(
    item: CategoryInsightItem,
    privacyMode: Boolean
) {
    val summary = item.summary
    val color = Color(summary.categoryColorHex)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryAvatar(
                category = CategoryEntity(
                    id = summary.categoryId ?: 0L,
                    name = summary.categoryName,
                    icon = summary.categoryIcon,
                    colorHex = summary.categoryColorHex
                ),
                merchantFallback = summary.categoryName,
                size = 38.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = summary.categoryName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.percentage.roundToInt()}% · ${summary.txCount} txns",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = IndianCurrencyFormatter.format(
                        summary.totalPaise,
                        showDecimals = false,
                        isMasked = privacyMode
                    ),
                    style = TabularAmountStyle.merge(
                        MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                )
                item.deltaPercentVsLastMonth?.let { delta ->
                    Spacer(modifier = Modifier.height(2.dp))
                    DeltaChip(deltaPercent = delta)
                }
            }
        }
        LinearProgressIndicator(
            progress = { (item.percentage / 100f).coerceIn(0f, 1f) },
            color = color,
            trackColor = color.copy(alpha = 0.16f),
            strokeCap = StrokeCap.Round,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
        )
    }
}

@Composable
private fun DeltaChip(deltaPercent: Int) {
    val trackerColors = LocalTrackerColors.current
    val isUp = deltaPercent > 0
    val color = if (isUp) trackerColors.expense else trackerColors.income
    val arrow = if (isUp) "↑" else "↓"
    Surface(
        shape = PillShape,
        color = color.copy(alpha = 0.16f)
    ) {
        Text(
            text = "$arrow${abs(deltaPercent)}%",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun DailyBarChart(points: List<DailySpendPoint>) {
    val barColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val maxVal = (points.maxOfOrNull { it.amountPaise } ?: 1L).coerceAtLeast(1L)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp)
        ) {
            val count = points.size.coerceAtLeast(1)
            val spacing = 3.dp.toPx()
            val barWidth = ((size.width - spacing * (count - 1)) / count).coerceAtLeast(2f)
            points.forEachIndexed { idx, pt ->
                val x = idx * (barWidth + spacing)
                val ratio = (pt.amountPaise.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                val barHeight = (size.height * ratio).coerceAtLeast(if (pt.amountPaise > 0) 4.dp.toPx() else 2.dp.toPx())
                drawRoundRect(
                    color = if (pt.amountPaise > 0) barColor else trackColor.copy(alpha = 0.4f),
                    topLeft = Offset(x, size.height - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("1", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("15", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${points.size}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TopMerchantRow(
    merchant: MerchantSpendSummary,
    privacyMode: Boolean
) {
    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = merchant.merchant.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = merchant.merchant,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${merchant.txCount} ${if (merchant.txCount == 1) "payment" else "payments"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = IndianCurrencyFormatter.format(
                    merchant.totalPaise,
                    showDecimals = false,
                    isMasked = privacyMode
                ),
                style = TabularAmountStyle.merge(
                    MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
            )
        }
    }
}
