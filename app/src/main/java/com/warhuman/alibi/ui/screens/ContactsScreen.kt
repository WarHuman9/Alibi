package com.warhuman.alibi.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.warhuman.alibi.util.ContactsHelper
import com.warhuman.alibi.MainActivity
import com.warhuman.alibi.ui.components.DialerRefreshContainer
import com.warhuman.alibi.ui.components.EmptyStateView
import kotlinx.coroutines.flow.onEach

data class ContactItem(
    val name: String,
    val number: String
)

@Composable
fun ContactsScreen(
    searchQuery: String = "",
    refreshKey: Int = 0,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onRefreshComplete: (Int) -> Unit = {},
    onContactClick: (phoneNumber: String, contactName: String?) -> Unit
) {
    val context = LocalContext.current
    val isInspectionMode = LocalInspectionMode.current
    val contactsHelper = remember { ContactsHelper(context) }
    val systemStatus = MainActivity.LocalSystemStatus.current
    
    val hasPermission = systemStatus.isContactsPermissionGranted
    val isStatusInitialized = systemStatus.isStatusInitialized

    val currentOnRefreshComplete by rememberUpdatedState(onRefreshComplete)
    val contactsFlow = remember(contactsHelper, hasPermission, isStatusInitialized, isInspectionMode, refreshKey) {
        if (hasPermission && isStatusInitialized && !isInspectionMode) {
            contactsHelper.getContactsFlow().onEach { currentOnRefreshComplete(refreshKey) }
        } else {
            null
        }
    }
    LaunchedEffect(refreshKey, hasPermission, isStatusInitialized) {
        if (isStatusInitialized && !hasPermission) {
            currentOnRefreshComplete(refreshKey)
        }
    }
    val rawContacts by if (contactsFlow != null) {
        contactsFlow.collectAsStateWithLifecycle(initialValue = null)
    } else {
        remember { mutableStateOf<List<ContactItem>?>(null) }
    }
    var lastKnownContacts by remember { mutableStateOf<List<ContactItem>?>(null) }
    LaunchedEffect(rawContacts, hasPermission) {
        if (!hasPermission) {
            lastKnownContacts = null
        } else if (rawContacts != null) {
            lastKnownContacts = rawContacts
        }
    }
    val contacts = if (hasPermission) (rawContacts ?: lastKnownContacts) else null

    val filteredContacts = remember(searchQuery, contacts) {
        val list = contacts ?: emptyList()
        if (searchQuery.isBlank()) {
            list
        } else {
            list.filter { it.name.contains(searchQuery, ignoreCase = true) || it.number.contains(searchQuery) }
        }
    }

    if (!isInspectionMode && (!isStatusInitialized || (hasPermission && contacts == null))) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                modifier = Modifier.size(48.dp),
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 4.dp
            )
        }
    } else if (!hasPermission && !isInspectionMode) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyStateView(
                icon = Icons.Rounded.Lock,
                title = "Grant Contact Permission to view contacts"
            )
        }
    } else {
        DialerRefreshContainer(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            refreshingLabel = "Refreshing contacts..."
        ) {
            if (filteredContacts.isEmpty()) {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    item {
                        Box(modifier = Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                            val isSearching = searchQuery.isNotBlank()
                            EmptyStateView(
                                icon = if (isSearching) Icons.Rounded.SearchOff else Icons.Rounded.PersonOff,
                                title = if (isSearching) "No matching contacts" else "No contacts found"
                            )
                        }
                    }
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(filteredContacts) { contact ->
                        ContactListItem(contact = contact, onClick = { onContactClick(contact.number, contact.name) })
                    }
                }
            }
        }
    }
}

@Composable
fun ContactListItem(contact: ContactItem, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable { onClick() },
        headlineContent = { 
            Text(
                text = contact.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
        },
        supportingContent = { 
            Text(
                text = contact.number,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
        }
    )
}
