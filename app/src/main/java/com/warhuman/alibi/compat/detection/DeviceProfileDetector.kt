package com.warhuman.alibi.compat.detection

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.warhuman.alibi.compat.model.DeviceProfile
import com.warhuman.alibi.compat.model.OemSkin
import java.util.Locale

/**
 * Raw platform signals used by [DeviceProfileDetector.detect].
 * Isolated into a value object so OEM classification can be unit-tested on the JVM.
 */
data class DeviceSignals(
    val manufacturer: String,
    val brand: String,
    val model: String,
    val apiLevel: Int,
    val miuiVersionName: String? = null,
    val hyperOsVersionName: String? = null,
    val oneUiVersion: String? = null,
    val hasMiuiSecurityCenter: Boolean = false
)

/**
 * Detects the current [DeviceProfile] from system properties, package presence, and [Build] metadata.
 */
object DeviceProfileDetector {

    private const val MIUI_SECURITY_CENTER_PKG = "com.miui.securitycenter"
    private const val HYPER_OS_MIUI_VERSION_FLOOR = 816

    fun detect(signals: DeviceSignals): DeviceProfile {
        val manufacturer = signals.manufacturer.lowercase(Locale.ROOT)
        val brand = signals.brand.lowercase(Locale.ROOT)

        val isXiaomiFamily = manufacturer.contains("xiaomi") ||
            manufacturer.contains("redmi") ||
            manufacturer.contains("poco") ||
            brand.contains("xiaomi") ||
            brand.contains("redmi") ||
            brand.contains("poco") ||
            signals.hasMiuiSecurityCenter ||
            !signals.hyperOsVersionName.isNullOrBlank() ||
            !signals.miuiVersionName.isNullOrBlank()

        val skin = when {
            isXiaomiFamily -> {
                if (isHyperOs(signals.hyperOsVersionName, signals.miuiVersionName)) {
                    OemSkin.HYPER_OS
                } else {
                    OemSkin.MIUI
                }
            }
            manufacturer.contains("samsung") ||
                brand.contains("samsung") ||
                !signals.oneUiVersion.isNullOrBlank() -> OemSkin.ONE_UI
            else -> OemSkin.STOCK_OR_AOSP
        }

        return DeviceProfile(
            oemSkin = skin,
            apiLevel = signals.apiLevel,
            manufacturer = signals.manufacturer,
            brand = signals.brand,
            model = signals.model
        )
    }

    fun detectFromSystem(context: Context?): DeviceProfile {
        val signals = DeviceSignals(
            manufacturer = Build.MANUFACTURER ?: "",
            brand = Build.BRAND ?: "",
            model = Build.MODEL ?: "",
            apiLevel = Build.VERSION.SDK_INT,
            miuiVersionName = readSystemProperty("ro.miui.ui.version.name"),
            hyperOsVersionName = readSystemProperty("ro.mi.os.version.name"),
            oneUiVersion = readSystemProperty("ro.build.version.oneui"),
            hasMiuiSecurityCenter = isPackageInstalled(context, MIUI_SECURITY_CENTER_PKG)
        )
        return detect(signals)
    }

    private fun isHyperOs(hyperOsVersionName: String?, miuiVersionName: String?): Boolean {
        if (!hyperOsVersionName.isNullOrBlank()) return true
        val numericMiuiVersion = miuiVersionName
            ?.trim()
            ?.removePrefix("V")
            ?.removePrefix("v")
            ?.toIntOrNull()
        return numericMiuiVersion != null && numericMiuiVersion >= HYPER_OS_MIUI_VERSION_FLOOR
    }

    internal fun readSystemProperty(key: String): String? {
        return try {
            val propertyClass = Class.forName("android.os.SystemProperties")
            val getMethod = propertyClass.getMethod("get", String::class.java)
            (getMethod.invoke(null, key) as? String)?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun isPackageInstalled(context: Context?, packageName: String): Boolean {
        val pm = context?.packageManager ?: return false
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                pm.getPackageInfo(packageName, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }
}
