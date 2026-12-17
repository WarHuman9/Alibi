package com.warhuman.alibi.compat.intent

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.warhuman.alibi.compat.model.SetupAction

/**
 * Pure JVM description of a resolved settings [Intent] for unit testing and construction.
 */
internal data class IntentSpec(
    val action: String? = null,
    val dataScheme: String? = null,
    val dataSchemeSpecificPart: String? = null,
    val componentPackage: String? = null,
    val componentClass: String? = null,
    val extras: Map<String, String> = emptyMap(),
    val flags: Int = Intent.FLAG_ACTIVITY_NEW_TASK
)

/**
 * Resolves and launches system or OEM settings intents with safe fallback to App Details.
 */
object SafeSettingsLauncher {

    fun launch(context: Context, action: SetupAction) {
        try {
            context.startActivity(resolveIntent(context, action))
        } catch (_: Exception) {
            openAppDetails(context)
        }
    }

    fun resolveIntent(context: Context, action: SetupAction): Intent {
        val spec = resolveIntentSpec(context.packageName, action)
        return Intent(spec.action).apply {
            if (spec.dataScheme != null && spec.dataSchemeSpecificPart != null) {
                data = Uri.fromParts(spec.dataScheme, spec.dataSchemeSpecificPart, null)
            }
            if (spec.componentPackage != null && spec.componentClass != null) {
                component = ComponentName(spec.componentPackage, spec.componentClass)
            }
            spec.extras.forEach { (key, value) -> putExtra(key, value) }
            addFlags(spec.flags)
        }
    }

    @SuppressLint("InlinedApi")
    internal fun resolveIntentSpec(
        packageName: String,
        action: SetupAction,
        apiLevel: Int = Build.VERSION.SDK_INT
    ): IntentSpec {
        return when (action) {
            SetupAction.AppDetails -> buildAppDetailsSpec(packageName)
            SetupAction.NotificationSettings -> {
                if (apiLevel >= Build.VERSION_CODES.O) {
                    IntentSpec(
                        action = Settings.ACTION_APP_NOTIFICATION_SETTINGS,
                        extras = mapOf(Settings.EXTRA_APP_PACKAGE to packageName)
                    )
                } else {
                    buildAppDetailsSpec(packageName)
                }
            }
            SetupAction.BatteryOptimizationSettings -> {
                if (apiLevel >= Build.VERSION_CODES.M) {
                    IntentSpec(action = Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                } else {
                    buildAppDetailsSpec(packageName)
                }
            }
            is SetupAction.ComponentIntent -> IntentSpec(
                componentPackage = action.packageName,
                componentClass = action.className,
                extras = action.packageExtraKey?.let { key -> mapOf(key to packageName) } ?: emptyMap()
            )
        }
    }

    fun openAppDetails(context: Context) {
        try {
            context.startActivity(resolveIntent(context, SetupAction.AppDetails))
        } catch (_: Exception) {}
    }

    fun openNotificationSettings(context: Context) {
        try {
            context.startActivity(resolveIntent(context, SetupAction.NotificationSettings))
        } catch (_: Exception) {
            openAppDetails(context)
        }
    }

    private fun buildAppDetailsSpec(packageName: String): IntentSpec {
        return IntentSpec(
            action = Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            dataScheme = "package",
            dataSchemeSpecificPart = packageName
        )
    }
}
