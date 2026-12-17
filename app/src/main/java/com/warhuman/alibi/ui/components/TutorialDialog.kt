package com.warhuman.alibi.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BuildCircle
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.warhuman.alibi.compat.model.DeviceSetupGuide
import com.warhuman.alibi.compat.model.DeviceSetupStep
import com.warhuman.alibi.compat.model.SetupAction
import com.warhuman.alibi.ui.theme.AlibiTheme

/**
 * Step-by-step tutorial dialog guiding users on how to enable
 * "Allow full-screen intents" / "Display over Lock Screen" in Android System Settings on Android 14+ (API 34+).
 */
@Composable
fun FsiTutorialDialog(
    onDismissRequest: () -> Unit,
    onOpenSystemSettings: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        icon = {
            Icon(
                imageVector = Icons.Rounded.NotificationsActive,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = "Lockscreen Permission Required",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Android 14+ requires explicit permission for calls to display full-screen pop-ups over your lockscreen or when screen is off.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "How to enable in System Settings:",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        TutorialStepItem(
                            step = "1",
                            text = "Tap 'Open Settings' below to open Alibi's system app settings."
                        )
                        TutorialStepItem(
                            step = "2",
                            text = "Tap 'Allow full-screen intents' (or 'Display over Lock Screen')."
                        )
                        TutorialStepItem(
                            step = "3",
                            text = "Toggle the switch to ON."
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onOpenSystemSettings()
                    onDismissRequest()
                }
            ) {
                Text("Open Settings")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Generic configuration tutorial dialog for OEM or device-specific background/lockscreen requirements.
 * Driven entirely by [DeviceSetupGuide] from the compatibility layer.
 */
@Composable
fun DeviceSetupTutorialDialog(
    guide: DeviceSetupGuide,
    onStepAction: (DeviceSetupStep) -> Unit,
    onDismissRequest: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        icon = {
            Icon(
                imageVector = Icons.Rounded.BuildCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = guide.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = guide.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = guide.stepsHeader,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        guide.steps.forEachIndexed { index, step ->
                            if (index > 0) {
                                Spacer(modifier = Modifier.height(2.dp))
                            }
                            TutorialStepItem(
                                step = (index + 1).toString(),
                                text = step.description
                            )
                            OutlinedButton(
                                onClick = { onStepAction(step) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 36.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Text(step.actionLabel, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismissRequest) {
                Text("Done")
            }
        }
    )
}

@Composable
private fun TutorialStepItem(step: String, text: String) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(20.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = step,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Preview(showBackground = true)
@Composable
fun FsiTutorialDialogPreview() {
    AlibiTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            FsiTutorialDialog(
                onDismissRequest = {},
                onOpenSystemSettings = {}
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun DeviceSetupTutorialDialogPreview() {
    AlibiTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            DeviceSetupTutorialDialog(
                guide = DeviceSetupGuide(
                    id = "preview_guide",
                    title = "Device Setup Required",
                    summary = "This device requires additional background and lockscreen settings for reliable simulated calls.",
                    stepsHeader = "Required Steps:",
                    steps = listOf(
                        DeviceSetupStep(
                            id = "step_1",
                            description = "Enable Autostart for background call simulations.",
                            actionLabel = "Configure Autostart",
                            action = SetupAction.AppDetails
                        ),
                        DeviceSetupStep(
                            id = "step_2",
                            description = "Allow lockscreen notification content.",
                            actionLabel = "Configure Notifications",
                            action = SetupAction.NotificationSettings
                        )
                    )
                ),
                onStepAction = {},
                onDismissRequest = {}
            )
        }
    }
}
