package com.warhuman.alibi.compat.oem

import com.warhuman.alibi.compat.model.DeviceProfile
import com.warhuman.alibi.compat.model.DeviceSetupGuide
import com.warhuman.alibi.compat.model.StepVerificationSignals
import com.warhuman.alibi.compat.model.StepVerificationState
import com.warhuman.alibi.compat.model.WindowBlurInfo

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

    fun getStepStatuses(
        profile: DeviceProfile,
        guide: DeviceSetupGuide,
        signals: StepVerificationSignals
    ): Map<String, StepVerificationState> {
        val handler = resolveHandler(profile)
        return guide.steps.associate { step ->
            step.id to handler.verifyStep(step.id, signals)
        }
    }

    fun getBlurUnavailableNotice(profile: DeviceProfile, blurInfo: WindowBlurInfo): String? {
        return resolveHandler(profile).getBlurUnavailableNotice(profile, blurInfo)
    }
}
