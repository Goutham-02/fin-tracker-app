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
import com.tracker.app.data.backup.BackupPasswordStore
import com.tracker.app.data.backup.RestoreSummary
import com.tracker.app.data.update.AppUpdateManager
import com.tracker.app.data.update.UpdateCheckResult
import com.tracker.app.data.update.UpdateInstallResult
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

data class AvailableUpdateUi(
    val version: String,
    val releaseNotes: String,
    val apkUrl: String,
    val fileName: String,
    val sizeBytes: Long,
    val isDownloading: Boolean = false,
    val progressPercent: Int? = null
)

data class SettingsUiState(
    val settings: UserSettings = UserSettings(),
    val categories: List<CategoryEntity> = emptyList(),
    val budgets: List<BudgetEntity> = emptyList(),
    val accountTags: List<AccountTagEntity> = emptyList(),
    val smsImportProgress: SmsImportProgress? = null,
    val statusMessage: String? = null,
    val isCheckingForUpdate: Boolean = false,
    val availableUpdate: AvailableUpdateUi? = null,
    val encryptedRestorePreview: RestoreSummary? = null
)

class SettingsViewModel(
    private val repository: TransactionRepository,
    private val preferences: UserPreferencesRepository,
    private val smsImporter: SmsHistoricalImporter,
    private val backupManager: BackupExportManager,
    private val updateManager: AppUpdateManager? = null
) : ViewModel() {

    private val importProgress = MutableStateFlow<SmsImportProgress?>(null)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val isCheckingForUpdate = MutableStateFlow(false)
    private val availableUpdate = MutableStateFlow<AvailableUpdateUi?>(null)
    private val encryptedRestorePreview = MutableStateFlow<RestoreSummary?>(null)
    private var pendingEncryptedRestore: Pair<Uri, CharArray>? = null
    private val currentMonth = DateTimeUtils.currentYearMonth()

    private val updateUiFlow = combine(isCheckingForUpdate, availableUpdate) { checking, update ->
        checking to update
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        preferences.settings,
        repository.observeCategories(),
        repository.observeBudgetsForMonth(currentMonth),
        repository.observeAccountTags(),
        importProgress,
        statusMessage,
        updateUiFlow,
        encryptedRestorePreview
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        val updatePair = arr[6] as Pair<Boolean, AvailableUpdateUi?>
        @Suppress("UNCHECKED_CAST")
        SettingsUiState(
            settings = arr[0] as UserSettings,
            categories = arr[1] as List<CategoryEntity>,
            budgets = arr[2] as List<BudgetEntity>,
            accountTags = arr[3] as List<AccountTagEntity>,
            smsImportProgress = arr[4] as SmsImportProgress?,
            statusMessage = arr[5] as String?,
            isCheckingForUpdate = updatePair.first,
            availableUpdate = updatePair.second,
            encryptedRestorePreview = arr[7] as RestoreSummary?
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

    fun setMonthlySummary(enabled: Boolean) = viewModelScope.launch {
        preferences.setMonthlySummaryEnabled(enabled)
    }

    fun setSummaryIncome(enabled: Boolean) = viewModelScope.launch {
        preferences.setSummaryIncomeEnabled(enabled)
    }

    fun setSummaryCategoryChanges(enabled: Boolean) = viewModelScope.launch {
        preferences.setSummaryCategoryChangesEnabled(enabled)
    }

    fun setSummaryUpcomingBills(enabled: Boolean) = viewModelScope.launch {
        preferences.setSummaryUpcomingBillsEnabled(enabled)
    }

    fun setSummaryReviewCounts(enabled: Boolean) = viewModelScope.launch {
        preferences.setSummaryReviewCountsEnabled(enabled)
    }

    fun setAutomaticBackupEnabled(enabled: Boolean) = viewModelScope.launch {
        val settings = preferences.getSettingsOnce()
        if (enabled && (settings.backupFolderUri.isNullOrBlank() ||
                settings.backupPasswordCiphertext.isNullOrBlank())
        ) {
            statusMessage.value = "Choose a backup folder and set a password first"
            return@launch
        }
        preferences.setAutomaticBackupEnabled(enabled)
    }

    fun setBackupFolder(uri: String) = viewModelScope.launch {
        preferences.setBackupFolder(uri)
        statusMessage.value = "Automatic backup folder updated"
    }

    fun reportBackupSetupError(message: String) = viewModelScope.launch {
        preferences.reportBackupFailure(message)
        statusMessage.value = message
    }

    fun setBackupPassword(password: String) = viewModelScope.launch {
        if (password.length < 8) {
            statusMessage.value = "Backup password must be at least 8 characters"
            return@launch
        }
        val passwordChars = password.toCharArray()
        runCatching {
            BackupPasswordStore().encrypt(passwordChars)
        }.onSuccess { encrypted ->
            preferences.setBackupPasswordCiphertext(encrypted)
            statusMessage.value = "Backup password saved securely on this device"
        }.onFailure { error ->
            statusMessage.value = "Could not protect the backup password: ${error.message}"
        }.also {
            passwordChars.fill('\u0000')
        }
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
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        backupManager.exportCsv(out)
                    } ?: 0
                }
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
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        backupManager.exportJsonBackup(out)
                    } ?: 0
                }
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
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        backupManager.restoreJsonBackup(input)
                    }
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

    fun previewEncryptedBackup(context: Context, uri: Uri, password: String) {
        val passwordChars = password.toCharArray()
        viewModelScope.launch {
            runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        backupManager.previewEncryptedBackup(input, passwordChars)
                    } ?: throw IllegalStateException("Could not open the selected backup")
                }
            }.onSuccess { summary ->
                pendingEncryptedRestore?.second?.fill('\u0000')
                pendingEncryptedRestore = uri to passwordChars
                encryptedRestorePreview.value = summary
            }.onFailure { error ->
                passwordChars.fill('\u0000')
                statusMessage.value = "Backup preview failed: ${error.message}"
            }
        }
    }

    fun confirmEncryptedBackupRestore(context: Context) {
        val pending = pendingEncryptedRestore ?: return
        pendingEncryptedRestore = null
        encryptedRestorePreview.value = null
        viewModelScope.launch {
            try {
                runCatching {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        context.contentResolver.openInputStream(pending.first)?.use { input ->
                            backupManager.restoreEncryptedBackup(input, pending.second)
                        } ?: throw IllegalStateException("Could not reopen the selected backup")
                    }
                }.onSuccess { summary ->
                    statusMessage.value = "Restored ${summary.transactionsCount} transactions"
                    com.tracker.app.widget.WidgetUpdater.refreshAllAsync(context)
                }.onFailure { error ->
                    statusMessage.value = "Restore failed: ${error.message}"
                }
            } finally {
                pending.second.fill('\u0000')
            }
        }
    }

    fun dismissEncryptedBackupPreview() {
        pendingEncryptedRestore?.second?.fill('\u0000')
        pendingEncryptedRestore = null
        encryptedRestorePreview.value = null
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    fun checkForUpdates() {
        val mgr = updateManager ?: return
        if (isCheckingForUpdate.value) return
        viewModelScope.launch {
            isCheckingForUpdate.value = true
            when (val res = mgr.checkForUpdates()) {
                is UpdateCheckResult.UpToDate -> {
                    statusMessage.value = "You're on the latest version (v${res.currentVersion})"
                }
                is UpdateCheckResult.UpdateAvailable -> {
                    availableUpdate.value = AvailableUpdateUi(
                        version = res.version,
                        releaseNotes = res.releaseNotes,
                        apkUrl = res.apkUrl,
                        fileName = res.fileName,
                        sizeBytes = res.sizeBytes
                    )
                }
                is UpdateCheckResult.Error -> {
                    statusMessage.value = res.message
                }
            }
            isCheckingForUpdate.value = false
        }
    }

    fun downloadAndInstallUpdate() {
        val mgr = updateManager ?: return
        val current = availableUpdate.value ?: return
        if (current.isDownloading) return
        viewModelScope.launch {
            availableUpdate.value = current.copy(isDownloading = true, progressPercent = 0)
            val result = mgr.downloadAndInstall(
                apkUrl = current.apkUrl,
                fileName = current.fileName,
                onProgress = { pct ->
                    availableUpdate.value = availableUpdate.value?.copy(
                        isDownloading = true,
                        progressPercent = pct
                    )
                }
            )
            when (result) {
                is UpdateInstallResult.InstallerLaunched -> {
                    availableUpdate.value = null
                }
                is UpdateInstallResult.PermissionRequired -> {
                    availableUpdate.value = current.copy(isDownloading = false, progressPercent = null)
                    statusMessage.value = "Allow \"Install unknown apps\" for Tracker, then tap Download & Install again"
                }
                is UpdateInstallResult.Error -> {
                    availableUpdate.value = current.copy(isDownloading = false, progressPercent = null)
                    statusMessage.value = result.message
                }
            }
        }
    }

    fun dismissUpdateDialog() {
        if (availableUpdate.value?.isDownloading == true) return
        availableUpdate.value = null
    }

    override fun onCleared() {
        pendingEncryptedRestore?.second?.fill('\u0000')
        pendingEncryptedRestore = null
        super.onCleared()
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
        private val backupManager: BackupExportManager,
        private val updateManager: AppUpdateManager? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(repository, preferences, smsImporter, backupManager, updateManager) as T
        }
    }
}
