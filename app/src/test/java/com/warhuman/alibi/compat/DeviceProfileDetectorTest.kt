package com.warhuman.alibi.compat

import com.warhuman.alibi.compat.detection.DeviceProfileDetector
import com.warhuman.alibi.compat.detection.DeviceSignals
import com.warhuman.alibi.compat.model.DeviceCapabilities
import com.warhuman.alibi.compat.model.OemSkin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceProfileDetectorTest {

    @Test
    fun stockPixelDevice_detectedAsStockOrAosp() {
        val profile = DeviceProfileDetector.detect(
            DeviceSignals(
                manufacturer = "Google",
                brand = "google",
                model = "Pixel 8",
                apiLevel = 34
            )
        )
        assertEquals(OemSkin.STOCK_OR_AOSP, profile.oemSkin)
    }

    @Test
    fun samsungDevice_detectedAsOneUi() {
        val profile = DeviceProfileDetector.detect(
            DeviceSignals(
                manufacturer = "samsung",
                brand = "samsung",
                model = "SM-S911B",
                apiLevel = 34,
                oneUiVersion = "60100"
            )
        )
        assertEquals(OemSkin.ONE_UI, profile.oemSkin)
    }

    @Test
    fun xiaomiWithMiuiVersion_detectedAsMiui() {
        val profile = DeviceProfileDetector.detect(
            DeviceSignals(
                manufacturer = "Xiaomi",
                brand = "Redmi",
                model = "2201117TG",
                apiLevel = 33,
                miuiVersionName = "V140",
                hasMiuiSecurityCenter = true
            )
        )
        assertEquals(OemSkin.MIUI, profile.oemSkin)
    }

    @Test
    fun xiaomiWithHyperOsProperty_detectedAsHyperOs() {
        val profile = DeviceProfileDetector.detect(
            DeviceSignals(
                manufacturer = "Xiaomi",
                brand = "Xiaomi",
                model = "23127PN0CG",
                apiLevel = 34,
                miuiVersionName = "V816",
                hyperOsVersionName = "OS1.0.5.0"
            )
        )
        assertEquals(OemSkin.HYPER_OS, profile.oemSkin)
    }

    @Test
    fun xiaomiWithV816Fallback_detectedAsHyperOs() {
        val profile = DeviceProfileDetector.detect(
            DeviceSignals(
                manufacturer = "Xiaomi",
                brand = "POCO",
                model = "2311DRK48G",
                apiLevel = 34,
                miuiVersionName = "V816"
            )
        )
        assertEquals(OemSkin.HYPER_OS, profile.oemSkin)
    }

    @Test
    fun capabilities_reflectLegacyVsModernApiLevels() {
        val api24 = DeviceCapabilities.from(apiLevel = 24)
        assertFalse(api24.supportsWindowBlur)
        assertFalse(api24.usesModernLockscreenApi)
        assertFalse(api24.supportsVariableFontVariation)
        assertFalse(api24.supportsDynamicColor)
        assertFalse(api24.requiresPostNotificationsPermission)
        assertFalse(api24.requiresExplicitFullScreenIntentGrant)

        val api30 = DeviceCapabilities.from(apiLevel = 30)
        assertFalse(api30.supportsWindowBlur)
        assertTrue(api30.usesModernLockscreenApi)
        assertTrue(api30.supportsVariableFontVariation)
        assertTrue(api30.supportsEdgeToEdgeContrastEnforcement)
        assertFalse(api30.requiresPostNotificationsPermission)

        val api34 = DeviceCapabilities.from(apiLevel = 34)
        assertTrue(api34.supportsWindowBlur)
        assertTrue(api34.supportsDynamicColor)
        assertTrue(api34.requiresPostNotificationsPermission)
        assertTrue(api34.requiresExplicitFullScreenIntentGrant)
    }

    @Test
    fun capabilities_supportsWindowBlurRespectsRuntimeBlurFlag() {
        assertTrue(DeviceCapabilities.from(apiLevel = 34, isCrossWindowBlurEnabled = true).supportsWindowBlur)
        assertFalse(DeviceCapabilities.from(apiLevel = 34, isCrossWindowBlurEnabled = false).supportsWindowBlur)
        assertFalse(DeviceCapabilities.from(apiLevel = 30, isCrossWindowBlurEnabled = true).supportsWindowBlur)
    }
}
