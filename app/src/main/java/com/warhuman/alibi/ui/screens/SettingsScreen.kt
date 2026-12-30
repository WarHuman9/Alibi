package com.warhuman.alibi.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.function.Consumer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.seconds
import com.warhuman.alibi.MainActivity
import com.warhuman.alibi.compat.DeviceCompat
import com.warhuman.alibi.compat.model.WindowBlurInfo
import com.warhuman.alibi.compat.model.WindowBlurStatus
import com.warhuman.alibi.telecom.AppPreferences
import com.warhuman.alibi.telecom.TelecomHelper
import com.warhuman.alibi.telecom.TelecomPrefs
import com.warhuman.alibi.ui.components.CallStyleInfoSubtext
import com.warhuman.alibi.ui.components.CallStyleSelectionRow
import com.warhuman.alibi.ui.components.DeviceSetupCard
import com.warhuman.alibi.ui.components.DeviceSetupTutorialDialog
import com.warhuman.alibi.ui.components.FsiTutorialDialog
import com.warhuman.alibi.ui.components.SystemStatusDashboard
import com.warhuman.alibi.ui.components.ThemeSelectionRow
import com.warhuman.alibi.ui.components.rememberMinimumHold
import com.warhuman.alibi.ui.components.rememberSetupStepStatuses
import com.warhuman.alibi.ui.theme.AlibiTheme
import com.warhuman.alibi.util.RoleHelper

@Composable
fun SettingsScreen(
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val isInspectionMode = LocalInspectionMode.current
    val systemStatus = MainActivity.LocalSystemStatus.current
    val appPrefs = remember { AppPreferences.getInstance(context) }
    val acknowledgedGuides by appPrefs.acknowledgedSetupGuides.collectAsStateWithLifecycle()
    val setupStepAttempts by appPrefs.setupStepAttempts.collectAsStateWithLifecycle()
    val deviceSetupGuide = remember(context, isInspectionMode) {
        if (!isInspectionMode) DeviceCompat.getSetupGuide(context) else null
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    var blurInfo by remember(context, isInspectionMode) {
        mutableStateOf(
            if (!isInspectionMode) DeviceCompat.windowBlurInfo(context)
            else WindowBlurInfo(WindowBlurStatus.AVAILABLE)
        )
    }
    DisposableEffect(context, lifecycleOwner, isInspectionMode) {
        if (isInspectionMode) return@DisposableEffect onDispose {}
        val windowManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(WindowManager::class.java)
        } else {
            null
        }
        val blurListener = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Consumer<Boolean> { enabled ->
                blurInfo = DeviceCompat.windowBlurInfo(
                    context = context,
                    isCrossWindowBlurEnabledOverride = enabled
                )
            }
        } else {
            null
        }
        val powerSaveReceiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context, intent: Intent) {
                if (intent.action == PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) {
                    blurInfo = DeviceCompat.windowBlurInfo(context)
                }
            }
        }
        var skipInitialResume = true
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (skipInitialResume) {
                    skipInitialResume = false
                } else {
                    blurInfo = DeviceCompat.windowBlurInfo(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        skipInitialResume = false
        var isPowerSaveReceiverRegistered = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                ContextCompat.registerReceiver(
                    context,
                    powerSaveReceiver,
                    IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
                isPowerSaveReceiverRegistered = true
            } catch (_: Exception) {
                // Retain the value computed by DeviceCompat.windowBlurInfo(context).
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && windowManager != null && blurListener != null) {
            try {
                windowManager.addCrossWindowBlurEnabledListener(
                    ContextCompat.getMainExecutor(context),
                    blurListener
                )
            } catch (_: Exception) {
                // Retain the value computed by DeviceCompat.windowBlurInfo(context).
            }
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (isPowerSaveReceiverRegistered) {
                try {
                    context.unregisterReceiver(powerSaveReceiver)
                } catch (_: Exception) {
                    // Ignore if receiver registration failed or was already unregistered.
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && windowManager != null && blurListener != null) {
                try {
                    windowManager.removeCrossWindowBlurEnabledListener(blurListener)
                } catch (_: Exception) {
                    // Ignore if listener registration failed or service is unavailable.
                }
            }
        }
    }
    val blurUnavailableNotice = remember(context, blurInfo, isInspectionMode) {
        if (!isInspectionMode) DeviceCompat.getBlurUnavailableNotice(context, blurInfo)
        else null
    }
    var showFsiTutorial by remember { mutableStateOf(false) }
    var showDeviceSetupTutorial by remember { mutableStateOf(false) }
    val setupStepStatuses = rememberSetupStepStatuses(
        if (showDeviceSetupTutorial) deviceSetupGuide else null
    )

    if (showFsiTutorial) {
        FsiTutorialDialog(
            onDismissRequest = { showFsiTutorial = false },
            onOpenSystemSettings = {
                RoleHelper.openFullScreenIntentSettings(context)
            }
        )
    }

    if (showDeviceSetupTutorial && deviceSetupGuide != null) {
        DeviceSetupTutorialDialog(
            guide = deviceSetupGuide,
            stepStatuses = setupStepStatuses,
            stepAttempts = setupStepAttempts,
            onStepAction = { step ->
                appPrefs.recordSetupStepAttempt(step.id)
                DeviceCompat.launchStep(context, step)
            },
            onDismissRequest = {
                showDeviceSetupTutorial = false
                appPrefs.acknowledgeSetupGuide(deviceSetupGuide.id)
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Anchor 1: Permanent Diagnostic Dashboard at top of Settings
            SystemStatusDashboard(
                status = systemStatus,
                onRepair = {
                    if (!systemStatus.isFullScreenIntentGranted) {
                        RoleHelper.openFullScreenIntentSettings(context)
                        showFsiTutorial = true
                    } else {
                        (context as? MainActivity)?.triggerRepair()
                    }
                }
            )

            deviceSetupGuide?.let { guide ->
                DeviceSetupCard(
                    guide = guide,
                    isAcknowledged = acknowledgedGuides.contains(guide.id),
                    onOpenGuide = { showDeviceSetupTutorial = true }
                )
            }

            HorizontalDivider()

            val telecomHelper = remember { TelecomHelper(context) }
            val telecomPrefs = remember { if (!isInspectionMode) TelecomPrefs(context) else null }
            var isAirplaneModeOn by remember(telecomHelper, isInspectionMode) {
                mutableStateOf(if (!isInspectionMode) telecomHelper.isAirplaneModeOn() else false)
            }
            var isSimReinitializing by remember { mutableStateOf(false) }

            DisposableEffect(context, lifecycleOwner, telecomHelper, isInspectionMode) {
                if (isInspectionMode) return@DisposableEffect onDispose {}
                val airplaneReceiver = object : BroadcastReceiver() {
                    override fun onReceive(receiverContext: Context, intent: Intent) {
                        if (intent.action == Intent.ACTION_AIRPLANE_MODE_CHANGED) {
                            val nowOn = intent.getBooleanExtra("state", telecomHelper.isAirplaneModeOn())
                            if (isAirplaneModeOn && !nowOn) {
                                isSimReinitializing = true
                            } else if (nowOn) {
                                isSimReinitializing = false
                            }
                            isAirplaneModeOn = nowOn
                        }
                    }
                }
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        val nowOn = telecomHelper.isAirplaneModeOn()
                        if (isAirplaneModeOn && !nowOn) {
                            isSimReinitializing = true
                        } else if (nowOn) {
                            isSimReinitializing = false
                        }
                        isAirplaneModeOn = nowOn
                    }
                }
                var registered = false
                try {
                    ContextCompat.registerReceiver(
                        context,
                        airplaneReceiver,
                        IntentFilter(Intent.ACTION_AIRPLANE_MODE_CHANGED),
                        ContextCompat.RECEIVER_EXPORTED
                    )
                    registered = true
                } catch (_: Exception) {
                    // Retain the value read from telecomHelper.isAirplaneModeOn().
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                    if (registered) {
                        try {
                            context.unregisterReceiver(airplaneReceiver)
                        } catch (_: Exception) {
                            // Ignore if already unregistered.
                        }
                    }
                }
            }

            val liveSimsFlow = remember(
                telecomHelper,
                systemStatus.isPhonePermissionsGranted,
                systemStatus.isDialerRoleHeld,
                isInspectionMode
            ) {
                if (!isInspectionMode && systemStatus.isPhonePermissionsGranted) {
                    telecomHelper.liveSimAccounts
                        .map<List<TelecomHelper.SimAccount>, List<TelecomHelper.SimAccount>?> { it }
                } else {
                    null
                }
            }
            val rawLiveSims by if (liveSimsFlow != null) {
                liveSimsFlow.collectAsStateWithLifecycle(initialValue = null)
            } else {
                remember { mutableStateOf<List<TelecomHelper.SimAccount>?>(emptyList()) }
            }
            var lastKnownLiveSims by remember { mutableStateOf<List<TelecomHelper.SimAccount>?>(null) }
            LaunchedEffect(rawLiveSims, systemStatus.isPhonePermissionsGranted, isAirplaneModeOn) {
                if (!systemStatus.isPhonePermissionsGranted) {
                    lastKnownLiveSims = null
                    isSimReinitializing = false
                } else if (isAirplaneModeOn) {
                    lastKnownLiveSims = emptyList()
                } else if (rawLiveSims != null) {
                    lastKnownLiveSims = rawLiveSims
                    if (rawLiveSims.orEmpty().isNotEmpty()) {
                        isSimReinitializing = false
                    }
                }
            }
            LaunchedEffect(isSimReinitializing, isAirplaneModeOn) {
                if (isSimReinitializing && !isAirplaneModeOn) {
                    delay(7.seconds)
                    isSimReinitializing = false
                }
            }
            val liveSims = if (isAirplaneModeOn) emptyList() else (rawLiveSims ?: lastKnownLiveSims ?: emptyList())
            val preferredSimId by appPrefs.preferredSimId.collectAsStateWithLifecycle()
            val proximityEnabled by appPrefs.proximityEnabled.collectAsStateWithLifecycle()
            val cloakingEnabled by appPrefs.cloakingEnabled.collectAsStateWithLifecycle()
            val cloakingTimingSeconds by appPrefs.cloakingTimingSeconds.collectAsStateWithLifecycle()
            val deepLinkTarget by appPrefs.deepLinkTarget.collectAsStateWithLifecycle()
            val themeMode by appPrefs.themeMode.collectAsStateWithLifecycle()
            val callScreenStyle by appPrefs.callScreenStyle.collectAsStateWithLifecycle()

            val isSimChecking = systemStatus.isPhonePermissionsGranted &&
                !isInspectionMode &&
                !isAirplaneModeOn &&
                (systemStatus.isDetectingDefaultSim || lastKnownLiveSims == null || (isSimReinitializing && liveSims.isEmpty()))
            val showDetectingSim = rememberMinimumHold(active = isSimChecking, minDurationMs = 600L)

            LaunchedEffect(
                liveSims.isNotEmpty(),
                preferredSimId,
                isAirplaneModeOn,
                systemStatus.isPhonePermissionsGranted,
                isInspectionMode
            ) {
                if (!isInspectionMode &&
                    systemStatus.isPhonePermissionsGranted &&
                    !isAirplaneModeOn &&
                    preferredSimId == AppPreferences.AUTOMATIC &&
                    liveSims.isNotEmpty()
                ) {
                    (context as? MainActivity)?.retryAutomaticSimDetection()
                }
            }

            SettingsSectionHeader("Telecom & SIM Management")
            var simDropdownExpanded by remember { mutableStateOf(false) }

            val currentSimAccount = remember(preferredSimId, liveSims) {
                liveSims.find { it.handle.id == preferredSimId }
            }
            val needsPersistedFallback = !isInspectionMode &&
                systemStatus.isPhonePermissionsGranted &&
                !isAirplaneModeOn &&
                preferredSimId != AppPreferences.ASK_EACH_TIME &&
                preferredSimId != AppPreferences.AUTOMATIC &&
                currentSimAccount == null &&
                liveSims.isNotEmpty()
            val persistedFallbackLabel by produceState<String?>(
                initialValue = null,
                key1 = preferredSimId,
                key2 = needsPersistedFallback,
                key3 = telecomPrefs
            ) {
                value = if (needsPersistedFallback && telecomPrefs != null) {
                    withContext(Dispatchers.IO) {
                        if (telecomPrefs.getPersistedSimHandle()?.id == preferredSimId) {
                            telecomPrefs.getPersistedSimLabel()
                        } else {
                            null
                        }
                    }
                } else {
                    null
                }
            }
            val currentLabel = when {
                !systemStatus.isPhonePermissionsGranted -> {
                    if (preferredSimId == AppPreferences.ASK_EACH_TIME) {
                        "Ask Each Time • Phone permission required"
                    } else {
                        "Phone permission required"
                    }
                }
                preferredSimId == AppPreferences.ASK_EACH_TIME -> "Ask Each Time"
                isAirplaneModeOn -> "No SIM available (Airplane mode)"
                showDetectingSim -> if (preferredSimId == AppPreferences.AUTOMATIC) "Detecting default SIM..." else "Detecting SIMs..."
                preferredSimId == AppPreferences.AUTOMATIC -> if (liveSims.isNotEmpty()) "Detecting default SIM..." else "No SIM available"
                currentSimAccount != null -> currentSimAccount.label
                liveSims.isEmpty() -> "No SIM available"
                else -> "${persistedFallbackLabel ?: preferredSimId.replace("_", " ")} (Unavailable)"
            }

            Surface(
                onClick = { simDropdownExpanded = true },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Preferred SIM Mode", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ) {
                                Text(
                                    text = "Default",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if ((showDetectingSim || (preferredSimId == AppPreferences.AUTOMATIC && liveSims.isNotEmpty())) &&
                                !isAirplaneModeOn &&
                                systemStatus.isPhonePermissionsGranted &&
                                preferredSimId != AppPreferences.ASK_EACH_TIME
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(12.dp),
                                    strokeWidth = 1.5.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(currentLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Box {
                        Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
                        DropdownMenu(
                            expanded = simDropdownExpanded,
                            onDismissRequest = { simDropdownExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Ask Each Time", fontWeight = if (preferredSimId == AppPreferences.ASK_EACH_TIME) FontWeight.Bold else FontWeight.Normal)
                                        if (preferredSimId == AppPreferences.ASK_EACH_TIME) {
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                },
                                onClick = {
                                    appPrefs.setPreferredSimIdAndPersistHandle(AppPreferences.ASK_EACH_TIME) {
                                        telecomPrefs?.setPersistedSimHandle(null)
                                    }
                                    simDropdownExpanded = false
                                }
                            )
                            if (liveSims.isNotEmpty()) {
                                HorizontalDivider()
                                liveSims.forEach { sim ->
                                    val isSelected = sim.handle.id == preferredSimId
                                    DropdownMenuItem(
                                        text = {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Column {
                                                    Text(sim.label, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                                                    sim.address?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                                }
                                                if (isSelected) {
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                                }
                                            }
                                        },
                                        onClick = {
                                            appPrefs.setPreferredSimIdAndPersistHandle(sim.handle.id) {
                                                telecomPrefs?.setPersistedSimHandle(sim.handle, sim.label)
                                            }
                                            simDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            SettingsSectionHeader("Hardware & Protection Control")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { appPrefs.setProximityEnabled(!proximityEnabled) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Proximity Sensor Screen-Off", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Text("Turns off display during active calls when held to the ear", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = proximityEnabled, onCheckedChange = { appPrefs.setProximityEnabled(it) })
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { appPrefs.setCloakingEnabled(!cloakingEnabled) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("State Cloaking Watchdog", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Text("Protects background simulated calls from Android 15+ process kills", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = cloakingEnabled, onCheckedChange = { appPrefs.setCloakingEnabled(it) })
            }

            if (cloakingEnabled) {
                Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    Text("Cloaking Trigger Delay (${cloakingTimingSeconds}s)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Slider(
                        value = cloakingTimingSeconds.toFloat(),
                        onValueChange = { appPrefs.setCloakingTimingSeconds(it.toInt()) },
                        valueRange = 5f..120f,
                        steps = 22
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Setting trigger delay too high or disabling cloaking may cause Android 15+ to terminate long background simulated calls early.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            HorizontalDivider()

            SettingsSectionHeader("External Links & Deep-Links")
            Text("External Phone Number Action Target", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val targets = listOf("DialPad" to 0, "Simulate" to 1, "SearchBar" to 2, "Profile" to 3)
                targets.forEachIndexed { index, (label, targetValue) ->
                    SegmentedButton(
                        selected = deepLinkTarget == targetValue,
                        onClick = { appPrefs.setDeepLinkTarget(targetValue) },
                        shape = SegmentedButtonDefaults.itemShape(index, targets.size)
                    ) {
                        Text(label, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            HorizontalDivider()

            SettingsSectionHeader("Appearance & Customization")
            Text("App Theme", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ThemeSelectionRow(
                selectedThemeMode = themeMode,
                onThemeSelected = { appPrefs.setThemeMode(it) }
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text("Active Call Screen Visual Style", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            CallStyleInfoSubtext(blurUnavailableNotice = blurUnavailableNotice)
            Spacer(modifier = Modifier.height(4.dp))
            CallStyleSelectionRow(
                selectedStyle = callScreenStyle,
                currentThemeMode = themeMode,
                blurStatus = blurInfo.status,
                onStyleSelected = { appPrefs.setCallScreenStyle(it) }
            )
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary
    )
}

@Preview(showBackground = true, heightDp = 1440)
@Composable
fun SettingsScreenPreview() {
    AlibiTheme {
        SettingsScreen(onBackClick = {})
    }
}
