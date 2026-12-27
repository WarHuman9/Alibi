package com.warhuman.alibi.util

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.warhuman.alibi.MainActivity
import com.warhuman.alibi.compat.DeviceCompat
import com.warhuman.alibi.compat.model.DeviceSetupGuide
import com.warhuman.alibi.telecom.AppPreferences
import com.warhuman.alibi.ui.MainViewModel
import com.warhuman.alibi.ui.SystemStatus
import com.warhuman.alibi.ui.components.DeviceSetupTutorialDialog
import com.warhuman.alibi.ui.components.rememberSetupStepStatuses

object OnboardingManager {

    @Composable
    fun Render(
        viewModel: MainViewModel,
        status: SystemStatus,
        content: @Composable () -> Unit
    ) {
        val context = LocalContext.current
        val appPrefs = remember(context) { AppPreferences.getInstance(context) }
        val acknowledgedGuides by appPrefs.acknowledgedSetupGuides.collectAsStateWithLifecycle()
        val setupStepAttempts by appPrefs.setupStepAttempts.collectAsStateWithLifecycle()
        var activeSetupGuide by remember { mutableStateOf<DeviceSetupGuide?>(null) }
        val setupStepStatuses = rememberSetupStepStatuses(activeSetupGuide)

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

        LaunchedEffect(lifecycleState, status, acknowledgedGuides) {
            if (lifecycleState != Lifecycle.State.RESUMED || activeSetupGuide != null) return@LaunchedEffect

            val needsNotifications = Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

            val needsCallLog = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED

            val needsContacts = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED

            val needsPhoneState = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED
            val needsPhoneNumbers = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_NUMBERS) != PackageManager.PERMISSION_GRANTED

            val needsDialerRole = !RoleHelper.isDialerRoleHeld(context)
            val needsFullScreenIntent = !RoleHelper.canUseFullScreenIntent(context)
            val setupGuide = DeviceCompat.getSetupGuide(context)
            val needsDeviceSetup = setupGuide != null &&
                    setupGuide.showDuringOnboarding &&
                    !acknowledgedGuides.contains(setupGuide.id)

            when {
                needsNotifications -> {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                needsCallLog -> {
                    callLogPermissionLauncher.launch(Manifest.permission.READ_CALL_LOG)
                }
                needsContacts -> {
                    contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                }
                (needsPhoneState || needsPhoneNumbers) -> {
                    val permissions = mutableListOf(Manifest.permission.READ_PHONE_STATE)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        permissions.add(Manifest.permission.READ_PHONE_NUMBERS)
                    }
                    phonePermissionsLauncher.launch(permissions.toTypedArray())
                }
                needsDialerRole -> {
                    requestDialerRole(context, roleLauncher)
                }
                needsFullScreenIntent -> {
                    RoleHelper.openFullScreenIntentSettings(context)
                }
                needsDeviceSetup -> {
                    activeSetupGuide = setupGuide
                }
                else -> {
                    if (!status.isLegacyCleanedUp && status.isFullyIntegrated) {
                        viewModel.cleanupLegacy()
                    }
                }
            }
        }

        activeSetupGuide?.let { guide ->
            DeviceSetupTutorialDialog(
                guide = guide,
                stepStatuses = setupStepStatuses,
                stepAttempts = setupStepAttempts,
                onStepAction = { step ->
                    appPrefs.recordSetupStepAttempt(step.id)
                    DeviceCompat.launchStep(context, step)
                },
                onDismissRequest = {
                    activeSetupGuide = null
                    appPrefs.acknowledgeSetupGuide(guide.id)
                    if (!status.isLegacyCleanedUp && status.isFullyIntegrated) {
                        viewModel.cleanupLegacy()
                    }
                }
            )
        }

        CompositionLocalProvider(MainActivity.LocalSystemStatus provides status) {
            content()
        }
    }

    private fun requestDialerRole(context: Context, launcher: ActivityResultLauncher<Intent>) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roleManager = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager
                if (roleManager?.isRoleAvailable(RoleManager.ROLE_DIALER) == true) {
                    launcher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER))
                } else {
                    RoleHelper.openDefaultDialerSettings(context)
                }
            } else {
                RoleHelper.openDefaultDialerSettings(context)
            }
        } catch (_: Exception) {
            RoleHelper.openDefaultDialerSettings(context)
        }
    }
}
