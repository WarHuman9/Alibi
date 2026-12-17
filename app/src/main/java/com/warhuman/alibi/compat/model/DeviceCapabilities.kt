package com.warhuman.alibi.compat.model

import android.os.Build

/**
 * Cross-cutting UI, window, theme, and onboarding capability flags derived from [DeviceProfile].
 */
data class DeviceCapabilities(
    val supportsWindowBlur: Boolean,
    val usesModernLockscreenApi: Boolean,
    val supportsVariableFontVariation: Boolean,
    val supportsDynamicColor: Boolean,
    val supportsEdgeToEdgeContrastEnforcement: Boolean,
    val requiresPostNotificationsPermission: Boolean,
    val requiresReadPhoneNumbersPermission: Boolean,
    val requiresExplicitFullScreenIntentGrant: Boolean
) {
    companion object {
        fun from(
            apiLevel: Int = Build.VERSION.SDK_INT,
            @Suppress("UNUSED_PARAMETER") oemSkin: OemSkin = OemSkin.STOCK_OR_AOSP,
            isCrossWindowBlurEnabled: Boolean = true
        ): DeviceCapabilities {
            return DeviceCapabilities(
                supportsWindowBlur = apiLevel >= Build.VERSION_CODES.S && isCrossWindowBlurEnabled,
                usesModernLockscreenApi = apiLevel >= Build.VERSION_CODES.O_MR1,
                supportsVariableFontVariation = apiLevel >= Build.VERSION_CODES.O,
                supportsDynamicColor = apiLevel >= Build.VERSION_CODES.S,
                supportsEdgeToEdgeContrastEnforcement = apiLevel >= Build.VERSION_CODES.Q,
                requiresPostNotificationsPermission = apiLevel >= 33,
                requiresReadPhoneNumbersPermission = apiLevel >= Build.VERSION_CODES.O,
                requiresExplicitFullScreenIntentGrant = apiLevel >= 34
            )
        }
    }
}
