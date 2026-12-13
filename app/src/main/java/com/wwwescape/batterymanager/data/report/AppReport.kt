package com.wwwescape.batterymanager.data.report

import com.wwwescape.batterymanager.data.detailed.DetailedStats
import com.wwwescape.batterymanager.data.detailed.UidStats
import com.wwwescape.batterymanager.data.history.DrainSummary
import com.wwwescape.batterymanager.data.usage.DataUse
import com.wwwescape.batterymanager.data.usage.Timeline

/** Everything known about one app over a range. */
data class AppReport(
    val packageName: String,
    val label: String,
    val uid: Int,
    /** Part of Android itself (or pre-installed). */
    val system: Boolean,
    /** Has an icon in the launcher, so a person knows it and can open it. */
    val launchable: Boolean,
    /** Time in front with the screen on. */
    val foregroundMillis: Long = 0,
    /** Time running a foreground service (music, navigation, tracking, a permanent notification). */
    val serviceMillis: Long = 0,
    val data: DataUse = DataUse(),
    /** Allowed to read the location even when it isn't open. */
    val locationAlways: Boolean = false,
    /** Excluded from battery optimisation ("Unrestricted"). */
    val unrestricted: Boolean = false,
    val lastUsed: Long? = null,
    /** Percent of a full battery used in the range. From Android's accounting in Detailed mode,
     * otherwise estimated from the time in front. Null: not known yet. */
    val batteryPct: Double? = null,
    /** Only in Detailed mode. Always covers "since last charge", whatever the range. */
    val detail: UidStats? = null,
    /** Days on battery that [detail] covers. */
    val detailDays: Double = 1.0,
) {
    /** How busy the app is while it isn't in front; used for ordering and "why" notes. */
    fun backgroundScore(days: Double): Double {
        val d = days.coerceAtLeast(0.1)
        val dd = detailDays.coerceAtLeast(0.1)
        return data.mobileBackground / MB / 50 / d +
            data.wifiBackground / MB / 400 / d +
            serviceMillis / HOUR / 6 / d +
            (detail?.let { (it.backgroundWakeMillis + it.gpsBackgroundMillis) / HOUR * 2 / dd + it.bleScanBackgroundMillis / HOUR / 2 / dd } ?: 0.0) +
            (if (locationAlways) 0.3 else 0.0) +
            (if (unrestricted) 0.2 else 0.0)
    }

    companion object {
        const val MB = 1_048_576.0
        const val HOUR = 3_600_000.0
    }
}

enum class Range(val millis: Long) {
    /** Only offered in Detailed mode: the period Android's own accounting covers. */
    SINCE_CHARGE(0),
    DAY(24L * 60 * 60 * 1000),
    THREE_DAYS(3L * 24 * 60 * 60 * 1000),
    WEEK(7L * 24 * 60 * 60 * 1000),
}

/** One range, fully worked out. */
data class RangeReport(
    val range: Range,
    val start: Long,
    val end: Long,
    val apps: List<AppReport>,
    val drain: DrainSummary?,
    val timeline: Timeline?,
    /** Android's own accounting, in Detailed mode. Covers "since last charge" in every range. */
    val detailed: DetailedStats?,
) {
    val sinceCharge: Boolean get() = range == Range.SINCE_CHARGE && detailed != null
    val days: Double get() = ((end - start) / 86_400_000.0).coerceAtLeast(0.05)
}
