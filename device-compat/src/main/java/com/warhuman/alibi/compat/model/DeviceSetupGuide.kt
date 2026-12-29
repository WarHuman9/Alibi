package com.warhuman.alibi.compat.model

/**
 * Declarative action describing which system or OEM settings screen a setup step opens.
 */
sealed interface SetupAction {
    data object AppDetails : SetupAction
    data object NotificationSettings : SetupAction
    data object BatteryOptimizationSettings : SetupAction
    data class ComponentIntent(
        val packageName: String,
        val className: String,
        val packageExtraKey: String? = null
    ) : SetupAction
    data class ActionIntent(
        val action: String,
        val packageName: String? = null,
        val packageExtraKey: String? = null
    ) : SetupAction
    data class OrderedActions(
        val candidates: List<SetupAction>
    ) : SetupAction
}

/**
 * Verification status for an individual [DeviceSetupStep].
 */
sealed interface StepVerificationState {
    data object VerifiedDone : StepVerificationState
    data object ActionRequired : StepVerificationState
    data object Unverifiable : StepVerificationState
}

/**
 * Runtime OS signals evaluated by [com.warhuman.alibi.compat.oem.OemQuirkHandler.verifyStep].
 */
data class StepVerificationSignals(
    val isIgnoringBatteryOptimizations: Boolean = true,
    val areNotificationsEnabled: Boolean = true,
    val isDefaultDialer: Boolean = false,
    val isBackgroundRestricted: Boolean = false
)

/**
 * Single user-facing step inside a [DeviceSetupGuide].
 */
data class DeviceSetupStep(
    val id: String,
    val description: String,
    val actionLabel: String,
    val action: SetupAction
)

/**
 * Data-driven OEM/device setup guide rendered generically by the app UI.
 */
data class DeviceSetupGuide(
    val id: String,
    val title: String,
    val summary: String,
    val stepsHeader: String,
    val steps: List<DeviceSetupStep>,
    val showDuringOnboarding: Boolean = true
)
