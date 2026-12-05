package com.tracker.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "tracker_prefs")

enum class ThemeMode {
    DARK,
    LIGHT,
    SYSTEM
}

data class UserSettings(
    val userName: String = "",
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicColor: Boolean = false,
    val privacyMode: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val persistentNotificationEnabled: Boolean = true,
    val nightlyReviewHour: Int = 21,
    val nightlyReviewMinute: Int = 30,
    val onboardingCompleted: Boolean = false,
    val customBankSenders: Set<String> = emptySet(),
    val cashWalletEnabled: Boolean = true,
    val cashWalletBalancePaise: Long = 0L,
    val weeklySummaryEnabled: Boolean = true,
    val automaticBackupEnabled: Boolean = false,
    val backupFolderUri: String? = null,
    val backupPasswordCiphertext: String? = null,
    val lastBackupAt: Long? = null,
    val backupError: String? = null,
    val monthlySummaryEnabled: Boolean = true,
    val summaryIncomeEnabled: Boolean = true,
    val summaryCategoryChangesEnabled: Boolean = true,
    val summaryUpcomingBillsEnabled: Boolean = true,
    val summaryReviewCountsEnabled: Boolean = true
)

class UserPreferencesRepository(
    private val context: Context,
    private val onWidgetRelevantChange: () -> Unit = {}
) {

    private object Keys {
        val USER_NAME = stringPreferencesKey("user_name")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val PRIVACY_MODE = booleanPreferencesKey("privacy_mode")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
        val PERSISTENT_NOTIFICATION = booleanPreferencesKey("persistent_notification")
        val REVIEW_HOUR = intPreferencesKey("review_hour")
        val REVIEW_MINUTE = intPreferencesKey("review_minute")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val CUSTOM_BANK_SENDERS = stringSetPreferencesKey("custom_bank_senders")
        val BUDGET_ALERTS_SENT = stringSetPreferencesKey("budget_alerts_sent")
        val CASH_WALLET_ENABLED = booleanPreferencesKey("cash_wallet_enabled")
        val CASH_WALLET_BALANCE = longPreferencesKey("cash_wallet_balance_paise")
        val WEEKLY_SUMMARY_ENABLED = booleanPreferencesKey("weekly_summary_enabled")
        val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val BACKUP_FOLDER_URI = stringPreferencesKey("backup_folder_uri")
        val BACKUP_PASSWORD = stringPreferencesKey("backup_password_ciphertext")
        val LAST_BACKUP_AT = longPreferencesKey("last_backup_at")
        val BACKUP_ERROR = stringPreferencesKey("backup_error")
        val MONTHLY_SUMMARY_ENABLED = booleanPreferencesKey("monthly_summary_enabled")
        val SUMMARY_INCOME_ENABLED = booleanPreferencesKey("summary_income_enabled")
        val SUMMARY_CATEGORY_CHANGES_ENABLED = booleanPreferencesKey("summary_category_changes_enabled")
        val SUMMARY_UPCOMING_BILLS_ENABLED = booleanPreferencesKey("summary_upcoming_bills_enabled")
        val SUMMARY_REVIEW_COUNTS_ENABLED = booleanPreferencesKey("summary_review_counts_enabled")
    }

    val settings: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            userName = prefs[Keys.USER_NAME].orEmpty(),
            themeMode = prefs[Keys.THEME_MODE]?.let { name ->
                ThemeMode.entries.firstOrNull { it.name == name }
            } ?: ThemeMode.DARK,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            privacyMode = prefs[Keys.PRIVACY_MODE] ?: false,
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK] ?: false,
            persistentNotificationEnabled = prefs[Keys.PERSISTENT_NOTIFICATION] ?: true,
            nightlyReviewHour = prefs[Keys.REVIEW_HOUR] ?: 21,
            nightlyReviewMinute = prefs[Keys.REVIEW_MINUTE] ?: 30,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            customBankSenders = prefs[Keys.CUSTOM_BANK_SENDERS] ?: emptySet(),
            cashWalletEnabled = prefs[Keys.CASH_WALLET_ENABLED] ?: true,
            cashWalletBalancePaise = prefs[Keys.CASH_WALLET_BALANCE] ?: 0L,
            weeklySummaryEnabled = prefs[Keys.WEEKLY_SUMMARY_ENABLED] ?: true,
            automaticBackupEnabled = prefs[Keys.AUTO_BACKUP_ENABLED] ?: false,
            backupFolderUri = prefs[Keys.BACKUP_FOLDER_URI],
            backupPasswordCiphertext = prefs[Keys.BACKUP_PASSWORD],
            lastBackupAt = prefs[Keys.LAST_BACKUP_AT],
            backupError = prefs[Keys.BACKUP_ERROR],
            monthlySummaryEnabled = prefs[Keys.MONTHLY_SUMMARY_ENABLED] ?: true,
            summaryIncomeEnabled = prefs[Keys.SUMMARY_INCOME_ENABLED] ?: true,
            summaryCategoryChangesEnabled = prefs[Keys.SUMMARY_CATEGORY_CHANGES_ENABLED] ?: true,
            summaryUpcomingBillsEnabled = prefs[Keys.SUMMARY_UPCOMING_BILLS_ENABLED] ?: true,
            summaryReviewCountsEnabled = prefs[Keys.SUMMARY_REVIEW_COUNTS_ENABLED] ?: true
        )
    }

    suspend fun getSettingsOnce(): UserSettings = settings.first()

    suspend fun restoreSettings(settings: UserSettings) {
        context.dataStore.edit { prefs ->
            prefs[Keys.USER_NAME] = settings.userName
            prefs[Keys.THEME_MODE] = settings.themeMode.name
            prefs[Keys.DYNAMIC_COLOR] = settings.dynamicColor
            prefs[Keys.PRIVACY_MODE] = settings.privacyMode
            prefs[Keys.BIOMETRIC_LOCK] = settings.biometricLockEnabled
            prefs[Keys.PERSISTENT_NOTIFICATION] = settings.persistentNotificationEnabled
            prefs[Keys.REVIEW_HOUR] = settings.nightlyReviewHour
            prefs[Keys.REVIEW_MINUTE] = settings.nightlyReviewMinute
            prefs[Keys.ONBOARDING_COMPLETED] = settings.onboardingCompleted
            prefs[Keys.CUSTOM_BANK_SENDERS] = settings.customBankSenders
            prefs[Keys.CASH_WALLET_ENABLED] = settings.cashWalletEnabled
            prefs[Keys.CASH_WALLET_BALANCE] = settings.cashWalletBalancePaise
            prefs[Keys.WEEKLY_SUMMARY_ENABLED] = settings.weeklySummaryEnabled
            prefs[Keys.MONTHLY_SUMMARY_ENABLED] = settings.monthlySummaryEnabled
            prefs[Keys.SUMMARY_INCOME_ENABLED] = settings.summaryIncomeEnabled
            prefs[Keys.SUMMARY_CATEGORY_CHANGES_ENABLED] = settings.summaryCategoryChangesEnabled
            prefs[Keys.SUMMARY_UPCOMING_BILLS_ENABLED] = settings.summaryUpcomingBillsEnabled
            prefs[Keys.SUMMARY_REVIEW_COUNTS_ENABLED] = settings.summaryReviewCountsEnabled
        }
        onWidgetRelevantChange()
    }

    suspend fun setUserName(name: String) {
        context.dataStore.edit { it[Keys.USER_NAME] = name.trim() }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setPrivacyMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PRIVACY_MODE] = enabled }
        onWidgetRelevantChange()
    }

    suspend fun togglePrivacyMode() {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.PRIVACY_MODE] ?: false
            prefs[Keys.PRIVACY_MODE] = !current
        }
        onWidgetRelevantChange()
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BIOMETRIC_LOCK] = enabled }
    }

    suspend fun setPersistentNotificationEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PERSISTENT_NOTIFICATION] = enabled }
    }

    suspend fun setNightlyReviewTime(hour: Int, minute: Int) {
        context.dataStore.edit {
            it[Keys.REVIEW_HOUR] = hour.coerceIn(0, 23)
            it[Keys.REVIEW_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setCustomBankSenders(senders: Set<String>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.CUSTOM_BANK_SENDERS] = senders.map { it.trim().uppercase() }
                .filter { it.isNotEmpty() }.toSet()
        }
    }

    suspend fun addCustomBankSender(sender: String) {
        val clean = sender.trim().uppercase()
        if (clean.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_BANK_SENDERS] ?: emptySet()
            prefs[Keys.CUSTOM_BANK_SENDERS] = current + clean
        }
    }

    suspend fun removeCustomBankSender(sender: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_BANK_SENDERS] ?: emptySet()
            prefs[Keys.CUSTOM_BANK_SENDERS] = current - sender
        }
    }

    suspend fun hasSentBudgetAlert(key: String): Boolean {
        val sent = context.dataStore.data.first()[Keys.BUDGET_ALERTS_SENT] ?: emptySet()
        return key in sent
    }

    suspend fun markBudgetAlertSent(key: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.BUDGET_ALERTS_SENT] ?: emptySet()
            prefs[Keys.BUDGET_ALERTS_SENT] = current + key
        }
    }

    suspend fun adjustCashWallet(deltaPaise: Long) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.CASH_WALLET_BALANCE] ?: 0L
            prefs[Keys.CASH_WALLET_BALANCE] = (current + deltaPaise).coerceAtLeast(0L)
        }
    }

    suspend fun setCashWalletBalance(balancePaise: Long) {
        context.dataStore.edit { prefs ->
            prefs[Keys.CASH_WALLET_BALANCE] = balancePaise.coerceAtLeast(0L)
        }
    }

    suspend fun setCashWalletEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CASH_WALLET_ENABLED] = enabled }
    }

    suspend fun setWeeklySummaryEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.WEEKLY_SUMMARY_ENABLED] = enabled }
    }

    suspend fun setMonthlySummaryEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.MONTHLY_SUMMARY_ENABLED] = enabled }
    }

    suspend fun setSummaryIncomeEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SUMMARY_INCOME_ENABLED] = enabled }
    }

    suspend fun setSummaryCategoryChangesEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SUMMARY_CATEGORY_CHANGES_ENABLED] = enabled }
    }

    suspend fun setSummaryUpcomingBillsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SUMMARY_UPCOMING_BILLS_ENABLED] = enabled }
    }

    suspend fun setSummaryReviewCountsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SUMMARY_REVIEW_COUNTS_ENABLED] = enabled }
    }

    suspend fun setAutomaticBackupEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_BACKUP_ENABLED] = enabled }
    }

    suspend fun setBackupFolder(uri: String) {
        context.dataStore.edit {
            it[Keys.BACKUP_FOLDER_URI] = uri
            it.remove(Keys.BACKUP_ERROR)
        }
    }

    suspend fun setBackupPasswordCiphertext(encryptedPassword: String) {
        context.dataStore.edit {
            it[Keys.BACKUP_PASSWORD] = encryptedPassword
            it.remove(Keys.BACKUP_ERROR)
        }
    }

    suspend fun reportBackupSuccess(timestamp: Long) {
        context.dataStore.edit {
            it[Keys.LAST_BACKUP_AT] = timestamp
            it.remove(Keys.BACKUP_ERROR)
        }
    }

    suspend fun reportBackupFailure(message: String) {
        context.dataStore.edit { it[Keys.BACKUP_ERROR] = message.take(240) }
    }
}
