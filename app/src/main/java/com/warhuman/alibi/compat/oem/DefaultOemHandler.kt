package com.warhuman.alibi.compat.oem

import com.warhuman.alibi.compat.model.DeviceProfile
import com.warhuman.alibi.compat.model.DeviceSetupGuide
import com.warhuman.alibi.compat.model.OemSkin

/**
 * Baseline handler for Stock Android / AOSP devices requiring no OEM-specific manual setup.
 */
object DefaultOemHandler : OemQuirkHandler {
    override fun supports(profile: DeviceProfile): Boolean = profile.oemSkin == OemSkin.STOCK_OR_AOSP

    override fun buildSetupGuide(profile: DeviceProfile, setupContext: SetupContext): DeviceSetupGuide? = null
}
