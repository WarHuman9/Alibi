package com.warhuman.alibi.compat.model

/**
 * Immutable snapshot describing the device OEM skin and OS API level.
 */
data class DeviceProfile(
    val oemSkin: OemSkin,
    val apiLevel: Int,
    val manufacturer: String,
    val brand: String,
    val model: String
)
