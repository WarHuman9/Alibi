package com.warhuman.alibi.compat.oem

import android.os.Build
import com.warhuman.alibi.compat.model.DeviceProfile
import com.warhuman.alibi.compat.model.DeviceSetupGuide
import com.warhuman.alibi.compat.model.StepVerificationSignals
import com.warhuman.alibi.compat.model.StepVerificationState
import com.warhuman.alibi.compat.model.WindowBlurInfo
import com.warhuman.alibi.compat.model.WindowBlurStatus

/**
 * Runtime context evaluated when building OEM setup guides without coupling handlers to Android APIs.
 */
data class SetupContext(
    val isIgnoringBatteryOptimizations: Boolean = true
)

/**
 * Strategy contract for handling OEM-specific setup requirements and quirks.
 */
interface OemQuirkHandler {
    fun supports(profile: DeviceProfile): Boolean
    fun buildSetupGuide(profile: DeviceProfile, setupContext: SetupContext): DeviceSetupGuide?

    fun verifyStep(stepId: String, signals: StepVerificationSignals): StepVerificationState {
        return StepVerificationState.Unverifiable
    }

    fun getBlurUnavailableNotice(profile: DeviceProfile, blurInfo: WindowBlurInfo): String? {
        return when (blurInfo.status) {
            WindowBlurStatus.AVAILABLE -> null
            WindowBlurStatus.UNSUPPORTED_BY_FIRMWARE -> {
                if (profile.apiLevel < Build.VERSION_CODES.S) {
                    "Window blur is not supported on Android 11 and below. Transparent style falls back to a solid gradient."
                } else {
                    "Window blur is not supported by this device's firmware. Transparent style falls back to a solid gradient."
                }
            }
            WindowBlurStatus.DISABLED_BY_SETTINGS -> {
                if (blurInfo.isPowerSaveMode) {
                    "Window blur is temporarily disabled because Battery Saver / Power saving is active. Transparent style falls back to a solid gradient."
                } else {
                    "Window blur is turned off in system settings (check Battery Saver or Developer Options). Transparent style falls back to a solid gradient."
                }
            }
            WindowBlurStatus.UNKNOWN_DISABLED -> {
                "Window blur is currently unavailable on this device (it may be unsupported by firmware or disabled in system settings). Transparent style falls back to a solid gradient."
            }
        }
    }
}
