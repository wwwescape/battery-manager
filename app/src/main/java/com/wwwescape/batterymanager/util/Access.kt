package com.wwwescape.batterymanager.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/**
 * Shortcuts into Android's own settings. Android doesn't let one app change another, so
 * everything about an app is changed on the exact page this opens.
 */
object Access {

    // Not a public constant; opens an app's battery page (Optimized / Restricted) directly.
    private const val APP_BATTERY_USAGE = "android.settings.VIEW_ADVANCED_POWER_USAGE_DETAIL"

    fun openUsageAccess(context: Context) = launchFirst(
        context,
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, packageUri(context.packageName)),
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
    )

    /** App info: permissions, battery, data, force stop and uninstall all start here. */
    fun openAppInfo(context: Context, packageName: String = context.packageName) = launchFirst(context, appInfo(packageName))

    fun openAppBattery(context: Context, packageName: String) =
        launchFirst(context, Intent(APP_BATTERY_USAGE, packageUri(packageName)), appInfo(packageName))

    fun openAppData(context: Context, packageName: String) = launchFirst(
        context,
        Intent(Settings.ACTION_IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS, packageUri(packageName)),
        appInfo(packageName),
    )

    fun openAppNotificationSettings(context: Context) = launchFirst(
        context,
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
        appInfo(context.packageName),
    )

    /** "Modify system settings": lets the app set the screen timeout and adaptive brightness. */
    fun openWriteSettings(context: Context) = launchFirst(
        context,
        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, packageUri(context.packageName)),
        appInfo(context.packageName),
    )

    fun openLocation(context: Context) = launchFirst(context, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS), settings())
    fun openDisplay(context: Context) = launchFirst(context, Intent(Settings.ACTION_DISPLAY_SETTINGS), settings())
    fun openBluetooth(context: Context) = launchFirst(context, Intent(Settings.ACTION_BLUETOOTH_SETTINGS), settings())
    fun openNetwork(context: Context) = launchFirst(context, Intent(Settings.ACTION_WIRELESS_SETTINGS), settings())
    fun openBattery(context: Context) = launchFirst(context, Intent(Intent.ACTION_POWER_USAGE_SUMMARY), settings())
    fun openBatterySaver(context: Context) =
        launchFirst(context, Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS), Intent(Intent.ACTION_POWER_USAGE_SUMMARY), settings())

    private fun settings() = Intent(Settings.ACTION_SETTINGS)
    private fun packageUri(packageName: String): Uri = Uri.fromParts("package", packageName, null)
    private fun appInfo(packageName: String) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri(packageName))

    private fun launchFirst(context: Context, vararg intents: Intent): Boolean {
        for (intent in intents) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: ActivityNotFoundException) {
                // Try the next one.
            } catch (_: SecurityException) {
            }
        }
        return false
    }
}
