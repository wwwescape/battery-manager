package com.wwwescape.batterymanager.data.fixes

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings

/**
 * Changes a phone-wide setting directly, only when the user taps Fix. Android allows this for two
 * display settings after "Modify system settings" is granted, and for the others after the optional
 * adb command. Everything about another app can only be changed on Android's own pages.
 */
object FixApplier {

    private enum class Table { SYSTEM, SECURE, GLOBAL }
    private data class Switch(val table: Table, val key: String, val better: Int)

    private val switches = mapOf(
        FixKind.SCREEN_TIMEOUT to Switch(Table.SYSTEM, Settings.System.SCREEN_OFF_TIMEOUT, 30_000),
        FixKind.BRIGHTNESS to Switch(
            Table.SYSTEM,
            Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC,
        ),
        FixKind.ALWAYS_ON_DISPLAY to Switch(Table.SECURE, "doze_always_on", 0),
        FixKind.ADAPTIVE_BATTERY_OFF to Switch(Table.GLOBAL, "adaptive_battery_management_enabled", 1),
        FixKind.BLUETOOTH_SCANNING to Switch(Table.GLOBAL, "ble_scan_always_enabled", 0),
        FixKind.WIFI_SCANNING to Switch(Table.GLOBAL, "wifi_scan_always_enabled", 0),
    )

    fun canWriteSystem(context: Context): Boolean = Settings.System.canWrite(context)

    fun canWriteSecure(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    fun canApply(context: Context, kind: FixKind): Boolean = when (switches[kind]?.table) {
        Table.SYSTEM -> canWriteSystem(context)
        Table.SECURE, Table.GLOBAL -> canWriteSecure(context)
        null -> false
    }

    /** Applies the fix and returns the previous value for [restore], or null if it didn't work. */
    fun apply(context: Context, kind: FixKind): Int? {
        val switch = switches[kind] ?: return null
        val previous = read(context, switch) ?: return null
        return if (write(context, switch, switch.better)) previous else null
    }

    fun restore(context: Context, kind: FixKind, previous: Int): Boolean =
        switches[kind]?.let { write(context, it, previous) } == true

    private fun read(context: Context, s: Switch): Int? = runCatching {
        val r = context.contentResolver
        when (s.table) {
            Table.SYSTEM -> Settings.System.getInt(r, s.key)
            Table.SECURE -> Settings.Secure.getInt(r, s.key)
            Table.GLOBAL -> Settings.Global.getInt(r, s.key)
        }
    }.getOrNull()

    private fun write(context: Context, s: Switch, value: Int): Boolean = runCatching {
        val r = context.contentResolver
        when (s.table) {
            Table.SYSTEM -> Settings.System.putInt(r, s.key, value)
            Table.SECURE -> Settings.Secure.putInt(r, s.key, value)
            Table.GLOBAL -> Settings.Global.putInt(r, s.key, value)
        }
        // Some phones accept the write and ignore it.
        read(context, s) == value
    }.getOrDefault(false)
}
