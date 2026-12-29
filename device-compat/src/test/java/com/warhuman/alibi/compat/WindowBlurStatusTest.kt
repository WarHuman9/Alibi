package com.warhuman.alibi.compat

import com.warhuman.alibi.compat.model.DeviceCapabilities
import com.warhuman.alibi.compat.model.WindowBlurSignals
import com.warhuman.alibi.compat.model.WindowBlurStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class WindowBlurStatusTest {

    @Test
    fun belowAndroid12_isAlwaysUnsupportedByFirmware() {
        val status = DeviceCapabilities.resolveWindowBlurStatus(
            WindowBlurSignals(
                apiLevel = 30,
                isCrossWindowBlurEnabled = true,
                firmwareSupportsBlurProp = "1"
            )
        )
        assertEquals(WindowBlurStatus.UNSUPPORTED_BY_FIRMWARE, status)
    }

    @Test
    fun android12PlusWithCrossWindowBlurEnabled_isAvailable() {
        val status = DeviceCapabilities.resolveWindowBlurStatus(
            WindowBlurSignals(
                apiLevel = 34,
                isCrossWindowBlurEnabled = true,
                isPowerSaveMode = false,
                firmwareSupportsBlurProp = "0"
            )
        )
        assertEquals(WindowBlurStatus.AVAILABLE, status)
    }

    @Test
    fun android12PlusWithExplicitFirmwareOptOut_isUnsupportedByFirmware() {
        listOf("0", "false", " 0 ").forEach { prop ->
            val status = DeviceCapabilities.resolveWindowBlurStatus(
                WindowBlurSignals(
                    apiLevel = 34,
                    isCrossWindowBlurEnabled = false,
                    firmwareSupportsBlurProp = prop
                )
            )
            assertEquals(WindowBlurStatus.UNSUPPORTED_BY_FIRMWARE, status)
        }
    }

    @Test
    fun android12PlusWithPowerSaveMode_isDisabledBySettings() {
        val status = DeviceCapabilities.resolveWindowBlurStatus(
            WindowBlurSignals(
                apiLevel = 34,
                isCrossWindowBlurEnabled = false,
                isPowerSaveMode = true,
                firmwareSupportsBlurProp = null
            )
        )
        assertEquals(WindowBlurStatus.DISABLED_BY_SETTINGS, status)
    }

    @Test
    fun android12PlusWithDisableWindowBlursSetting_isDisabledBySettings() {
        val status = DeviceCapabilities.resolveWindowBlurStatus(
            WindowBlurSignals(
                apiLevel = 34,
                isCrossWindowBlurEnabled = false,
                disableWindowBlursSetting = 1,
                firmwareSupportsBlurProp = null
            )
        )
        assertEquals(WindowBlurStatus.DISABLED_BY_SETTINGS, status)
    }

    @Test
    fun android12PlusWithFirmwareSupportPropTrue_isDisabledBySettings() {
        listOf("1", "true").forEach { prop ->
            val status = DeviceCapabilities.resolveWindowBlurStatus(
                WindowBlurSignals(
                    apiLevel = 34,
                    isCrossWindowBlurEnabled = false,
                    firmwareSupportsBlurProp = prop
                )
            )
            assertEquals(WindowBlurStatus.DISABLED_BY_SETTINGS, status)
        }
    }

    @Test
    fun android12PlusWithUnreadableSignals_isUnknownDisabled() {
        val status = DeviceCapabilities.resolveWindowBlurStatus(
            WindowBlurSignals(
                apiLevel = 34,
                isCrossWindowBlurEnabled = false,
                isPowerSaveMode = false,
                disableWindowBlursSetting = null,
                firmwareSupportsBlurProp = null
            )
        )
        assertEquals(WindowBlurStatus.UNKNOWN_DISABLED, status)
    }
}
