package com.warhuman.alibi.ui.screens

import android.os.Build
import android.telecom.Call
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material3.*
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.window.core.layout.WindowSizeClass
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.warhuman.alibi.compat.DeviceCompat
import com.warhuman.alibi.compat.model.DeviceCapabilities
import com.warhuman.alibi.telecom.CallStateManager
import com.warhuman.alibi.telecom.TelecomHelper
import com.warhuman.alibi.telecom.TelecomPrefs
import com.warhuman.alibi.ui.components.*
import com.warhuman.alibi.ui.theme.AlibiTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.seconds

@Composable
fun ActiveCallScreen(
    callId: String
) {
    val isInspectionMode = LocalInspectionMode.current

    val activeCallsMap by if (!isInspectionMode) {
        CallStateManager.activeCalls.collectAsStateWithLifecycle()
    } else {
        remember { mutableStateOf(kotlinx.collections.immutable.persistentMapOf()) }
    }
    val callInfo = activeCallsMap[callId]
    
    val isMuted by if (!isInspectionMode) {
        CallStateManager.isMuted.collectAsStateWithLifecycle()
    } else {
        remember { mutableStateOf(false) }
    }
    val speakerOn by if (!isInspectionMode) {
        CallStateManager.isSpeakerOn.collectAsStateWithLifecycle()
    } else {
        remember { mutableStateOf(false) }
    }
    val isCloaking = if (!isInspectionMode) CallStateManager.isCloaking else false

    val context = LocalContext.current

    val appPrefs = remember { com.warhuman.alibi.telecom.AppPreferences.getInstance(context) }
    val callScreenStyle by appPrefs.callScreenStyle.collectAsStateWithLifecycle()
    val themeMode by appPrefs.themeMode.collectAsStateWithLifecycle()
    val systemInDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        1 -> false
        2 -> true
        else -> systemInDark
    }

    val telecomHelper = remember { if (!isInspectionMode) TelecomHelper(context) else null }
    val telecomPrefs = remember { if (!isInspectionMode) TelecomPrefs(context) else null }

    val activeSimLabel by produceState<String?>(
        initialValue = null,
        key1 = callInfo?.simHandle,
        key2 = callInfo?.isSimulated
    ) {
        val handle = callInfo?.simHandle
        val isSimulated = callInfo?.isSimulated == true
        value = withContext(Dispatchers.IO) {
            val persistedFallback = if (isSimulated) {
                val persistedHandle = telecomPrefs?.getPersistedSimHandle()
                val matchesPersisted = handle != null && persistedHandle != null &&
                    (persistedHandle == handle ||
                        (persistedHandle.id == handle.id && persistedHandle.componentName == handle.componentName))
                if (matchesPersisted) {
                    telecomPrefs?.getPersistedSimLabel()
                } else {
                    null
                }
            } else {
                null
            }
            if (handle != null && telecomHelper != null) {
                telecomHelper.resolveSimLabel(handle, fallbackLabel = persistedFallback)
            } else {
                persistedFallback
            }
        }
    }

    val holdingCalls = activeCallsMap.values.filter {
        it.id != callId && (it.isHolding || it.state == Call.STATE_HOLDING)
    }

    val incomingCalls = activeCallsMap.values.filter {
        it.id != callId && it.state == Call.STATE_RINGING
    }

    val callState = callInfo?.state ?: Call.STATE_DISCONNECTED
    val isHolding = callInfo?.isHolding ?: false
    val displayPhoneNumber = callInfo?.number ?: ""
    val answerTime = callInfo?.answerTime ?: 0L

    var durationSeconds by remember { mutableLongStateOf(0L) }
    LaunchedEffect(callState, answerTime) {
        if (callState == Call.STATE_ACTIVE || callState == Call.STATE_HOLDING) {
            if (answerTime > 0) {
                while (true) {
                    val currentTime = System.currentTimeMillis()
                    durationSeconds = if (currentTime >= answerTime) (currentTime - answerTime) / 1000 else 0
                    delay(1.seconds)
                }
            }
        } else {
            durationSeconds = 0
        }
    }

    val statusText = when (callState) {
        Call.STATE_RINGING -> "Incoming call..."
        Call.STATE_DIALING, Call.STATE_CONNECTING -> "Calling..."
        Call.STATE_ACTIVE -> if (isCloaking) "Calling..." else "Active call"
        Call.STATE_HOLDING -> "Active call"
        Call.STATE_DISCONNECTED -> "Call Ended"
        else -> "Connecting..."
    }

    val isExpanded = if (!isInspectionMode) {
        val windowAdaptiveInfo = currentWindowAdaptiveInfoV2()
        windowAdaptiveInfo.windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
    } else false

    ActiveCallContent(
        statusText = statusText,
        displayName = callInfo?.name ?: "",
        phoneNumber = displayPhoneNumber,
        callState = callState,
        isHolding = isHolding,
        holdingCalls = holdingCalls,
        incomingCalls = incomingCalls,
        isMuted = isMuted,
        speakerOn = speakerOn,
        isCloaking = isCloaking,
        callScreenStyle = callScreenStyle,
        isDarkTheme = isDark,
        durationSeconds = durationSeconds,
        activeSimLabel = activeSimLabel,
        isExpanded = isExpanded,
        onAnswer = { CallStateManager.answer(callId) },
        onHangup = { CallStateManager.disconnect(callId) },
        onSwap = {
            val primaryHolding = holdingCalls.firstOrNull()
            if (primaryHolding != null) {
                CallStateManager.hold(callId)
                CallStateManager.resume(primaryHolding.id)
            }
        },
        onSwapWithCall = { targetHoldingId ->
            CallStateManager.hold(callId)
            CallStateManager.resume(targetHoldingId)
        },
        onToggleHold = {
            if (isHolding) {
                CallStateManager.resume(callId)
            } else {
                CallStateManager.hold(callId)
            }
        },
        onToggleMute = { CallStateManager.toggleMute() },
        onToggleSpeaker = { CallStateManager.toggleSpeaker() },
        onAnswerIncoming = { incomingId ->
            if (callState == Call.STATE_ACTIVE) {
                CallStateManager.hold(callId)
            }
            CallStateManager.answer(incomingId)
        },
        onRejectIncoming = { incomingId ->
            CallStateManager.disconnect(incomingId)
        }
    )
}

@Composable
fun ActiveCallContent(
    statusText: String,
    displayName: String,
    phoneNumber: String,
    callState: Int = Call.STATE_DISCONNECTED,
    isHolding: Boolean = false,
    holdingCalls: List<com.warhuman.alibi.telecom.CallMetadata> = emptyList(),
    incomingCalls: List<com.warhuman.alibi.telecom.CallMetadata> = emptyList(),
    isMuted: Boolean = false,
    speakerOn: Boolean = false,
    isCloaking: Boolean = false,
    callScreenStyle: Int = 0,
    isDarkTheme: Boolean = true,
    durationSeconds: Long = 0,
    activeSimLabel: String? = null,
    isExpanded: Boolean = false,
    onAnswer: () -> Unit = {},
    onHangup: () -> Unit = {},
    onSwap: () -> Unit = {},
    onSwapWithCall: (String) -> Unit = {},
    onToggleHold: () -> Unit = {},
    onToggleMute: () -> Unit = {},
    onToggleSpeaker: () -> Unit = {},
    onAnswerIncoming: (callId: String) -> Unit = {},
    onRejectIncoming: (callId: String) -> Unit = {}
) {
    var lastPhoneNumber by rememberSaveable { mutableStateOf("") }
    var lastDisplayName by rememberSaveable { mutableStateOf("") }
    var lastDurationText by rememberSaveable { mutableStateOf("00:00") }

    val displayPhoneNumber = phoneNumber.takeIf { it.isNotBlank() } ?: lastPhoneNumber
    val displayCallerName = displayName.takeIf { it.isNotBlank() } ?: lastDisplayName

    LaunchedEffect(phoneNumber) {
        if (phoneNumber.isNotBlank()) {
            lastPhoneNumber = phoneNumber
        }
    }

    LaunchedEffect(displayName) {
        if (displayName.isNotBlank()) {
            lastDisplayName = displayName
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val configuration = LocalConfiguration.current
    val locale = configuration.locales[0]
    val timeText = String.format(locale, "%02d:%02d", durationSeconds / 60, durationSeconds % 60)

    if (durationSeconds > 0) {
        lastDurationText = timeText
    }

    val context = LocalContext.current
    val isInspectionMode = LocalInspectionMode.current
    val isWallpaperBlurSupported = if (!isInspectionMode) {
        DeviceCompat.capabilities(context).supportsWindowBlur
    } else {
        remember { DeviceCapabilities.from().supportsWindowBlur }
    }

    val backgroundBrush = when (callScreenStyle) {
        1 -> { // Subtle
            if (isDarkTheme) Brush.verticalGradient(colors = listOf(Color(0xFF121212), Color(0xFF1E1E1E)))
            else SolidColor(MaterialTheme.colorScheme.background)
        }
        2 -> { // Transparent / Frosted Fog
            if (isWallpaperBlurSupported) {
                if (isDarkTheme) {
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF2A3042).copy(alpha = 0.60f),
                            Color(0xFF121620).copy(alpha = 0.75f)
                        )
                    )
                } else {
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.70f),
                            Color(0xFFE2E8F0).copy(alpha = 0.80f)
                        )
                    )
                }
            } else { // Fallback for API < 31: Angled Gradient with Transparent Fog Overlay
                if (isDarkTheme) {
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF06101E),
                            Color(0xFF3A86FF)
                        )
                    )
                } else {
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFFD8B4FE),
                            Color(0xFFA5F3FC)
                        )
                    )
                }
            }
        }
        else -> { // 0 = Angled Gradient (Bottom-Left to Top-Right)
            if (isDarkTheme) {
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF06101E), // Deep Midnight Navy
                        Color(0xFF3A86FF)  // Soft Sky Blue
                    )
                )
            } else {
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFFD8B4FE), // Soft Royal Purple
                        Color(0xFFA5F3FC)  // Light Sky Cyan
                    )
                )
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        floatingActionButton = {
            if (callState != Call.STATE_DISCONNECTED) {
                CallActionButtons(
                    callState = callState,
                    onAnswer = onAnswer,
                    onHangup = onHangup
                )
            }
        },
        floatingActionButtonPosition = FabPosition.Center
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            // LAYER 1: Edge-to-Edge Background (Frosted/Blurred ONLY for background in Transparent style)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (callScreenStyle == 2 && isWallpaperBlurSupported && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Modifier.blur(36.dp)
                        } else Modifier
                    )
                    .background(backgroundBrush)
            )

            // LAYER 2: Foreground UI Content (CRISP, UNBLURRED)
            Box(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp)
                        .verticalScroll(rememberScrollState())
                        .align(Alignment.TopCenter),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (incomingCalls.isNotEmpty()) {
                        incomingCalls.forEach { incoming ->
                            IncomingCallBanner(
                                callerName = incoming.name,
                                callerNumber = incoming.number,
                                onAnswer = { onAnswerIncoming(incoming.id) },
                                onReject = { onRejectIncoming(incoming.id) }
                            )
                        }
                    }
                    if (holdingCalls.isNotEmpty()) {
                        holdingCalls.forEach { holding ->
                            MultiCallSwapBanner(
                                holdingCallName = holding.name,
                                holdingCallNumber = holding.number,
                                onSwap = { onSwapWithCall(holding.id) }
                            )
                        }
                    }
                    if (incomingCalls.isEmpty() && holdingCalls.isEmpty() && (callState == Call.STATE_ACTIVE || callState == Call.STATE_HOLDING)) {
                        HoldBadge(
                            isHolding = isHolding,
                            onToggleHold = onToggleHold
                        )
                    }
                }

                val contentScale = if (isExpanded) 1.2f else 1f
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .scale(contentScale),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (callState == Call.STATE_RINGING || callState == Call.STATE_DIALING || (callState == Call.STATE_ACTIVE && isCloaking)) {
                            PulsingAvatar(infiniteTransition, isExpanded)
                        }
                        Surface(
                            modifier = Modifier.size(if (isExpanded) 150.dp else 100.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            tonalElevation = 8.dp
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = null,
                                modifier = Modifier
                                    .padding(if (isExpanded) 36.dp else 24.dp)
                                    .fillMaxSize(),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(32.dp))

                    CallHeader(
                        statusText = statusText,
                        displayName = displayCallerName,
                        phoneNumber = displayPhoneNumber,
                        simLabel = activeSimLabel
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    CallTimer(
                        visible = callState == Call.STATE_ACTIVE && !isCloaking,
                        timeText = timeText
                    )

                    CallControls(
                        visible = callState != Call.STATE_DISCONNECTED,
                        isMuted = isMuted,
                        speakerOn = speakerOn,
                        isCloaking = isCloaking,
                        onToggleMute = onToggleMute,
                        onToggleSpeaker = onToggleSpeaker
                    )

                    if (callState == Call.STATE_DISCONNECTED) {
                        Text(
                            text = lastDurationText,
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontWeight = FontWeight.Light
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "Single Call Active", showBackground = true)
@Composable
fun ActiveCallScreenSingleCallPreview() {
    AlibiTheme {
        ActiveCallContent(
            statusText = "Active call",
            displayName = "Jane Doe",
            phoneNumber = "+1 555-019-9100",
            callState = Call.STATE_ACTIVE,
            durationSeconds = 165L,
            activeSimLabel = "SIM 1"
        )
    }
}

@Preview(name = "Angled Gradient Style (Light Mode)", showBackground = true)
@Composable
fun ActiveCallScreenGradientLightPreview() {
    AlibiTheme(themeMode = 1) {
        ActiveCallContent(
            statusText = "Active call",
            displayName = "Jane Doe",
            phoneNumber = "+1 555-019-9100",
            callState = Call.STATE_ACTIVE,
            callScreenStyle = 0,
            isDarkTheme = false,
            durationSeconds = 125L,
            activeSimLabel = "SIM 1"
        )
    }
}

@Preview(name = "Angled Gradient Style (Dark Mode)", showBackground = true)
@Composable
fun ActiveCallScreenGradientDarkPreview() {
    AlibiTheme(themeMode = 2) {
        ActiveCallContent(
            statusText = "Active call",
            displayName = "Jane Doe",
            phoneNumber = "+1 555-019-9100",
            callState = Call.STATE_ACTIVE,
            callScreenStyle = 0,
            isDarkTheme = true,
            durationSeconds = 125L,
            activeSimLabel = "SIM 1"
        )
    }
}

@Preview(name = "Ongoing Call with Unanswered Incoming Call", showBackground = true)
@Composable
fun ActiveCallScreenIncomingCallArrivedPreview() {
    AlibiTheme {
        ActiveCallContent(
            statusText = "Active call",
            displayName = "Jane Doe",
            phoneNumber = "+1 555-019-9100",
            callState = Call.STATE_ACTIVE,
            incomingCalls = listOf(
                com.warhuman.alibi.telecom.CallMetadata(id = "call2", name = "Bob Smith", number = "+1 555-019-9200", state = Call.STATE_RINGING)
            ),
            durationSeconds = 210L,
            activeSimLabel = "SIM 1"
        )
    }
}

@Preview(name = "Multi-Call Scenario (Answered Arrived Call)", showBackground = true)
@Composable
fun ActiveCallScreenMultiCallAnsweredPreview() {
    AlibiTheme {
        ActiveCallContent(
            statusText = "Active call",
            displayName = "Bob Smith",
            phoneNumber = "+1 555-019-9200",
            callState = Call.STATE_ACTIVE,
            holdingCalls = listOf(
                com.warhuman.alibi.telecom.CallMetadata(id = "call1", name = "Jane Doe", number = "+1 555-019-9100", state = Call.STATE_HOLDING, isHolding = true)
            ),
            durationSeconds = 45L,
            activeSimLabel = "SIM 2"
        )
    }
}

@Preview(name = "3+ Multiple Incoming Calls Stacked", showBackground = true)
@Composable
fun ActiveCallScreenMultiIncomingCallsPreview() {
    AlibiTheme {
        ActiveCallContent(
            statusText = "Active call",
            displayName = "Jane Doe",
            phoneNumber = "+1 555-019-9100",
            callState = Call.STATE_ACTIVE,
            incomingCalls = listOf(
                com.warhuman.alibi.telecom.CallMetadata(id = "call2", name = "Alice Johnson", number = "+1 555-019-9300", state = Call.STATE_RINGING),
                com.warhuman.alibi.telecom.CallMetadata(id = "call3", name = "Bob Smith", number = "+1 555-019-9200", state = Call.STATE_RINGING),
                com.warhuman.alibi.telecom.CallMetadata(id = "call4", name = "Charlie Brown", number = "+1 555-019-9400", state = Call.STATE_RINGING)
            ),
            durationSeconds = 120L,
            activeSimLabel = "SIM 1"
        )
    }
}

@Preview(name = "Long Caller Name & Number Preview", showBackground = true)
@Composable
fun ActiveCallScreenLongCallerNamePreview() {
    AlibiTheme {
        ActiveCallContent(
            statusText = "Incoming call...",
            displayName = "Dr. Alexander Montgomery-Wellington III (Global Enterprise Corp)",
            phoneNumber = "+1 (800) 555-0199-8877-6655-4433-2211",
            callState = Call.STATE_RINGING,
            incomingCalls = listOf(
                com.warhuman.alibi.telecom.CallMetadata(
                    id = "call5",
                    name = "Professor Bartholomew Flapjack-McTavish Senior Executive Vice President",
                    number = "+1 (888) 555-9999-8888-7777-6666",
                    state = Call.STATE_RINGING
                )
            ),
            durationSeconds = 0L,
            activeSimLabel = "SIM 1"
        )
    }
}

@Preview(name = "Incoming Call Number Only (Blank Name)", showBackground = true)
@Composable
fun ActiveCallScreenPhoneNumberOnlyPreview() {
    AlibiTheme {
        ActiveCallContent(
            statusText = "Incoming call...",
            displayName = "",
            phoneNumber = "+1 800-555-0199",
            callState = Call.STATE_RINGING,
            incomingCalls = listOf(
                com.warhuman.alibi.telecom.CallMetadata(id = "call6", name = "", number = "+1 888-555-7777", state = Call.STATE_RINGING)
            ),
            durationSeconds = 0L,
            activeSimLabel = "SIM 2"
        )
    }
}
