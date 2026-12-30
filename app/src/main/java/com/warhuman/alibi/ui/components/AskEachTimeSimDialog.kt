package com.warhuman.alibi.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.warhuman.alibi.telecom.AppPreferences
import com.warhuman.alibi.telecom.TelecomHelper
import com.warhuman.alibi.telecom.TelecomPrefs
import com.warhuman.alibi.ui.theme.AlibiTheme

/**
 * Modal dialog prompted when "Ask Each Time" is active, allowing the user
 * to choose a SIM identity before placing a call.
 * Includes a smart default SIM suggestion checkbox if a single SIM was used 3 consecutive times.
 */
@Composable
fun AskEachTimeSimDialog(
    simAccounts: List<TelecomHelper.SimAccount>,
    onDismissRequest: () -> Unit,
    onSimSelected: (selectedSim: TelecomHelper.SimAccount, setAsDefault: Boolean) -> Unit
) {
    val context = LocalContext.current
    val appPrefs = remember { AppPreferences.getInstance(context) }
    val suggestedSimId = remember { appPrefs.getSuggestedDefaultSimId() }

    var selectedSim by remember { mutableStateOf(simAccounts.find { it.handle.id == suggestedSimId } ?: simAccounts.firstOrNull()) }
    var setAsDefaultChecked by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Text(
                text = "Select SIM for Call",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (simAccounts.isEmpty()) {
                    Text(
                        text = "No active SIM accounts detected on this device.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                simAccounts.forEach { sim ->
                    val isSelected = selectedSim?.handle?.id == sim.handle.id
                    Surface(
                        onClick = { selectedSim = sim },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SimCard,
                                contentDescription = null,
                                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sim.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                sim.address?.let {
                                    Text(
                                        text = it,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            RadioButton(
                                selected = isSelected,
                                onClick = { selectedSim = sim }
                            )
                        }
                    }
                }

                if (suggestedSimId != null && selectedSim?.handle?.id == suggestedSimId) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { setAsDefaultChecked = !setAsDefaultChecked }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = setAsDefaultChecked,
                            onCheckedChange = { setAsDefaultChecked = it }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Set ${selectedSim?.label ?: "this SIM"} as Default SIM",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    selectedSim?.let {
                        appPrefs.recordOutgoingSimUsage(it.handle.id)
                        if (setAsDefaultChecked) {
                            appPrefs.setPreferredSimIdAndPersistHandle(it.handle.id) {
                                TelecomPrefs(context).setPersistedSimHandle(it.handle, it.label)
                            }
                        }
                        onSimSelected(it, setAsDefaultChecked)
                    }
                },
                enabled = selectedSim != null
            ) {
                Text(if (setAsDefaultChecked) "Set as Default & Call" else "Call")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text("Cancel")
            }
        }
    )
}

@Preview(showBackground = true)
@Composable
fun AskEachTimeSimDialogPreview() {
    AlibiTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            val mockHandle1 = android.telecom.PhoneAccountHandle(
                android.content.ComponentName("com.warhuman.alibi", "CallService"), "sim1"
            )
            val mockHandle2 = android.telecom.PhoneAccountHandle(
                android.content.ComponentName("com.warhuman.alibi", "CallService"), "sim2"
            )
            val mockSims = listOf(
                TelecomHelper.SimAccount(mockHandle1, "SIM 1", "tel:+15550199100"),
                TelecomHelper.SimAccount(mockHandle2, "SIM 2", "tel:+15550199200")
            )
            AskEachTimeSimDialog(
                simAccounts = mockSims,
                onDismissRequest = {},
                onSimSelected = { _, _ -> }
            )
        }
    }
}
