package com.warhuman.alibi.compat

import com.warhuman.alibi.compat.model.DeviceProfile
import com.warhuman.alibi.compat.model.OemSkin
import com.warhuman.alibi.compat.model.SetupAction
import com.warhuman.alibi.compat.model.StepVerificationSignals
import com.warhuman.alibi.compat.model.StepVerificationState
import com.warhuman.alibi.compat.model.WindowBlurInfo
import com.warhuman.alibi.compat.model.WindowBlurStatus
import com.warhuman.alibi.compat.oem.OemHandlerRegistry
import com.warhuman.alibi.compat.oem.OneUiOemHandler
import com.warhuman.alibi.compat.oem.SetupContext
import com.warhuman.alibi.compat.oem.XiaomiOemHandler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OemQuirkHandlerTest {

    @Test
    fun stockDevice_hasNoSetupGuide() {
        val profile = DeviceProfile(OemSkin.STOCK_OR_AOSP, apiLevel = 34, manufacturer = "Google", brand = "google", model = "Pixel 8")
        val guide = OemHandlerRegistry.getSetupGuide(profile, SetupContext())
        assertNull(guide)
    }

    @Test
    fun miuiAndHyperOs_returnFourStepTailoredXiaomiGuideShownDuringOnboarding() {
        val expectedTitles = mapOf(
            OemSkin.MIUI to "MIUI Setup Required",
            OemSkin.HYPER_OS to "HyperOS Setup Required"
        )

        expectedTitles.forEach { (skin, expectedTitle) ->
            val profile = DeviceProfile(skin, apiLevel = 34, manufacturer = "Xiaomi", brand = "Xiaomi", model = "Xiaomi 14")
            val guide = OemHandlerRegistry.getSetupGuide(profile, SetupContext())
            assertNotNull(guide)
            assertEquals(XiaomiOemHandler.GUIDE_ID, guide!!.id)
            assertEquals(expectedTitle, guide.title)
            assertTrue(guide.showDuringOnboarding)
            assertEquals(4, guide.steps.size)

            assertEquals("miui_autostart", guide.steps[0].id)
            val autostartAction = guide.steps[0].action as SetupAction.OrderedActions
            assertEquals(2, autostartAction.candidates.size)
            val firstAutostart = autostartAction.candidates[0] as SetupAction.ActionIntent
            assertEquals("miui.intent.action.OP_AUTO_START", firstAutostart.action)
            assertEquals("com.miui.securitycenter", firstAutostart.packageName)
            val fallbackAutostart = autostartAction.candidates[1] as SetupAction.ComponentIntent
            assertEquals("com.miui.securitycenter", fallbackAutostart.packageName)
            assertEquals("com.miui.permcenter.autostart.AutoStartManagementActivity", fallbackAutostart.className)

            assertEquals("miui_other_permissions", guide.steps[1].id)
            val permAction = guide.steps[1].action as SetupAction.OrderedActions
            assertEquals(3, permAction.candidates.size)
            val firstPerm = permAction.candidates[0] as SetupAction.ComponentIntent
            assertEquals("com.miui.securitycenter", firstPerm.packageName)
            assertEquals("com.miui.permcenter.permissions.PermissionsEditorActivity", firstPerm.className)
            assertEquals("extra_pkgname", firstPerm.packageExtraKey)
            val secondPerm = permAction.candidates[1] as SetupAction.ActionIntent
            assertEquals("miui.intent.action.APP_PERM_EDITOR", secondPerm.action)
            assertEquals("com.miui.securitycenter", secondPerm.packageName)
            assertEquals("extra_pkgname", secondPerm.packageExtraKey)
            val thirdPerm = permAction.candidates[2] as SetupAction.ComponentIntent
            assertEquals("com.miui.securitycenter", thirdPerm.packageName)
            assertEquals("com.miui.permcenter.permissions.AppPermissionsEditorActivity", thirdPerm.className)
            assertEquals("extra_pkgname", thirdPerm.packageExtraKey)

            assertEquals("miui_battery_saver", guide.steps[2].id)
            assertEquals(SetupAction.AppDetails, guide.steps[2].action)

            assertEquals("miui_lockscreen_notifications", guide.steps[3].id)
            assertEquals(SetupAction.NotificationSettings, guide.steps[3].action)
        }
    }

    @Test
    fun oneUi_android12AndAbove_isAlwaysSettingsOnly() {
        listOf(31, 34).forEach { apiLevel ->
            val profile = DeviceProfile(OemSkin.ONE_UI, apiLevel = apiLevel, manufacturer = "samsung", brand = "samsung", model = "Galaxy S23")

            val restrictedGuide = OemHandlerRegistry.getSetupGuide(
                profile,
                SetupContext(isIgnoringBatteryOptimizations = false)
            )
            assertNotNull(restrictedGuide)
            assertEquals(OneUiOemHandler.GUIDE_ID, restrictedGuide!!.id)
            assertFalse(restrictedGuide.showDuringOnboarding)

            val unrestrictedGuide = OemHandlerRegistry.getSetupGuide(
                profile,
                SetupContext(isIgnoringBatteryOptimizations = true)
            )
            assertNotNull(unrestrictedGuide)
            assertFalse(unrestrictedGuide!!.showDuringOnboarding)
        }
    }

    @Test
    fun oneUi_belowAndroid12_showsInOnboardingOnlyWhenBatteryOptimized() {
        val profile = DeviceProfile(OemSkin.ONE_UI, apiLevel = 30, manufacturer = "samsung", brand = "samsung", model = "Galaxy S10")

        val restrictedGuide = OemHandlerRegistry.getSetupGuide(
            profile,
            SetupContext(isIgnoringBatteryOptimizations = false)
        )
        assertNotNull(restrictedGuide)
        assertEquals(OneUiOemHandler.GUIDE_ID, restrictedGuide!!.id)
        assertTrue(restrictedGuide.showDuringOnboarding)

        val unrestrictedGuide = OemHandlerRegistry.getSetupGuide(
            profile,
            SetupContext(isIgnoringBatteryOptimizations = true)
        )
        assertNotNull(unrestrictedGuide)
        assertFalse(unrestrictedGuide!!.showDuringOnboarding)
    }

    @Test
    fun blurUnavailableNotice_variesByStatusAndOem() {
        val stock34 = DeviceProfile(OemSkin.STOCK_OR_AOSP, apiLevel = 34, manufacturer = "Google", brand = "google", model = "Pixel 8")
        val stock30 = DeviceProfile(OemSkin.STOCK_OR_AOSP, apiLevel = 30, manufacturer = "Google", brand = "google", model = "Pixel 4")
        val oneUi34 = DeviceProfile(OemSkin.ONE_UI, apiLevel = 34, manufacturer = "samsung", brand = "samsung", model = "SM-M346B")
        val miui31 = DeviceProfile(OemSkin.MIUI, apiLevel = 31, manufacturer = "Xiaomi", brand = "Redmi", model = "Redmi Note 11")
        val hyperOs34 = DeviceProfile(OemSkin.HYPER_OS, apiLevel = 34, manufacturer = "Xiaomi", brand = "Xiaomi", model = "Xiaomi 14")

        assertNull(OemHandlerRegistry.getBlurUnavailableNotice(stock34, WindowBlurInfo(WindowBlurStatus.AVAILABLE)))

        val legacyNotice = OemHandlerRegistry.getBlurUnavailableNotice(stock30, WindowBlurInfo(WindowBlurStatus.UNSUPPORTED_BY_FIRMWARE))
        assertTrue(legacyNotice!!.contains("Android 11 and below"))

        val firmwareNotice = OemHandlerRegistry.getBlurUnavailableNotice(oneUi34, WindowBlurInfo(WindowBlurStatus.UNSUPPORTED_BY_FIRMWARE))
        assertTrue(firmwareNotice!!.contains("firmware"))

        val powerSaveNotice = OemHandlerRegistry.getBlurUnavailableNotice(oneUi34, WindowBlurInfo(WindowBlurStatus.DISABLED_BY_SETTINGS, isPowerSaveMode = true))
        assertTrue(powerSaveNotice!!.contains("Power saving"))

        val oneUiSettingsNotice = OemHandlerRegistry.getBlurUnavailableNotice(oneUi34, WindowBlurInfo(WindowBlurStatus.DISABLED_BY_SETTINGS, isPowerSaveMode = false))
        assertTrue(oneUiSettingsNotice!!.contains("Reduce transparency and blur"))

        val miuiNotice = OemHandlerRegistry.getBlurUnavailableNotice(miui31, WindowBlurInfo(WindowBlurStatus.DISABLED_BY_SETTINGS, isPowerSaveMode = false))
        assertTrue(miuiNotice!!.contains("MIUI"))

        val hyperOsNotice = OemHandlerRegistry.getBlurUnavailableNotice(hyperOs34, WindowBlurInfo(WindowBlurStatus.DISABLED_BY_SETTINGS, isPowerSaveMode = false))
        assertTrue(hyperOsNotice!!.contains("HyperOS"))

        val unknownNotice = OemHandlerRegistry.getBlurUnavailableNotice(oneUi34, WindowBlurInfo(WindowBlurStatus.UNKNOWN_DISABLED))
        assertTrue(unknownNotice!!.contains("unsupported by firmware or disabled in system settings"))
    }

    @Test
    fun getStepStatuses_oneUiVerifiesBatteryOptimization() {
        val profile = DeviceProfile(OemSkin.ONE_UI, apiLevel = 30, manufacturer = "samsung", brand = "samsung", model = "Galaxy S10")
        val guide = OemHandlerRegistry.getSetupGuide(profile, SetupContext(isIgnoringBatteryOptimizations = false))!!

        val unexemptedNotRestricted = OemHandlerRegistry.getStepStatuses(
            profile,
            guide,
            StepVerificationSignals(
                isIgnoringBatteryOptimizations = false,
                isDefaultDialer = false,
                isBackgroundRestricted = false
            )
        )
        assertEquals(StepVerificationState.ActionRequired, unexemptedNotRestricted["oneui_unrestricted_battery"])
        assertEquals(StepVerificationState.Unverifiable, unexemptedNotRestricted["oneui_sleeping_apps"])

        val restricted = OemHandlerRegistry.getStepStatuses(
            profile,
            guide,
            StepVerificationSignals(
                isIgnoringBatteryOptimizations = false,
                isDefaultDialer = true,
                isBackgroundRestricted = true
            )
        )
        assertEquals(StepVerificationState.ActionRequired, restricted["oneui_unrestricted_battery"])
        assertEquals(StepVerificationState.ActionRequired, restricted["oneui_sleeping_apps"])

        val defaultDialer = OemHandlerRegistry.getStepStatuses(
            profile,
            guide,
            StepVerificationSignals(
                isIgnoringBatteryOptimizations = false,
                isDefaultDialer = true,
                isBackgroundRestricted = false
            )
        )
        assertEquals(StepVerificationState.VerifiedDone, defaultDialer["oneui_unrestricted_battery"])
        assertEquals(StepVerificationState.Unverifiable, defaultDialer["oneui_sleeping_apps"])

        val unrestricted = OemHandlerRegistry.getStepStatuses(
            profile,
            guide,
            StepVerificationSignals(
                isIgnoringBatteryOptimizations = true,
                isBackgroundRestricted = false
            )
        )
        assertEquals(StepVerificationState.VerifiedDone, unrestricted["oneui_unrestricted_battery"])
        assertEquals(StepVerificationState.Unverifiable, unrestricted["oneui_sleeping_apps"])
    }

    @Test
    fun getStepStatuses_xiaomiNeverReportsFalseVerifiedDone() {
        val profile = DeviceProfile(OemSkin.MIUI, apiLevel = 29, manufacturer = "Xiaomi", brand = "Redmi", model = "Redmi Note 9")
        val guide = OemHandlerRegistry.getSetupGuide(profile, SetupContext())!!

        val restricted = OemHandlerRegistry.getStepStatuses(
            profile,
            guide,
            StepVerificationSignals(isIgnoringBatteryOptimizations = false, areNotificationsEnabled = false)
        )
        assertEquals(StepVerificationState.Unverifiable, restricted["miui_autostart"])
        assertEquals(StepVerificationState.Unverifiable, restricted["miui_other_permissions"])
        assertEquals(StepVerificationState.ActionRequired, restricted["miui_battery_saver"])
        assertEquals(StepVerificationState.ActionRequired, restricted["miui_lockscreen_notifications"])

        val exempted = OemHandlerRegistry.getStepStatuses(
            profile,
            guide,
            StepVerificationSignals(isIgnoringBatteryOptimizations = true, areNotificationsEnabled = true)
        )
        assertEquals(StepVerificationState.Unverifiable, exempted["miui_autostart"])
        assertEquals(StepVerificationState.Unverifiable, exempted["miui_other_permissions"])
        assertEquals(StepVerificationState.Unverifiable, exempted["miui_battery_saver"])
        assertEquals(StepVerificationState.Unverifiable, exempted["miui_lockscreen_notifications"])
    }
}
