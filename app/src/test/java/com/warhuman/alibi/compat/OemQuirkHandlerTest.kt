package com.warhuman.alibi.compat

import com.warhuman.alibi.compat.model.DeviceProfile
import com.warhuman.alibi.compat.model.OemSkin
import com.warhuman.alibi.compat.model.SetupAction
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
}
