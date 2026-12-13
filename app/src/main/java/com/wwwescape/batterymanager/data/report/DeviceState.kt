package com.wwwescape.batterymanager.data.report

import android.content.ContentResolver
import android.content.Context
import android.os.PowerManager
import android.provider.Settings

/** The phone-wide settings that matter for battery. Null: this phone doesn't say. */
data class DeviceState(
    val location: Boolean? = null,
    val bluetooth: Boolean? = null,
    val mobileData: Boolean? = null,
    val wifi: Boolean? = null,
    /** Wi-Fi and Bluetooth keep scanning for location even when they're switched off. */
    val wifiScanning: Boolean? = null,
    val bluetoothScanning: Boolean? = null,
    val screenTimeoutMillis: Long? = null,
    /** 0–1, only when the brightness is set by hand. */
    val manualBrightness: Float? = null,
    val alwaysOnDisplay: Boolean? = null,
    val adaptiveBattery: Boolean? = null,
    val batterySaver: Boolean = false,
)

object DeviceStateReader {

    // Not public constants, but marked readable by apps in Android's own source.
    private const val MOBILE_DATA = "mobile_data"
    private const val WIFI_SCANNING = "wifi_scan_always_enabled"
    private const val BLE_SCANNING = "ble_scan_always_enabled"
    private const val ALWAYS_ON_DISPLAY = "doze_always_on"
    private const val ADAPTIVE_BATTERY = "adaptive_battery_management_enabled"

    fun read(context: Context): DeviceState {
        val r = context.contentResolver
        @Suppress("DEPRECATION")
        val location = secure(r, Settings.Secure.LOCATION_MODE)?.let { it != Settings.Secure.LOCATION_MODE_OFF }
        val manual = system(r, Settings.System.SCREEN_BRIGHTNESS_MODE) == Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        return DeviceState(
            location = location,
            bluetooth = global(r, Settings.Global.BLUETOOTH_ON)?.let { it != 0 },
            mobileData = global(r, MOBILE_DATA)?.let { it != 0 },
            wifi = global(r, Settings.Global.WIFI_ON)?.let { it != 0 },
            wifiScanning = global(r, WIFI_SCANNING)?.let { it == 1 },
            bluetoothScanning = global(r, BLE_SCANNING)?.let { it == 1 },
            screenTimeoutMillis = system(r, Settings.System.SCREEN_OFF_TIMEOUT)?.toLong(),
            manualBrightness = if (manual) system(r, Settings.System.SCREEN_BRIGHTNESS)?.let { (it / 255f).coerceIn(0f, 1f) } else null,
            alwaysOnDisplay = secure(r, ALWAYS_ON_DISPLAY)?.let { it == 1 },
            adaptiveBattery = global(r, ADAPTIVE_BATTERY)?.let { it != 0 },
            batterySaver = context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true,
        )
    }

    private fun global(r: ContentResolver, key: String): Int? = runCatching { Settings.Global.getInt(r, key) }.getOrNull()
    private fun secure(r: ContentResolver, key: String): Int? = runCatching { Settings.Secure.getInt(r, key) }.getOrNull()
    private fun system(r: ContentResolver, key: String): Int? = runCatching { Settings.System.getInt(r, key) }.getOrNull()
}
