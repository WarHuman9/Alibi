package com.warhuman.alibi.compat.model

import android.os.Build

/**
 * Cross-cutting UI, window, theme, and onboarding capability flags derived from [DeviceProfile].
 */
data class DeviceCapabilities(
    val windowBlurStatus: WindowBlurStatus,
    val supportsVariableFontVariation: Boolean,
    val supportsDynamicColor: Boolean
) {
    val supportsWindowBlur: Boolean
        get() = windowBlurStatus == WindowBlurStatus.AVAILABLE

    companion object {
        fun resolveWindowBlurStatus(signals: WindowBlurSignals): WindowBlurStatus {
            if (signals.apiLevel < Build.VERSION_CODES.S) {
                return WindowBlurStatus.UNSUPPORTED_BY_FIRMWARE
            }
            if (signals.isCrossWindowBlurEnabled) {
                return WindowBlurStatus.AVAILABLE
            }
            val prop = signals.firmwareSupportsBlurProp?.trim()
            if (prop == "0" || prop.equals("false", ignoreCase = true)) {
                return WindowBlurStatus.UNSUPPORTED_BY_FIRMWARE
            }
            if (
                signals.isPowerSaveMode ||
                signals.disableWindowBlursSetting == 1 ||
                prop == "1" ||
                prop.equals("true", ignoreCase = true)
            ) {
                return WindowBlurStatus.DISABLED_BY_SETTINGS
            }
            return WindowBlurStatus.UNKNOWN_DISABLED
        }

        fun from(
            apiLevel: Int = Build.VERSION.SDK_INT,
            isCrossWindowBlurEnabled: Boolean = true,
            isPowerSaveMode: Boolean = false,
            disableWindowBlursSetting: Int? = null,
            firmwareSupportsBlurProp: String? = null
        ): DeviceCapabilities {
            val status = resolveWindowBlurStatus(
                WindowBlurSignals(
                    apiLevel = apiLevel,
                    isCrossWindowBlurEnabled = isCrossWindowBlurEnabled,
                    isPowerSaveMode = isPowerSaveMode,
                    disableWindowBlursSetting = disableWindowBlursSetting,
                    firmwareSupportsBlurProp = firmwareSupportsBlurProp
                )
            )
            return DeviceCapabilities(
                windowBlurStatus = status,
                supportsVariableFontVariation = apiLevel >= Build.VERSION_CODES.O,
                supportsDynamicColor = apiLevel >= Build.VERSION_CODES.S
            )
        }
    }
}
