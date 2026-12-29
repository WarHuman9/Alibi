package com.warhuman.alibi.compat.oem

import android.os.Build
import com.warhuman.alibi.compat.model.DeviceProfile
import com.warhuman.alibi.compat.model.DeviceSetupGuide
import com.warhuman.alibi.compat.model.DeviceSetupStep
import com.warhuman.alibi.compat.model.OemSkin
import com.warhuman.alibi.compat.model.SetupAction
import com.warhuman.alibi.compat.model.StepVerificationSignals
import com.warhuman.alibi.compat.model.StepVerificationState
import com.warhuman.alibi.compat.model.WindowBlurInfo
import com.warhuman.alibi.compat.model.WindowBlurStatus

/**
 * Quirk handler for Samsung OneUI devices.
 * Android 12+ aligns closely with AOSP and stays Settings-only; Android 11 and below
 * may surface the battery-optimization guide during onboarding when restricted.
 */
object OneUiOemHandler : OemQuirkHandler {

    const val GUIDE_ID = "samsung_oneui_battery"

    override fun supports(profile: DeviceProfile): Boolean = profile.oemSkin == OemSkin.ONE_UI

    override fun buildSetupGuide(profile: DeviceProfile, setupContext: SetupContext): DeviceSetupGuide {
        val isLegacyOneUi = profile.apiLevel < Build.VERSION_CODES.S

        return DeviceSetupGuide(
            id = GUIDE_ID,
            title = "Samsung OneUI Battery Setup",
            summary = if (isLegacyOneUi) {
                "Samsung OneUI on Android 11 and below may restrict background calls or put Alibi into Sleeping Apps unless battery usage is set to Unrestricted."
            } else {
                "Samsung OneUI on Android 12+ aligns closely with standard Android. Use these settings only if background call simulations are being interrupted."
            },
            stepsHeader = "Recommended OneUI Steps:",
            showDuringOnboarding = isLegacyOneUi && !setupContext.isIgnoringBatteryOptimizations,
            steps = listOf(
                DeviceSetupStep(
                    id = "oneui_unrestricted_battery",
                    description = "Open App Info -> Battery and select 'Unrestricted' (or disable optimization) so background call simulations stay active.",
                    actionLabel = "Open App Battery Settings",
                    action = SetupAction.AppDetails
                ),
                DeviceSetupStep(
                    id = "oneui_sleeping_apps",
                    description = "Verify Alibi is not restricted under Battery Optimization / Sleeping Apps settings.",
                    actionLabel = "Open Battery Optimization",
                    action = SetupAction.BatteryOptimizationSettings
                )
            )
        )
    }

    override fun verifyStep(stepId: String, signals: StepVerificationSignals): StepVerificationState {
        return when (stepId) {
            "oneui_unrestricted_battery" -> {
                if (signals.isIgnoringBatteryOptimizations || (signals.isDefaultDialer && !signals.isBackgroundRestricted)) {
                    StepVerificationState.VerifiedDone
                } else {
                    StepVerificationState.ActionRequired
                }
            }
            "oneui_sleeping_apps" -> {
                if (signals.isBackgroundRestricted) {
                    StepVerificationState.ActionRequired
                } else {
                    StepVerificationState.Unverifiable
                }
            }
            else -> StepVerificationState.Unverifiable
        }
    }

    override fun getBlurUnavailableNotice(profile: DeviceProfile, blurInfo: WindowBlurInfo): String? {
        if (blurInfo.status == WindowBlurStatus.DISABLED_BY_SETTINGS && !blurInfo.isPowerSaveMode) {
            return "Window blur is turned off in system settings (check Power saving or Accessibility -> Visibility enhancements -> Reduce transparency and blur). Transparent style falls back to a solid gradient."
        }
        return super.getBlurUnavailableNotice(profile, blurInfo)
    }
}
