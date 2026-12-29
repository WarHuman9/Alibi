package com.warhuman.alibi.compat.oem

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
 * Quirk handler for Xiaomi, Redmi, and Poco devices running MIUI or HyperOS.
 */
object XiaomiOemHandler : OemQuirkHandler {

    // Bumped from LEGACY_GUIDE_ID after adding the required Battery Saver step (miui_battery_saver)
    // so existing MIUI/HyperOS users who dismissed the 3-step guide are prompted again.
    const val LEGACY_GUIDE_ID = "xiaomi_miui_hyperos"
    const val GUIDE_ID = "xiaomi_miui_hyperos_v2"
    private const val SECURITY_CENTER_PKG = "com.miui.securitycenter"
    private const val EXTRA_PKG_NAME = "extra_pkgname"

    override fun supports(profile: DeviceProfile): Boolean {
        return profile.oemSkin == OemSkin.MIUI || profile.oemSkin == OemSkin.HYPER_OS
    }

    override fun buildSetupGuide(profile: DeviceProfile, setupContext: SetupContext): DeviceSetupGuide {
        val isHyperOs = profile.oemSkin == OemSkin.HYPER_OS
        val skinLabel = if (isHyperOs) "HyperOS" else "MIUI"

        return DeviceSetupGuide(
            id = GUIDE_ID,
            title = "$skinLabel Setup Required",
            summary = "Xiaomi $skinLabel devices require four manual settings for incoming calls and scheduled simulations to function reliably in the background and on the lock screen.",
            stepsHeader = "Required $skinLabel Steps:",
            showDuringOnboarding = true,
            steps = listOf(
                DeviceSetupStep(
                    id = "miui_autostart",
                    description = "Enable Autostart: Allows background incoming call simulation and cold starts.",
                    actionLabel = "Configure Autostart",
                    action = SetupAction.OrderedActions(
                        candidates = listOf(
                            SetupAction.ActionIntent(
                                action = "miui.intent.action.OP_AUTO_START",
                                packageName = SECURITY_CENTER_PKG
                            ),
                            SetupAction.ComponentIntent(
                                packageName = SECURITY_CENTER_PKG,
                                className = "com.miui.permcenter.autostart.AutoStartManagementActivity"
                            )
                        )
                    )
                ),
                DeviceSetupStep(
                    id = "miui_other_permissions",
                    description = "Enable 'Display Pop-up Windows' & 'Show on Lock Screen' under Permissions.",
                    actionLabel = "Configure Permissions",
                    action = SetupAction.OrderedActions(
                        candidates = listOf(
                            SetupAction.ComponentIntent(
                                packageName = SECURITY_CENTER_PKG,
                                className = "com.miui.permcenter.permissions.PermissionsEditorActivity",
                                packageExtraKey = EXTRA_PKG_NAME
                            ),
                            SetupAction.ActionIntent(
                                action = "miui.intent.action.APP_PERM_EDITOR",
                                packageName = SECURITY_CENTER_PKG,
                                packageExtraKey = EXTRA_PKG_NAME
                            ),
                            SetupAction.ComponentIntent(
                                packageName = SECURITY_CENTER_PKG,
                                className = "com.miui.permcenter.permissions.AppPermissionsEditorActivity",
                                packageExtraKey = EXTRA_PKG_NAME
                            )
                        )
                    )
                ),
                DeviceSetupStep(
                    id = "miui_battery_saver",
                    description = "Set Battery Saver to 'No restrictions' under App Info so scheduled and background calls are not killed.",
                    actionLabel = "Open App Battery Settings",
                    action = SetupAction.AppDetails
                ),
                DeviceSetupStep(
                    id = "miui_lockscreen_notifications",
                    description = "Enable 'Lock screen notifications' and 'Show content' in App Notification Settings.",
                    actionLabel = "Configure Notifications",
                    action = SetupAction.NotificationSettings
                )
            )
        )
    }

    override fun verifyStep(stepId: String, signals: StepVerificationSignals): StepVerificationState {
        return when (stepId) {
            "miui_battery_saver" -> {
                // Only flag ActionRequired when AOSP exemption is missing; MIUI's own Battery Saver
                // toggle cannot be verified via public APIs, so never report a false VerifiedDone.
                if (!signals.isIgnoringBatteryOptimizations) {
                    StepVerificationState.ActionRequired
                } else {
                    StepVerificationState.Unverifiable
                }
            }
            "miui_lockscreen_notifications" -> {
                // Only flag ActionRequired when app notifications are disabled; MIUI's "Show content"
                // lockscreen toggle is not exposed via public APIs.
                if (!signals.areNotificationsEnabled) {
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
            val skinLabel = if (profile.oemSkin == OemSkin.HYPER_OS) "HyperOS" else "MIUI"
            return "Window blur is turned off in $skinLabel settings (check Battery Saver or Developer Options -> Allow window-level blurs). Transparent style falls back to a solid gradient."
        }
        return super.getBlurUnavailableNotice(profile, blurInfo)
    }
}
