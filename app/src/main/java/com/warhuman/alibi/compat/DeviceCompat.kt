package com.warhuman.alibi.compat

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.view.WindowManager
import com.warhuman.alibi.compat.detection.DeviceProfileDetector
import com.warhuman.alibi.compat.intent.SafeSettingsLauncher
import com.warhuman.alibi.compat.model.DeviceCapabilities
import com.warhuman.alibi.compat.model.DeviceProfile
import com.warhuman.alibi.compat.model.DeviceSetupGuide
import com.warhuman.alibi.compat.model.DeviceSetupStep
import com.warhuman.alibi.compat.oem.OemHandlerRegistry
import com.warhuman.alibi.compat.oem.SetupContext

/**
 * Top-level facade managing OEM detection, shared UI/onboarding capabilities,
 * and device-specific setup guides.
 */
object DeviceCompat {

    @Volatile
    private var cachedProfile: DeviceProfile? = null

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
        return capabilitiesFor(current, isCrossWindowBlurEnabled(context))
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
        val isIgnoringBattery = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: true
            } else {
                true
            }
        } catch (_: Exception) {
            true
        }
        return SetupContext(isIgnoringBatteryOptimizations = isIgnoringBattery)
    }

    private fun isCrossWindowBlurEnabled(context: Context?): Boolean {
        if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return try {
            val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            windowManager?.isCrossWindowBlurEnabled ?: true
        } catch (_: Exception) {
            true
        }
    }
}
