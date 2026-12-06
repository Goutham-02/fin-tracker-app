package com.tracker.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.paging.compose.collectAsLazyPagingItems
import com.tracker.app.data.preferences.UserSettings
import com.tracker.app.notification.NotificationHelper
import com.tracker.app.service.PersistentNotificationService
import com.tracker.app.ui.activity.ActivityScreen
import com.tracker.app.ui.activity.ActivityViewModel
import com.tracker.app.ui.components.CategoryIcons
import com.tracker.app.ui.home.HomeScreen
import com.tracker.app.ui.home.HomeViewModel
import com.tracker.app.ui.insights.InsightsScreen
import com.tracker.app.ui.insights.InsightsViewModel
import com.tracker.app.ui.onboarding.OnboardingScreen
import com.tracker.app.ui.review.ReviewScreen
import com.tracker.app.ui.review.ReviewViewModel
import com.tracker.app.ui.security.BiometricHelper
import com.tracker.app.ui.settings.SettingsScreen
import com.tracker.app.ui.settings.SettingsViewModel
import com.tracker.app.ui.theme.PillShape
import com.tracker.app.ui.theme.TrackerTheme
import com.tracker.app.worker.NightlyReviewScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private enum class TopLevelRoute(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    Home("home", "Home", CategoryIcons.Home),
    Activity("activity", "Activity", CategoryIcons.ReceiptLong),
    Insights("insights", "Insights", CategoryIcons.Insights),
    Settings("settings", "Settings", CategoryIcons.Settings)
}

class MainActivity : FragmentActivity() {

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            lifecycleScope.launch {
                val settings = (application as TrackerApplication).container
                    .preferencesRepository.settings.first()
                if (settings.persistentNotificationEnabled) {
                    PersistentNotificationService.start(this@MainActivity)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as TrackerApplication).container
        NotificationHelper.ensureChannels(this)

        setContent {
            val loadedSettings by container.preferencesRepository.settings
                .collectAsState(initial = null)
            val settings = loadedSettings ?: UserSettings()
            var unlocked by rememberSaveable { mutableStateOf(false) }

            LaunchedEffect(
                loadedSettings?.persistentNotificationEnabled,
                loadedSettings?.weeklySummaryEnabled,
                loadedSettings?.monthlySummaryEnabled,
                loadedSettings?.onboardingCompleted
            ) {
                val activeSettings = loadedSettings ?: return@LaunchedEffect
                val needsNotificationPermission = activeSettings.persistentNotificationEnabled ||
                    activeSettings.weeklySummaryEnabled ||
                    activeSettings.monthlySummaryEnabled
                if (needsNotificationPermission && activeSettings.onboardingCompleted &&
                    !NotificationHelper.hasPostNotificationPermission(this@MainActivity) &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                if (activeSettings.persistentNotificationEnabled && activeSettings.onboardingCompleted) {
                    if (NotificationHelper.hasPostNotificationPermission(this@MainActivity)) {
                        PersistentNotificationService.start(this@MainActivity)
                    }
                } else if (!activeSettings.persistentNotificationEnabled) {
                    PersistentNotificationService.stop(this@MainActivity)
                }
            }

            LaunchedEffect(loadedSettings?.nightlyReviewHour, loadedSettings?.nightlyReviewMinute) {
                val activeSettings = loadedSettings ?: return@LaunchedEffect
                NightlyReviewScheduler.scheduleNext(
                    context = this@MainActivity,
                    hour = activeSettings.nightlyReviewHour,
                    minute = activeSettings.nightlyReviewMinute
                )
            }

            LaunchedEffect(loadedSettings?.weeklySummaryEnabled) {
                val activeSettings = loadedSettings ?: return@LaunchedEffect
                if (activeSettings.weeklySummaryEnabled) {
                    com.tracker.app.worker.WeeklySummaryScheduler.schedule(this@MainActivity)
                } else {
                    com.tracker.app.worker.WeeklySummaryScheduler.cancel(this@MainActivity)
                }
            }

            LaunchedEffect(loadedSettings?.automaticBackupEnabled) {
                val activeSettings = loadedSettings ?: return@LaunchedEffect
                if (activeSettings.automaticBackupEnabled) {
                    com.tracker.app.worker.AutomaticBackupWorker.schedule(this@MainActivity)
                } else {
                    com.tracker.app.worker.AutomaticBackupWorker.cancel(this@MainActivity)
                }
            }

            LaunchedEffect(loadedSettings?.monthlySummaryEnabled) {
                val activeSettings = loadedSettings ?: return@LaunchedEffect
                if (activeSettings.monthlySummaryEnabled) {
                    com.tracker.app.worker.MonthlySummaryScheduler.schedule(this@MainActivity)
                } else {
                    com.tracker.app.worker.MonthlySummaryScheduler.cancel(this@MainActivity)
                }
            }

            val needsBiometricGate = settings.biometricLockEnabled &&
                !unlocked &&
                BiometricHelper.canAuthenticate(this@MainActivity)

            LaunchedEffect(needsBiometricGate) {
                if (needsBiometricGate) {
                    BiometricHelper.authenticate(
                        activity = this@MainActivity,
                        onSuccess = { unlocked = true },
                        onError = { }
                    )
                }
            }

            val openReviewOnStart = intent?.getBooleanExtra(NotificationHelper.EXTRA_OPEN_REVIEW, false) == true

            TrackerTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor
            ) {
                if (needsBiometricGate) {
                    BiometricLockGate(
                        onRetryUnlock = {
                            BiometricHelper.authenticate(
                                activity = this@MainActivity,
                                onSuccess = { unlocked = true },
                                onError = { }
                            )
                        }
                    )
                } else {
                    val startDest = when {
                        !settings.onboardingCompleted -> "onboarding"
                        openReviewOnStart -> "review"
                        else -> TopLevelRoute.Home.route
                    }
                    TrackerAppShell(
                        container = container,
                        startDestination = startDest
                    )
                }
            }
        }
    }
}

@Composable
private fun BiometricLockGate(onRetryUnlock: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
    ) {
        Text("Tracker is locked", style = MaterialTheme.typography.headlineMedium)
        Button(onClick = onRetryUnlock, shape = PillShape) {
            Text("Unlock")
        }
    }
}

@Composable
private fun TrackerAppShell(
    container: AppContainer,
    startDestination: String
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute in TopLevelRoute.entries.map { it.route } ||
        currentRoute?.startsWith("activity") == true
    val scope = rememberCoroutineScope()

    val settingsViewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.Factory(
            repository = container.transactionRepository,
            preferences = container.preferencesRepository,
            smsImporter = container.smsHistoricalImporter,
            backupManager = container.backupExportManager,
            updateManager = container.appUpdateManager
        )
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    TopLevelRoute.entries.forEach { dest ->
                        val selected = currentRoute == dest.route ||
                            (dest == TopLevelRoute.Activity && currentRoute?.startsWith("activity") == true)
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(dest.route) {
                                    popUpTo(TopLevelRoute.Home.route) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(TopLevelRoute.Home.route) {
                val vm: HomeViewModel = viewModel(
                    factory = HomeViewModel.Factory(
                        repository = container.transactionRepository,
                        preferences = container.preferencesRepository,
                        capturePipeline = container.capturePipeline
                    )
                )
                val uiState by vm.uiState.collectAsState()
                HomeScreen(
                    uiState = uiState,
                    onSelectMonth = vm::selectMonth,
                    onTogglePrivacy = vm::togglePrivacyMode,
                    onNavigateToInsights = { navController.navigate(TopLevelRoute.Insights.route) },
                    onNavigateToActivity = { catId ->
                        if (catId != null) {
                            navController.navigate("activity?categoryId=$catId")
                        } else {
                            navController.navigate(TopLevelRoute.Activity.route)
                        }
                    },
                    onNavigateToReview = { navController.navigate("review") },
                    onNavigateToSettings = { navController.navigate(TopLevelRoute.Settings.route) },
                    onSaveNewTransaction = vm::saveTransaction,
                    onUpdateTransaction = vm::updateTransaction,
                    onDeleteTransaction = vm::deleteTransaction,
                    onRestoreTransaction = vm::restoreTransaction,
                    suggestCategories = { query ->
                        container.autoCategorizer.suggestTop3(
                            text = query,
                            type = com.tracker.app.data.local.entity.TransactionType.EXPENSE,
                            categories = uiState.categories,
                            rules = uiState.rules
                        )
                    }
                )
            }

            composable(
                route = "activity?categoryId={categoryId}",
                arguments = listOf(
                    navArgument("categoryId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    }
                )
            ) { entry ->
                val rawCatId = entry.arguments?.getLong("categoryId") ?: -1L
                val initialCatId = if (rawCatId > 0L) rawCatId else null
                val vm: ActivityViewModel = viewModel(
                    key = "activity_$rawCatId",
                    factory = ActivityViewModel.Factory(
                        repository = container.transactionRepository,
                        preferences = container.preferencesRepository,
                        initialCategoryId = initialCatId
                    )
                )
                val uiState by vm.uiState.collectAsState()
                val pagedItems = vm.pagedTransactions.collectAsLazyPagingItems()
                ActivityScreen(
                    uiState = uiState,
                    pagedItems = pagedItems,
                    onSearchQueryChange = vm::setSearchQuery,
                    onSelectType = vm::setTypeFilter,
                    onSelectCategory = vm::setCategoryFilter,
                    onSelectSource = vm::setSourceFilter,
                    onSelectDateRange = vm::setDateRangePreset,
                    onUpdateTransaction = vm::updateTransaction,
                    onDeleteTransaction = vm::deleteTransaction,
                    onRestoreTransaction = vm::restoreTransaction,
                    onLoadExpenseSplit = vm::loadExpenseSplitDetails,
                    onSaveExpenseSplit = vm::saveExpenseSplit,
                    onLinkReimbursementPayment = vm::linkReimbursementPayment,
                    onClearStatusMessage = vm::clearStatusMessage
                )
            }

            composable(TopLevelRoute.Activity.route) {
                val vm: ActivityViewModel = viewModel(
                    factory = ActivityViewModel.Factory(
                        repository = container.transactionRepository,
                        preferences = container.preferencesRepository,
                        initialCategoryId = null
                    )
                )
                val uiState by vm.uiState.collectAsState()
                val pagedItems = vm.pagedTransactions.collectAsLazyPagingItems()
                ActivityScreen(
                    uiState = uiState,
                    pagedItems = pagedItems,
                    onSearchQueryChange = vm::setSearchQuery,
                    onSelectType = vm::setTypeFilter,
                    onSelectCategory = vm::setCategoryFilter,
                    onSelectSource = vm::setSourceFilter,
                    onSelectDateRange = vm::setDateRangePreset,
                    onUpdateTransaction = vm::updateTransaction,
                    onDeleteTransaction = vm::deleteTransaction,
                    onRestoreTransaction = vm::restoreTransaction,
                    onLoadExpenseSplit = vm::loadExpenseSplitDetails,
                    onSaveExpenseSplit = vm::saveExpenseSplit,
                    onLinkReimbursementPayment = vm::linkReimbursementPayment,
                    onClearStatusMessage = vm::clearStatusMessage
                )
            }

            composable(TopLevelRoute.Insights.route) {
                val vm: InsightsViewModel = viewModel(
                    factory = InsightsViewModel.Factory(
                        repository = container.transactionRepository,
                        preferences = container.preferencesRepository
                    )
                )
                val uiState by vm.uiState.collectAsState()
                InsightsScreen(
                    uiState = uiState,
                    onShiftMonth = vm::shiftMonth
                )
            }

            composable(TopLevelRoute.Settings.route) {
                val context = androidx.compose.ui.platform.LocalContext.current
                val uiState by settingsViewModel.uiState.collectAsState()
                SettingsScreen(
                    uiState = uiState,
                    onSetUserName = settingsViewModel::setUserName,
                    onSetThemeMode = settingsViewModel::setThemeMode,
                    onSetDynamicColor = settingsViewModel::setDynamicColor,
                    onSetPrivacyMode = settingsViewModel::setPrivacyMode,
                    onSetBiometricLock = settingsViewModel::setBiometricLock,
                    onSetPersistentNotification = settingsViewModel::setPersistentNotification,
                    onSetReviewTime = settingsViewModel::setReviewTime,
                    onSetWeeklySummary = settingsViewModel::setWeeklySummary,
                    onSetMonthlySummary = settingsViewModel::setMonthlySummary,
                    onSetSummaryIncome = settingsViewModel::setSummaryIncome,
                    onSetSummaryCategoryChanges = settingsViewModel::setSummaryCategoryChanges,
                    onSetSummaryUpcomingBills = settingsViewModel::setSummaryUpcomingBills,
                    onSetSummaryReviewCounts = settingsViewModel::setSummaryReviewCounts,
                    onSetCashWalletEnabled = settingsViewModel::setCashWalletEnabled,
                    onSetAutomaticBackupEnabled = settingsViewModel::setAutomaticBackupEnabled,
                    onSetBackupFolder = settingsViewModel::setBackupFolder,
                    onSetBackupPassword = settingsViewModel::setBackupPassword,
                    onBackupSetupError = settingsViewModel::reportBackupSetupError,
                    onSaveBudget = settingsViewModel::saveBudget,
                    onSaveCategory = settingsViewModel::saveCategory,
                    onDeleteCategory = settingsViewModel::deleteCategory,
                    onAddBankSender = settingsViewModel::addCustomBankSender,
                    onRemoveBankSender = settingsViewModel::removeCustomBankSender,
                    onSaveAccountTag = settingsViewModel::saveAccountTag,
                    onDeleteAccountTag = settingsViewModel::deleteAccountTag,
                    onRunSmsImport = settingsViewModel::runSmsImport,
                    onExportCsv = { uri -> settingsViewModel.exportCsv(context, uri) },
                    onExportBackupJson = { uri -> settingsViewModel.exportBackupJson(context, uri) },
                    onRestoreBackupJson = { uri -> settingsViewModel.restoreBackupJson(context, uri) },
                    onPreviewEncryptedBackup = { uri, password ->
                        settingsViewModel.previewEncryptedBackup(context, uri, password)
                    },
                    onConfirmEncryptedBackupRestore = {
                        settingsViewModel.confirmEncryptedBackupRestore(context)
                    },
                    onDismissEncryptedBackupPreview = settingsViewModel::dismissEncryptedBackupPreview,
                    onOpenOnboarding = { navController.navigate("onboarding") },
                    onClearStatus = settingsViewModel::clearStatusMessage,
                    onCheckForUpdates = settingsViewModel::checkForUpdates,
                    onDownloadAndInstallUpdate = settingsViewModel::downloadAndInstallUpdate,
                    onDismissUpdateDialog = settingsViewModel::dismissUpdateDialog
                )
            }

            composable("review") {
                val vm: ReviewViewModel = viewModel(
                    factory = ReviewViewModel.Factory(
                        repository = container.transactionRepository,
                        capturePipeline = container.capturePipeline,
                        preferences = container.preferencesRepository
                    )
                )
                val uiState by vm.uiState.collectAsState()
                ReviewScreen(
                    uiState = uiState,
                    onAssignCategory = vm::assignCategory,
                    onMarkNotExpense = vm::markNotAnExpense,
                    onSkip = vm::skipItem,
                    onSelectTransaction = vm::setTransactionSelected,
                    onBulkAssignCategory = vm::bulkAssignCategory,
                    onBulkIgnoreSelected = vm::bulkIgnoreSelected,
                    onUndoBulkAction = vm::undoBulkAction,
                    onDecideDuplicate = vm::decideDuplicate,
                    onSavePendingParse = vm::savePendingParse,
                    onIgnorePendingParse = vm::ignorePendingParse,
                    onBack = { navController.popBackStack() }
                )
            }

            composable("onboarding") {
                val uiState by settingsViewModel.uiState.collectAsState()
                OnboardingScreen(
                    initialName = uiState.settings.userName,
                    smsImportProgress = uiState.smsImportProgress,
                    onRunSmsImport = settingsViewModel::runSmsImport,
                    onSaveName = { name ->
                        scope.launch {
                            container.preferencesRepository.setUserName(name)
                        }
                    },
                    onFinish = {
                        scope.launch {
                            container.preferencesRepository.setOnboardingCompleted(true)
                        }
                        navController.navigate(TopLevelRoute.Home.route) {
                            popUpTo("onboarding") { inclusive = true }
                        }
                    }
                )
            }
        }
    }
}
