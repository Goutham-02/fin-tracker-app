package com.tracker.app.ui.settings

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tracker.app.data.backup.BackupExportManager
import com.tracker.app.data.local.entity.AccountTagEntity
import com.tracker.app.data.local.entity.BudgetEntity
import com.tracker.app.data.local.entity.CategoryEntity
import com.tracker.app.data.preferences.ThemeMode
import com.tracker.app.data.preferences.UserPreferencesRepository
import com.tracker.app.data.preferences.UserSettings
import com.tracker.app.data.repository.TransactionRepository
import com.tracker.app.domain.sms.SmsHistoricalImporter
import com.tracker.app.domain.sms.SmsImportProgress
import com.tracker.app.domain.util.DateTimeUtils
import com.tracker.app.service.UpiNotificationListenerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: UserSettings = UserSettings(),
    val categories: List<CategoryEntity> = emptyList(),
    val budgets: List<BudgetEntity> = emptyList(),
    val accountTags: List<AccountTagEntity> = emptyList(),
    val smsImportProgress: SmsImportProgress? = null,
    val statusMessage: String? = null
)

class SettingsViewModel(
    private val repository: TransactionRepository,
    private val preferences: UserPreferencesRepository,
    private val smsImporter: SmsHistoricalImporter,
    private val backupManager: BackupExportManager
) : ViewModel() {

    private val importProgress = MutableStateFlow<SmsImportProgress?>(null)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val currentMonth = DateTimeUtils.currentYearMonth()

    val uiState: StateFlow<SettingsUiState> = combine(
        preferences.settings,
        repository.observeCategories(),
        repository.observeBudgetsForMonth(currentMonth),
        repository.observeAccountTags(),
        importProgress,
        statusMessage
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        SettingsUiState(
            settings = arr[0] as UserSettings,
            categories = arr[1] as List<CategoryEntity>,
            budgets = arr[2] as List<BudgetEntity>,
            accountTags = arr[3] as List<AccountTagEntity>,
            smsImportProgress = arr[4] as SmsImportProgress?,
            statusMessage = arr[5] as String?
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState()
    )

    fun setUserName(name: String) = viewModelScope.launch {
        preferences.setUserName(name)
        statusMessage.value = if (name.trim().isEmpty()) "Name cleared" else "Name updated"
    }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { preferences.setThemeMode(mode) }
    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch { preferences.setDynamicColor(enabled) }
    fun setPrivacyMode(enabled: Boolean) = viewModelScope.launch { preferences.setPrivacyMode(enabled) }
    fun setBiometricLock(enabled: Boolean) = viewModelScope.launch { preferences.setBiometricLockEnabled(enabled) }
    fun setPersistentNotification(enabled: Boolean) = viewModelScope.launch {
        preferences.setPersistentNotificationEnabled(enabled)
    }

    fun setReviewTime(hour: Int, minute: Int) = viewModelScope.launch {
        preferences.setNightlyReviewTime(hour, minute)
    }

    fun setWeeklySummary(enabled: Boolean) = viewModelScope.launch {
        preferences.setWeeklySummaryEnabled(enabled)
    }

    fun setCashWalletEnabled(enabled: Boolean) = viewModelScope.launch {
        preferences.setCashWalletEnabled(enabled)
    }

    fun saveBudget(categoryId: Long?, limitPaise: Long) = viewModelScope.launch {
        repository.saveBudget(DateTimeUtils.monthKey(currentMonth), categoryId, limitPaise)
        statusMessage.value = "Budget updated"
    }

    fun saveCategory(category: CategoryEntity) = viewModelScope.launch {
        repository.saveCategory(category)
    }

    fun deleteCategory(id: Long) = viewModelScope.launch {
        repository.deleteCategory(id)
    }

    fun addCustomBankSender(code: String) = viewModelScope.launch {
        preferences.addCustomBankSender(code)
    }

    fun removeCustomBankSender(code: String) = viewModelScope.launch {
        preferences.removeCustomBankSender(code)
    }

    fun saveAccountTag(last4: String, label: String) = viewModelScope.launch {
        repository.saveAccountTag(last4, label)
    }

    fun deleteAccountTag(last4: String) = viewModelScope.launch {
        repository.deleteAccountTag(last4)
    }

    fun runSmsImport() {
        viewModelScope.launch {
            smsImporter.importLast90Days().collect { progress ->
                importProgress.value = progress
                if (progress.isDone) {
                    statusMessage.value = "Imported ${progress.importedCount} SMS (${progress.unparsedCount} queued for review)"
                }
            }
        }
    }

    fun exportCsv(context: Context, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    backupManager.exportCsv(out)
                } ?: 0
            }.onSuccess { count ->
                statusMessage.value = "Exported $count transactions to CSV"
            }.onFailure { err ->
                statusMessage.value = "CSV export failed: ${err.message}"
            }
        }
    }

    fun exportBackupJson(context: Context, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    backupManager.exportJsonBackup(out)
                } ?: 0
            }.onSuccess { count ->
                statusMessage.value = "Backup saved ($count transactions)"
            }.onFailure { err ->
                statusMessage.value = "Backup failed: ${err.message}"
            }
        }
    }

    fun restoreBackupJson(context: Context, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    backupManager.restoreJsonBackup(input)
                }
            }.onSuccess { summary ->
                if (summary != null) {
                    statusMessage.value = "Restored ${summary.transactionsCount} transactions"
                    com.tracker.app.widget.WidgetUpdater.refreshAllAsync(context)
                }
            }.onFailure { err ->
                statusMessage.value = "Restore failed: ${err.message}"
            }
        }
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    companion object {
        fun isNotificationListenerEnabled(context: Context): Boolean {
            val enabledPackages = NotificationManagerCompat.getEnabledListenerPackages(context)
            return context.packageName in enabledPackages
        }

        fun isBatteryOptimizationIgnored(context: Context): Boolean {
            val pm = context.getSystemService(PowerManager::class.java) ?: return true
            return pm.isIgnoringBatteryOptimizations(context.packageName)
        }

        fun openNotificationListenerSettings(context: Context) {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) {
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            } else {
                Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }

        fun openAppDetailsSettings(context: Context) {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }

        fun openBatteryOptimizationRequest(context: Context) {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
                .onFailure { openAppDetailsSettings(context) }
        }
    }

    class Factory(
        private val repository: TransactionRepository,
        private val preferences: UserPreferencesRepository,
        private val smsImporter: SmsHistoricalImporter,
        private val backupManager: BackupExportManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(repository, preferences, smsImporter, backupManager) as T
        }
    }
}
