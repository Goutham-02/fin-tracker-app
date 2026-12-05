package com.tracker.app.ui.settings

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.tracker.app.BuildConfig
import com.tracker.app.data.local.entity.CategoryEntity
import com.tracker.app.data.preferences.ThemeMode
import com.tracker.app.domain.util.DateTimeUtils
import com.tracker.app.domain.util.IndianCurrencyFormatter
import com.tracker.app.ui.components.CategoryAvatar
import com.tracker.app.ui.components.CategoryIcons
import com.tracker.app.ui.theme.CardShape
import com.tracker.app.ui.theme.PillShape
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onSetUserName: (String) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    onSetPrivacyMode: (Boolean) -> Unit,
    onSetBiometricLock: (Boolean) -> Unit,
    onSetPersistentNotification: (Boolean) -> Unit,
    onSetReviewTime: (Int, Int) -> Unit,
    onSetWeeklySummary: (Boolean) -> Unit,
    onSetMonthlySummary: (Boolean) -> Unit,
    onSetSummaryIncome: (Boolean) -> Unit,
    onSetSummaryCategoryChanges: (Boolean) -> Unit,
    onSetSummaryUpcomingBills: (Boolean) -> Unit,
    onSetSummaryReviewCounts: (Boolean) -> Unit,
    onSetCashWalletEnabled: (Boolean) -> Unit,
    onSetAutomaticBackupEnabled: (Boolean) -> Unit,
    onSetBackupFolder: (String) -> Unit,
    onSetBackupPassword: (String) -> Unit,
    onBackupSetupError: (String) -> Unit,
    onPreviewEncryptedBackup: (android.net.Uri, String) -> Unit,
    onConfirmEncryptedBackupRestore: () -> Unit,
    onDismissEncryptedBackupPreview: () -> Unit,
    onSaveBudget: (Long?, Long) -> Unit,
    onSaveCategory: (CategoryEntity) -> Unit,
    onDeleteCategory: (Long) -> Unit,
    onAddBankSender: (String) -> Unit,
    onRemoveBankSender: (String) -> Unit,
    onSaveAccountTag: (String, String) -> Unit,
    onDeleteAccountTag: (String) -> Unit,
    onRunSmsImport: () -> Unit,
    onExportCsv: (android.net.Uri) -> Unit,
    onExportBackupJson: (android.net.Uri) -> Unit,
    onRestoreBackupJson: (android.net.Uri) -> Unit,
    onOpenOnboarding: () -> Unit,
    onClearStatus: () -> Unit,
    onCheckForUpdates: () -> Unit = {},
    onDownloadAndInstallUpdate: () -> Unit = {},
    onDismissUpdateDialog: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        onClearStatus()
    }

    val smsPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants[Manifest.permission.READ_SMS] == true) {
            onRunSmsImport()
        }
    }

    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri -> uri?.let(onExportCsv) }

    val jsonExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(onExportBackupJson) }

    val jsonRestoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onRestoreBackupJson) }

    var encryptedBackupUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var showEncryptedBackupPasswordDialog by remember { mutableStateOf(false) }
    val encryptedRestoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        encryptedBackupUri = uri
        if (uri != null) showEncryptedBackupPasswordDialog = true
    }

    val backupFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                onSetBackupFolder(uri.toString())
            } catch (error: SecurityException) {
                onBackupSetupError("Folder access could not be saved: ${error.message}")
            }
        }
    }

    var showNameDialog by remember { mutableStateOf(false) }
    var showBackupPasswordDialog by remember { mutableStateOf(false) }
    var showBudgetDialog by remember { mutableStateOf(false) }
    var showCategoriesDialog by remember { mutableStateOf(false) }
    var showSendersDialog by remember { mutableStateOf(false) }
    var showAccountTagsDialog by remember { mutableStateOf(false) }

    val overallBudget = uiState.budgets.firstOrNull { it.categoryId == null }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Settings", style = MaterialTheme.typography.headlineMedium) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "sec_profile") {
                SettingsGroupCard(title = "Profile") {
                    SettingsActionRow(
                        title = "Your name",
                        subtitle = uiState.settings.userName.ifBlank { "Tap to set your name for greetings" },
                        onClick = { showNameDialog = true }
                    )
                }
            }

            item(key = "sec_budgets_cats") {
                SettingsGroupCard(title = "Budgets & Categories") {
                    SettingsActionRow(
                        title = "Monthly budgets",
                        subtitle = if (overallBudget != null) {
                            "Overall: ${IndianCurrencyFormatter.format(overallBudget.limitPaise, showDecimals = false)}"
                        } else {
                            "Set overall & category monthly limits"
                        },
                        onClick = { showBudgetDialog = true }
                    )
                    SettingsActionRow(
                        title = "Categories",
                        subtitle = "${uiState.categories.size} categories · customize icons & colors",
                        onClick = { showCategoriesDialog = true }
                    )
                    SettingsActionRow(
                        title = "Account tags",
                        subtitle = if (uiState.accountTags.isEmpty()) {
                            "Label cards/accounts by last 4 digits"
                        } else {
                            "${uiState.accountTags.size} saved account labels"
                        },
                        onClick = { showAccountTagsDialog = true }
                    )
                }
            }

            item(key = "sec_capture") {
                SettingsGroupCard(title = "Capture & Reminders") {
                    SettingsSwitchRow(
                        title = "Persistent Quick-Add notification",
                        subtitle = "Shows today's spend with instant inline reply",
                        checked = uiState.settings.persistentNotificationEnabled,
                        onCheckedChange = onSetPersistentNotification
                    )
                    SettingsActionRow(
                        title = "Nightly review time",
                        subtitle = String.format(
                            Locale.ENGLISH,
                            "%02d:%02d daily (silent when caught up)",
                            uiState.settings.nightlyReviewHour,
                            uiState.settings.nightlyReviewMinute
                        ),
                        onClick = {
                            TimePickerDialog(
                                context,
                                { _, h, m -> onSetReviewTime(h, m) },
                                uiState.settings.nightlyReviewHour,
                                uiState.settings.nightlyReviewMinute,
                                false
                            ).show()
                        }
                    )
                    SettingsSwitchRow(
                        title = "Weekly summary notification",
                        subtitle = "Weekly income, spending and insights",
                        checked = uiState.settings.weeklySummaryEnabled,
                        onCheckedChange = onSetWeeklySummary
                    )
                    SettingsSwitchRow(
                        title = "Monthly summary notification",
                        subtitle = "Monthly totals and comparison",
                        checked = uiState.settings.monthlySummaryEnabled,
                        onCheckedChange = onSetMonthlySummary
                    )
                    SettingsSwitchRow(
                        title = "Include income",
                        subtitle = "Show income and period comparison",
                        checked = uiState.settings.summaryIncomeEnabled,
                        onCheckedChange = onSetSummaryIncome
                    )
                    SettingsSwitchRow(
                        title = "Include category changes",
                        subtitle = "Mention the category with the largest change",
                        checked = uiState.settings.summaryCategoryChangesEnabled,
                        onCheckedChange = onSetSummaryCategoryChanges
                    )
                    SettingsSwitchRow(
                        title = "Include upcoming bills",
                        subtitle = "Show detected recurring payments due soon",
                        checked = uiState.settings.summaryUpcomingBillsEnabled,
                        onCheckedChange = onSetSummaryUpcomingBills
                    )
                    SettingsSwitchRow(
                        title = "Include review count",
                        subtitle = "Show how many items need attention",
                        checked = uiState.settings.summaryReviewCountsEnabled,
                        onCheckedChange = onSetSummaryReviewCounts
                    )
                    SettingsSwitchRow(
                        title = "Cash wallet tracking",
                        subtitle = "Tracks ATM withdrawals as cash balance",
                        checked = uiState.settings.cashWalletEnabled,
                        onCheckedChange = onSetCashWalletEnabled
                    )
                }
            }

            item(key = "sec_sms_notif") {
                val notifAccessOn = SettingsViewModel.isNotificationListenerEnabled(context)
                val batteryOk = SettingsViewModel.isBatteryOptimizationIgnored(context)
                SettingsGroupCard(title = "Auto-Capture Permissions & SMS") {
                    SettingsActionRow(
                        title = "UPI Notification Access",
                        subtitle = if (notifAccessOn) "Enabled for GPay, PhonePe, BHIM" else "Tap to enable in System Settings",
                        onClick = { SettingsViewModel.openNotificationListenerSettings(context) }
                    )
                    SettingsActionRow(
                        title = "Background / Battery optimization",
                        subtitle = if (batteryOk) "Unrestricted" else "Tap to disable battery optimization",
                        onClick = { SettingsViewModel.openBatteryOptimizationRequest(context) }
                    )
                    SettingsActionRow(
                        title = "Custom SMS bank sender codes",
                        subtitle = if (uiState.settings.customBankSenders.isEmpty()) {
                            "Using BankPatterns.kt defaults"
                        } else {
                            uiState.settings.customBankSenders.joinToString(", ")
                        },
                        onClick = { showSendersDialog = true }
                    )
                    SettingsActionRow(
                        title = "Scan last 3 months of SMS",
                        subtitle = "Import historical bank & UPI messages",
                        onClick = {
                            val hasRead = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.READ_SMS
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasRead) {
                                onRunSmsImport()
                            } else {
                                smsPermLauncher.launch(
                                    arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS)
                                )
                            }
                        }
                    )
                    uiState.smsImportProgress?.let { progress ->
                        if (!progress.isDone && progress.total > 0) {
                            LinearProgressIndicator(
                                progress = { progress.processed.toFloat() / progress.total.toFloat() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp)
                            )
                            Text(
                                text = "Scanning ${progress.processed} / ${progress.total} SMS…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    SettingsActionRow(
                        title = "Permissions walkthrough",
                        subtitle = "Review restricted settings & auto-start guide",
                        onClick = onOpenOnboarding
                    )
                }
            }

            item(key = "sec_appearance") {
                SettingsGroupCard(title = "Appearance & Security") {
                    Text(
                        text = "Theme",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = uiState.settings.themeMode == mode,
                                onClick = { onSetThemeMode(mode) },
                                label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercaseChar() }) },
                                shape = PillShape
                            )
                        }
                    }
                    SettingsSwitchRow(
                        title = "Dynamic color (Material You)",
                        subtitle = "Use wallpaper accent instead of Tracker palette",
                        checked = uiState.settings.dynamicColor,
                        onCheckedChange = onSetDynamicColor
                    )
                    SettingsSwitchRow(
                        title = "Privacy mode",
                        subtitle = "Mask amounts as ₹ •••• across the app",
                        checked = uiState.settings.privacyMode,
                        onCheckedChange = onSetPrivacyMode
                    )
                    SettingsSwitchRow(
                        title = "Biometric app lock",
                        subtitle = "Require fingerprint or face unlock on launch",
                        checked = uiState.settings.biometricLockEnabled,
                        onCheckedChange = onSetBiometricLock
                    )
                }
            }

            item(key = "sec_data") {
                SettingsGroupCard(title = "Data & Local Backup") {
                    SettingsActionRow(
                        title = "Export CSV",
                        subtitle = "Save all transactions as a spreadsheet",
                        onClick = { csvLauncher.launch("tracker-expenses.csv") }
                    )
                    SettingsActionRow(
                        title = "Backup to JSON",
                        subtitle = "Save categories, rules, budgets & transactions locally",
                        onClick = {
                            val ts = DateTimeUtils.formatBackupTimestamp()
                            jsonExportLauncher.launch("tracker-backup-$ts.json")
                        }
                    )
                    SettingsActionRow(
                        title = "Restore from JSON",
                        subtitle = "Replace local data from a Tracker backup file",
                        onClick = { jsonRestoreLauncher.launch(arrayOf("application/json", "*/*")) }
                    )
                    SettingsActionRow(
                        title = "Restore encrypted backup",
                        subtitle = "Preview the backup contents before replacing local data",
                        onClick = {
                            encryptedRestoreLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                        }
                    )
                    SettingsSwitchRow(
                        title = "Daily encrypted backups",
                        subtitle = "Keep the latest seven encrypted backups",
                        checked = uiState.settings.automaticBackupEnabled,
                        onCheckedChange = onSetAutomaticBackupEnabled
                    )
                    SettingsActionRow(
                        title = "Choose backup folder",
                        subtitle = if (uiState.settings.backupFolderUri == null) {
                            "Select a folder on this device"
                        } else {
                            "Folder selected"
                        },
                        onClick = { backupFolderLauncher.launch(null) }
                    )
                    SettingsActionRow(
                        title = if (uiState.settings.backupPasswordCiphertext == null) {
                            "Set backup password"
                        } else {
                            "Change backup password"
                        },
                        subtitle = "Protected with Android Keystore on this device",
                        onClick = { showBackupPasswordDialog = true }
                    )
                    Text(
                        text = uiState.settings.lastBackupAt?.let {
                            "Last successful backup: ${DateTimeUtils.formatFullDateTime(it)}"
                        } ?: "No successful automatic backup yet",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    uiState.settings.backupError?.let { error ->
                        Text(
                            text = "Backup issue: $error",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            item(key = "sec_updates") {
                SettingsGroupCard(title = "App & Updates") {
                    SettingsActionRow(
                        title = if (uiState.isCheckingForUpdate) "Checking for updates…" else "Check for updates",
                        subtitle = "Current version v${BuildConfig.VERSION_NAME} · GitHub Releases",
                        onClick = {
                            if (!uiState.isCheckingForUpdate) {
                                onCheckForUpdates()
                            }
                        }
                    )
                }
            }
        }
    }

    if (showNameDialog) {
        UserNameDialog(
            currentName = uiState.settings.userName,
            onSave = {
                onSetUserName(it)
                showNameDialog = false
            },
            onDismiss = { showNameDialog = false }
        )
    }

    if (showBackupPasswordDialog) {
        BackupPasswordDialog(
            onSave = {
                onSetBackupPassword(it)
                showBackupPasswordDialog = false
            },
            onDismiss = { showBackupPasswordDialog = false }
        )
    }

    if (showEncryptedBackupPasswordDialog) {
        EncryptedRestorePasswordDialog(
            onPreview = { password ->
                val uri = encryptedBackupUri
                if (uri != null) onPreviewEncryptedBackup(uri, password)
                showEncryptedBackupPasswordDialog = false
            },
            onDismiss = { showEncryptedBackupPasswordDialog = false }
        )
    }

    uiState.encryptedRestorePreview?.let { preview ->
        AlertDialog(
            onDismissRequest = onDismissEncryptedBackupPreview,
            title = { Text("Restore backup?") },
            text = {
                Text(
                    "${preview.transactionsCount} transactions, ${preview.categoriesCount} categories, " +
                        "${preview.pendingReviewsCount} pending reviews and ${preview.splitCount} split portions. " +
                        "This replaces your current transaction data."
                )
            },
            confirmButton = {
                Button(onClick = onConfirmEncryptedBackupRestore) { Text("Restore") }
            },
            dismissButton = {
                TextButton(onClick = onDismissEncryptedBackupPreview) { Text("Cancel") }
            }
        )
    }

    uiState.availableUpdate?.let { update ->
        UpdateAvailableDialog(
            update = update,
            onDownloadAndInstall = onDownloadAndInstallUpdate,
            onDismiss = onDismissUpdateDialog
        )
    }

    if (showBudgetDialog) {
        BudgetEditorDialog(
            categories = uiState.categories.filter { !it.isExcludedFromTotals },
            budgets = uiState.budgets,
            onSaveBudget = onSaveBudget,
            onDismiss = { showBudgetDialog = false }
        )
    }

    if (showCategoriesDialog) {
        CategoriesManagerDialog(
            categories = uiState.categories,
            onSaveCategory = onSaveCategory,
            onDeleteCategory = onDeleteCategory,
            onDismiss = { showCategoriesDialog = false }
        )
    }

    if (showSendersDialog) {
        BankSendersDialog(
            customSenders = uiState.settings.customBankSenders,
            onAddSender = onAddBankSender,
            onRemoveSender = onRemoveBankSender,
            onDismiss = { showSendersDialog = false }
        )
    }

    if (showAccountTagsDialog) {
        AccountTagsDialog(
            tags = uiState.accountTags,
            onSaveTag = onSaveAccountTag,
            onDeleteTag = onDeleteAccountTag,
            onDismiss = { showAccountTagsDialog = false }
        )
    }
}

@Composable
private fun UpdateAvailableDialog(
    update: AvailableUpdateUi,
    onDownloadAndInstall: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!update.isDownloading) onDismiss() },
        title = { Text("Update available: v${update.version}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (update.releaseNotes.isNotBlank()) {
                    Text(
                        text = update.releaseNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "A newer release (${update.fileName}) is ready to download and install.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (update.isDownloading) {
                    val pct = update.progressPercent
                    if (pct != null) {
                        androidx.compose.material3.LinearProgressIndicator(
                            progress = { pct / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Downloading… $pct%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        androidx.compose.material3.LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Downloading…",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDownloadAndInstall,
                enabled = !update.isDownloading
            ) {
                Text(if (update.isDownloading) "Downloading…" else "Download & Install")
            }
        },
        dismissButton = {
            if (!update.isDownloading) {
                TextButton(onClick = onDismiss) { Text("Later") }
            }
        }
    )
}

@Composable
private fun UserNameDialog(
    currentName: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var nameText by remember(currentName) { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Your name") },
        text = {
            OutlinedTextField(
                value = nameText,
                onValueChange = { nameText = it },
                label = { Text("Name") },
                placeholder = { Text("Used for greetings & summaries") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = { onSave(nameText.trim()) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun BackupPasswordDialog(
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Encrypted backup password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Use at least 8 characters. You will need this password to restore backups.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmation,
                    onValueChange = { confirmation = it },
                    label = { Text("Confirm password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                if (confirmation.isNotEmpty() && password != confirmation) {
                    Text(
                        "Passwords do not match",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(password) },
                enabled = password.length >= 8 && password == confirmation
            ) {
                Text("Save password")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun EncryptedRestorePasswordDialog(
    onPreview: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Unlock backup") },
        text = {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Backup password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val entered = password
                    password = ""
                    onPreview(entered)
                },
                enabled = password.length >= 8
            ) {
                Text("Preview")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    password = ""
                    onDismiss()
                }
            ) { Text("Cancel") }
        }
    )
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable () -> Unit
) {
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
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun BudgetEditorDialog(
    categories: List<CategoryEntity>,
    budgets: List<com.tracker.app.data.local.entity.BudgetEntity>,
    onSaveBudget: (Long?, Long) -> Unit,
    onDismiss: () -> Unit
) {
    val overallExisting = budgets.firstOrNull { it.categoryId == null }
    var overallText by remember {
        mutableStateOf(overallExisting?.let { (it.limitPaise / 100L).toString() } ?: "")
    }
    var selectedCatId by remember { mutableStateOf<Long?>(null) }
    var catBudgetText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Monthly Budgets") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = overallText,
                    onValueChange = { overallText = it },
                    label = { Text("Overall monthly budget (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Optional category limit:",
                    style = MaterialTheme.typography.labelLarge
                )
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(categories.size) { idx ->
                        val cat = categories[idx]
                        FilterChip(
                            selected = selectedCatId == cat.id,
                            onClick = {
                                selectedCatId = cat.id
                                val existing = budgets.firstOrNull { it.categoryId == cat.id }
                                catBudgetText = existing?.let { (it.limitPaise / 100L).toString() } ?: ""
                            },
                            label = { Text(cat.name) },
                            shape = PillShape
                        )
                    }
                }
                if (selectedCatId != null) {
                    OutlinedTextField(
                        value = catBudgetText,
                        onValueChange = { catBudgetText = it },
                        label = { Text("Category limit (₹, 0 to clear)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val overallPaise = IndianCurrencyFormatter.parseRupeesToPaise(overallText) ?: 0L
                    onSaveBudget(null, overallPaise)
                    selectedCatId?.let { catId ->
                        val catPaise = IndianCurrencyFormatter.parseRupeesToPaise(catBudgetText) ?: 0L
                        onSaveBudget(catId, catPaise)
                    }
                    onDismiss()
                },
                shape = PillShape
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoriesManagerDialog(
    categories: List<CategoryEntity>,
    onSaveCategory: (CategoryEntity) -> Unit,
    onDeleteCategory: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var editingCat by remember { mutableStateOf<CategoryEntity?>(null) }
    var name by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf("category") }
    var colorHex by remember { mutableStateOf(0xFF8AB4F8L) }

    val colorChoices = listOf(
        0xFFE57373L, 0xFF81C784L, 0xFF64B5F6L, 0xFFBA68C8L,
        0xFFFFB74DL, 0xFF4DB6ACL, 0xFFF06292L, 0xFF7986CBL
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Categories") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LazyColumn(
                    modifier = Modifier.height(180.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(categories.size) { idx ->
                        val cat = categories[idx]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    editingCat = cat
                                    name = cat.name
                                    icon = cat.icon
                                    colorHex = cat.colorHex
                                }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CategoryAvatar(category = cat, size = 32.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(cat.name, modifier = Modifier.weight(1f))
                            if (!cat.isDefault) {
                                IconButton(onClick = { onDeleteCategory(cat.id) }) {
                                    Icon(CategoryIcons.Delete, contentDescription = "Delete", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(if (editingCat == null) "New category name" else "Edit category") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    colorChoices.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .then(
                                    if (colorHex == hex) Modifier.border(2.dp, Color.White, CircleShape)
                                    else Modifier
                                )
                                .clickable { colorHex = hex }
                        )
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CategoryIcons.allCategoryIconKeys.take(8).forEach { key ->
                        FilterChip(
                            selected = icon == key,
                            onClick = { icon = key },
                            label = {
                                Icon(
                                    imageVector = CategoryIcons.forKey(key),
                                    contentDescription = key,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            shape = PillShape
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = name.trim()
                    if (clean.isNotEmpty()) {
                        val base = editingCat
                        onSaveCategory(
                            base?.copy(name = clean, icon = icon, colorHex = colorHex)
                                ?: CategoryEntity(name = clean, icon = icon, colorHex = colorHex)
                        )
                        editingCat = null
                        name = ""
                    }
                },
                shape = PillShape
            ) {
                Text(if (editingCat == null) "Add" else "Update")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
private fun BankSendersDialog(
    customSenders: Set<String>,
    onAddSender: (String) -> Unit,
    onRemoveSender: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom SMS Senders") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Add 3-8 letter bank header codes (e.g. HDFCBK, MYBANK) if a bank isn't auto-detected.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it.uppercase() },
                    label = { Text("Header code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                customSenders.forEach { code ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(code)
                        TextButton(onClick = { onRemoveSender(code) }) { Text("Remove") }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (input.isNotBlank()) {
                        onAddSender(input)
                        input = ""
                    }
                },
                shape = PillShape
            ) { Text("Add") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
private fun AccountTagsDialog(
    tags: List<com.tracker.app.data.local.entity.AccountTagEntity>,
    onSaveTag: (String, String) -> Unit,
    onDeleteTag: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var last4 by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Account Tags") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                tags.forEach { tag ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("••${tag.last4} · ${tag.label}")
                        TextButton(onClick = { onDeleteTag(tag.last4) }) { Text("Remove") }
                    }
                }
                OutlinedTextField(
                    value = last4,
                    onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) last4 = it },
                    label = { Text("Last 4 digits (e.g. 1234)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Label (e.g. HDFC Millennia)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (last4.length == 4 && label.isNotBlank()) {
                        onSaveTag(last4, label)
                        last4 = ""
                        label = ""
                    }
                },
                shape = PillShape
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}
