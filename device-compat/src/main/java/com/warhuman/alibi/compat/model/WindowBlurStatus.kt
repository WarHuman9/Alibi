package com.warhuman.alibi.compat.model

import android.os.Build

/**
 * Classifies live cross-window blur availability to distinguish firmware limits
 * from temporary user or power-saving settings.
 */
enum class WindowBlurStatus {
    AVAILABLE,
    DISABLED_BY_SETTINGS,
    UNSUPPORTED_BY_FIRMWARE,
    UNKNOWN_DISABLED
}

/**
 * Snapshot of OS blur signals used by [DeviceCapabilities.resolveWindowBlurStatus].
 */
data class WindowBlurSignals(
    val apiLevel: Int = Build.VERSION.SDK_INT,
    val isCrossWindowBlurEnabled: Boolean = true,
    val isPowerSaveMode: Boolean = false,
    val disableWindowBlursSetting: Int? = null,
    val firmwareSupportsBlurProp: String? = null
)

/**
 * Runtime blur evaluation passed into OEM handlers to generate accurate user-facing guidance.
 */
data class WindowBlurInfo(
    val status: WindowBlurStatus,
    val isPowerSaveMode: Boolean = false
)
