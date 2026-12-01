package com.tracker.app.ui.onboarding

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.tracker.app.domain.sms.SmsImportProgress
import com.tracker.app.notification.NotificationHelper
import com.tracker.app.ui.components.CategoryIcons
import com.tracker.app.ui.settings.SettingsViewModel
import com.tracker.app.ui.theme.CardShape
import com.tracker.app.ui.theme.LocalTrackerColors
import com.tracker.app.ui.theme.PillShape
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(
    initialName: String = "",
    smsImportProgress: SmsImportProgress?,
    onRunSmsImport: () -> Unit,
    onSaveName: (String) -> Unit = {},
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val pagerState = rememberPagerState(pageCount = { 3 })
    val scope = rememberCoroutineScope()
    val trackerColors = LocalTrackerColors.current
    var nameInput by remember(initialName) { mutableStateOf(initialName) }

    var smsGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var notifAccessEnabled by remember {
        mutableStateOf(SettingsViewModel.isNotificationListenerEnabled(context))
    }
    var postNotifGranted by remember {
        mutableStateOf(NotificationHelper.hasPostNotificationPermission(context))
    }
    var batteryIgnored by remember {
        mutableStateOf(SettingsViewModel.isBatteryOptimizationIgnored(context))
    }

    // Refresh permission statuses automatically when returning from System Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                smsGranted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_SMS
                ) == PackageManager.PERMISSION_GRANTED
                notifAccessEnabled = SettingsViewModel.isNotificationListenerEnabled(context)
                postNotifGranted = NotificationHelper.hasPostNotificationPermission(context)
                batteryIgnored = SettingsViewModel.isBatteryOptimizationIgnored(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val smsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        smsGranted = grants[Manifest.permission.RECEIVE_SMS] == true ||
            grants[Manifest.permission.READ_SMS] == true
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        postNotifGranted = granted
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) { idx ->
                    val active = pagerState.currentPage == idx
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .clip(PillShape)
                            .background(
                                if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline
                            )
                            .then(Modifier.size(width = if (active) 24.dp else 8.dp, height = 6.dp))
                    )
                }
            }
            TextButton(onClick = {
                onSaveName(nameInput)
                onFinish()
            }) {
                Text("Skip")
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f)
        ) { page ->
            when (page) {
                0 -> OnboardingPageOne(
                    nameInput = nameInput,
                    onNameChange = { nameInput = it },
                    postNotifGranted = postNotifGranted,
                    onRequestPostNotif = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onUseManualOnly = {
                        onSaveName(nameInput)
                        onFinish()
                    },
                    onSetupAutoCapture = {
                        onSaveName(nameInput)
                        scope.launch { pagerState.animateScrollToPage(1) }
                    }
                )
                1 -> OnboardingPageRestrictedAndSms(
                    smsGranted = smsGranted,
                    smsImportProgress = smsImportProgress,
                    incomeColor = trackerColors.income,
                    onOpenAppSettings = { SettingsViewModel.openAppDetailsSettings(context) },
                    onRequestSms = {
                        smsLauncher.launch(
                            arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS)
                        )
                    },
                    onImportSms = onRunSmsImport
                )
                else -> OnboardingPageUpiAndBattery(
                    notifAccessEnabled = notifAccessEnabled,
                    batteryIgnored = batteryIgnored,
                    incomeColor = trackerColors.income,
                    onOpenAppSettings = { SettingsViewModel.openAppDetailsSettings(context) },
                    onOpenNotifAccess = { SettingsViewModel.openNotificationListenerSettings(context) },
                    onRequestBattery = { SettingsViewModel.openBatteryOptimizationRequest(context) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (pagerState.currentPage > 0) {
                OutlinedButton(
                    onClick = {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                    },
                    shape = PillShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                ) {
                    Text("Back")
                }
            }
            Button(
                onClick = {
                    onSaveName(nameInput)
                    if (pagerState.currentPage < 2) {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    } else {
                        onFinish()
                    }
                },
                shape = PillShape,
                modifier = Modifier
                    .weight(1.4f)
                    .height(52.dp)
            ) {
                Text(if (pagerState.currentPage < 2) "Next" else "Done")
            }
        }
    }
}

@Composable
private fun OnboardingPageOne(
    nameInput: String,
    onNameChange: (String) -> Unit,
    postNotifGranted: Boolean,
    onRequestPostNotif: () -> Unit,
    onUseManualOnly: () -> Unit,
    onSetupAutoCapture: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = CategoryIcons.Payments,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = "Private, 3-second tracking",
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "100% offline with zero internet permission. Choose how you want to start:",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))
        OutlinedTextField(
            value = nameInput,
            onValueChange = onNameChange,
            label = { Text("Your name (optional)") },
            placeholder = { Text("Used for greetings & summaries") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            shape = CardShape,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(16.dp))

        if (!postNotifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CardShape)
                    .clickable(onClick = onRequestPostNotif)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Allow Quick-Add notification bar",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Shows \"Today ₹X spent\" with instant inline typing — no extra Play Protect steps.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        Surface(
            shape = CardShape,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .clip(CardShape)
                .clickable(onClick = onUseManualOnly)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Quick-Add Only (Start immediately)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = "No SMS or special Android permissions needed. You can turn on auto-capture anytime in Settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            shape = CardShape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier
                .fillMaxWidth()
                .clip(CardShape)
                .clickable(onClick = onSetupAutoCapture)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Auto-Capture (Bank SMS + UPI Alerts) →",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = "Optional: requires unlocking Android's one-time \"Restricted settings\" for sideloaded apps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun OnboardingPageRestrictedAndSms(
    smsGranted: Boolean,
    smsImportProgress: SmsImportProgress?,
    incomeColor: androidx.compose.ui.graphics.Color,
    onOpenAppSettings: () -> Unit,
    onRequestSms: () -> Unit,
    onImportSms: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Auto-Capture: Step 1 of 2 (SMS)",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Android blocks SMS & Notification access on sideloaded apps until you unlock Restricted Settings once:",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(14.dp))

        Surface(
            shape = CardShape,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "A. Unlock Restricted Settings",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "1. Tap Open App Info below\n2. Tap ⋮ (top right) → Allow restricted settings\n3. Come back here",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onOpenAppSettings,
                    shape = PillShape,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Open App Info")
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            shape = CardShape,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "B. Grant SMS Permission",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                    if (smsGranted) {
                        Text(
                            text = "Granted ✓",
                            style = MaterialTheme.typography.labelMedium,
                            color = incomeColor
                        )
                    }
                }
                Text(
                    text = "Reads only bank/UPI transaction SMS locally. Never leaves your phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onRequestSms,
                    enabled = !smsGranted,
                    shape = PillShape,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (smsGranted) "SMS permission granted ✓" else "Allow SMS")
                }
                if (smsGranted) {
                    OutlinedButton(
                        onClick = onImportSms,
                        shape = PillShape,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Scan last 3 months of SMS")
                    }
                    if (smsImportProgress != null) {
                        if (!smsImportProgress.isDone && smsImportProgress.total > 0) {
                            LinearProgressIndicator(
                                progress = { smsImportProgress.processed.toFloat() / smsImportProgress.total.toFloat() },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else if (smsImportProgress.isDone) {
                            Text(
                                text = "Imported ${smsImportProgress.importedCount} transactions",
                                style = MaterialTheme.typography.bodySmall,
                                color = incomeColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingPageUpiAndBattery(
    notifAccessEnabled: Boolean,
    batteryIgnored: Boolean,
    incomeColor: androidx.compose.ui.graphics.Color,
    onOpenAppSettings: () -> Unit,
    onOpenNotifAccess: () -> Unit,
    onRequestBattery: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Auto-Capture: Step 2 of 2 (UPI)",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Optional: read payment confirmations from Google Pay, PhonePe, and BHIM for clean merchant names.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(14.dp))

        Surface(
            shape = CardShape,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "UPI Notification Access",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                    if (notifAccessEnabled) {
                        Text("Enabled ✓", style = MaterialTheme.typography.labelMedium, color = incomeColor)
                    }
                }
                Text(
                    text = "If \"Tracker UPI Capture\" is greyed out, tap App Info → ⋮ → Allow restricted settings first.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onOpenNotifAccess,
                    shape = PillShape,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (notifAccessEnabled) "Notification Access enabled ✓" else "Open Notification Access")
                }
                if (!notifAccessEnabled) {
                    TextButton(
                        onClick = onOpenAppSettings,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Open App Info")
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            shape = CardShape,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Background Reliability",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                    if (batteryIgnored) {
                        Text("Unrestricted ✓", style = MaterialTheme.typography.labelMedium, color = incomeColor)
                    }
                }
                Text(
                    text = "Keeps the Quick-Add notification and 9:30 PM review active after reboot.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onRequestBattery,
                    shape = PillShape,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (batteryIgnored) "Battery optimization disabled ✓" else "Disable Battery Optimization")
                }
            }
        }
    }
}
