package com.tracker.app.ui.add

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tracker.app.TrackerApplication
import com.tracker.app.data.local.entity.CategoryEntity
import com.tracker.app.data.local.entity.TransactionEntity
import com.tracker.app.data.local.entity.TransactionSource
import com.tracker.app.data.preferences.UserSettings
import com.tracker.app.domain.util.IndianCurrencyFormatter
import com.tracker.app.ui.theme.SheetTopShape
import com.tracker.app.ui.theme.TrackerTheme
import kotlinx.coroutines.launch

class QuickAddActivity : ComponentActivity() {

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as TrackerApplication).container

        setContent {
            val settings by container.preferencesRepository.settings
                .collectAsState(initial = UserSettings())
            val categories by container.transactionRepository.observeCategories()
                .collectAsState(initial = emptyList())
            val rules by container.transactionRepository.observeRules()
                .collectAsState(initial = emptyList())
            var noteQuery by remember { mutableStateOf("") }
            val scope = rememberCoroutineScope()
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

            TrackerTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor
            ) {
                ModalBottomSheet(
                    onDismissRequest = { finish() },
                    sheetState = sheetState,
                    shape = SheetTopShape,
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val suggestions = remember(noteQuery, categories, rules) {
                        container.autoCategorizer.suggestTop3(
                            text = noteQuery,
                            type = com.tracker.app.data.local.entity.TransactionType.EXPENSE,
                            categories = categories,
                            rules = rules
                        )
                    }
                    AddTransactionContent(
                        categories = categories,
                        suggestedCategories = suggestions,
                        onNoteChanged = { noteQuery = it },
                        onExtractInlineAmountAndDate = { parseInlineQuickPreview(it) },
                        onSave = { draft ->
                            scope.launch {
                                container.capturePipeline.ingest(
                                    amountPaise = draft.amountPaise,
                                    type = draft.type,
                                    merchant = draft.merchant,
                                    note = draft.note,
                                    timestampMs = draft.timestamp,
                                    source = TransactionSource.MANUAL,
                                    explicitCategoryId = draft.categoryId,
                                    postCaptureNotification = false
                                )
                                val formatted = IndianCurrencyFormatter.format(
                                    draft.amountPaise,
                                    showDecimals = draft.amountPaise % 100L != 0L
                                )
                                Toast.makeText(
                                    this@QuickAddActivity,
                                    "Saved $formatted · ${draft.merchant}",
                                    Toast.LENGTH_SHORT
                                ).show()
                                finish()
                            }
                        }
                    )
                }
            }
        }
    }
}

/**
 * Lightweight inline preview helper used in Phase 1; replaced by OneLinerParser in Phase 2.
 */
fun parseInlineQuickPreview(raw: String): InlinePreview? {
    val parsed = com.tracker.app.domain.parser.OneLinerParser.parse(raw) ?: return null
    return InlinePreview(
        amountPaise = parsed.amountPaise,
        cleanText = parsed.text,
        timestamp = parsed.timestampMs
    )
}

fun quickSuggestCategories(query: String, categories: List<CategoryEntity>): List<CategoryEntity> {
    if (categories.isEmpty()) return emptyList()
    val q = query.lowercase()
    val matched = categories.filter { cat ->
        val n = cat.name.lowercase()
        q.isNotBlank() && (n.contains(q) || q.split(" ").any { token -> token.length >= 3 && n.contains(token) })
    }
    return if (matched.isNotEmpty()) matched.take(3) else categories.take(3)
}
