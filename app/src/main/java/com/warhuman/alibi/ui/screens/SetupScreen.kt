package com.warhuman.alibi.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.provider.CallLog
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.ReportDrawnWhen
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.warhuman.alibi.MainActivity
import com.warhuman.alibi.telecom.AppPreferences
import com.warhuman.alibi.telecom.CallStateManager
import com.warhuman.alibi.telecom.TelecomHelper
import com.warhuman.alibi.telecom.TelecomPrefs
import com.warhuman.alibi.ui.components.*
import com.warhuman.alibi.ui.theme.AlibiTheme
import com.warhuman.alibi.util.CallLogHelper
import com.warhuman.alibi.util.RoleHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*
import kotlin.time.Duration.Companion.seconds

/**
 * Periodic ticker component updating timing state.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LiveTicker(
    isTimeManuallySet: Boolean,
    datePickerState: DatePickerState,
    timePickerState: TimePickerState,
    onSecondsChange: (Int) -> Unit
) {
    val isInspectionMode = androidx.compose.ui.platform.LocalInspectionMode.current
    if (!isTimeManuallySet && !isInspectionMode) {
        LaunchedEffect(Unit) {
            while (true) {
                val now = Calendar.getInstance()
                // Convert local Year, Month, Day to UTC Midnight for DatePickerState
                val utcTodayMillis = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                    clear()
                    set(now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH))
                }.timeInMillis

                datePickerState.selectedDateMillis = utcTodayMillis
                timePickerState.hour = now.get(Calendar.HOUR_OF_DAY)
                timePickerState.minute = now.get(Calendar.MINUTE)
                onSecondsChange(now.get(Calendar.SECOND))
                delay(1.seconds)
            }
        }
    }
}

/**
 * Main Setup/Simulate screen. Configures parameters for new simulated calls.
 */
@SuppressLint("MissingPermission")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(
    deeplinkNumber: String? = null,
    onConsumeDeeplink: () -> Unit = {},
    onNavigateToCall: (String) -> Unit,
    onNavigateToSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isInspectionMode = androidx.compose.ui.platform.LocalInspectionMode.current
    val telecomHelper = remember { if (!isInspectionMode) TelecomHelper(context) else null }
    val telecomPrefs = remember { if (!isInspectionMode) TelecomPrefs(context) else null }
    val callLogHelper = remember { if (!isInspectionMode) CallLogHelper.getInstance(context) else null }
    val is24Hour = remember(context) {
        if (!isInspectionMode) {
            try { DateFormat.is24HourFormat(context) } catch (_: Exception) { true }
        } else true
    }
    
    val systemStatus = MainActivity.LocalSystemStatus.current
    val isBusy by CallStateManager.isBusy.collectAsStateWithLifecycle()
    val busyMessage by CallStateManager.busyMessage.collectAsStateWithLifecycle()
    
    if (!isInspectionMode) {
        ReportDrawnWhen { true }
    }
    
    // --- Main States ---
    var phoneNumber by rememberSaveable { mutableStateOf("") }
    var selectedContactName by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(deeplinkNumber) {
        deeplinkNumber?.let { number ->
            phoneNumber = number
            onConsumeDeeplink()
        }
    }
    var isDialerHeld by remember { mutableStateOf(false) }
    var callDirection by rememberSaveable { mutableIntStateOf(CallLog.Calls.INCOMING_TYPE) }
    var durationSeconds by rememberSaveable { mutableStateOf("") }
    var autoAnswerDelay by rememberSaveable { mutableStateOf("5") }

    // Advanced Metadata
    var showAdvanced by rememberSaveable { mutableStateOf(false) }
    var networkType by rememberSaveable { mutableIntStateOf(0) } // 0: Std, 1: HD
    var callTypeMetadata by rememberSaveable { mutableIntStateOf(0) } // 0: Voice, 1: Video
    var callOrigin by rememberSaveable { mutableIntStateOf(0) } // 0: Cell, 1: Wi-Fi

    // --- Live Timing logic ---
    var isTimeManuallySet by rememberSaveable { mutableStateOf(false) }
    var selectedSeconds by rememberSaveable { mutableIntStateOf(Calendar.getInstance().get(Calendar.SECOND)) }

    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = System.currentTimeMillis())
    val timePickerState = rememberTimePickerState(
        initialHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        initialMinute = Calendar.getInstance().get(Calendar.MINUTE),
        is24Hour = is24Hour
    )

    LiveTicker(
        isTimeManuallySet = isTimeManuallySet,
        datePickerState = datePickerState,
        timePickerState = timePickerState,
        onSecondsChange = { selectedSeconds = it }
    )

    val fallbackFlow = remember { kotlinx.coroutines.flow.flowOf(emptyList<TelecomHelper.SimAccount>()) }
    val liveSims by (telecomHelper?.liveSimAccounts ?: fallbackFlow)
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val simAccounts = remember(liveSims, isInspectionMode) {
        if (isInspectionMode) {
            val mockHandle1 = android.telecom.PhoneAccountHandle(
                android.content.ComponentName("com.warhuman.alibi", "CallService"), "sim1"
            )
            val mockHandle2 = android.telecom.PhoneAccountHandle(
                android.content.ComponentName("com.warhuman.alibi", "CallService"), "esim"
            )
            listOf(
                TelecomHelper.SimAccount(mockHandle1, "SIM 1", "tel:+15550199100"),
                TelecomHelper.SimAccount(mockHandle2, "eSIM", "tel:+15550199200")
            )
        } else if (liveSims.isNotEmpty()) {
            liveSims
        } else {
            // Offline / Airplane Mode Fallback: Use Persisted TelecomPrefs Mimic SIM for simulated calls
            val persistedHandle = telecomPrefs?.getPersistedSimHandle()
            val persistedLabel = telecomPrefs?.getPersistedSimLabel() ?: "Simulated SIM"
            if (persistedHandle != null) {
                listOf(TelecomHelper.SimAccount(persistedHandle, persistedLabel, null))
            } else {
                emptyList()
            }
        }
    }
    val appPrefs = remember { AppPreferences.getInstance(context) }
    val preferredSimId by appPrefs.preferredSimId.collectAsStateWithLifecycle()
    val preferredSimMode by appPrefs.preferredSimMode.collectAsStateWithLifecycle()
    var selectedSim by remember { mutableStateOf<TelecomHelper.SimAccount?>(null) }
    var lastReconciledPreferredSimId by remember { mutableStateOf<String?>(null) }

    // --- Lifecycle Sync ---
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsStateWithLifecycle()
    LaunchedEffect(simAccounts, lifecycleState, preferredSimId, preferredSimMode) {
        if (!isInspectionMode) {
            val isHeld = withContext(Dispatchers.IO) { RoleHelper.isDialerRoleHeld(context) }
            isDialerHeld = isHeld

            val preferredChanged = lastReconciledPreferredSimId != preferredSimId
            val currentStillAvailable = selectedSim?.let { current ->
                simAccounts.find { it.handle == current.handle || it.handle.id == current.handle.id }
            }
            if (preferredChanged || (preferredSimMode != 0 && currentStillAvailable == null)) {
                selectedSim = if (preferredSimMode != 0) {
                    val preferredSpecificId = preferredSimId.takeIf {
                        it != AppPreferences.AUTOMATIC && it != AppPreferences.ASK_EACH_TIME
                    }
                    val persistedHandle = if (preferredSpecificId == null) {
                        withContext(Dispatchers.IO) { telecomPrefs?.getPersistedSimHandle() }
                    } else {
                        null
                    }
                    when {
                        preferredSpecificId != null -> simAccounts.find { it.handle.id == preferredSpecificId }
                        persistedHandle != null -> simAccounts.find { it.handle == persistedHandle || it.handle.id == persistedHandle.id }
                        else -> null
                    } ?: simAccounts.firstOrNull()
                } else {
                    null
                }
                lastReconciledPreferredSimId = preferredSimId
            } else if (currentStillAvailable != null) {
                selectedSim = currentStillAvailable
            } else if (selectedSim != null) {
                selectedSim = null
            }

            // Automatic Network Detection (Smart Defaults)
            if (lifecycleState == Lifecycle.State.RESUMED && telecomHelper != null) {
                val snapshot = telecomHelper.getNetworkSnapshot()
                if (!showAdvanced) {
                    networkType = if (snapshot.isHdCapable) 1 else 0
                    callOrigin = if (snapshot.isWifiCallingActive) 1 else 0
                }
            }
        } else if (selectedSim == null) {
            selectedSim = simAccounts.firstOrNull()
        }
    }

    val isReady by remember(systemStatus) {
        derivedStateOf {
            systemStatus.isDialerRoleHeld && 
            systemStatus.isCallLogGranted && 
            systemStatus.isNotificationsGranted && 
            systemStatus.isRegistryWarmedUp
        }
    }

    val isExpanded = if (!isInspectionMode) {
        val windowAdaptiveInfo = currentWindowAdaptiveInfoV2()
        windowAdaptiveInfo.windowSizeClass.isWidthAtLeastBreakpoint(androidx.window.core.layout.WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
    } else false

    // --- Internal Helpers ---
    fun getSelectedTimestamp(): Long {
        val selectedDateMillis = datePickerState.selectedDateMillis ?: System.currentTimeMillis()
        // Extract Year, Month, Day in UTC (matching DatePickerState representation)
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = selectedDateMillis
        }

        // Apply Year, Month, Day to local Calendar alongside timePickerState hour/minute/seconds
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
            set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, timePickerState.hour)
            set(Calendar.MINUTE, timePickerState.minute)
            set(Calendar.SECOND, selectedSeconds)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    val featureFlags by remember(networkType, callTypeMetadata, callOrigin) {
        derivedStateOf {
            var flags = 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (networkType == 1) flags = flags or CallLog.Calls.FEATURES_HD_CALL
                if (callTypeMetadata == 1) flags = flags or CallLog.Calls.FEATURES_VIDEO
                if (callOrigin == 1) flags = flags or CallLog.Calls.FEATURES_WIFI
            }
            flags
        }
    }

    // --- UI Logic ---
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showContactPicker by remember { mutableStateOf(false) }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (!isInspectionMode) {
            scope.launch {
                val isHeld = withContext(Dispatchers.IO) { RoleHelper.isDialerRoleHeld(context) }
                isDialerHeld = isHeld
            }
        }
    }

    // Dialog Rendering
    if (showDatePicker) {
        DatePickerDialog(onDismissRequest = { showDatePicker = false }, confirmButton = { TextButton(onClick = { showDatePicker = false }) { Text("OK") } }) {
            DatePicker(state = datePickerState)
        }
    }
    if (showTimePicker) {
        TimePickerDialog(state = timePickerState, onDismiss = { showTimePicker = false }, onConfirm = { showTimePicker = false })
    }
    if (showContactPicker) {
        ContactPickerDialog(
            onDismissRequest = { showContactPicker = false },
            onContactSelected = { number, name ->
                phoneNumber = number
                selectedContactName = name
                showContactPicker = false
            }
        )
    }

    val formContent = @Composable {
        SetupForm(
            callDirection = callDirection,
            onCallDirectionChange = { callDirection = it },
            simAccounts = simAccounts,
            selectedSim = selectedSim,
            onSimSelected = { 
                selectedSim = it
            },
            phoneNumber = phoneNumber,
            onPhoneNumberChange = { 
                phoneNumber = it 
                selectedContactName = null
            },
            onPickContactClick = { showContactPicker = true },
            durationSeconds = durationSeconds,
            onDurationChange = { durationSeconds = it },
            autoAnswerDelay = autoAnswerDelay,
            onDelayChange = { autoAnswerDelay = it },
            datePickerState = datePickerState,
            timePickerState = timePickerState,
            selectedSeconds = selectedSeconds,
            onSecondsChange = { selectedSeconds = it; isTimeManuallySet = true },
            onShowDatePicker = { showDatePicker = true; isTimeManuallySet = true },
            onShowTimePicker = { showTimePicker = true; isTimeManuallySet = true },
            onRefreshTime = {
                isTimeManuallySet = false
                val now = Calendar.getInstance()
                datePickerState.selectedDateMillis = now.timeInMillis
                timePickerState.hour = now.get(Calendar.HOUR_OF_DAY)
                timePickerState.minute = now.get(Calendar.MINUTE)
                selectedSeconds = now.get(Calendar.SECOND)
            },
            showAdvanced = showAdvanced,
            onAdvancedExpandedChange = { expanded ->
                showAdvanced = expanded
                if (expanded) {
                    scope.launch {
                        if (telecomHelper != null) {
                            val snap = telecomHelper.getNetworkSnapshot()
                            networkType = if (snap.isHdCapable) 1 else 0
                            callOrigin = if (snap.isWifiCallingActive) 1 else 0
                        }
                    }
                }
            },
            networkType = networkType,
            onNetworkChange = { networkType = it },
            callTypeMetadata = callTypeMetadata,
            onCallTypeChange = { callTypeMetadata = it },
            callOrigin = callOrigin,
            onOriginChange = { callOrigin = it },
            isDialerHeld = isDialerHeld,
            onRequestRole = { (context as? Activity)?.let { requestDialerRole(it, roleLauncher) } },
            onRegisterOnly = {
                if (preferredSimMode == 0 && selectedSim == null) {
                    Toast.makeText(context, "Kindly select a SIM identity", Toast.LENGTH_SHORT).show()
                } else {
                    scope.launch {
                        try {
                            val customTime = getSelectedTimestamp()
                            callLogHelper?.insertCallLog(
                                phoneNumber, 
                                durationSeconds.toLongOrNull() ?: 0L, 
                                customTime, 
                                callDirection, 
                                selectedSim?.handle, 
                                featureFlags
                            )
                            Toast.makeText(context, "Call registered in log", Toast.LENGTH_SHORT).show()
                            if (preferredSimMode == 0) {
                                selectedSim = null
                            }
                        } catch (e: Exception) {
                            Toast.makeText(context, "Failed to register call log: ${e.message}", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        floatingActionButton = {
            if (isReady && phoneNumber.isNotBlank()) {
                StartCallFAB(enabled = !isBusy) {
                    if (preferredSimMode == 0 && selectedSim == null) {
                        Toast.makeText(context, "Kindly select a SIM identity", Toast.LENGTH_SHORT).show()
                        return@StartCallFAB
                    }
                    val customTime = getSelectedTimestamp()
                    val parsedDuration = if (durationSeconds.isBlank() || durationSeconds == "0") 0L else durationSeconds.toLongOrNull() ?: 0L
                    val duration = parsedDuration.coerceIn(0L, 86400L)
                    scope.launch {
                        try {
                            val launchedCallId = if (callDirection == CallLog.Calls.OUTGOING_TYPE) {
                                telecomHelper?.startOutgoingCall(phoneNumber, autoAnswerDelay.toIntOrNull() ?: 0, customTime, duration, selectedSim?.handle, featureFlags, selectedContactName)
                            } else {
                                telecomHelper?.startIncomingCall(phoneNumber, callDirection, customTime, duration, selectedSim?.handle, featureFlags, selectedContactName)
                            }
                            if (preferredSimMode == 0) {
                                selectedSim = null
                            }
                            if (!launchedCallId.isNullOrBlank()) {
                                onNavigateToCall(launchedCallId)
                            }
                        } catch (e: Exception) {
                            Toast.makeText(context, "Failed to start call: ${e.message}", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    ) { padding ->
        Row(
            modifier = Modifier.padding(padding).fillMaxSize().padding(horizontal = if (isExpanded) 32.dp else 16.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 16.dp)
            ) {
                SetupHeader()

                IntegrationStatusBanner(status = systemStatus, onNavigateToSettings = onNavigateToSettings)

                val currentCallId by CallStateManager.currentCallId.collectAsStateWithLifecycle()
                val activeCalls by CallStateManager.activeCalls.collectAsStateWithLifecycle()
                val targetCallId = currentCallId ?: activeCalls.values.firstOrNull {
                    it.state != android.telecom.Call.STATE_DISCONNECTED &&
                    it.state != android.telecom.Call.STATE_DISCONNECTING
                }?.id

                if (isBusy && busyMessage != null) {
                    BusyBanner(
                        message = busyMessage!!,
                        onClick = { MainActivity.launchInCallActivity(context, targetCallId) }
                    )
                }

                if (!isExpanded) {
                    formContent()
                } else {
                    Spacer(Modifier.height(16.dp))
                    Text("Ready to simulate secure calls. Configure your parameters on the right.", style = MaterialTheme.typography.bodyLarge)
                }
            }

            if (isExpanded) {
                Column(
                    modifier = Modifier
                        .weight(1.5f)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 16.dp)
                ) {
                    formContent()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetupForm(
    callDirection: Int,
    onCallDirectionChange: (Int) -> Unit,
    simAccounts: List<TelecomHelper.SimAccount>,
    selectedSim: TelecomHelper.SimAccount?,
    onSimSelected: (TelecomHelper.SimAccount) -> Unit,
    phoneNumber: String,
    onPhoneNumberChange: (String) -> Unit,
    onPickContactClick: () -> Unit,
    durationSeconds: String,
    onDurationChange: (String) -> Unit,
    autoAnswerDelay: String,
    onDelayChange: (String) -> Unit,
    datePickerState: DatePickerState,
    timePickerState: TimePickerState,
    selectedSeconds: Int,
    onSecondsChange: (Int) -> Unit,
    onShowDatePicker: () -> Unit,
    onShowTimePicker: () -> Unit,
    onRefreshTime: () -> Unit,
    showAdvanced: Boolean,
    onAdvancedExpandedChange: (Boolean) -> Unit,
    networkType: Int,
    onNetworkChange: (Int) -> Unit,
    callTypeMetadata: Int,
    onCallTypeChange: (Int) -> Unit,
    callOrigin: Int,
    onOriginChange: (Int) -> Unit,
    isDialerHeld: Boolean,
    onRequestRole: () -> Unit,
    onRegisterOnly: () -> Unit
) {
    val is24Hour = timePickerState.is24hour
    val dateFormatter = remember { SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()) }
    val timeFormatter = remember(is24Hour) { SimpleDateFormat(if (is24Hour) "HH:mm" else "hh:mm a", Locale.getDefault()) }

    Column {
        SectionTitle("Call Direction")
        DirectionPicker(current = callDirection, onSelected = onCallDirectionChange)

        Spacer(Modifier.height(8.dp))

        if (simAccounts.isNotEmpty()) {
            SectionTitle("SIM Identity")
            SimPicker(accounts = simAccounts, selected = selectedSim, onSelected = onSimSelected)
            Spacer(Modifier.height(8.dp))
        }

        PhoneNumberField(
            value = phoneNumber, 
            onValueChange = onPhoneNumberChange,
            onPickContactClick = onPickContactClick
        )

        Spacer(Modifier.height(8.dp))

        DurationFields(
            duration = durationSeconds, onDurationChange = onDurationChange,
            showDelay = (callDirection == CallLog.Calls.OUTGOING_TYPE),
            delay = autoAnswerDelay, onDelayChange = onDelayChange,
            isMissed = (callDirection == CallLog.Calls.MISSED_TYPE)
        )

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        
        CustomStartTimeSection(
            dateText = datePickerState.selectedDateMillis?.let {
                val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = it }
                val localCal = Calendar.getInstance().apply {
                    set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                    set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                    set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                }
                dateFormatter.format(localCal.time)
            } ?: "Select Date",
            timeText = Calendar.getInstance().apply { 
                set(Calendar.HOUR_OF_DAY, timePickerState.hour)
                set(Calendar.MINUTE, timePickerState.minute) 
            }.let { timeFormatter.format(it.time) },
            seconds = selectedSeconds,
            onSecondsChange = onSecondsChange,
            onShowDatePicker = onShowDatePicker,
            onShowTimePicker = onShowTimePicker,
            onRefresh = onRefreshTime
        )

        Spacer(Modifier.height(8.dp))
        HorizontalDivider(Modifier.padding(vertical = 4.dp))

        AdvancedDetailsSection(
            expanded = showAdvanced,
            onExpandedChange = onAdvancedExpandedChange,
            networkType = networkType, onNetworkChange = onNetworkChange,
            callType = callTypeMetadata, onCallTypeChange = onCallTypeChange,
            origin = callOrigin, onOriginChange = onOriginChange
        )

        Spacer(Modifier.height(8.dp))

        DialerRoleSection(
            isDialerHeld = isDialerHeld,
            onRequestRole = onRequestRole,
            onRegisterOnly = onRegisterOnly,
            canRegister = phoneNumber.isNotBlank()
        )
    }
}

@Preview(showBackground = true)
@Composable
fun SetupScreenPreview() {
    AlibiTheme {
        SetupScreen(onNavigateToCall = {})
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Preview(showBackground = true, name = "Setup Form Multi-SIM Preview")
@Composable
fun SetupFormPreview() {
    AlibiTheme {
        val mockHandle1 = android.telecom.PhoneAccountHandle(
            android.content.ComponentName("com.warhuman.alibi", "CallService"), "sim1"
        )
        val mockHandle2 = android.telecom.PhoneAccountHandle(
            android.content.ComponentName("com.warhuman.alibi", "CallService"), "esim"
        )
        val mockSims = listOf(
            TelecomHelper.SimAccount(mockHandle1, "SIM 1", "tel:+15550199100"),
            TelecomHelper.SimAccount(mockHandle2, "eSIM", "tel:+15550199200")
        )
        val datePickerState = rememberDatePickerState()
        val timePickerState = rememberTimePickerState()
        Surface(modifier = Modifier.padding(16.dp)) {
            SetupForm(
                callDirection = CallLog.Calls.INCOMING_TYPE,
                onCallDirectionChange = {},
                simAccounts = mockSims,
                selectedSim = mockSims.first(),
                onSimSelected = {},
                phoneNumber = "+1 555-019-9100",
                onPhoneNumberChange = {},
                onPickContactClick = {},
                durationSeconds = "60",
                onDurationChange = {},
                autoAnswerDelay = "5",
                onDelayChange = {},
                datePickerState = datePickerState,
                timePickerState = timePickerState,
                selectedSeconds = 0,
                onSecondsChange = {},
                onShowDatePicker = {},
                onShowTimePicker = {},
                onRefreshTime = {},
                showAdvanced = true,
                onAdvancedExpandedChange = {},
                networkType = 1,
                onNetworkChange = {},
                callTypeMetadata = 0,
                onCallTypeChange = {},
                callOrigin = 0,
                onOriginChange = {},
                isDialerHeld = true,
                onRequestRole = {},
                onRegisterOnly = {}
            )
        }
    }
}
