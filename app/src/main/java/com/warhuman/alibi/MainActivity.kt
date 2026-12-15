package com.warhuman.alibi

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.telecom.TelecomManager
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.warhuman.alibi.telecom.CallStateManager
import com.warhuman.alibi.ui.ContactProfileRoute
import com.warhuman.alibi.ui.MainTabScreen
import com.warhuman.alibi.ui.MainTabsRoute
import com.warhuman.alibi.ui.MainViewModel
import com.warhuman.alibi.ui.SettingsRoute
import com.warhuman.alibi.ui.SystemStatus
import com.warhuman.alibi.ui.screens.ActiveCallScreen
import com.warhuman.alibi.ui.screens.ContactProfileScreen
import com.warhuman.alibi.ui.theme.AlibiTheme
import com.warhuman.alibi.util.RoleHelper
import android.Manifest
import android.app.role.RoleManager
import android.content.pm.PackageManager
import android.net.Uri
import android.telecom.Call
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.warhuman.alibi.telecom.SimulationPhase
import com.warhuman.alibi.util.ProximityController
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val proximityController by lazy { ProximityController(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
            @Suppress("DEPRECATION")
            window.isStatusBarContrastEnforced = false
        }
        configureLockscreenFlags()
        
        lifecycleScope.launch {
            CallStateManager.isBusy.collect { isBusy ->
                if (isBusy) proximityController.start() else proximityController.stop()
            }
        }
        
        // CRITICAL: Pre-register the simulation account before any call attempts.
        viewModel.onTelecomInitialization()

        extractPhoneNumberFromIntent(intent)?.let { number ->
            viewModel.onDeeplinkReceived(number)
        }

        setContent {
            val status by viewModel.systemStatus.collectAsStateWithLifecycle()
            val appPrefs = remember { com.warhuman.alibi.telecom.AppPreferences.getInstance(applicationContext) }
            val themeMode by appPrefs.themeMode.collectAsStateWithLifecycle()
            
            AppOnboarding(status) {
                AlibiTheme(themeMode = themeMode) {
                    AlibiApp()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        configureLockscreenFlags()
        
        extractPhoneNumberFromIntent(intent)?.let { number ->
            viewModel.onDeeplinkReceived(number)
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
            keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            val isRinging = CallStateManager.activeCalls.value.values.any {
                it.state == Call.STATE_RINGING || it.phase == SimulationPhase.RINGING
            }
            if (isRinging) {
                Log.d(TAG, "Volume button pressed during incoming call. Silencing ringtone.")
                CallStateManager.silenceRingtone()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        super.onDestroy()
        proximityController.stop()
    }

    private fun configureLockscreenFlags() {
        // MainActivity does not request lockscreen or keyguard bypass.
        // Lockscreen display is handled exclusively by InCallActivity.
    }

    /**
     * Component to handle sequential permission and role onboarding.
     * Implements the "Reverse Chain": Notifications -> Call Log -> Dialer Role.
     */
    @Composable
    private fun AppOnboarding(status: SystemStatus, content: @Composable () -> Unit) {
        val context = this
        
        val roleLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartActivityForResult()
        ) { 
            val isHeld = RoleHelper.isDialerRoleHeld(context)
            viewModel.updateRoleStatus(isHeld)
        }

        val phonePermissionsLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions()
        ) { results ->
            val isGranted = results.values.all { it }
            viewModel.updatePhonePermissionsStatus(isGranted)
        }

        val contactsPermissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { isGranted ->
            viewModel.updateContactsPermissionStatus(isGranted)
        }

        val callLogPermissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { isGranted -> 
            viewModel.updateCallLogPermissionStatus(isGranted)
        }

        val notificationPermissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { isGranted ->
            viewModel.updateNotificationsPermissionStatus(isGranted)
        }

        val lifecycleOwner = LocalLifecycleOwner.current
        val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsStateWithLifecycle()

        LaunchedEffect(lifecycleState) {
            if (lifecycleState == Lifecycle.State.RESUMED) {
                viewModel.refreshStatus()
            }
        }

        // Consolidate permission chain logic while preserving the reverse sequence.
        LaunchedEffect(lifecycleState, status) {
            if (lifecycleState != Lifecycle.State.RESUMED) return@LaunchedEffect
            
            val needsNotifications = Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            
            val needsCallLog = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED
            
            val needsContacts = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED

            val needsPhoneState = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED
            val needsPhoneNumbers = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_NUMBERS) != PackageManager.PERMISSION_GRANTED
            
            val needsDialerRole = !RoleHelper.isDialerRoleHeld(context)
            val needsFullScreenIntent = !RoleHelper.canUseFullScreenIntent(context)

            Log.d("Alibi_Onboarding", "Step Check - Notifications: $needsNotifications, CallLog: $needsCallLog, Contacts: $needsContacts, Phone: ${needsPhoneState || needsPhoneNumbers}, Role: $needsDialerRole, FullScreenIntent: $needsFullScreenIntent")

            when {
                needsNotifications -> {
                    Log.d("Alibi_Onboarding", "Launching Notifications permission")
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                needsCallLog -> {
                    Log.d("Alibi_Onboarding", "Launching Call Log permission")
                    callLogPermissionLauncher.launch(Manifest.permission.READ_CALL_LOG)
                }
                needsContacts -> {
                    Log.d("Alibi_Onboarding", "Launching Contacts permission")
                    contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                }
                (needsPhoneState || needsPhoneNumbers) -> {
                    Log.d("Alibi_Onboarding", "Launching Phone permissions")
                    val permissions = mutableListOf(Manifest.permission.READ_PHONE_STATE)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        permissions.add(Manifest.permission.READ_PHONE_NUMBERS)
                    }
                    phonePermissionsLauncher.launch(permissions.toTypedArray())
                }
                needsDialerRole -> {
                    Log.d("Alibi_Onboarding", "Requesting Dialer Role")
                    requestDialerRole(context, roleLauncher)
                }
                needsFullScreenIntent -> {
                    Log.d("Alibi_Onboarding", "Requesting FullScreenIntent / Lockscreen permission")
                    RoleHelper.openFullScreenIntentSettings(context)
                }
                else -> {
                    if (!status.isLegacyCleanedUp && status.isFullyIntegrated) {
                        Log.d("Alibi_Onboarding", "Onboarding complete. Cleaning up legacy.")
                        viewModel.cleanupLegacy()
                    }
                }
            }
        }

        CompositionLocalProvider(LocalSystemStatus provides status) {
            content()
        }
    }

    fun triggerRepair() {
        val status = viewModel.systemStatus.value
        val needsNotifications = Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        val needsCallLog = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED
        val needsContacts = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED
        val needsPhoneState = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED
        val needsPhoneNumbers = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_NUMBERS) != PackageManager.PERMISSION_GRANTED

        val hasMissingPermissions = needsNotifications || needsCallLog || needsContacts || needsPhoneState || needsPhoneNumbers

        if (hasMissingPermissions) {
            viewModel.refreshStatus()
        } else if (!status.isDialerRoleHeld) {
            RoleHelper.openDefaultDialerSettings(this)
        } else if (!status.isFullScreenIntentGranted) {
            RoleHelper.openFullScreenIntentSettings(this)
        } else {
            viewModel.triggerRepair()
        }
    }

    companion object {
        val LocalSystemStatus = staticCompositionLocalOf { SystemStatus() }
        private const val TAG = "MainActivity"

        private fun extractPhoneNumberFromIntent(intent: Intent?): String? {
            if (intent == null) return null
            val action = intent.action
            if (action != Intent.ACTION_DIAL && action != Intent.ACTION_VIEW && action != Intent.ACTION_CALL) return null

            val scheme = intent.data?.scheme
            val dataNumber = if (scheme == "tel" || scheme == "smsto") {
                intent.data?.schemeSpecificPart?.takeIf { it.isNotBlank() }
            } else null

            val extraNumber = intent.getStringExtra(Intent.EXTRA_PHONE_NUMBER)?.takeIf { it.isNotBlank() }
            val rawNumber = dataNumber ?: extraNumber ?: return null
            return Uri.decode(rawNumber)
        }

        private fun requestDialerRole(activity: Activity, launcher: androidx.activity.result.ActivityResultLauncher<Intent>) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val roleManager = activity.getSystemService(ROLE_SERVICE) as RoleManager
                    if (roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
                        launcher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER))
                    }
                } else {
                    val intent = Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER)
                        .putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, activity.packageName)
                    launcher.launch(intent)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error requesting dialer role", e)
            }
        }
    }
}

@Composable
fun AlibiApp(viewModel: MainViewModel = androidx.lifecycle.viewmodel.compose.viewModel()) {
    val backStack = rememberNavBackStack(MainTabsRoute)
    val currentCallId by CallStateManager.currentCallId.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val appPrefs = remember(context) { com.warhuman.alibi.telecom.AppPreferences.getInstance(context) }

    // Ensure InCallActivity is launched in its dedicated task whenever a call is active
    LaunchedEffect(currentCallId) {
        val callId = currentCallId
        if (!callId.isNullOrBlank()) {
            val activeMap = CallStateManager.activeCalls.value
            val callToShow = activeMap[callId] ?: activeMap.values.find {
                it.state == Call.STATE_CONNECTING ||
                it.state == Call.STATE_DIALING ||
                it.state == Call.STATE_RINGING ||
                it.state == Call.STATE_ACTIVE ||
                it.state == Call.STATE_HOLDING
            }

            if (callToShow != null && callToShow.id.isNotBlank()) {
                Log.d("AlibiApp", "Active call detected: ${callToShow.id}. Launching InCallActivity.")
                val launchIntent = Intent(context, com.warhuman.alibi.ui.InCallActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(com.warhuman.alibi.telecom.TelecomConstants.EXTRA_CALL_ID, callToShow.id)
                }
                context.startActivity(launchIntent)
            }
        }
    }

    val deeplinkNumber by viewModel.deeplinkNumber.collectAsStateWithLifecycle()
    val deepLinkTarget by appPrefs.deepLinkTarget.collectAsStateWithLifecycle()

    LaunchedEffect(deeplinkNumber, deepLinkTarget) {
        val number = deeplinkNumber
        if (number != null && deepLinkTarget == 3) {
            viewModel.consumeDeeplink()
            backStack.add(ContactProfileRoute(phoneNumber = number))
        }
    }

    val entryProvider: (NavKey) -> NavEntry<NavKey> = remember(deepLinkTarget) {
        { key ->
            @Suppress("UNCHECKED_CAST")
            when (key) {
                is MainTabsRoute -> NavEntry(key) {
                    MainTabScreen(
                        deepLinkTarget = deepLinkTarget,
                        onNavigateToCall = { _ -> },
                        onNavigateToContactProfile = { number, name ->
                            backStack.add(ContactProfileRoute(number, name))
                        },
                        onNavigateToSettings = {
                            backStack.add(SettingsRoute)
                        }
                    )
                } as NavEntry<NavKey>
                is ContactProfileRoute -> NavEntry(key) {
                    ContactProfileScreen(
                        phoneNumber = key.phoneNumber,
                        contactName = key.contactName,
                        onBackClick = { backStack.removeLastOrNull() }
                    )
                } as NavEntry<NavKey>
                is SettingsRoute -> NavEntry(key) {
                    com.warhuman.alibi.ui.screens.SettingsScreen(
                        onBackClick = { backStack.removeLastOrNull() }
                    )
                } as NavEntry<NavKey>
                else -> error("Unknown key: $key")
            }
        }
    }

    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        entryProvider = entryProvider
    )
}
