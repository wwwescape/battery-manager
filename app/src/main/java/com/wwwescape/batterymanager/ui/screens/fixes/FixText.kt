package com.wwwescape.batterymanager.ui.screens.fixes

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.wwwescape.batterymanager.R
import com.wwwescape.batterymanager.data.fixes.Fix
import com.wwwescape.batterymanager.data.fixes.FixKind
import com.wwwescape.batterymanager.data.fixes.Profile
import com.wwwescape.batterymanager.data.fixes.Saving
import com.wwwescape.batterymanager.data.fixes.Savings
import com.wwwescape.batterymanager.util.Access
import com.wwwescape.batterymanager.util.Format
import kotlin.math.roundToInt

/** The words for each piece of advice: what to do, the evidence, how, and what it costs you. */
object FixText {

    fun title(context: Context, kind: FixKind, label: String?): String = when (kind) {
        FixKind.UNUSED -> context.getString(R.string.fix_unused, label)
        FixKind.BACKGROUND_DATA -> context.getString(R.string.fix_data, label)
        FixKind.LOCATION_ALWAYS -> context.getString(R.string.fix_location, label)
        FixKind.LONG_SERVICE -> context.getString(R.string.fix_service, label)
        FixKind.UNRESTRICTED -> context.getString(R.string.fix_unrestricted, label)
        FixKind.KEEPS_AWAKE -> context.getString(R.string.fix_awake, label)
        FixKind.WAKES_OFTEN -> context.getString(R.string.fix_wakes, label)
        FixKind.BLUETOOTH_SCANS -> context.getString(R.string.fix_ble, label)
        FixKind.HEAVY_USE -> context.getString(R.string.fix_heavy, label)
        FixKind.IDLE_DRAIN -> context.getString(R.string.fix_idle)
        FixKind.WEAK_SIGNAL -> context.getString(R.string.fix_signal)
        FixKind.ADAPTIVE_BATTERY_OFF -> context.getString(R.string.fix_adaptive)
        FixKind.ALWAYS_ON_DISPLAY -> context.getString(R.string.fix_aod)
        FixKind.BRIGHTNESS -> context.getString(R.string.fix_brightness)
        FixKind.SCREEN_TIMEOUT -> context.getString(R.string.fix_timeout)
        FixKind.BLUETOOTH_SCANNING -> context.getString(R.string.fix_ble_scanning)
        FixKind.WIFI_SCANNING -> context.getString(R.string.fix_wifi_scanning)
    }

    fun why(context: Context, fix: Fix): String {
        val number = fix.value.roundToInt()
        return when (fix.kind) {
            FixKind.UNUSED ->
                if (fix.value < 0) context.getString(R.string.why_unused_never) else context.getString(R.string.why_unused, number)
            FixKind.BACKGROUND_DATA -> context.getString(R.string.why_data, Format.bytes((fix.value * 1_048_576).toLong()))
            FixKind.LOCATION_ALWAYS ->
                if (fix.value >= 1) context.getString(R.string.why_location_used, minutes(context, fix.value))
                else context.getString(R.string.why_location)
            FixKind.LONG_SERVICE -> context.getString(R.string.why_service, minutes(context, fix.value * 60))
            FixKind.UNRESTRICTED -> context.getString(R.string.why_unrestricted)
            FixKind.KEEPS_AWAKE -> context.getString(R.string.why_awake, minutes(context, fix.value))
            FixKind.WAKES_OFTEN -> context.getString(R.string.why_wakes, number)
            FixKind.BLUETOOTH_SCANS -> context.getString(R.string.why_ble, minutes(context, fix.value))
            FixKind.HEAVY_USE -> context.getString(R.string.why_heavy, Format.pct(fix.value))
            FixKind.IDLE_DRAIN -> context.getString(R.string.why_idle, Format.pct(fix.value))
            FixKind.WEAK_SIGNAL -> context.getString(R.string.why_signal, number)
            FixKind.ADAPTIVE_BATTERY_OFF -> context.getString(R.string.why_adaptive)
            FixKind.ALWAYS_ON_DISPLAY -> context.getString(R.string.why_aod)
            FixKind.BRIGHTNESS -> context.getString(R.string.why_brightness, number)
            FixKind.SCREEN_TIMEOUT -> context.getString(R.string.why_timeout, minutes(context, fix.value))
            FixKind.BLUETOOTH_SCANNING -> context.getString(R.string.why_ble_scanning)
            FixKind.WIFI_SCANNING -> context.getString(R.string.why_wifi_scanning)
        }
    }

    /** What to press on the page the button opens. */
    fun how(context: Context, kind: FixKind): String = context.getString(
        when (kind) {
            FixKind.UNUSED -> R.string.how_unused
            FixKind.BACKGROUND_DATA -> R.string.how_data
            FixKind.LOCATION_ALWAYS -> R.string.how_location
            FixKind.LONG_SERVICE -> R.string.how_service
            FixKind.UNRESTRICTED -> R.string.how_unrestricted
            FixKind.KEEPS_AWAKE, FixKind.WAKES_OFTEN -> R.string.how_restrict
            FixKind.BLUETOOTH_SCANS -> R.string.how_ble
            FixKind.HEAVY_USE -> R.string.how_heavy
            FixKind.IDLE_DRAIN -> R.string.how_idle
            FixKind.WEAK_SIGNAL -> R.string.how_signal
            FixKind.ADAPTIVE_BATTERY_OFF -> R.string.how_adaptive
            FixKind.ALWAYS_ON_DISPLAY -> R.string.how_aod
            FixKind.BRIGHTNESS -> R.string.how_brightness
            FixKind.SCREEN_TIMEOUT -> R.string.how_timeout
            FixKind.BLUETOOTH_SCANNING, FixKind.WIFI_SCANNING -> R.string.how_scanning
        },
    )

    /** What you give up. Every change has a price, and it's only a choice when you know it. */
    fun tradeOff(context: Context, kind: FixKind): String = context.getString(
        when (kind) {
            FixKind.UNUSED -> R.string.cost_unused
            FixKind.BACKGROUND_DATA -> R.string.cost_data
            FixKind.LOCATION_ALWAYS -> R.string.cost_location
            FixKind.LONG_SERVICE -> R.string.cost_service
            FixKind.UNRESTRICTED, FixKind.KEEPS_AWAKE, FixKind.WAKES_OFTEN -> R.string.cost_restrict
            FixKind.BLUETOOTH_SCANS -> R.string.cost_ble
            FixKind.HEAVY_USE -> R.string.cost_heavy
            FixKind.IDLE_DRAIN -> R.string.cost_idle
            FixKind.WEAK_SIGNAL -> R.string.cost_signal
            FixKind.ADAPTIVE_BATTERY_OFF -> R.string.cost_adaptive
            FixKind.ALWAYS_ON_DISPLAY -> R.string.cost_aod
            FixKind.BRIGHTNESS -> R.string.cost_brightness
            FixKind.SCREEN_TIMEOUT -> R.string.cost_timeout
            FixKind.BLUETOOTH_SCANNING, FixKind.WIFI_SCANNING -> R.string.cost_scanning
        },
    )

    /** "≈ 3.2% a day · about 45 min more per charge". */
    fun saving(context: Context, saving: Saving, profile: Profile): String {
        if (saving.pctPerDay < 0.1) return context.getString(R.string.saving_small)
        val pct = Format.pct(saving.pctPerDay)
        val base = context.getString(if (saving.measured) R.string.saving_measured else R.string.saving_typical, pct)
        val extra = Savings.extraMillis(saving.pctPerDay, profile)?.takeIf { it >= 5 * 60_000 } ?: return base
        return context.getString(R.string.saving_with_time, base, Format.duration(context, extra))
    }

    fun openLabel(context: Context, kind: FixKind): String = context.getString(
        when (kind) {
            FixKind.UNUSED -> R.string.open_uninstall
            FixKind.IDLE_DRAIN -> R.string.open_apps
            else -> R.string.open_setting
        },
    )

    /** Opens the page where [fix] is done. [FixKind.IDLE_DRAIN] is answered inside the app instead. */
    fun open(context: Context, fix: Fix) {
        val pkg = fix.packageName
        when (fix.kind) {
            FixKind.UNUSED -> pkg?.let { uninstall(context, it) }
            FixKind.BACKGROUND_DATA -> pkg?.let { Access.openAppData(context, it) }
            FixKind.LOCATION_ALWAYS, FixKind.BLUETOOTH_SCANS -> pkg?.let { Access.openAppInfo(context, it) }
            FixKind.LONG_SERVICE, FixKind.UNRESTRICTED, FixKind.KEEPS_AWAKE, FixKind.WAKES_OFTEN, FixKind.HEAVY_USE ->
                pkg?.let { Access.openAppBattery(context, it) }
            FixKind.IDLE_DRAIN -> Unit
            FixKind.WEAK_SIGNAL -> Access.openNetwork(context)
            FixKind.ADAPTIVE_BATTERY_OFF -> Access.openBattery(context)
            FixKind.ALWAYS_ON_DISPLAY, FixKind.BRIGHTNESS, FixKind.SCREEN_TIMEOUT -> Access.openDisplay(context)
            FixKind.BLUETOOTH_SCANNING, FixKind.WIFI_SCANNING -> Access.openLocation(context)
        }
    }

    /** Android asks for confirmation itself before anything is removed. */
    private fun uninstall(context: Context, packageName: String) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_DELETE, Uri.fromParts("package", packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { Access.openAppInfo(context, packageName) }
    }

    private fun minutes(context: Context, minutes: Double) = Format.duration(context, (minutes * 60_000).toLong())
}
