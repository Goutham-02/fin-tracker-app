package com.tracker.app

import android.content.Context
import com.tracker.app.data.backup.BackupExportManager
import com.tracker.app.data.backup.BackupPasswordStore
import com.tracker.app.data.local.TrackerDatabase
import com.tracker.app.data.preferences.UserPreferencesRepository
import com.tracker.app.data.repository.TransactionRepository
import com.tracker.app.domain.categorizer.AutoCategorizer
import com.tracker.app.domain.dedupe.TransactionCapturePipeline
import com.tracker.app.domain.dedupe.TransactionDeduplicator
import com.tracker.app.domain.insights.BudgetAlertEvaluator
import com.tracker.app.domain.sms.SmsHistoricalImporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: TrackerDatabase by lazy {
        TrackerDatabase.getInstance(appContext)
    }

    val preferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(
            context = appContext,
            onWidgetRelevantChange = { com.tracker.app.widget.WidgetUpdater.refreshAllAsync(appContext) }
        )
    }

    val transactionRepository: TransactionRepository by lazy {
        TransactionRepository(
            database = database,
            onDataChanged = { com.tracker.app.widget.WidgetUpdater.refreshAllAsync(appContext) }
        )
    }

    val autoCategorizer: AutoCategorizer by lazy {
        AutoCategorizer(
            ruleDao = database.ruleDao(),
            categoryDao = database.categoryDao(),
            transactionDao = database.transactionDao()
        )
    }

    val deduplicator: TransactionDeduplicator by lazy {
        TransactionDeduplicator(database)
    }

    val budgetAlertEvaluator: BudgetAlertEvaluator by lazy {
        BudgetAlertEvaluator(
            context = appContext,
            database = database,
            preferences = preferencesRepository
        )
    }

    val capturePipeline: TransactionCapturePipeline by lazy {
        TransactionCapturePipeline(
            context = appContext,
            repository = transactionRepository,
            autoCategorizer = autoCategorizer,
            deduplicator = deduplicator,
            preferences = preferencesRepository,
            budgetAlertEvaluator = budgetAlertEvaluator
        )
    }

    val smsHistoricalImporter: SmsHistoricalImporter by lazy {
        SmsHistoricalImporter(
            context = appContext,
            repository = transactionRepository,
            capturePipeline = capturePipeline,
            preferences = preferencesRepository
        )
    }

    val backupExportManager: BackupExportManager by lazy {
        BackupExportManager(database, preferencesRepository)
    }

    val backupPasswordStore: BackupPasswordStore by lazy { BackupPasswordStore() }

    val appUpdateManager: com.tracker.app.data.update.AppUpdateManager by lazy {
        com.tracker.app.data.update.AppUpdateManager(appContext)
    }

    val lastQuickReplyConfirmation = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    private val initScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        initScope.launch {
            transactionRepository.ensureSeeded()
        }
    }
}
