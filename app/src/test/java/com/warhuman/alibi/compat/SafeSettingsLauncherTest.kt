package com.warhuman.alibi.compat

import android.content.ActivityNotFoundException
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.provider.Settings
import com.warhuman.alibi.compat.intent.SafeSettingsLauncher
import com.warhuman.alibi.compat.model.SetupAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SafeSettingsLauncherTest {

    private val testPackage = "com.warhuman.alibi"

    @Test
    fun resolveIntentSpec_appDetailsMapsToPackageSettingsWithNewTaskFlag() {
        val spec = SafeSettingsLauncher.resolveIntentSpec(testPackage, SetupAction.AppDetails, apiLevel = 34)

        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, spec.action)
        assertEquals("package", spec.dataScheme)
        assertEquals(testPackage, spec.dataSchemeSpecificPart)
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, spec.flags)
    }

    @Test
    fun resolveIntentSpec_notificationSettingsUsesNotificationActionOnOreoAndAbove() {
        val spec = SafeSettingsLauncher.resolveIntentSpec(
            testPackage,
            SetupAction.NotificationSettings,
            apiLevel = Build.VERSION_CODES.O
        )

        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, spec.action)
        assertEquals(testPackage, spec.extras[Settings.EXTRA_APP_PACKAGE])
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, spec.flags)
    }

    @Test
    fun resolveIntentSpec_notificationSettingsFallsBackToAppDetailsBelowOreo() {
        val spec = SafeSettingsLauncher.resolveIntentSpec(
            testPackage,
            SetupAction.NotificationSettings,
            apiLevel = Build.VERSION_CODES.N_MR1
        )

        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, spec.action)
        assertEquals("package", spec.dataScheme)
        assertEquals(testPackage, spec.dataSchemeSpecificPart)
    }

    @Test
    fun resolveIntentSpec_batteryOptimizationUsesBatteryActionOnMarshmallowAndAbove() {
        val spec = SafeSettingsLauncher.resolveIntentSpec(
            testPackage,
            SetupAction.BatteryOptimizationSettings,
            apiLevel = Build.VERSION_CODES.M
        )

        assertEquals(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS, spec.action)
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, spec.flags)
    }

    @Test
    fun resolveIntentSpec_batteryOptimizationFallsBackToAppDetailsBelowMarshmallow() {
        val spec = SafeSettingsLauncher.resolveIntentSpec(
            testPackage,
            SetupAction.BatteryOptimizationSettings,
            apiLevel = Build.VERSION_CODES.LOLLIPOP_MR1
        )

        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, spec.action)
        assertEquals(testPackage, spec.dataSchemeSpecificPart)
    }

    @Test
    fun resolveIntentSpec_componentIntentPopulatesComponentAndOptionalPackageExtra() {
        val withoutExtra = SafeSettingsLauncher.resolveIntentSpec(
            testPackage,
            SetupAction.ComponentIntent(
                packageName = "com.miui.securitycenter",
                className = "com.miui.permcenter.autostart.AutoStartManagementActivity"
            ),
            apiLevel = 34
        )
        assertNull(withoutExtra.action)
        assertEquals("com.miui.securitycenter", withoutExtra.componentPackage)
        assertEquals("com.miui.permcenter.autostart.AutoStartManagementActivity", withoutExtra.componentClass)
        assertEquals(emptyMap<String, String>(), withoutExtra.extras)
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, withoutExtra.flags)

        val withExtra = SafeSettingsLauncher.resolveIntentSpec(
            testPackage,
            SetupAction.ComponentIntent(
                packageName = "com.miui.securitycenter",
                className = "com.miui.permcenter.permissions.PermissionsEditorActivity",
                packageExtraKey = "extra_pkgname"
            ),
            apiLevel = 34
        )
        assertEquals(mapOf("extra_pkgname" to testPackage), withExtra.extras)
    }

    @Test
    fun launch_fallsBackToAppDetailsWhenPrimaryStartActivityFails() {
        var launchAttempts = 0
        val context = object : ContextWrapper(null) {
            override fun getPackageName(): String = testPackage

            override fun startActivity(intent: Intent?) {
                launchAttempts++
                if (launchAttempts == 1) {
                    throw ActivityNotFoundException("Not found")
                }
            }
        }

        SafeSettingsLauncher.launch(
            context,
            SetupAction.ComponentIntent(
                packageName = "com.miui.securitycenter",
                className = "com.miui.permcenter.autostart.AutoStartManagementActivity"
            )
        )

        assertEquals(2, launchAttempts)
    }
}
