package com.warhuman.alibi

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.warhuman.alibi.telecom.CallStateManager
import com.warhuman.alibi.telecom.TelecomConstants
import com.warhuman.alibi.ui.ContactProfileRoute
import com.warhuman.alibi.ui.InCallActivity
import com.warhuman.alibi.ui.MainTabScreen
import com.warhuman.alibi.ui.MainTabsRoute
import com.warhuman.alibi.ui.MainViewModel
import com.warhuman.alibi.ui.SettingsRoute
import com.warhuman.alibi.ui.SystemStatus
import com.warhuman.alibi.util.OnboardingManager
import com.warhuman.alibi.ui.screens.ContactProfileScreen
import com.warhuman.alibi.ui.theme.AlibiTheme
import com.warhuman.alibi.util.RoleHelper
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.telecom.Call
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.warhuman.alibi.telecom.SimulationPhase
import com.warhuman.alibi.util.NotificationChannelHelper
import com.warhuman.alibi.util.ProximityController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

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

        lifecycleScope.launch {
            CallStateManager.isBusy.collect { isBusy ->
                if (isBusy) proximityController.start() else proximityController.stop()
            }
        }
        
        // Ensure notification channels exist before onboarding opens Notification Settings.
        lifecycleScope.launch(Dispatchers.IO) {
            NotificationChannelHelper.ensureChannelsCreated(applicationContext)
        }

        // Pre-register the simulation account before any call attempts.
        viewModel.onTelecomInitialization()

        extractPhoneNumberFromIntent(intent)?.let { number ->
            viewModel.onDeeplinkReceived(number)
        }

        setContent {
            val status by viewModel.systemStatus.collectAsStateWithLifecycle()
            val appPrefs = remember { com.warhuman.alibi.telecom.AppPreferences.getInstance(applicationContext) }
            val themeMode by appPrefs.themeMode.collectAsStateWithLifecycle()
            
            OnboardingManager.Render(viewModel = viewModel, status = status) {
                AlibiTheme(themeMode = themeMode) {
                    AlibiApp()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)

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

    fun triggerRepair() {
        val status = viewModel.systemStatus.value
        val needsNotifications = Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        val needsCallLog = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED
        val needsContacts = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED
        val needsPhoneState = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED
        val needsPhoneNumbers = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_NUMBERS) != PackageManager.PERMISSION_GRANTED

        val hasMissingRuntimePermissions = needsNotifications || needsCallLog || needsContacts || needsPhoneState || needsPhoneNumbers

        when {
            hasMissingRuntimePermissions -> {
                RoleHelper.openAppDetailsSettings(this)
            }
            !status.isDialerRoleHeld -> {
                RoleHelper.openDefaultDialerSettings(this)
            }
            !status.isFullScreenIntentGranted -> {
                RoleHelper.openFullScreenIntentSettings(this)
            }
            else -> {
                viewModel.triggerRepair()
            }
        }
    }

    fun retryAutomaticSimDetection() {
        viewModel.retryAutomaticSimDetection()
    }

    companion object {
        val LocalSystemStatus = staticCompositionLocalOf { SystemStatus() }
        private const val TAG = "MainActivity"

        fun launchInCallActivity(context: Context, callId: String?) {
            if (callId.isNullOrBlank()) return
            val launchIntent = Intent(context, InCallActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(TelecomConstants.EXTRA_CALL_ID, callId)
            }
            context.startActivity(launchIntent)
        }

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
    }
}

@Composable
fun AlibiApp(viewModel: MainViewModel = androidx.lifecycle.viewmodel.compose.viewModel()) {
    val backStack = rememberNavBackStack(MainTabsRoute)
    val currentCallId by CallStateManager.currentCallId.collectAsStateWithLifecycle()
    val activeCalls by CallStateManager.activeCalls.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val appPrefs = remember(context) { com.warhuman.alibi.telecom.AppPreferences.getInstance(context) }
    var lastLaunchedCallId by rememberSaveable { mutableStateOf<String?>(null) }

    // Ensure InCallActivity is launched in its dedicated task whenever a call is active
    LaunchedEffect(currentCallId, activeCalls) {
        val isActiveState = { meta: com.warhuman.alibi.telecom.CallMetadata ->
            meta.state == Call.STATE_CONNECTING ||
            meta.state == Call.STATE_DIALING ||
            meta.state == Call.STATE_RINGING ||
            meta.state == Call.STATE_ACTIVE ||
            meta.state == Call.STATE_HOLDING
        }
        val callId = currentCallId
        val callToShow = callId?.let { activeCalls[it] }?.takeIf(isActiveState)
            ?: activeCalls.values.find(isActiveState)

        if (callToShow == null) {
            lastLaunchedCallId = null
        } else if (callToShow.id.isNotBlank() && callToShow.id != lastLaunchedCallId) {
            lastLaunchedCallId = callToShow.id
            Log.d("AlibiApp", "Active call detected: ${callToShow.id}. Launching InCallActivity.")
            MainActivity.launchInCallActivity(context, callToShow.id)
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
                        onNavigateToCall = { callId ->
                            MainActivity.launchInCallActivity(context, callId)
                        },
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
