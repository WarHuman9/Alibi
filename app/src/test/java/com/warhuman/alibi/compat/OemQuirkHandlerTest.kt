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
    fun miuiAndHyperOs_returnThreeStepXiaomiGuideShownDuringOnboarding() {
        listOf(OemSkin.MIUI, OemSkin.HYPER_OS).forEach { skin ->
            val profile = DeviceProfile(skin, apiLevel = 34, manufacturer = "Xiaomi", brand = "Xiaomi", model = "Xiaomi 14")
            val guide = OemHandlerRegistry.getSetupGuide(profile, SetupContext())
            assertNotNull(guide)
            assertEquals(XiaomiOemHandler.GUIDE_ID, guide!!.id)
            assertTrue(guide.showDuringOnboarding)
            assertEquals(3, guide.steps.size)
            assertTrue(guide.steps[0].action is SetupAction.ComponentIntent)
            assertTrue(guide.steps[1].action is SetupAction.ComponentIntent)
            assertEquals(SetupAction.NotificationSettings, guide.steps[2].action)
        }
    }

    @Test
    fun oneUi_showsInOnboardingOnlyWhenBatteryOptimized() {
        val profile = DeviceProfile(OemSkin.ONE_UI, apiLevel = 34, manufacturer = "samsung", brand = "samsung", model = "Galaxy S23")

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
