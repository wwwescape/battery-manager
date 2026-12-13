package com.wwwescape.batterymanager.data.usage

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.os.PowerManager
import android.os.Process

/** Bytes one app moved, split by where they went. "Background" is while it wasn't in front. */
data class DataUse(
    val mobile: Long = 0,
    val wifi: Long = 0,
    val mobileBackground: Long = 0,
    val wifiBackground: Long = 0,
) {
    val background: Long get() = mobileBackground + wifiBackground
    val total: Long get() = mobile + wifi
}

/** Reads what Android shares with apps that have Usage access: events, last use and data use. */
object UsageReader {

    private const val DAY = 24L * 60 * 60 * 1000

    // Not public constants, but present in the event stream. A service that has been running for
    // days only shows up through these daily markers.
    private const val CONTINUING_FOREGROUND_SERVICE = 21
    private const val ROLLOVER_FOREGROUND_SERVICE = 22

    fun hasAccess(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java) ?: return false
        @Suppress("DEPRECATION")
        val mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /**
     * The timeline between [start] and [end]. Events are read from [lookback] earlier, so anything
     * already running at [start] is known.
     */
    fun timeline(context: Context, start: Long, end: Long, lookback: Long = DAY): Timeline? {
        if (!hasAccess(context)) return null
        val manager = context.getSystemService(UsageStatsManager::class.java) ?: return null
        val events = runCatching { manager.queryEvents(start - lookback, end) }.getOrNull() ?: return null
        val list = ArrayList<UsageEvent>()
        val event = UsageEvents.Event()
        while (events.getNextEvent(event)) {
            val kind = when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> EventKind.RESUMED
                UsageEvents.Event.ACTIVITY_PAUSED -> EventKind.PAUSED
                UsageEvents.Event.ACTIVITY_STOPPED -> EventKind.STOPPED
                UsageEvents.Event.SCREEN_INTERACTIVE -> EventKind.SCREEN_ON
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> EventKind.SCREEN_OFF
                UsageEvents.Event.FOREGROUND_SERVICE_START, CONTINUING_FOREGROUND_SERVICE -> EventKind.SERVICE_START
                UsageEvents.Event.FOREGROUND_SERVICE_STOP, ROLLOVER_FOREGROUND_SERVICE -> EventKind.SERVICE_STOP
                UsageEvents.Event.DEVICE_SHUTDOWN -> EventKind.SHUTDOWN
                else -> continue
            }
            list += UsageEvent(event.timeStamp, kind, event.packageName.orEmpty(), event.className.orEmpty())
        }
        val screenOn = context.getSystemService(PowerManager::class.java)?.isInteractive == true
        return Timeline.build(list, start - lookback, end, screenOn).clip(start, end)
    }

    /** When each app was last opened, over the last 60 days. */
    fun lastUsed(context: Context, now: Long): Map<String, Long> {
        if (!hasAccess(context)) return emptyMap()
        val manager = context.getSystemService(UsageStatsManager::class.java) ?: return emptyMap()
        return runCatching { manager.queryAndAggregateUsageStats(now - 60 * DAY, now) }
            .getOrNull().orEmpty()
            .mapValues { (_, stats) ->
                // lastTimeVisible also counts apps shown without being tapped (split screen).
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) maxOf(stats.lastTimeUsed, stats.lastTimeVisible) else stats.lastTimeUsed
            }
    }

    /** Data use per uid. Android records it in two-hour blocks, so short ranges are approximate. */
    fun dataUse(context: Context, start: Long, end: Long): Map<Int, DataUse> {
        if (!hasAccess(context)) return emptyMap()
        val manager = context.getSystemService(NetworkStatsManager::class.java) ?: return emptyMap()
        val out = HashMap<Int, DataUse>()
        @Suppress("DEPRECATION")
        for (type in listOf(ConnectivityManager.TYPE_MOBILE, ConnectivityManager.TYPE_WIFI)) {
            val mobile = type == ConnectivityManager.TYPE_MOBILE
            runCatching {
                manager.querySummary(type, null, start, end)?.use { stats ->
                    val bucket = NetworkStats.Bucket()
                    while (stats.hasNextBucket()) {
                        stats.getNextBucket(bucket)
                        val bytes = bucket.rxBytes + bucket.txBytes
                        val background = if (bucket.state == NetworkStats.Bucket.STATE_FOREGROUND) 0L else bytes
                        val old = out[bucket.uid] ?: DataUse()
                        out[bucket.uid] = if (mobile) {
                            old.copy(mobile = old.mobile + bytes, mobileBackground = old.mobileBackground + background)
                        } else {
                            old.copy(wifi = old.wifi + bytes, wifiBackground = old.wifiBackground + background)
                        }
                    }
                }
            }
        }
        return out
    }
}
