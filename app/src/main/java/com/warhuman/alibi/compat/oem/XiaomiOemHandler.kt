package com.warhuman.alibi.compat.oem

import com.warhuman.alibi.compat.model.DeviceProfile
import com.warhuman.alibi.compat.model.DeviceSetupGuide
import com.warhuman.alibi.compat.model.DeviceSetupStep
import com.warhuman.alibi.compat.model.OemSkin
import com.warhuman.alibi.compat.model.SetupAction

/**
 * Quirk handler for Xiaomi, Redmi, and Poco devices running MIUI or HyperOS.
 */
object XiaomiOemHandler : OemQuirkHandler {

    const val GUIDE_ID = "xiaomi_miui_hyperos"

    override fun supports(profile: DeviceProfile): Boolean {
        return profile.oemSkin == OemSkin.MIUI || profile.oemSkin == OemSkin.HYPER_OS
    }

    override fun buildSetupGuide(profile: DeviceProfile, setupContext: SetupContext): DeviceSetupGuide {
        return DeviceSetupGuide(
            id = GUIDE_ID,
            title = "MIUI / HyperOS Setup Required",
            summary = "Xiaomi / MIUI / HyperOS devices require three manual settings for incoming calls and scheduled simulations to function reliably in the background.",
            stepsHeader = "Required MIUI / HyperOS Steps:",
            showDuringOnboarding = true,
            steps = listOf(
                DeviceSetupStep(
                    id = "miui_autostart",
                    description = "Enable Autostart: Allows background incoming call simulation and cold starts.",
                    actionLabel = "Configure Autostart",
                    action = SetupAction.ComponentIntent(
                        packageName = "com.miui.securitycenter",
                        className = "com.miui.permcenter.autostart.AutoStartManagementActivity"
                    )
                ),
                DeviceSetupStep(
                    id = "miui_other_permissions",
                    description = "Enable 'Display Pop-up Windows' & 'Show on Lock Screen' under Permissions.",
                    actionLabel = "Configure Permissions",
                    action = SetupAction.ComponentIntent(
                        packageName = "com.miui.securitycenter",
                        className = "com.miui.permcenter.permissions.PermissionsEditorActivity",
                        packageExtraKey = "extra_pkgname"
                    )
                ),
                DeviceSetupStep(
                    id = "miui_lockscreen_notifications",
                    description = "Enable Lockscreen Notifications content in App Notification Settings.",
                    actionLabel = "Configure Notifications",
                    action = SetupAction.NotificationSettings
                )
            )
        )
    }
}
