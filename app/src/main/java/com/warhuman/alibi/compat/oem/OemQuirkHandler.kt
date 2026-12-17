package com.warhuman.alibi.compat.oem

import com.warhuman.alibi.compat.model.DeviceProfile
import com.warhuman.alibi.compat.model.DeviceSetupGuide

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
}
