package com.warhuman.alibi.ui.components

import android.telecom.Call
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.SwapCalls
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.warhuman.alibi.ui.theme.AlibiTheme

@Composable
fun HoldBadge(
    isHolding: Boolean,
    onToggleHold: () -> Unit
) {
    val containerColor by animateColorAsState(
        if (isHolding) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant,
        label = "containerColor"
    )
    val contentColor by animateColorAsState(
        if (isHolding) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "contentColor"
    )

    Surface(
        onClick = onToggleHold,
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        contentColor = contentColor,
        tonalElevation = 4.dp,
        shadowElevation = if (isHolding) 6.dp else 2.dp,
        modifier = Modifier
            .padding(top = 32.dp)
            .zIndex(10f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isHolding) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = contentColor
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isHolding) "ON HOLD — TAP TO RESUME" else "HOLD CALL",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.1.sp
                ),
                color = contentColor
            )
        }
    }
}

@Composable
fun MultiCallSwapBanner(
    holdingCallName: String,
    holdingCallNumber: String,
    onSwap: () -> Unit
) {
    val displayName = holdingCallName.ifBlank { holdingCallNumber }

    Surface(
        onClick = onSwap,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        tonalElevation = 8.dp,
        shadowElevation = 6.dp,
        modifier = Modifier
            .padding(top = 32.dp)
            .zIndex(10f)
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.SwapCalls,
                contentDescription = "Swap Calls",
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "ON HOLD: $displayName — TAP TO SWAP",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.1.sp
                ),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1
            )
        }
    }
}

@Composable
fun IncomingCallBanner(
    callerName: String,
    callerNumber: String,
    onAnswer: () -> Unit,
    onReject: () -> Unit
) {
    val displayName = callerName.ifBlank { callerNumber }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        tonalElevation = 8.dp,
        shadowElevation = 6.dp,
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .fillMaxWidth()
            .zIndex(10f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.tertiary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "INCOMING CALL",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.1.sp
                        ),
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee()
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                    onClick = onReject,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CallEnd,
                        contentDescription = "Reject",
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = onAnswer,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = Color(0xFF4CAF50),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Answer",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun CallHeader(
    statusText: String,
    displayName: String,
    phoneNumber: String,
    simLabel: String? = null
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = statusText,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )

        Spacer(modifier = Modifier.height(16.dp))

        val nameToDisplay = displayName.ifBlank { phoneNumber.ifBlank { "Unknown" } }
        Text(
            text = nameToDisplay,
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 32.sp
            ),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        val showNumberOverlay = phoneNumber.isNotBlank() &&
                !phoneNumber.equals(displayName, ignoreCase = true) &&
                displayName.isNotBlank()

        if (showNumberOverlay) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = phoneNumber,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Medium
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                textAlign = TextAlign.Center
            )
        }

        if (!simLabel.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            ) {
                Text(
                    text = simLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
fun CallTimer(visible: Boolean, timeText: String) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically()
    ) {
        Text(
            text = timeText,
            style = MaterialTheme.typography.displaySmall.copy(
                fontWeight = FontWeight.Light
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun CallControls(
    visible: Boolean,
    isMuted: Boolean,
    speakerOn: Boolean,
    isCloaking: Boolean,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically()
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(modifier = Modifier.height(48.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                FilledTonalIconButton(
                    onClick = onToggleMute,
                    enabled = !isCloaking,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (isMuted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (isMuted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = if (isMuted) "Unmute" else "Mute"
                    )
                }
                
                FilledTonalIconButton(
                    onClick = onToggleSpeaker,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (speakerOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (speakerOn) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                ) {
                    Icon(
                        imageVector = if (speakerOn) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription = "Speaker"
                    )
                }
            }
        }
    }
}

@Composable
fun CallActionButtons(
    callState: Int,
    onAnswer: () -> Unit,
    onHangup: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val showAnswer = callState == Call.STATE_RINGING

        if (showAnswer) {
            LargeFloatingActionButton(
                onClick = onAnswer,
                containerColor = Color(0xFF4CAF50),
                contentColor = Color.White,
                shape = CircleShape
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Answer Call",
                    modifier = Modifier.size(36.dp)
                )
            }
        }
        
        LargeFloatingActionButton(
            onClick = onHangup,
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
            shape = CircleShape
        ) {
            Icon(
                imageVector = Icons.Rounded.CallEnd,
                contentDescription = "End Call",
                modifier = Modifier.size(36.dp)
            )
        }
    }
}

@Composable
fun PulsingAvatar(infiniteTransition: InfiniteTransition, isExpanded: Boolean) {
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )
    Box(
        modifier = Modifier
            .size(if (isExpanded) 180.dp else 120.dp)
            .scale(pulseScale)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
    )
}

@Preview(showBackground = true)
@Composable
fun HoldBadgePreview() {
    AlibiTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            HoldBadge(isHolding = true, onToggleHold = {})
        }
    }
}

@Preview(showBackground = true)
@Composable
fun MultiCallSwapBannerPreview() {
    AlibiTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            MultiCallSwapBanner(
                holdingCallName = "Alice Smith",
                holdingCallNumber = "+1 555-019-9200",
                onSwap = {}
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun IncomingCallBannerPreview() {
    AlibiTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            IncomingCallBanner(
                callerName = "Bob Smith",
                callerNumber = "+1 555-019-9300",
                onAnswer = {},
                onReject = {}
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun CallHeaderComponentPreview() {
    AlibiTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            CallHeader(
                statusText = "Active call",
                displayName = "John Doe",
                phoneNumber = "+1 555-019-9100",
                simLabel = "SIM 1"
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun CallControlsPreview() {
    AlibiTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            CallControls(
                visible = true,
                isMuted = false,
                speakerOn = true,
                isCloaking = false,
                onToggleMute = {},
                onToggleSpeaker = {}
            )
        }
    }
}
