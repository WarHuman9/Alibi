package com.warhuman.alibi.compat.model

import android.os.Build

/**
 * Cross-cutting UI, window, theme, and onboarding capability flags derived from [DeviceProfile].
 */
data class DeviceCapabilities(
    val supportsWindowBlur: Boolean,
    val supportsVariableFontVariation: Boolean,
    val supportsDynamicColor: Boolean
) {
    companion object {
        fun from(
            apiLevel: Int = Build.VERSION.SDK_INT,
            isCrossWindowBlurEnabled: Boolean = true
        ): DeviceCapabilities {
            return DeviceCapabilities(
                supportsWindowBlur = apiLevel >= Build.VERSION_CODES.S && isCrossWindowBlurEnabled,
                supportsVariableFontVariation = apiLevel >= Build.VERSION_CODES.O,
                supportsDynamicColor = apiLevel >= Build.VERSION_CODES.S
            )
        }
    }
}
