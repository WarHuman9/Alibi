package com.warhuman.alibi.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.warhuman.alibi.ui.screens.DialerScreen
import com.warhuman.alibi.ui.screens.SetupScreen

@Composable
fun MainTabScreen(
    deepLinkTarget: Int = 0,
    viewModel: MainViewModel = androidx.lifecycle.viewmodel.compose.viewModel(),
    onNavigateToCall: (String) -> Unit,
    onNavigateToContactProfile: (phoneNumber: String, contactName: String?) -> Unit = { _, _ -> },
    onNavigateToSettings: () -> Unit = {}
) {
    val initialTab = if (deepLinkTarget == 1) "simulate" else "phone"
    var activeTab by rememberSaveable(deepLinkTarget) { mutableStateOf(initialTab) }
    val deeplinkNumber by viewModel.deeplinkNumber.collectAsStateWithLifecycle()
    
    LaunchedEffect(deeplinkNumber, deepLinkTarget) {
        if (deeplinkNumber != null && deepLinkTarget == 1) {
            activeTab = "simulate"
        }
    }
    
    NavigationSuiteScaffold(
        navigationSuiteItems = {
            item(
                selected = activeTab == "phone",
                onClick = { activeTab = "phone" },
                icon = { Icon(Icons.Rounded.Call, contentDescription = "Phone") },
                label = { Text("Phone") }
            )
            item(
                selected = activeTab == "simulate",
                onClick = { activeTab = "simulate" },
                icon = { Icon(Icons.Rounded.Settings, contentDescription = "Simulate") },
                label = { Text("Simulate") }
            )
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            when (activeTab) {
                "phone" -> DialerScreen(
                    onNavigateToContactProfile = onNavigateToContactProfile,
                    onNavigateToSettings = onNavigateToSettings
                )
                "simulate" -> SetupScreen(
                    deeplinkNumber = deeplinkNumber,
                    onConsumeDeeplink = viewModel::consumeDeeplink,
                    onNavigateToCall = onNavigateToCall,
                    onNavigateToSettings = onNavigateToSettings
                )
            }
        }
    }
}
