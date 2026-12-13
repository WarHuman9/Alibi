package com.warhuman.alibi.ui.screens

import android.telecom.Call
import android.util.Log
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.warhuman.alibi.telecom.CallStateManager
import com.warhuman.alibi.telecom.SimulationPhase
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
    val activeCallsMap by CallStateManager.activeCalls.collectAsStateWithLifecycle()
    val callInfo = activeCallsMap[callId]
    
    val isMuted by CallStateManager.isMuted.collectAsStateWithLifecycle()
    val speakerOn by CallStateManager.isSpeakerOn.collectAsStateWithLifecycle()
    
    // Remember saveable properties for smooth transitions and configuration change safety
    var lastPhoneNumber by rememberSaveable { mutableStateOf("") }
    var lastDurationText by rememberSaveable { mutableStateOf("00:00") }

    LaunchedEffect(callInfo?.number) {
        val num = callInfo?.number
        if (!num.isNullOrBlank()) {
            lastPhoneNumber = num
        }
    }

    val callState = callInfo?.state ?: Call.STATE_DISCONNECTED
    val simulationPhase = callInfo?.phase ?: SimulationPhase.IDLE
    val isHolding = callInfo?.isHolding ?: false
    val displayPhoneNumber = callInfo?.number?.takeIf { it.isNotBlank() } ?: lastPhoneNumber
    val answerTime = callInfo?.answerTime ?: 0L

    LaunchedEffect(callState, simulationPhase) {
        Log.d("Alibi_UI", "Screen received state change: callId=$callId, callState=$callState, phase=$simulationPhase, isHolding=$isHolding")
    }

    val isInspectionMode = androidx.compose.ui.platform.LocalInspectionMode.current
    var durationSeconds by remember { mutableLongStateOf(0L) }
    
    val isExpanded = if (!isInspectionMode) {
        val windowAdaptiveInfo = currentWindowAdaptiveInfoV2()
        windowAdaptiveInfo.windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
    } else false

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

    val isCloaking = CallStateManager.isCloaking
    val statusText = when (callState) {
        Call.STATE_RINGING -> "Incoming call..."
        Call.STATE_DIALING, Call.STATE_CONNECTING -> "Calling..."
        Call.STATE_ACTIVE -> if (isCloaking) "Calling..." else "Active call"
        Call.STATE_HOLDING -> "Active call"
        Call.STATE_DISCONNECTED -> "Call Ended"
        else -> "Connecting..."
    }

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")

    val configuration = LocalConfiguration.current
    val locale = configuration.locales[0]
    val timeText = String.format(locale, "%02d:%02d", durationSeconds / 60, durationSeconds % 60)

    if (durationSeconds > 0) {
        lastDurationText = timeText
    }

    val holdingCall = activeCallsMap.values.find {
        it.id != callId && (it.isHolding || it.state == Call.STATE_HOLDING)
    }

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

    val backgroundBrush = when (callScreenStyle) {
        1 -> { // Subtle
            if (isDark) Brush.verticalGradient(colors = listOf(Color(0xFF121212), Color(0xFF1E1E1E)))
            else SolidColor(MaterialTheme.colorScheme.background)
        }
        2 -> { // Transparent
            if (isDark) SolidColor(Color.Black.copy(alpha = 0.5f))
            else SolidColor(Color.White.copy(alpha = 0.5f))
        }
        else -> Brush.verticalGradient(
            colors = listOf(
                MaterialTheme.colorScheme.surface,
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
            )
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        floatingActionButton = {
            if (callState != Call.STATE_DISCONNECTED) {
                CallActionButtons(
                    callState = callState,
                    onAnswer = { CallStateManager.answer(callId) },
                    onHangup = { CallStateManager.disconnect(callId) }
                )
            }
        },
        floatingActionButtonPosition = FabPosition.Center
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .background(backgroundBrush)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
                contentAlignment = Alignment.TopCenter
            ) {
                if (holdingCall != null) {
                    MultiCallSwapBanner(
                        holdingCallName = holdingCall.name,
                        holdingCallNumber = holdingCall.number,
                        onSwap = {
                            Log.d("Alibi_UI", "MultiCallSwapBanner: Swapping active call $callId with holding call ${holdingCall.id}")
                            CallStateManager.hold(callId)
                            CallStateManager.resume(holdingCall.id)
                        }
                    )
                } else {
                    HoldBadge(
                        isHolding = isHolding,
                        onToggleHold = {
                            if (isHolding) {
                                Log.d("Alibi_UI", "HoldBadge: Resuming call $callId")
                                CallStateManager.resume(callId)
                            } else {
                                Log.d("Alibi_UI", "HoldBadge: Holding call $callId")
                                CallStateManager.hold(callId)
                            }
                        }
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

                val telecomHelper = remember { if (!isInspectionMode) TelecomHelper(context) else null }
                val telecomPrefs = remember { if (!isInspectionMode) TelecomPrefs(context) else null }

                val activeSimLabel by produceState<String?>(initialValue = null, key1 = callInfo?.simHandle) {
                    val handle = callInfo?.simHandle
                    value = withContext(Dispatchers.IO) {
                        if (handle != null && telecomHelper != null) {
                            telecomHelper.resolveSimLabel(handle) ?: telecomPrefs?.getPersistedSimLabel()
                        } else {
                            telecomPrefs?.getPersistedSimLabel()
                        }
                    }
                }

                CallHeader(
                    statusText = statusText,
                    displayName = callInfo?.name ?: "",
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
                    onToggleMute = { CallStateManager.toggleMute() },
                    onToggleSpeaker = { CallStateManager.toggleSpeaker() }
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

@Preview(showBackground = true)
@Composable
fun ActiveCallScreenPreview() {
    AlibiTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CallHeader(
                    statusText = "Active call",
                    displayName = "Jane Doe",
                    phoneNumber = "+1 555-019-9100",
                    simLabel = "SIM 1"
                )
            }
        }
    }
}
