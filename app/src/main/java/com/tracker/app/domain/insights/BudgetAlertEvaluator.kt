package com.tracker.app.domain.insights

import android.content.Context
import com.tracker.app.data.local.TrackerDatabase
import com.tracker.app.data.local.entity.TransactionEntity
import com.tracker.app.data.local.entity.TransactionType
import com.tracker.app.data.preferences.UserPreferencesRepository
import com.tracker.app.domain.util.DateTimeUtils
import com.tracker.app.domain.util.IndianCurrencyFormatter
import com.tracker.app.notification.NotificationHelper

class BudgetAlertEvaluator(
    private val context: Context,
    private val database: TrackerDatabase,
    private val preferences: UserPreferencesRepository
) {
    suspend fun evaluateAfterSave(savedTx: TransactionEntity) {
        if (savedTx.type != TransactionType.EXPENSE) return

        val currentMonth = DateTimeUtils.currentYearMonth()
        val monthKey = DateTimeUtils.monthKey(currentMonth)
        val (startMs, endMs) = DateTimeUtils.monthBoundsMillis(currentMonth)
        val settings = preferences.getSettingsOnce()

        // Overall monthly budget check
        val overallBudget = database.budgetDao().getOverallBudgetOnce(monthKey)
        if (overallBudget != null && overallBudget.limitPaise > 0L) {
            val spent = database.transactionDao().getNetSpentBetweenOnce(startMs, endMs)
            checkThreshold(
                keyPrefix = "overall_$monthKey",
                label = "Monthly budget",
                spentPaise = spent,
                limitPaise = overallBudget.limitPaise,
                privacyMode = settings.privacyMode
            )
        }

        // Category budget check
        val catId = savedTx.categoryId ?: return
        val catBudget = database.budgetDao().getCategoryBudgetOnce(monthKey, catId)
        if (catBudget != null && catBudget.limitPaise > 0L) {
            val catSpent = database.transactionDao().getCategorySpentOnce(catId, startMs, endMs)
            val catName = database.categoryDao().getById(catId)?.name ?: "Category"
            checkThreshold(
                keyPrefix = "cat_${catId}_$monthKey",
                label = "$catName budget",
                spentPaise = catSpent,
                limitPaise = catBudget.limitPaise,
                privacyMode = settings.privacyMode
            )
        }
    }

    private suspend fun checkThreshold(
        keyPrefix: String,
        label: String,
        spentPaise: Long,
        limitPaise: Long,
        privacyMode: Boolean
    ) {
        val ratio = spentPaise.toDouble() / limitPaise.toDouble()
        val spentStr = IndianCurrencyFormatter.format(spentPaise, showDecimals = false, isMasked = privacyMode)
        val limitStr = IndianCurrencyFormatter.format(limitPaise, showDecimals = false, isMasked = privacyMode)

        if (ratio >= 1.0) {
            val key100 = "${keyPrefix}_100"
            if (!preferences.hasSentBudgetAlert(key100)) {
                preferences.markBudgetAlertSent(key100)
                NotificationHelper.postAlertNotification(
                    context = context,
                    notifId = key100.hashCode(),
                    title = "$label reached (100%)",
                    body = "$spentStr of $limitStr spent this month"
                )
            }
        } else if (ratio >= 0.8) {
            val key80 = "${keyPrefix}_80"
            if (!preferences.hasSentBudgetAlert(key80)) {
                preferences.markBudgetAlertSent(key80)
                NotificationHelper.postAlertNotification(
                    context = context,
                    notifId = key80.hashCode(),
                    title = "80% of $label used",
                    body = "$spentStr of $limitStr spent this month"
                )
            }
        }
    }
}
