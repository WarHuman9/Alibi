package com.warhuman.alibi.compat

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.telecom.TelecomManager
import android.util.Log
import android.view.WindowManager
import com.warhuman.alibi.compat.detection.DeviceProfileDetector
import com.warhuman.alibi.compat.intent.SafeSettingsLauncher
import com.warhuman.alibi.compat.model.DeviceCapabilities
import com.warhuman.alibi.compat.model.DeviceProfile
import com.warhuman.alibi.compat.model.DeviceSetupGuide
import com.warhuman.alibi.compat.model.DeviceSetupStep
import com.warhuman.alibi.compat.model.StepVerificationSignals
import com.warhuman.alibi.compat.model.StepVerificationState
import com.warhuman.alibi.compat.model.WindowBlurInfo
import com.warhuman.alibi.compat.model.WindowBlurSignals
import com.warhuman.alibi.compat.model.WindowBlurStatus
import com.warhuman.alibi.compat.oem.OemHandlerRegistry
import com.warhuman.alibi.compat.oem.SetupContext

/**
 * Top-level facade managing OEM detection, shared UI/onboarding capabilities,
 * and device-specific setup guides.
 */
object DeviceCompat {

    private const val TAG = "DeviceCompat"
    private const val SETTING_DISABLE_WINDOW_BLURS = "disable_window_blurs"
    private const val PROP_SUPPORTS_BACKGROUND_BLUR = "ro.surface_flinger.supports_background_blur"

    @Volatile
    private var cachedProfile: DeviceProfile? = null

    @Volatile
    private var hasLoggedBlurDiagnostics = false

    @Volatile
    private var hasReadFirmwareBlurProp = false

    @Volatile
    private var cachedFirmwareBlurProp: String? = null

    fun profile(context: Context? = null): DeviceProfile {
        cachedProfile?.let { return it }
        val detected = DeviceProfileDetector.detectFromSystem(context)
        if (context != null) {
            cachedProfile = detected
        }
        return detected
    }

    fun capabilities(context: Context? = null): DeviceCapabilities {
        val current = profile(context)
        val signals = readWindowBlurSignals(context, current.apiLevel)
        val status = DeviceCapabilities.resolveWindowBlurStatus(signals)
        logBlurDiagnosticsIfUnavailable(current, signals, status)
        return DeviceCapabilities(
            windowBlurStatus = status,
            supportsVariableFontVariation = signals.apiLevel >= Build.VERSION_CODES.O,
            supportsDynamicColor = signals.apiLevel >= Build.VERSION_CODES.S
        )
    }

    fun windowBlurInfo(
        context: Context? = null,
        isCrossWindowBlurEnabledOverride: Boolean? = null
    ): WindowBlurInfo {
        val current = profile(context)
        val signals = readWindowBlurSignals(context, current.apiLevel, isCrossWindowBlurEnabledOverride)
        val status = DeviceCapabilities.resolveWindowBlurStatus(signals)
        logBlurDiagnosticsIfUnavailable(current, signals, status)
        return WindowBlurInfo(
            status = status,
            isPowerSaveMode = signals.isPowerSaveMode
        )
    }

    fun getBlurUnavailableNotice(context: Context, blurInfo: WindowBlurInfo? = null): String? {
        val current = profile(context)
        val resolvedInfo = blurInfo ?: windowBlurInfo(context)
        return OemHandlerRegistry.getBlurUnavailableNotice(current, resolvedInfo)
    }

    fun capabilitiesFor(
        profile: DeviceProfile,
        isCrossWindowBlurEnabled: Boolean = true
    ): DeviceCapabilities {
        return DeviceCapabilities.from(
            apiLevel = profile.apiLevel,
            isCrossWindowBlurEnabled = isCrossWindowBlurEnabled
        )
    }

    fun getSetupGuide(context: Context, setupContext: SetupContext? = null): DeviceSetupGuide? {
        val currentProfile = profile(context)
        val resolvedContext = setupContext ?: buildSetupContext(context)
        return OemHandlerRegistry.getSetupGuide(currentProfile, resolvedContext)
    }

    fun getStepStatuses(
        context: Context,
        guide: DeviceSetupGuide
    ): Map<String, StepVerificationState> {
        val currentProfile = profile(context)
        val signals = readStepVerificationSignals(context)
        return OemHandlerRegistry.getStepStatuses(currentProfile, guide, signals)
    }

    fun launchStep(context: Context, step: DeviceSetupStep) {
        SafeSettingsLauncher.launch(context, step.action)
    }

    fun openAppDetails(context: Context) {
        SafeSettingsLauncher.openAppDetails(context)
    }

    /**
     * Centralized cross-device entry point for opening app or channel notification settings.
     * Retained intentionally to absorb OEM and API-level notification-intent differences
     * (e.g., per-channel vs. app-level routing); pass [channelId] when targeting a specific channel.
     */
    fun openNotificationSettings(context: Context, channelId: String? = null) {
        SafeSettingsLauncher.openNotificationSettings(context, channelId)
    }

    private fun buildSetupContext(context: Context): SetupContext {
        return SetupContext(isIgnoringBatteryOptimizations = readIsIgnoringBatteryOptimizations(context))
    }

    private fun readStepVerificationSignals(context: Context): StepVerificationSignals {
        val isIgnoringBattery = readIsIgnoringBatteryOptimizations(context)
        val areNotificationsEnabled = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                notificationManager?.areNotificationsEnabled() ?: true
            } else {
                true
            }
        } catch (_: Exception) {
            true
        }
        val isDefaultDialer = isDefaultDialer(context)
        val isBackgroundRestricted = readIsBackgroundRestricted(context)
        return StepVerificationSignals(
            isIgnoringBatteryOptimizations = isIgnoringBattery,
            areNotificationsEnabled = areNotificationsEnabled,
            isDefaultDialer = isDefaultDialer,
            isBackgroundRestricted = isBackgroundRestricted
        )
    }

    fun isDefaultDialer(context: Context): Boolean = isDefaultDialer(context, Build.VERSION.SDK_INT)

    @SuppressLint("NewApi")
    internal fun isDefaultDialer(
        context: Context,
        apiLevel: Int
    ): Boolean {
        return isDefaultDialer(
            apiLevel = apiLevel,
            isDialerRoleHeld = {
                if (apiLevel >= Build.VERSION_CODES.Q) {
                    val roleManager = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager
                    roleManager?.isRoleHeld(RoleManager.ROLE_DIALER)
                } else {
                    null
                }
            },
            defaultDialerPackage = {
                val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                telecomManager?.defaultDialerPackage
            },
            packageName = { context.packageName }
        )
    }

    internal fun isDefaultDialer(
        apiLevel: Int,
        isDialerRoleHeld: () -> Boolean?,
        defaultDialerPackage: () -> String?,
        packageName: () -> String?
    ): Boolean {
        return try {
            if (apiLevel >= Build.VERSION_CODES.Q) {
                isDialerRoleHeld() ?: false
            } else {
                val defaultDialer = defaultDialerPackage()
                defaultDialer != null && packageName() == defaultDialer
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun readIsIgnoringBatteryOptimizations(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: true
            } else {
                true
            }
        } catch (_: Exception) {
            true
        }
    }

    private fun readIsBackgroundRestricted(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                activityManager?.isBackgroundRestricted ?: false
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun readWindowBlurSignals(
        context: Context?,
        apiLevel: Int,
        isCrossWindowBlurEnabledOverride: Boolean? = null
    ): WindowBlurSignals {
        if (context == null || apiLevel < Build.VERSION_CODES.S) {
            return WindowBlurSignals(apiLevel = apiLevel)
        }
        val isCrossWindowBlurEnabled = isCrossWindowBlurEnabledOverride ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                windowManager?.isCrossWindowBlurEnabled ?: true
            } catch (_: Exception) {
                true
            }
        } else {
            false
        }
        if (isCrossWindowBlurEnabled) {
            return WindowBlurSignals(apiLevel = apiLevel, isCrossWindowBlurEnabled = true)
        }
        val isPowerSaveMode = try {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            powerManager?.isPowerSaveMode ?: false
        } catch (_: Exception) {
            false
        }
        val disableWindowBlursSetting = try {
            Settings.Global.getInt(context.contentResolver, SETTING_DISABLE_WINDOW_BLURS)
        } catch (_: Exception) {
            null
        }
        val firmwareSupportsBlurProp = if (hasReadFirmwareBlurProp) {
            cachedFirmwareBlurProp
        } else {
            DeviceProfileDetector.readSystemProperty(PROP_SUPPORTS_BACKGROUND_BLUR).also {
                cachedFirmwareBlurProp = it
                hasReadFirmwareBlurProp = true
            }
        }

        return WindowBlurSignals(
            apiLevel = apiLevel,
            isCrossWindowBlurEnabled = isCrossWindowBlurEnabled,
            isPowerSaveMode = isPowerSaveMode,
            disableWindowBlursSetting = disableWindowBlursSetting,
            firmwareSupportsBlurProp = firmwareSupportsBlurProp
        )
    }

    private fun logBlurDiagnosticsIfUnavailable(
        profile: DeviceProfile,
        signals: WindowBlurSignals,
        status: WindowBlurStatus
    ) {
        if (status == WindowBlurStatus.AVAILABLE || hasLoggedBlurDiagnostics) return
        hasLoggedBlurDiagnostics = true
        try {
            Log.d(
                TAG,
                "Window blur unavailable: skin=${profile.oemSkin}, model=${profile.model}, api=${signals.apiLevel}, " +
                    "status=$status, crossWindowBlur=${signals.isCrossWindowBlurEnabled}, " +
                    "powerSave=${signals.isPowerSaveMode}, disableWindowBlurs=${signals.disableWindowBlursSetting}, " +
                    "supportsBackgroundBlurProp=${signals.firmwareSupportsBlurProp}"
            )
        } catch (_: Exception) {
            // Safe no-op in JVM tests without Android logging.
        }
    }
}
