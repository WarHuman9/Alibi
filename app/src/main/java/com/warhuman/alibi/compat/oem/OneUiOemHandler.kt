package com.warhuman.alibi.compat.oem

import com.warhuman.alibi.compat.model.DeviceProfile
import com.warhuman.alibi.compat.model.DeviceSetupGuide
import com.warhuman.alibi.compat.model.DeviceSetupStep
import com.warhuman.alibi.compat.model.OemSkin
import com.warhuman.alibi.compat.model.SetupAction

/**
 * Quirk handler for Samsung OneUI devices to prevent Sleeping Apps / battery throttling
 * from interrupting scheduled or background simulated calls.
 */
object OneUiOemHandler : OemQuirkHandler {

    const val GUIDE_ID = "samsung_oneui_battery"

    override fun supports(profile: DeviceProfile): Boolean = profile.oemSkin == OemSkin.ONE_UI

    override fun buildSetupGuide(profile: DeviceProfile, setupContext: SetupContext): DeviceSetupGuide {
        return DeviceSetupGuide(
            id = GUIDE_ID,
            title = "Samsung OneUI Battery Setup",
            summary = "Samsung OneUI may restrict background calls or put Alibi into Sleeping Apps unless battery usage is set to Unrestricted.",
            stepsHeader = "Recommended OneUI Steps:",
            showDuringOnboarding = !setupContext.isIgnoringBatteryOptimizations,
            steps = listOf(
                DeviceSetupStep(
                    id = "oneui_unrestricted_battery",
                    description = "Open App Info -> Battery and select 'Unrestricted' so background call simulations stay active.",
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
}
