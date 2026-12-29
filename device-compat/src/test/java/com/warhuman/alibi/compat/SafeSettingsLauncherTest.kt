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
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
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

    @Test
    fun resolveIntentSpec_actionIntentPopulatesActionPackageAndOptionalExtra() {
        val withoutPackageOrExtra = SafeSettingsLauncher.resolveIntentSpec(
            testPackage,
            SetupAction.ActionIntent(action = "miui.intent.action.OP_AUTO_START"),
            apiLevel = 34
        )
        assertEquals("miui.intent.action.OP_AUTO_START", withoutPackageOrExtra.action)
        assertNull(withoutPackageOrExtra.intentPackage)
        assertEquals(emptyMap<String, String>(), withoutPackageOrExtra.extras)
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, withoutPackageOrExtra.flags)

        val withPackageAndExtra = SafeSettingsLauncher.resolveIntentSpec(
            testPackage,
            SetupAction.ActionIntent(
                action = "miui.intent.action.APP_PERM_EDITOR",
                packageName = "com.miui.securitycenter",
                packageExtraKey = "extra_pkgname"
            ),
            apiLevel = 34
        )
        assertEquals("miui.intent.action.APP_PERM_EDITOR", withPackageAndExtra.action)
        assertEquals("com.miui.securitycenter", withPackageAndExtra.intentPackage)
        assertEquals(mapOf("extra_pkgname" to testPackage), withPackageAndExtra.extras)
    }

    @Test
    fun flattenActions_expandsNestedOrderedActionsInOrder() {
        val action = SetupAction.OrderedActions(
            listOf(
                SetupAction.ActionIntent("first.action"),
                SetupAction.OrderedActions(
                    listOf(
                        SetupAction.ComponentIntent("pkg", "cls"),
                        SetupAction.AppDetails
                    )
                )
            )
        )

        val flattened = SafeSettingsLauncher.flattenActions(action)
        assertEquals(3, flattened.size)
        assertTrue(flattened[0] is SetupAction.ActionIntent)
        assertTrue(flattened[1] is SetupAction.ComponentIntent)
        assertEquals(SetupAction.AppDetails, flattened[2])
    }

    @Test
    fun launch_orderedActionsTriesNextCandidateAndStopsOnSuccess() {
        var launchAttempts = 0
        val context = object : ContextWrapper(null) {
            override fun getPackageName(): String = testPackage

            override fun startActivity(intent: Intent?) {
                launchAttempts++
                if (launchAttempts == 1) {
                    throw ActivityNotFoundException("First candidate missing")
                }
            }
        }

        SafeSettingsLauncher.launch(
            context,
            SetupAction.OrderedActions(
                listOf(
                    SetupAction.ActionIntent("miui.intent.action.OP_AUTO_START"),
                    SetupAction.ComponentIntent(
                        packageName = "com.miui.securitycenter",
                        className = "com.miui.permcenter.autostart.AutoStartManagementActivity"
                    )
                )
            )
        )

        assertEquals(2, launchAttempts)
    }

    @Test
    fun launch_orderedActionsFallsBackToAppDetailsWhenAllCandidatesFail() {
        var launchAttempts = 0
        val context = object : ContextWrapper(null) {
            override fun getPackageName(): String = testPackage

            override fun startActivity(intent: Intent?) {
                launchAttempts++
                if (launchAttempts <= 2) {
                    throw SecurityException("Denied")
                }
            }
        }

        SafeSettingsLauncher.launch(
            context,
            SetupAction.OrderedActions(
                listOf(
                    SetupAction.ActionIntent("miui.intent.action.OP_AUTO_START"),
                    SetupAction.ComponentIntent(
                        packageName = "com.miui.securitycenter",
                        className = "com.miui.permcenter.autostart.AutoStartManagementActivity"
                    )
                )
            )
        )

        assertEquals(3, launchAttempts)
    }

    @Test
    fun resolveNotificationSettingsSpec_routesChannelAppAndLegacyAppropriately() {
        val channelSpec = SafeSettingsLauncher.resolveNotificationSettingsSpec(
            testPackage,
            channelId = "call_channel_incoming",
            apiLevel = Build.VERSION_CODES.O
        )
        assertEquals(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS, channelSpec.action)
        assertEquals(testPackage, channelSpec.extras[Settings.EXTRA_APP_PACKAGE])
        assertEquals("call_channel_incoming", channelSpec.extras[Settings.EXTRA_CHANNEL_ID])

        val blankChannelSpec = SafeSettingsLauncher.resolveNotificationSettingsSpec(
            testPackage,
            channelId = "   ",
            apiLevel = Build.VERSION_CODES.O
        )
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, blankChannelSpec.action)
        assertEquals(mapOf(Settings.EXTRA_APP_PACKAGE to testPackage), blankChannelSpec.extras)

        val legacySpec = SafeSettingsLauncher.resolveNotificationSettingsSpec(
            testPackage,
            channelId = "call_channel_incoming",
            apiLevel = Build.VERSION_CODES.N_MR1
        )
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, legacySpec.action)
        assertEquals(testPackage, legacySpec.dataSchemeSpecificPart)
    }

    @Test
    fun openNotificationSettings_fallsBackFromChannelToAppToAppDetails() {
        var launchAttempts = 0
        val context = object : ContextWrapper(null) {
            override fun getPackageName(): String = testPackage

            override fun startActivity(intent: Intent?) {
                launchAttempts++
                if (launchAttempts <= 2) {
                    throw ActivityNotFoundException("Attempt $launchAttempts failed")
                }
            }
        }

        SafeSettingsLauncher.openNotificationSettings(
            context,
            channelId = "call_channel_incoming",
            apiLevel = Build.VERSION_CODES.O
        )

        assertEquals(3, launchAttempts)
    }

    @Test
    fun openNotificationSettings_stopsAfterAppLevelFallbackWhenChannelFails() {
        var launchAttempts = 0
        val context = object : ContextWrapper(null) {
            override fun getPackageName(): String = testPackage

            override fun startActivity(intent: Intent?) {
                launchAttempts++
                if (launchAttempts == 1) {
                    throw ActivityNotFoundException("Channel settings missing")
                }
            }
        }

        SafeSettingsLauncher.openNotificationSettings(
            context,
            channelId = "call_channel_incoming",
            apiLevel = Build.VERSION_CODES.O
        )

        assertEquals(2, launchAttempts)
    }

    @Test
    fun launch_appDetailsFailureDoesNotRetryOpenAppDetails() {
        var launchAttempts = 0
        val context = object : ContextWrapper(null) {
            override fun getPackageName(): String = testPackage

            override fun startActivity(intent: Intent?) {
                launchAttempts++
                throw ActivityNotFoundException("App details unavailable")
            }
        }

        SafeSettingsLauncher.launch(context, SetupAction.AppDetails)

        assertEquals(1, launchAttempts)
    }

    @Test
    fun launch_orderedActionsContainingAppDetailsDoesNotRetryOpenAppDetails() {
        var launchAttempts = 0
        val context = object : ContextWrapper(null) {
            override fun getPackageName(): String = testPackage

            override fun startActivity(intent: Intent?) {
                launchAttempts++
                throw ActivityNotFoundException("Candidate failed")
            }
        }

        SafeSettingsLauncher.launch(
            context,
            SetupAction.OrderedActions(
                listOf(
                    SetupAction.ActionIntent("miui.intent.action.OP_AUTO_START"),
                    SetupAction.AppDetails
                )
            )
        ) { true }

        assertEquals(2, launchAttempts)
    }

    @Test
    fun launch_orderedActionsSkipsUnresolvableFirstCandidate() {
        val checkedIntents = mutableListOf<Intent>()
        val startedIntents = mutableListOf<Intent?>()
        val context = object : ContextWrapper(null) {
            override fun getPackageName(): String = testPackage

            override fun startActivity(intent: Intent?) {
                startedIntents += intent
            }
        }

        SafeSettingsLauncher.launch(
            context,
            SetupAction.OrderedActions(
                listOf(
                    SetupAction.ActionIntent("miui.intent.action.OP_AUTO_START", packageName = "com.miui.securitycenter"),
                    SetupAction.ComponentIntent(
                        packageName = "com.miui.securitycenter",
                        className = "com.miui.permcenter.autostart.AutoStartManagementActivity"
                    )
                )
            )
        ) { intent ->
            checkedIntents += intent
            checkedIntents.size == 2
        }

        assertEquals(2, checkedIntents.size)
        assertEquals(1, startedIntents.size)
        assertSame(checkedIntents[1], startedIntents[0])
    }

    @Test
    fun launch_orderedActionsFallsBackToAppDetailsWhenNoCandidateResolves() {
        var resolveChecks = 0
        var launchAttempts = 0
        val context = object : ContextWrapper(null) {
            override fun getPackageName(): String = testPackage

            override fun startActivity(intent: Intent?) {
                launchAttempts++
            }
        }

        SafeSettingsLauncher.launch(
            context,
            SetupAction.OrderedActions(
                listOf(
                    SetupAction.ActionIntent("miui.intent.action.OP_AUTO_START", packageName = "com.miui.securitycenter"),
                    SetupAction.ComponentIntent(
                        packageName = "com.miui.securitycenter",
                        className = "com.miui.permcenter.autostart.AutoStartManagementActivity"
                    )
                )
            )
        ) {
            resolveChecks++
            false
        }

        assertEquals(2, resolveChecks)
        assertEquals(1, launchAttempts)
    }

    @Test
    fun resolveIntent_skipsUnresolvableCandidatesAndReturnsFirstResolvable() {
        val checkedIntents = mutableListOf<Intent>()
        val context = object : ContextWrapper(null) {
            override fun getPackageName(): String = testPackage
        }

        val resolved = SafeSettingsLauncher.resolveIntent(
            context,
            SetupAction.OrderedActions(
                listOf(
                    SetupAction.ActionIntent("miui.intent.action.OP_AUTO_START", packageName = "com.miui.securitycenter"),
                    SetupAction.ComponentIntent(
                        packageName = "com.miui.securitycenter",
                        className = "com.miui.permcenter.autostart.AutoStartManagementActivity"
                    )
                )
            )
        ) { intent ->
            checkedIntents += intent
            checkedIntents.size == 2
        }

        assertEquals(2, checkedIntents.size)
        assertSame(checkedIntents[1], resolved)
    }

    @Test
    fun resolveIntent_fallsBackToAppDetailsWhenNoCandidateResolves() {
        val checkedIntents = mutableListOf<Intent>()
        val context = object : ContextWrapper(null) {
            override fun getPackageName(): String = testPackage
        }

        val resolved = SafeSettingsLauncher.resolveIntent(
            context,
            SetupAction.OrderedActions(
                listOf(
                    SetupAction.ActionIntent("miui.intent.action.OP_AUTO_START", packageName = "com.miui.securitycenter"),
                    SetupAction.ComponentIntent(
                        packageName = "com.miui.securitycenter",
                        className = "com.miui.permcenter.autostart.AutoStartManagementActivity"
                    )
                )
            )
        ) { intent ->
            checkedIntents += intent
            false
        }

        assertEquals(2, checkedIntents.size)
        assertTrue(checkedIntents.none { it === resolved })
    }

    @Test
    fun openNotificationSettings_belowOreoFailureDoesNotRetryOpenAppDetails() {
        var launchAttempts = 0
        val context = object : ContextWrapper(null) {
            override fun getPackageName(): String = testPackage

            override fun startActivity(intent: Intent?) {
                launchAttempts++
                throw ActivityNotFoundException("App details unavailable")
            }
        }

        SafeSettingsLauncher.openNotificationSettings(
            context,
            channelId = "call_channel_incoming",
            apiLevel = Build.VERSION_CODES.N_MR1
        )

        assertEquals(1, launchAttempts)
    }

    @Test
    fun launch_notificationSettingsBelowOreoFailureDoesNotRetryOpenAppDetails() {
        var launchAttempts = 0
        val context = object : ContextWrapper(null) {
            override fun getPackageName(): String = testPackage

            override fun startActivity(intent: Intent?) {
                launchAttempts++
                throw ActivityNotFoundException("App details unavailable")
            }
        }

        SafeSettingsLauncher.launch(
            context,
            SetupAction.NotificationSettings,
            apiLevel = Build.VERSION_CODES.N_MR1
        ) { true }

        assertEquals(1, launchAttempts)
    }
}
