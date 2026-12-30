package com.warhuman.alibi.compat.intent

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
    val intentPackage: String? = null,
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
        launch(context, action) { intent -> canResolve(context, intent) }
    }

    internal fun launch(
        context: Context,
        action: SetupAction,
        apiLevel: Int = Build.VERSION.SDK_INT,
        canResolve: (Intent) -> Boolean
    ) {
        val candidates = flattenActions(action)
        val appDetailsSpec = buildAppDetailsSpec(context.packageName)
        var attemptedAppDetails = false
        for (candidate in candidates) {
            val spec = resolveIntentSpec(context.packageName, candidate, apiLevel)
            val intent = buildIntent(spec)
            if (candidates.size > 1 && !canResolve(intent)) {
                continue
            }
            if (spec == appDetailsSpec) {
                attemptedAppDetails = true
            }
            try {
                context.startActivity(intent)
                return
            } catch (_: Exception) {
                // Try the next fallback candidate.
            }
        }
        if (!attemptedAppDetails) {
            openAppDetails(context)
        }
    }

    fun resolveIntent(context: Context, action: SetupAction): Intent {
        return resolveIntent(context, action) { intent -> canResolve(context, intent) }
    }

    internal fun resolveIntent(
        context: Context,
        action: SetupAction,
        canResolve: (Intent) -> Boolean
    ): Intent {
        val candidates = flattenActions(action)
        if (candidates.size > 1) {
            for (candidate in candidates) {
                val intent = buildIntent(resolveIntentSpec(context.packageName, candidate))
                if (canResolve(intent)) {
                    return intent
                }
            }
            return buildIntent(buildAppDetailsSpec(context.packageName))
        }
        val targetAction = candidates.firstOrNull() ?: SetupAction.AppDetails
        return buildIntent(resolveIntentSpec(context.packageName, targetAction))
    }

    internal fun flattenActions(action: SetupAction): List<SetupAction> {
        return when (action) {
            is SetupAction.OrderedActions -> action.candidates.flatMap { flattenActions(it) }
            else -> listOf(action)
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
            SetupAction.NotificationSettings -> resolveNotificationSettingsSpec(packageName, channelId = null, apiLevel = apiLevel)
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
            is SetupAction.ActionIntent -> IntentSpec(
                action = action.action,
                intentPackage = action.packageName,
                extras = action.packageExtraKey?.let { key -> mapOf(key to packageName) } ?: emptyMap()
            )
            is SetupAction.OrderedActions -> {
                val first = flattenActions(action).firstOrNull() ?: SetupAction.AppDetails
                resolveIntentSpec(packageName, first, apiLevel)
            }
        }
    }

    @SuppressLint("InlinedApi")
    internal fun resolveNotificationSettingsSpec(
        packageName: String,
        channelId: String? = null,
        apiLevel: Int = Build.VERSION.SDK_INT
    ): IntentSpec {
        if (apiLevel < Build.VERSION_CODES.O) {
            return buildAppDetailsSpec(packageName)
        }
        return if (!channelId.isNullOrBlank()) {
            IntentSpec(
                action = Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS,
                extras = mapOf(
                    Settings.EXTRA_APP_PACKAGE to packageName,
                    Settings.EXTRA_CHANNEL_ID to channelId
                )
            )
        } else {
            IntentSpec(
                action = Settings.ACTION_APP_NOTIFICATION_SETTINGS,
                extras = mapOf(Settings.EXTRA_APP_PACKAGE to packageName)
            )
        }
    }

    fun openAppDetails(context: Context) {
        try {
            context.startActivity(buildIntent(buildAppDetailsSpec(context.packageName)))
        } catch (_: Exception) {}
    }

    /**
     * Opens notification settings for the app, or for a specific [channelId] on API 26+.
     * Falls back cleanly to App Details when notification settings cannot be resolved.
     */
    fun openNotificationSettings(context: Context, channelId: String? = null) {
        openNotificationSettings(context, channelId, Build.VERSION.SDK_INT)
    }

    internal fun openNotificationSettings(
        context: Context,
        channelId: String?,
        apiLevel: Int
    ) {
        if (apiLevel < Build.VERSION_CODES.O) {
            openAppDetails(context)
            return
        }
        if (!channelId.isNullOrBlank()) {
            try {
                val channelSpec = resolveNotificationSettingsSpec(context.packageName, channelId, apiLevel)
                context.startActivity(buildIntent(channelSpec))
                return
            } catch (_: Exception) {
                // Fall back to app-level notification settings before App Details.
            }
        }
        try {
            val appSpec = resolveNotificationSettingsSpec(context.packageName, channelId = null, apiLevel = apiLevel)
            context.startActivity(buildIntent(appSpec))
        } catch (_: Exception) {
            openAppDetails(context)
        }
    }

    private fun buildIntent(spec: IntentSpec): Intent {
        return Intent(spec.action).apply {
            if (spec.dataScheme != null && spec.dataSchemeSpecificPart != null) {
                data = Uri.fromParts(spec.dataScheme, spec.dataSchemeSpecificPart, null)
            }
            if (!spec.intentPackage.isNullOrBlank()) {
                setPackage(spec.intentPackage)
            }
            if (spec.componentPackage != null && spec.componentClass != null) {
                component = ComponentName(spec.componentPackage, spec.componentClass)
            }
            spec.extras.forEach { (key, value) -> putExtra(key, value) }
            addFlags(spec.flags)
        }
    }

    private fun canResolve(context: Context, intent: Intent): Boolean {
        return try {
            val pm = context.packageManager ?: return true
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null
        } catch (_: Exception) {
            // If PackageManager is unavailable or restricted, attempt startActivity directly.
            true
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
