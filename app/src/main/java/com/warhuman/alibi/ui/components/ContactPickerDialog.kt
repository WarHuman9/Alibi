package com.warhuman.alibi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.warhuman.alibi.MainActivity
import com.warhuman.alibi.ui.theme.AlibiTheme
import com.warhuman.alibi.util.ContactsHelper
import com.warhuman.alibi.util.GroupedContact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Standalone in-app dialog for searching and selecting saved system contacts.
 * Features search filtering on Dispatchers.IO and multi-number sub-dialog picking.
 */
@Composable
fun ContactPickerDialog(
    onDismissRequest: () -> Unit,
    onContactSelected: (phoneNumber: String, contactName: String) -> Unit
) {
    val context = LocalContext.current
    val contactsHelper = remember { ContactsHelper(context) }
    val systemStatus = MainActivity.LocalSystemStatus.current
    val hasPermission = systemStatus.isContactsPermissionGranted

    val groupedContactsFlow = remember(contactsHelper, hasPermission) {
        if (hasPermission) contactsHelper.getGroupedContactsFlow() else null
    }
    val emptyGroupedContactsFlow = remember { kotlinx.coroutines.flow.flowOf(emptyList<GroupedContact>()) }
    val groupedContacts by (groupedContactsFlow ?: emptyGroupedContactsFlow)
        .collectAsStateWithLifecycle(initialValue = if (hasPermission) null else emptyList())

    ContactPickerContent(
        hasPermission = hasPermission,
        groupedContacts = groupedContacts,
        onDismissRequest = onDismissRequest,
        onContactSelected = onContactSelected
    )
}

@Composable
internal fun ContactPickerContent(
    hasPermission: Boolean,
    groupedContacts: List<GroupedContact>?,
    onDismissRequest: () -> Unit,
    onContactSelected: (phoneNumber: String, contactName: String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedContactForNumbers by remember { mutableStateOf<GroupedContact?>(null) }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.85f),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Select Contact",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismissRequest) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search by name or number") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium
                )

                Spacer(modifier = Modifier.height(16.dp))

                if (!hasPermission) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            "Contact permission is required to select saved contacts.",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                } else if (groupedContacts == null) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    val filtered by produceState(
                        initialValue = groupedContacts ?: emptyList(),
                        key1 = searchQuery,
                        key2 = groupedContacts
                    ) {
                        val list = groupedContacts ?: emptyList()
                        value = withContext(Dispatchers.IO) {
                            if (searchQuery.isBlank()) list
                            else list.filter { contact ->
                                contact.name.contains(searchQuery, ignoreCase = true) ||
                                        contact.numbers.any { it.contains(searchQuery) }
                            }
                        }
                    }

                    if (filtered.isEmpty()) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("No contacts found", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        LazyColumn(modifier = Modifier.weight(1f)) {
                            items(filtered) { contact ->
                                ListItem(
                                    modifier = Modifier.clickable {
                                        if (contact.numbers.size == 1) {
                                            onContactSelected(contact.numbers.first(), contact.name)
                                        } else if (contact.numbers.size > 1) {
                                            selectedContactForNumbers = contact
                                        }
                                    },
                                    headlineContent = {
                                        Text(contact.name, fontWeight = FontWeight.SemiBold)
                                    },
                                    supportingContent = {
                                        val subText = if (contact.numbers.size == 1) {
                                            contact.numbers.first()
                                        } else {
                                            "${contact.numbers.size} phone numbers available"
                                        }
                                        Text(subText, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    },
                                    leadingContent = {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = contact.name.take(1).uppercase(),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    },
                                    trailingContent = {
                                        if (contact.numbers.size > 1) {
                                            AssistChip(
                                                onClick = { selectedContactForNumbers = contact },
                                                label = { Text("${contact.numbers.size} Numbers") }
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    selectedContactForNumbers?.let { contact ->
        AlertDialog(
            onDismissRequest = { selectedContactForNumbers = null },
            title = { Text("Select Number for ${contact.name}") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    contact.numbers.forEach { num ->
                        ListItem(
                            modifier = Modifier.clickable {
                                onContactSelected(num, contact.name)
                                selectedContactForNumbers = null
                            },
                            headlineContent = { Text(num, fontWeight = FontWeight.Medium) },
                            leadingContent = { Icon(Icons.Rounded.Phone, contentDescription = null) }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedContactForNumbers = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Preview(showBackground = true)
@Composable
fun ContactPickerDialogPreview() {
    AlibiTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            val sampleContacts = listOf(
                GroupedContact("Alice Smith", listOf("+1 555-019-9100")),
                GroupedContact("Bob Johnson", listOf("+1 555-019-9200", "+1 555-019-9201")),
                GroupedContact("Charlie Brown", listOf("+1 555-019-9300"))
            )
            ContactPickerContent(
                hasPermission = true,
                groupedContacts = sampleContacts,
                onDismissRequest = {},
                onContactSelected = { _, _ -> }
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun ContactPickerDialogNoPermissionPreview() {
    AlibiTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            ContactPickerContent(
                hasPermission = false,
                groupedContacts = emptyList(),
                onDismissRequest = {},
                onContactSelected = { _, _ -> }
            )
        }
    }
}
