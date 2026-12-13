package com.wwwescape.batterymanager.data.detailed

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager

/**
 * Detailed mode: Android's own battery accounting, the same numbers behind Settings → Battery.
 * Android keeps it from ordinary apps, but the owner of the phone can allow it once from a
 * computer (see [grantCommands]). It is read-only and needs no root.
 */
object DetailedSource {

    /** The one-time commands, for a computer with adb. */
    fun grantCommands(packageName: String): List<String> = listOf(
        "adb shell pm grant $packageName android.permission.DUMP",
        "adb shell pm grant $packageName android.permission.BATTERY_STATS",
        // The Usage access switch isn't enough: Android checks for the permission itself as well.
        "adb shell pm grant $packageName android.permission.PACKAGE_USAGE_STATS",
        // Android lists the apps of all users while writing the report.
        "adb shell pm grant $packageName $ACROSS_USERS",
        // Optional: lets the Fix buttons change phone-wide battery settings directly.
        "adb shell pm grant $packageName android.permission.WRITE_SECURE_SETTINGS",
    )

    fun isGranted(context: Context): Boolean = listOf(
        Manifest.permission.DUMP,
        Manifest.permission.BATTERY_STATS,
        Manifest.permission.PACKAGE_USAGE_STATS,
        ACROSS_USERS,
    ).all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    /**
     * Takes a second or two. The report starts with the battery history, which can be over 99% of
     * it (13 MB on a Pixel) and isn't needed, so grep drops it before it reaches the app.
     */
    fun read(context: Context): DetailedResult {
        if (!isGranted(context)) return DetailedResult.Off
        return runCatching {
            // "-t 20": dumpsys gives up by itself, so this can't hang for good.
            val process = ProcessBuilder("/system/bin/sh", "-c", "/system/bin/dumpsys -t 20 batterystats -c --charged 2>&1 | grep -v '^9,h'")
                .redirectErrorStream(true)
                .start()
            process.outputStream.close()
            var message: String? = null
            try {
                val stats = process.inputStream.bufferedReader().useLines { lines ->
                    // Anything that isn't data is Android explaining why there is none.
                    CheckinParser.parse(lines.onEach { if (message == null && it.isNotBlank() && !it.startsWith("9,")) message = it.trim() })
                }
                if (stats != null) DetailedResult.Ready(stats) else DetailedResult.Failed(message.orEmpty().take(MAX_MESSAGE))
            } finally {
                process.destroy()
            }
        }.getOrElse { DetailedResult.Failed(it.message.orEmpty().take(MAX_MESSAGE)) }
    }

    private const val MAX_MESSAGE = 200

    /** Not in the public SDK. */
    private const val ACROSS_USERS = "android.permission.INTERACT_ACROSS_USERS"
}

sealed interface DetailedResult {
    /** The permissions haven't been granted. */
    data object Off : DetailedResult

    /** Granted, but nothing usable came back. [message] is what Android said, if anything. */
    data class Failed(val message: String) : DetailedResult

    data class Ready(val stats: DetailedStats) : DetailedResult
}
