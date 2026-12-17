package com.warhuman.alibi.compat.oem

import com.warhuman.alibi.compat.model.DeviceProfile
import com.warhuman.alibi.compat.model.DeviceSetupGuide

/**
 * Ordered registry mapping a detected [DeviceProfile] to its [OemQuirkHandler].
 */
object OemHandlerRegistry {

    private val handlers: List<OemQuirkHandler> = listOf(
        XiaomiOemHandler,
        OneUiOemHandler,
        DefaultOemHandler
    )

    fun resolveHandler(profile: DeviceProfile): OemQuirkHandler {
        return handlers.firstOrNull { it.supports(profile) } ?: DefaultOemHandler
    }

    fun getSetupGuide(profile: DeviceProfile, setupContext: SetupContext): DeviceSetupGuide? {
        return resolveHandler(profile).buildSetupGuide(profile, setupContext)
    }
}
