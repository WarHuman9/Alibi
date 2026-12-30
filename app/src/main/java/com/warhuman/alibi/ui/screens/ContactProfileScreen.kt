package com.warhuman.alibi.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.provider.CallLog
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.*
import androidx.compose.material3.ListItem
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.warhuman.alibi.MainActivity
import com.warhuman.alibi.telecom.AppPreferences
import com.warhuman.alibi.telecom.CallMetadata
import com.warhuman.alibi.telecom.CallStateManager
import com.warhuman.alibi.telecom.TelecomHelper
import com.warhuman.alibi.ui.components.AskEachTimeSimDialog
import com.warhuman.alibi.ui.theme.AlibiTheme
import com.warhuman.alibi.util.CallLogHelper
import com.warhuman.alibi.util.ContactResolver
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import androidx.core.net.toUri

@Composable
fun ContactProfileScreen(
    phoneNumber: String,
    contactName: String? = null,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isInspectionMode = androidx.compose.ui.platform.LocalInspectionMode.current
    val callLogHelper = remember { CallLogHelper.getInstance(context) }
    val telecomHelper = remember { if (!isInspectionMode) TelecomHelper(context) else null }
    val systemStatus = MainActivity.LocalSystemStatus.current
    val isBusy by CallStateManager.isBusy.collectAsStateWithLifecycle()

    val fallbackFlow = remember { kotlinx.coroutines.flow.flowOf(emptyList<TelecomHelper.SimAccount>()) }
    val simAccounts by (telecomHelper?.liveSimAccounts ?: fallbackFlow)
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val resolvedName = remember(phoneNumber, contactName) {
        val initial = contactName?.ifBlank { null }
        initial ?: ContactResolver.resolveFast(phoneNumber, null)
    }

    val displayName = resolvedName.ifBlank { phoneNumber.ifBlank { "Unknown" } }

    val contactCallHistoryFlow = remember(phoneNumber, systemStatus.isCallLogGranted, isInspectionMode) {
        if (systemStatus.isCallLogGranted && !isInspectionMode) {
            callLogHelper.getRecentCallsForNumberFlow(phoneNumber, 200)
        } else null
    }
    val fallbackHistoryFlow = remember { flowOf(emptyList<CallLogHelper.CallLogItem>()) }
    val contactCallHistory by (contactCallHistoryFlow ?: fallbackHistoryFlow)
        .collectAsStateWithLifecycle(initialValue = if (systemStatus.isCallLogGranted && !isInspectionMode) null else emptyList())

    val appPrefs = remember { AppPreferences.getInstance(context) }
    val preferredSimMode by appPrefs.preferredSimMode.collectAsStateWithLifecycle()
    var showAskEachTimeDialog by remember { mutableStateOf(false) }

    val performRealCall: (android.telecom.PhoneAccountHandle?) -> Unit = { handle ->
        if (!systemStatus.isPhonePermissionsGranted) {
            Toast.makeText(context, "Phone permission required", Toast.LENGTH_LONG).show()
            (context as? MainActivity)?.triggerRepair()
        } else if (telecomHelper?.isAirplaneModeOn() == true) {
            Toast.makeText(context, "Airplane mode is active. Disable it to place real calls.", Toast.LENGTH_SHORT).show()
        } else if (!isBusy) {
            scope.launch {
                val callId = "REAL_${UUID.randomUUID()}"
                CallStateManager.addCall(
                    callId, CallMetadata(
                        id = callId,
                        number = phoneNumber,
                        name = displayName,
                        isRealCall = true,
                        simHandle = handle,
                        state = android.telecom.Call.STATE_CONNECTING
                    )
                )
                try {
                    @SuppressLint("MissingPermission")
                    telecomHelper?.placeRealCall(phoneNumber, handle, callId)
                    MainActivity.launchInCallActivity(context, callId)
                } catch (e: Exception) {
                    Log.e("ContactProfileScreen", "Failed to place call", e)
                    Toast.makeText(context, "Failed to place call: ${e.message}", Toast.LENGTH_SHORT).show()
                    CallStateManager.removeCall(callId)
                }
            }
        }
    }

    val onInitiateCall: (android.telecom.PhoneAccountHandle?) -> Unit = { handle ->
        if (preferredSimMode == 0 || handle == null) {
            showAskEachTimeDialog = true
        } else {
            performRealCall(handle)
        }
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

    val isLoading = contactCallHistory == null

    ContactProfileContent(
        phoneNumber = phoneNumber,
        displayName = displayName,
        simAccounts = simAccounts,
        isAskEachTime = preferredSimMode == 0,
        contactCallHistory = contactCallHistory,
        isLoading = isLoading,
        onBackClick = onBackClick,
        onInitiateCall = onInitiateCall
    )
}

@Composable
fun ContactProfileContent(
    phoneNumber: String,
    displayName: String,
    simAccounts: List<TelecomHelper.SimAccount>,
    isAskEachTime: Boolean = false,
    contactCallHistory: List<CallLogHelper.CallLogItem>?,
    isLoading: Boolean,
    onBackClick: () -> Unit,
    onInitiateCall: (android.telecom.PhoneAccountHandle?) -> Unit
) {
    val context = LocalContext.current
    val showNumberSubtext = phoneNumber.isNotBlank() && !phoneNumber.equals(displayName, ignoreCase = true)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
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
                .background(MaterialTheme.colorScheme.background),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(16.dp))

            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = null,
                    modifier = Modifier.size(56.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = displayName,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 28.sp
                ),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp)
            )

            if (showNumberSubtext) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = phoneNumber,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Vertically Centered Actions Column: Call (Top) & Message (Bottom)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 1. Call Action Block
                when {
                    simAccounts.isEmpty() -> {
                        OutlinedButton(
                            onClick = {},
                            enabled = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CallEnd,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("No SIM Available", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    isAskEachTime -> {
                        FilledTonalButton(
                            onClick = { onInitiateCall(null) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = "Call",
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Call", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    simAccounts.size > 1 -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            simAccounts.chunked(2).forEach { chunk ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    chunk.forEach { sim ->
                                        FilledTonalButton(
                                            onClick = { onInitiateCall(sim.handle) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp),
                                            shape = RoundedCornerShape(24.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Call,
                                                contentDescription = "Call",
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = sim.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    simAccounts.size == 1 -> {
                        val sim = simAccounts.first()
                        FilledTonalButton(
                            onClick = { onInitiateCall(sim.handle) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = "Call",
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(sim.label, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 2. Message Action Block
                Button(
                    onClick = {
                        try {
                            val smsIntent = Intent(Intent.ACTION_SENDTO,
                                "smsto:$phoneNumber".toUri())
                            context.startActivity(smsIntent)
                        } catch (e: Exception) {
                            Log.e("ContactProfileScreen", "Failed to launch SMS app", e)
                            Toast.makeText(context, "No messaging app found", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Message,
                        contentDescription = "Message",
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Send Message", style = MaterialTheme.typography.labelLarge)
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Call History",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.weight(1f))
                val historyList = contactCallHistory ?: emptyList()
                if (historyList.isNotEmpty()) {
                    Text(
                        text = "${historyList.size} entries",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 24.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )

            val historyList = contactCallHistory ?: emptyList()
            if (isLoading || contactCallHistory == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(36.dp),
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 3.dp
                    )
                }
            } else if (historyList.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No call history found for this number",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    items(historyList, key = { it.id }) { call ->
                        CallHistoryItem(call = call)
                    }
                }
            }
        }
    }
}

@Composable
private fun CallHistoryItem(call: CallLogHelper.CallLogItem) {
    val formatter = remember { SimpleDateFormat("MMM dd, yyyy HH:mm:ss", Locale.getDefault()) }
    val isMissed = call.type == CallLog.Calls.MISSED_TYPE || call.type == CallLog.Calls.REJECTED_TYPE

    val directionText = when (call.type) {
        CallLog.Calls.INCOMING_TYPE -> "Incoming Call"
        CallLog.Calls.OUTGOING_TYPE -> "Outgoing Call"
        CallLog.Calls.MISSED_TYPE -> "Missed Call"
        CallLog.Calls.REJECTED_TYPE -> "Rejected Call"
        CallLog.Calls.BLOCKED_TYPE -> "Blocked Call"
        else -> "Call"
    }

    val icon = when (call.type) {
        CallLog.Calls.INCOMING_TYPE -> Icons.AutoMirrored.Rounded.CallReceived
        CallLog.Calls.OUTGOING_TYPE -> Icons.AutoMirrored.Rounded.CallMade
        else -> Icons.AutoMirrored.Rounded.CallMissed
    }

    ListItem(
        supportingContent = {
            Column {
                Text(
                    text = formatter.format(Date(call.date)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Duration: ${formatProfileDuration(call.duration)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }
        },
        leadingContent = {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (isMissed) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = if (isMissed) MaterialTheme.colorScheme.onErrorContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if ((call.features and CallLog.Calls.FEATURES_HD_CALL) != 0) {
                    Icon(
                        imageVector = Icons.Rounded.HighQuality,
                        contentDescription = "HD",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                if ((call.features and CallLog.Calls.FEATURES_WIFI) != 0) {
                    Icon(
                        imageVector = Icons.Rounded.Wifi,
                        contentDescription = "Wi-Fi",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                if ((call.features and CallLog.Calls.FEATURES_VIDEO) != 0) {
                    Icon(
                        imageVector = Icons.Rounded.Videocam,
                        contentDescription = "Video",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    ) {
        Text(
            text = directionText,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private fun formatProfileDuration(seconds: Long): String {
    return if (seconds >= 60) "${seconds / 60}m ${seconds % 60}s" else "${seconds}s"
}

@Preview(showBackground = true)
@Composable
fun ContactProfileScreenSingleSimPreview() {
    AlibiTheme {
        val sampleCalls = listOf(
            CallLogHelper.CallLogItem(
                id = 1L,
                number = "+1 555-019-9100",
                type = CallLog.Calls.OUTGOING_TYPE,
                date = System.currentTimeMillis() - 3600000L,
                duration = 125L,
                name = "Jane Doe"
            ),
            CallLogHelper.CallLogItem(
                id = 2L,
                number = "+1 555-019-9100",
                type = CallLog.Calls.INCOMING_TYPE,
                date = System.currentTimeMillis() - 86400000L,
                duration = 42L,
                name = "Jane Doe"
            )
        )
        val mockHandle = android.telecom.PhoneAccountHandle(
            android.content.ComponentName("com.warhuman.alibi", "CallService"), "sim1"
        )
        ContactProfileContent(
            phoneNumber = "+1 555-019-9100",
            displayName = "Jane Doe",
            simAccounts = listOf(TelecomHelper.SimAccount(mockHandle, "SIM 1", "tel:+15550199100")),
            contactCallHistory = sampleCalls,
            isLoading = false,
            onBackClick = {},
            onInitiateCall = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
fun ContactProfileScreenMultiSimPreview() {
    AlibiTheme {
        val sampleCalls = listOf(
            CallLogHelper.CallLogItem(
                id = 1L,
                number = "+1 555-019-9100",
                type = CallLog.Calls.OUTGOING_TYPE,
                date = System.currentTimeMillis() - 3600000L,
                duration = 125L,
                name = "Jane Doe"
            )
        )
        val mockHandle1 = android.telecom.PhoneAccountHandle(
            android.content.ComponentName("com.warhuman.alibi", "CallService"), "sim1"
        )
        val mockHandle2 = android.telecom.PhoneAccountHandle(
            android.content.ComponentName("com.warhuman.alibi", "CallService"), "sim2"
        )
        ContactProfileContent(
            phoneNumber = "+1 555-019-9100",
            displayName = "Jane Doe",
            simAccounts = listOf(
                TelecomHelper.SimAccount(mockHandle1, "SIM 1", "tel:+15550199100"),
                TelecomHelper.SimAccount(mockHandle2, "SIM 2", "tel:+15550199200")
            ),
            contactCallHistory = sampleCalls,
            isLoading = false,
            onBackClick = {},
            onInitiateCall = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
fun ContactProfileScreenNoSimPreview() {
    AlibiTheme {
        val sampleCalls = listOf(
            CallLogHelper.CallLogItem(
                id = 1L,
                number = "+1 555-019-9100",
                type = CallLog.Calls.MISSED_TYPE,
                date = System.currentTimeMillis() - 3600000L,
                duration = 0L,
                name = "Jane Doe"
            )
        )
        ContactProfileContent(
            phoneNumber = "+1 555-019-9100",
            displayName = "Jane Doe",
            simAccounts = emptyList(),
            contactCallHistory = sampleCalls,
            isLoading = false,
            onBackClick = {},
            onInitiateCall = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
fun ContactProfileScreenThreeSimsPreview() {
    AlibiTheme {
        val sampleCalls = listOf(
            CallLogHelper.CallLogItem(
                id = 1L,
                number = "+1 555-019-9100",
                type = CallLog.Calls.OUTGOING_TYPE,
                date = System.currentTimeMillis() - 3600000L,
                duration = 125L,
                name = "Jane Doe"
            )
        )
        val mockHandle1 = android.telecom.PhoneAccountHandle(
            android.content.ComponentName("com.warhuman.alibi", "CallService"), "sim1"
        )
        val mockHandle2 = android.telecom.PhoneAccountHandle(
            android.content.ComponentName("com.warhuman.alibi", "CallService"), "sim2"
        )
        val mockHandle3 = android.telecom.PhoneAccountHandle(
            android.content.ComponentName("com.warhuman.alibi", "CallService"), "esim1"
        )
        ContactProfileContent(
            phoneNumber = "+1 555-019-9100",
            displayName = "Jane Doe",
            simAccounts = listOf(
                TelecomHelper.SimAccount(mockHandle1, "SIM 1", "tel:+15550199100"),
                TelecomHelper.SimAccount(mockHandle2, "SIM 2", "tel:+15550199200"),
                TelecomHelper.SimAccount(mockHandle3, "eSIM 1", "tel:+15550199300")
            ),
            contactCallHistory = sampleCalls,
            isLoading = false,
            onBackClick = {},
            onInitiateCall = {}
        )
    }
}
