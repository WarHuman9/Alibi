package com.warhuman.alibi.ui.screens

import android.annotation.SuppressLint
import android.util.Log
import android.widget.Toast
import android.provider.CallLog
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.warhuman.alibi.MainActivity
import com.warhuman.alibi.ui.MainViewModel
import com.warhuman.alibi.telecom.AppPreferences
import com.warhuman.alibi.telecom.CallMetadata
import com.warhuman.alibi.telecom.CallStateManager
import com.warhuman.alibi.telecom.TelecomHelper
import com.warhuman.alibi.telecom.TelecomPrefs
import com.warhuman.alibi.ui.components.AskEachTimeSimDialog
import com.warhuman.alibi.ui.components.DialerRefreshContainer
import com.warhuman.alibi.ui.components.EmptyStateView
import com.warhuman.alibi.ui.components.rememberMinimumHold
import com.warhuman.alibi.util.CallLogHelper
import com.warhuman.alibi.util.ContactResolver
import androidx.compose.ui.tooling.preview.Preview
import com.warhuman.alibi.ui.theme.AlibiTheme
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class PhoneSubTab { RECENTS, CONTACTS }

/**
 * Main Dialer interface. Manages sub-tabs, search, and the interactive dial pad.
 */
@Composable
fun DialerScreen(
    mainViewModel: MainViewModel = viewModel(),
    onNavigateToContactProfile: (phoneNumber: String, contactName: String?) -> Unit = { _, _ -> },
    onNavigateToSettings: () -> Unit = {}
) {
    val deeplinkNumber by mainViewModel.deeplinkNumber.collectAsStateWithLifecycle()
    DialerScreenContent(
        deeplinkNumber = deeplinkNumber,
        onConsumeDeeplink = { mainViewModel.consumeDeeplink() },
        onRefreshStatus = { mainViewModel.refreshStatus() },
        onNavigateToContactProfile = onNavigateToContactProfile,
        onNavigateToSettings = onNavigateToSettings
    )
}

@Composable
private fun DialerScreenContent(
    deeplinkNumber: String?,
    onConsumeDeeplink: () -> Unit,
    onRefreshStatus: () -> Unit = {},
    onNavigateToContactProfile: (phoneNumber: String, contactName: String?) -> Unit,
    onNavigateToSettings: () -> Unit = {},
    previewBusyMessage: String? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isInspectionMode = androidx.compose.ui.platform.LocalInspectionMode.current
    val telecomHelper = remember { if (!isInspectionMode) TelecomHelper(context) else null }
    val telecomPrefs = remember { if (!isInspectionMode) TelecomPrefs(context) else null }
    val callLogHelper = remember { CallLogHelper.getInstance(context) }
    
    val isBusy by if (!isInspectionMode) {
        CallStateManager.isBusy.collectAsStateWithLifecycle()
    } else {
        remember(previewBusyMessage) { mutableStateOf(previewBusyMessage != null) }
    }
    val busyMessage by if (!isInspectionMode) {
        CallStateManager.busyMessage.collectAsStateWithLifecycle()
    } else {
        remember(previewBusyMessage) { mutableStateOf(previewBusyMessage) }
    }
    
    val systemStatus = MainActivity.LocalSystemStatus.current

    var selectedTab by rememberSaveable { mutableStateOf(PhoneSubTab.RECENTS) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var textFieldValue by remember { mutableStateOf(TextFieldValue(text = "")) }
    val phoneNumber = textFieldValue.text

    var dialPadVisible by rememberSaveable { mutableStateOf(false) }

    val appPrefs = remember { AppPreferences.getInstance(context) }
    val preferredSimId by appPrefs.preferredSimId.collectAsStateWithLifecycle()
    val preferredSimMode by appPrefs.preferredSimMode.collectAsStateWithLifecycle()
    val deepLinkTarget by appPrefs.deepLinkTarget.collectAsStateWithLifecycle()
    var isAskEachTimeActive by remember(preferredSimMode) { mutableStateOf(preferredSimMode == 0) }
    var showAskEachTimeDialog by remember { mutableStateOf(false) }

    // Sync phoneNumber with deep-links
    LaunchedEffect(deeplinkNumber, deepLinkTarget) {
        deeplinkNumber?.let { number ->
            if (deepLinkTarget == 0) { // DialPad
                textFieldValue = TextFieldValue(text = number, selection = TextRange(number.length))
                dialPadVisible = true
                onConsumeDeeplink()
                selectedTab = PhoneSubTab.RECENTS
            } else if (deepLinkTarget == 2) { // SearchBar
                searchQuery = number
                onConsumeDeeplink()
                selectedTab = PhoneSubTab.RECENTS
            }
        }
    }
    
    // --- Reactive Data ---
    var refreshKey by remember { mutableIntStateOf(0) }
    var isRefreshing by remember { mutableStateOf(false) }
    var pendingRefreshKey by remember { mutableStateOf<Int?>(null) }
    var callsRefreshedKey by remember { mutableIntStateOf(0) }
    var simsRefreshedKey by remember { mutableIntStateOf(0) }
    var contactsRefreshedKey by remember { mutableIntStateOf(0) }
    val onManualRefresh: () -> Unit = {
        if (!isRefreshing && !isInspectionMode) {
            ContactResolver.clearCache()
            val nextKey = refreshKey + 1
            refreshKey = nextKey
            pendingRefreshKey = nextKey
            isRefreshing = true
            onRefreshStatus()
        }
    }

    var callLimit by rememberSaveable { mutableIntStateOf(200) }
    val hasCallLogPermission = systemStatus.isCallLogGranted
    val isStatusInitialized = systemStatus.isStatusInitialized
    val recentCallsFlow = remember(
        hasCallLogPermission,
        isStatusInitialized,
        refreshKey,
        isInspectionMode
    ) {
        if (hasCallLogPermission && isStatusInitialized && !isInspectionMode) {
            val targetKey = refreshKey
            callLogHelper.getGroupedRecentCallsFlow(1000)
                .onEach { callsRefreshedKey = targetKey }
        } else null
    }
    val rawGroupedCalls by if (recentCallsFlow != null) {
        recentCallsFlow.collectAsStateWithLifecycle(initialValue = null)
    } else {
        remember { mutableStateOf<List<CallLogHelper.GroupedCallLogItem>?>(null) }
    }
    var lastKnownGroupedCalls by remember { mutableStateOf<List<CallLogHelper.GroupedCallLogItem>?>(null) }
    LaunchedEffect(rawGroupedCalls, hasCallLogPermission) {
        if (!hasCallLogPermission) {
            lastKnownGroupedCalls = null
        } else if (rawGroupedCalls != null) {
            lastKnownGroupedCalls = rawGroupedCalls
        }
    }
    val groupedCalls = if (hasCallLogPermission) (rawGroupedCalls ?: lastKnownGroupedCalls) else null
    
    val simAccountsFlow = remember(
        telecomHelper,
        systemStatus.isPhonePermissionsGranted,
        systemStatus.isDialerRoleHeld,
        refreshKey,
        isInspectionMode
    ) {
        if (telecomHelper != null && !isInspectionMode && systemStatus.isPhonePermissionsGranted) {
            val targetKey = refreshKey
            telecomHelper.liveSimAccounts
                .map<List<TelecomHelper.SimAccount>, List<TelecomHelper.SimAccount>?> { it }
                .onEach { simsRefreshedKey = targetKey }
        } else {
            null
        }
    }
    val rawSimAccounts by if (simAccountsFlow != null) {
        simAccountsFlow.collectAsStateWithLifecycle(initialValue = null)
    } else {
        remember { mutableStateOf<List<TelecomHelper.SimAccount>?>(emptyList()) }
    }
    var lastKnownSims by remember { mutableStateOf<List<TelecomHelper.SimAccount>?>(null) }
    LaunchedEffect(rawSimAccounts, systemStatus.isPhonePermissionsGranted) {
        if (!systemStatus.isPhonePermissionsGranted) {
            lastKnownSims = null
        } else if (rawSimAccounts != null) {
            lastKnownSims = rawSimAccounts
        }
    }
    val simAccounts = rawSimAccounts ?: lastKnownSims ?: emptyList()

    LaunchedEffect(
        pendingRefreshKey,
        selectedTab,
        callsRefreshedKey,
        simsRefreshedKey,
        contactsRefreshedKey,
        hasCallLogPermission,
        systemStatus.isPhonePermissionsGranted,
        systemStatus.isContactsPermissionGranted
    ) {
        val targetKey = pendingRefreshKey ?: return@LaunchedEffect
        val done = when (selectedTab) {
            PhoneSubTab.RECENTS -> {
                val callsDone = !hasCallLogPermission || callsRefreshedKey >= targetKey
                val simsDone = !systemStatus.isPhonePermissionsGranted || simsRefreshedKey >= targetKey
                callsDone && simsDone
            }
            PhoneSubTab.CONTACTS -> {
                !systemStatus.isContactsPermissionGranted || contactsRefreshedKey >= targetKey
            }
        }
        if (done) {
            pendingRefreshKey = null
            isRefreshing = false
        }
    }
    var selectedSim by remember { mutableStateOf<TelecomHelper.SimAccount?>(null) }
    var lastReconciledPreferredSimId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(simAccounts, preferredSimId) {
        val preferredChanged = lastReconciledPreferredSimId != preferredSimId
        val currentStillAvailable = selectedSim?.let { current ->
            simAccounts.find { it.handle == current.handle || it.handle.id == current.handle.id }
        }
        selectedSim = if (!preferredChanged && currentStillAvailable != null) {
            currentStillAvailable
        } else {
            val preferredSpecificId = preferredSimId.takeIf {
                it != AppPreferences.AUTOMATIC && it != AppPreferences.ASK_EACH_TIME
            }
            val persistedHandle = if (preferredSpecificId == null) {
                withContext(Dispatchers.IO) {
                    telecomPrefs?.getPersistedSimHandle()
                }
            } else {
                null
            }
            when {
                preferredSpecificId != null -> simAccounts.find { it.handle.id == preferredSpecificId }
                persistedHandle != null -> simAccounts.find { it.handle == persistedHandle || it.handle.id == persistedHandle.id }
                else -> null
            } ?: simAccounts.firstOrNull()
        }
        lastReconciledPreferredSimId = preferredSimId
    }
    
    // --- UI State ---
    val listState = rememberLazyListState()
    
    val isLoading = !isInspectionMode && (!isStatusInitialized || (hasCallLogPermission && groupedCalls == null))
    val simLoadingActive = systemStatus.isPhonePermissionsGranted && !isInspectionMode && lastKnownSims == null
    val showSimLoading = rememberMinimumHold(active = simLoadingActive && !isLoading)
    val displayCalls = remember(groupedCalls, callLimit) {
        (groupedCalls ?: emptyList()).take(callLimit)
    }

    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val totalItems = listState.layoutInfo.totalItemsCount
            totalItems > 0 && lastVisible >= totalItems - 5
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore && displayCalls.size >= callLimit) {
            callLimit += 200
        }
    }

    // --- Logic Hooks ---
    BackHandler(enabled = dialPadVisible) { dialPadVisible = false }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress && (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 10)) {
            dialPadVisible = false
        }
    }

    val currentCallId by CallStateManager.currentCallId.collectAsStateWithLifecycle()
    val activeCalls by CallStateManager.activeCalls.collectAsStateWithLifecycle()
    val targetCallId = currentCallId ?: activeCalls.values.firstOrNull {
        it.state != android.telecom.Call.STATE_DISCONNECTED &&
        it.state != android.telecom.Call.STATE_DISCONNECTING
    }?.id

    // --- Layout ---
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (isBusy && busyMessage != null) {
            DialerBusyBanner(
                message = busyMessage!!,
                onClick = { MainActivity.launchInCallActivity(context, targetCallId) }
            )
        }

        TabSelector(
            selectedTab = selectedTab,
            onTabSelected = { selectedTab = it },
            onNavigateToSettings = onNavigateToSettings
        )

        SearchBar(
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            placeholder = if (selectedTab == PhoneSubTab.CONTACTS) "Search contacts" else "Search calls"
        )

        Box(modifier = Modifier.weight(1f)) {
            AnimatedContent(
                targetState = isLoading,
                label = "loading_transition",
                transitionSpec = { fadeIn() togetherWith fadeOut() }
            ) { loading ->
                if (loading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(48.dp),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 4.dp
                        )
                    }
                } else {
                    val filteredCalls = remember(searchQuery, displayCalls) {
                        if (searchQuery.isBlank()) {
                            displayCalls
                        } else {
                            displayCalls.filter { call ->
                                val resolvedName = ContactResolver.resolveFast(call.number, call.name)
                                call.number.contains(searchQuery) || 
                                resolvedName.contains(searchQuery, true)
                            }
                        }
                    }
                    when (selectedTab) {
                        PhoneSubTab.RECENTS -> {
                            if (!hasCallLogPermission && !isInspectionMode) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    EmptyStateView(
                                        icon = Icons.Rounded.PhoneLocked,
                                        title = "Grant Call Log Permission to view recent calls"
                                    )
                                }
                            } else {
                                DialerRefreshContainer(
                                    isRefreshing = isRefreshing,
                                    onRefresh = onManualRefresh,
                                    refreshingLabel = "Refreshing call history..."
                                ) {
                                    if (filteredCalls.isEmpty()) {
                                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                                            item {
                                                Box(modifier = Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                                                    val isSearching = searchQuery.isNotBlank()
                                                    EmptyStateView(
                                                        icon = if (isSearching) Icons.Rounded.SearchOff else Icons.Rounded.HistoryToggleOff,
                                                        title = if (isSearching) "No matching calls" else "No recent calls"
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        RecentCallsList(
                                            state = listState,
                                            calls = filteredCalls,
                                            sims = simAccounts,
                                            isSimsLoading = showSimLoading,
                                            onCallClick = { number, name ->
                                                onNavigateToContactProfile(number, name)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        PhoneSubTab.CONTACTS -> {
                            ContactsScreen(
                                searchQuery = searchQuery,
                                refreshKey = refreshKey,
                                isRefreshing = isRefreshing,
                                onRefresh = onManualRefresh,
                                onRefreshComplete = { completedKey ->
                                    if (completedKey > contactsRefreshedKey) {
                                        contactsRefreshedKey = completedKey
                                    }
                                },
                                onContactClick = { number, name ->
                                    onNavigateToContactProfile(number, name)
                                }
                            )
                        }
                    }
                }
            }

            if (!dialPadVisible && selectedTab == PhoneSubTab.RECENTS && !isLoading) {
                FloatingActionButton(
                    onClick = { dialPadVisible = true },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    shape = CircleShape
                ) { Icon(Icons.Rounded.Dialpad, contentDescription = null) }
            }
        }

        val performRealCall: (android.telecom.PhoneAccountHandle?) -> Unit = { handle ->
            scope.launch {
                val callId = "REAL_${UUID.randomUUID()}"
                CallStateManager.addCall(callId, CallMetadata(
                    id = callId,
                    number = phoneNumber,
                    isRealCall = true,
                    simHandle = handle,
                    state = android.telecom.Call.STATE_CONNECTING
                ))
                
                try {
                    @SuppressLint("MissingPermission")
                    telecomHelper?.placeRealCall(phoneNumber, handle, callId)
                    MainActivity.launchInCallActivity(context, callId)
                } catch (e: SecurityException) {
                    Log.e("DialerScreen", "SecurityException: Phone permission revoked mid-dial", e)
                    Toast.makeText(context, "Error: Permission revoked", Toast.LENGTH_SHORT).show()
                    CallStateManager.removeCall(callId)
                } catch (e: Exception) {
                    Log.e("DialerScreen", "Failed to place real call", e)
                    Toast.makeText(context, "Failed to place call: ${e.message}", Toast.LENGTH_SHORT).show()
                    CallStateManager.removeCall(callId)
                } finally {
                    isAskEachTimeActive = (preferredSimMode == 0)
                }
            }
        }

        AnimatedVisibility(
            visible = dialPadVisible && selectedTab == PhoneSubTab.RECENTS,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            val isCallEnabled = phoneNumber.isNotBlank() && phoneNumber.any { it.isDigit() || it == '*' || it == '#' }
            DialPad(
                textFieldValue = textFieldValue,
                onValueChange = { textFieldValue = it },
                selectedSim = selectedSim,
                availableSims = simAccounts,
                isCallEnabled = isCallEnabled,
                onDigitClick = { digit ->
                    val text = textFieldValue.text
                    val selection = textFieldValue.selection
                    val start = selection.min.coerceIn(0, text.length)
                    val end = selection.max.coerceIn(0, text.length)
                    val newText = text.replaceRange(start, end, digit)
                    val newCursor = start + digit.length
                    textFieldValue = TextFieldValue(
                        text = newText,
                        selection = TextRange(newCursor)
                    )
                },
                onBackspace = {
                    val text = textFieldValue.text
                    val selection = textFieldValue.selection
                    if (selection.length > 0) {
                        val start = selection.min.coerceIn(0, text.length)
                        val end = selection.max.coerceIn(0, text.length)
                        val newText = text.removeRange(start, end)
                        textFieldValue = TextFieldValue(
                            text = newText,
                            selection = TextRange(start)
                        )
                    } else if (selection.start > 0) {
                        val start = selection.start - 1
                        val newText = text.removeRange(start, selection.start)
                        textFieldValue = TextFieldValue(
                            text = newText,
                            selection = TextRange(start)
                        )
                    }
                },
                isAskEachTimeActive = isAskEachTimeActive,
                onSimSelected = { 
                    selectedSim = it
                    isAskEachTimeActive = false
                },
                onAskEachTimeSelected = {
                    isAskEachTimeActive = true
                },
                onCallClick = { 
                    if (isCallEnabled && !isBusy) {
                        if (!systemStatus.isPhonePermissionsGranted) {
                            Toast.makeText(context, "Phone permission required", Toast.LENGTH_LONG).show()
                            (context as? MainActivity)?.triggerRepair()
                        } else if (telecomHelper?.isAirplaneModeOn() == true) {
                            Toast.makeText(context, "Airplane mode is active. Disable it to place real calls.", Toast.LENGTH_SHORT).show()
                        } else if (isAskEachTimeActive || selectedSim == null) {
                            showAskEachTimeDialog = true
                        } else if (telecomHelper?.isRealCallCapable(selectedSim?.handle) == false) {
                            Toast.makeText(context, "No active SIM available for real calls.", Toast.LENGTH_SHORT).show()
                        } else {
                            performRealCall(selectedSim?.handle)
                        }
                    }
                }
            )
        }

        if (showAskEachTimeDialog) {
            AskEachTimeSimDialog(
                simAccounts = simAccounts,
                onDismissRequest = { showAskEachTimeDialog = false },
                onSimSelected = { sim, _ ->
                    showAskEachTimeDialog = false
                    performRealCall(sim.handle)
                }
            )
        }
    }
}

// --- Sub-Components ---

@Composable
private fun DialerBusyBanner(message: String, onClick: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(8.dp),
            textAlign = TextAlign.Center
        )
    }
}



@Composable
private fun TabSelector(
    selectedTab: PhoneSubTab, 
    onTabSelected: (PhoneSubTab) -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val systemStatus = MainActivity.LocalSystemStatus.current

    Box(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TabItem(icon = Icons.Rounded.Call, isSelected = selectedTab == PhoneSubTab.RECENTS, onClick = { onTabSelected(PhoneSubTab.RECENTS) })
            Spacer(Modifier.width(48.dp))
            TabItem(icon = Icons.Rounded.Person, isSelected = selectedTab == PhoneSubTab.CONTACTS, onClick = { onTabSelected(PhoneSubTab.CONTACTS) })
        }

        IconButton(
            onClick = onNavigateToSettings,
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            Box {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!systemStatus.isFullyIntegrated) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFE53935))
                            .align(Alignment.TopEnd)
                    )
                }
            }
        }
    }
}

@Composable
private fun TabItem(icon: ImageVector, isSelected: Boolean, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = if (isSelected) Modifier.background(MaterialTheme.colorScheme.primaryContainer, CircleShape) else Modifier
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SearchBar(query: String, onQueryChange: (String) -> Unit, placeholder: String) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    ) {
        Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) Text(placeholder, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface)
                )
            }
        }
    }
}

@Composable
fun RecentCallsList(
    state: LazyListState,
    calls: List<CallLogHelper.GroupedCallLogItem>,
    sims: List<TelecomHelper.SimAccount>,
    isSimsLoading: Boolean = false,
    onCallClick: (number: String, name: String?) -> Unit
) {
    LazyColumn(state = state, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        items(calls, key = { it.id }) { call ->
            val sim = sims.find { 
                it.handle.id == call.phoneAccountId && 
                it.handle.componentName?.flattenToString() == call.phoneAccountComponent 
            } ?: sims.find { it.handle.id == call.phoneAccountId }
            val simLabel = when {
                isSimsLoading -> "Loading..."
                sim != null -> sim.label
                else -> "Unknown"
            }
            RecentCallListItem(call = call, simLabel = simLabel, onClick = { onCallClick(call.number, call.name) })
        }
    }
}

@Composable
private fun RecentCallListItem(call: CallLogHelper.GroupedCallLogItem, simLabel: String, onClick: () -> Unit) {
    val formatter = remember { SimpleDateFormat("MMM dd, HH:mm:ss", Locale.getDefault()) }
    val isMissed = call.type == CallLog.Calls.MISSED_TYPE || call.type == CallLog.Calls.REJECTED_TYPE
    
    val directionText = when (call.type) {
        CallLog.Calls.INCOMING_TYPE -> "Incoming"
        CallLog.Calls.OUTGOING_TYPE -> "Outgoing"
        CallLog.Calls.MISSED_TYPE -> "Missed"
        CallLog.Calls.REJECTED_TYPE -> "Rejected"
        CallLog.Calls.BLOCKED_TYPE -> "Blocked"
        else -> "Call"
    }
    
    val icon = when (call.type) {
        CallLog.Calls.INCOMING_TYPE -> Icons.AutoMirrored.Rounded.CallReceived
        CallLog.Calls.OUTGOING_TYPE -> Icons.AutoMirrored.Rounded.CallMade
        else -> Icons.AutoMirrored.Rounded.CallMissed
    }
    
    ListItem(
        modifier = Modifier.clickable { onClick() },
        headlineContent = { 
            Row(verticalAlignment = Alignment.CenterVertically) {
                val resolvedName = ContactResolver.resolveFast(call.number, call.name)
                val titleText = if (call.count > 1) "$resolvedName (${call.count})" else resolvedName
                Text(text = titleText, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
                if ((call.features and CallLog.Calls.FEATURES_HD_CALL) != 0) FeatureBadge(Icons.Rounded.HighQuality)
                if ((call.features and CallLog.Calls.FEATURES_WIFI) != 0) FeatureBadge(Icons.Rounded.Wifi)
                if ((call.features and CallLog.Calls.FEATURES_VIDEO) != 0) FeatureBadge(Icons.Rounded.Videocam)
            }
        },
        supportingContent = { 
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = if (isMissed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(4.dp))
                    Text(text = "$directionText: $simLabel", style = MaterialTheme.typography.bodySmall)
                }
                Text(text = "Duration: ${formatDuration(call.duration)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f))
                Text(text = formatter.format(Date(call.date)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
            }
        },
        leadingContent = {
            Box(modifier = Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Person, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        },
        trailingContent = { Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.outlineVariant) }
    )
}

@Composable
private fun FeatureBadge(icon: ImageVector) {
    Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
    Spacer(Modifier.width(4.dp))
}

private fun formatDuration(seconds: Long): String {
    return if (seconds >= 60) "${seconds / 60}m ${seconds % 60}s" else "${seconds}s"
}

@Composable
fun DialPad(
    textFieldValue: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    selectedSim: TelecomHelper.SimAccount?,
    availableSims: List<TelecomHelper.SimAccount>,
    isAskEachTimeActive: Boolean = false,
    isCallEnabled: Boolean,
    onDigitClick: (String) -> Unit,
    onBackspace: () -> Unit,
    onSimSelected: (TelecomHelper.SimAccount) -> Unit,
    onAskEachTimeSelected: () -> Unit = {},
    onCallClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        color = MaterialTheme.colorScheme.surfaceColorAtElevation(4.dp),
        tonalElevation = 8.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            NumberDisplay(
                textFieldValue = textFieldValue,
                onValueChange = onValueChange,
                onBackspace = onBackspace
            )

            val keys = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("*", "0", "#"))
            keys.forEach { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    row.forEach { key -> DialKey(text = key, onClick = { onDigitClick(key) }) }
                }
                Spacer(Modifier.height(8.dp))
            }

            DialPadActions(
                availableSims = availableSims,
                selectedSim = selectedSim,
                isAskEachTimeActive = isAskEachTimeActive,
                isCallEnabled = isCallEnabled,
                onSimSelected = onSimSelected,
                onAskEachTimeSelected = onAskEachTimeSelected,
                onCallClick = onCallClick
            )
        }
    }
}

@Composable
private fun NumberDisplay(
    textFieldValue: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    onBackspace: () -> Unit
) {
    val keyboardController = LocalSoftwareKeyboardController.current

    Box(modifier = Modifier.fillMaxWidth().height(52.dp), contentAlignment = Alignment.Center) {
        BasicTextField(
            value = textFieldValue,
            onValueChange = {
                onValueChange(it)
                keyboardController?.hide()
            },
            readOnly = false,
            textStyle = MaterialTheme.typography.headlineSmall.copy(
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 48.dp)
                .onFocusChanged { if (it.isFocused) keyboardController?.hide() },
            singleLine = true
        )
        if (textFieldValue.text.isNotEmpty()) {
            IconButton(onClick = onBackspace, modifier = Modifier.align(Alignment.CenterEnd)) {
                Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DialPadActions(
    availableSims: List<TelecomHelper.SimAccount>,
    selectedSim: TelecomHelper.SimAccount?,
    isAskEachTimeActive: Boolean,
    isCallEnabled: Boolean,
    onSimSelected: (TelecomHelper.SimAccount) -> Unit,
    onAskEachTimeSelected: () -> Unit,
    onCallClick: () -> Unit
) {
    var showSimMenu by remember { mutableStateOf(false) }

    Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
            when {
                availableSims.size > 1 -> {
                    SimSelector(selectedSim = selectedSim, isAskEachTime = isAskEachTimeActive, onClick = { showSimMenu = true })
                    
                    SimSelectionMenu(
                        expanded = showSimMenu, 
                        sims = availableSims, 
                        onDismiss = { showSimMenu = false }, 
                        onSimSelected = onSimSelected,
                        onAskEachTimeSelected = onAskEachTimeSelected
                    )
                }
                availableSims.isEmpty() -> {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.SimCard,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "No SIM",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
                else -> Spacer(Modifier.size(40.dp))
            }
        }

        val canCall = isCallEnabled

        Button(
            onClick = onCallClick,
            enabled = canCall,
            modifier = Modifier.size(56.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF4CAF50),
                disabledContainerColor = Color(0xFF4CAF50).copy(alpha = 0.3f)
            ),
            contentPadding = PaddingValues(0.dp)
        ) { Icon(Icons.Rounded.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp)) }

        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun SimSelector(selectedSim: TelecomHelper.SimAccount?, isAskEachTime: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.SimCard, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(text = if (isAskEachTime) "Ask Each Time" else selectedSim?.label?.take(8) ?: "SIM", style = MaterialTheme.typography.labelSmall)
            }
            if (!isAskEachTime) {
                selectedSim?.address?.let { Text(text = it, style = MaterialTheme.typography.bodySmall.copy(fontSize = 7.sp), color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)) }
            }
        }
    }
}

@Composable
private fun SimSelectionMenu(
    expanded: Boolean,
    sims: List<TelecomHelper.SimAccount>,
    onDismiss: () -> Unit,
    onSimSelected: (TelecomHelper.SimAccount) -> Unit,
    onAskEachTimeSelected: () -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text("Ask Each Time", fontWeight = FontWeight.Bold) },
            onClick = { onAskEachTimeSelected(); onDismiss() }
        )
        HorizontalDivider()
        sims.forEach { sim ->
            DropdownMenuItem(
                text = { Column { Text(sim.label); sim.address?.let { Text(it, style = MaterialTheme.typography.bodySmall) } } },
                onClick = { onSimSelected(sim); onDismiss() }
            )
        }
    }
}

@Composable
fun DialKey(text: String, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = Modifier.size(68.dp), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)) {
        Box(contentAlignment = Alignment.Center) {
            Text(text = text, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Normal)
        }
    }
}

@Preview(showBackground = true)
@Composable
fun DialerScreenPreview() {
    AlibiTheme {
        DialerScreenContent(
            deeplinkNumber = null,
            onConsumeDeeplink = {},
            onNavigateToContactProfile = { _, _ -> },
            previewBusyMessage = "There is an ongoing call. Try again later."
        )
    }
}

@Preview(showBackground = true)
@Composable
fun DialPadPreview() {
    AlibiTheme {
        DialPad(
            textFieldValue = TextFieldValue("+15550199100"),
            onValueChange = {},
            selectedSim = null,
            availableSims = emptyList(),
            isCallEnabled = true,
            onDigitClick = {},
            onBackspace = {},
            onSimSelected = {},
            onCallClick = {}
        )
    }
}
