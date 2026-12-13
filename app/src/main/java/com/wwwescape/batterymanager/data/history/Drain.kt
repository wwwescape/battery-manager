package com.wwwescape.batterymanager.data.history

import com.wwwescape.batterymanager.data.usage.Timeline
import kotlin.math.abs

private const val HOUR = 3_600_000.0

/** Battery used between two readings, on battery power. [pct] is in percent of a full battery. */
data class DrainInterval(
    val start: Long,
    val end: Long,
    val pct: Double,
    val onMillis: Long,
    val offMillis: Long,
)

/** Percent of battery per hour, with the screen on and off. */
data class DrainRates(val onPerHour: Double, val offPerHour: Double)

data class DrainSummary(
    val onPct: Double,
    val offPct: Double,
    val onMillis: Long,
    val offMillis: Long,
    /** Estimated percent of battery used while each app was in front. */
    val perApp: Map<String, Double>,
) {
    val totalPct: Double get() = onPct + offPct
    val totalMillis: Long get() = onMillis + offMillis
    val onPerHour: Double? get() = if (onMillis >= MIN_RATE_MILLIS) onPct / (onMillis / HOUR) else null
    val offPerHour: Double? get() = if (offMillis >= MIN_RATE_MILLIS) offPct / (offMillis / HOUR) else null
    val perHour: Double? get() = if (totalMillis >= MIN_RATE_MILLIS) totalPct / (totalMillis / HOUR) else null

    private companion object {
        const val MIN_RATE_MILLIS = 20L * 60 * 1000
    }
}

/**
 * Turns battery readings into "how much, how fast, and doing what". Android only tells ordinary
 * apps the battery's level, not who used it, so this combines the level with the screen and app
 * timeline: what the battery lost while an app was in front is that app's share.
 */
object Drain {

    /** Doze can delay a reading for hours; longer gaps may hide a charge, so they're left out. */
    const val MAX_GAP = 8L * 60 * 60 * 1000

    /** Typical ratio of screen-on to screen-off drain, until there's enough data to measure it. */
    private const val DEFAULT_RATIO = 8.0

    fun intervals(samples: List<Sample>): List<DrainInterval> {
        val capacity = capacityUah(samples)
        return samples.zipWithNext().mapNotNull { (a, b) ->
            val gap = b.at - a.at
            if (a.charging || b.charging || gap <= 0 || gap > MAX_GAP) return@mapNotNull null
            if (b.level > a.level || b.screenOnMillis < 0) return@mapNotNull null
            val on = b.screenOnMillis.coerceAtMost(gap)
            DrainInterval(a.at, b.at, lost(a, b, capacity), on, gap - on)
        }
    }

    /** Percent lost between two readings: from the fuel gauge when it agrees with the level. */
    private fun lost(a: Sample, b: Sample, capacity: Double?): Double {
        val byLevel = (a.level - b.level).toDouble()
        if (capacity == null || a.chargeUah == null || b.chargeUah == null) return byLevel
        val byCharge = (a.chargeUah - b.chargeUah) / capacity * 100
        return if (byCharge >= 0 && abs(byCharge - byLevel) <= 2.0) byCharge else byLevel
    }

    /** What the fuel gauge would read at 100%: the median across readings. */
    fun capacityUah(samples: List<Sample>): Double? {
        val estimates = samples.filter { it.level >= 20 && (it.chargeUah ?: 0) > 0 }
            .map { it.chargeUah!! * 100.0 / it.level }
            .sorted()
        if (estimates.size < 3) return null
        return estimates[estimates.size / 2]
    }

    /** Least-squares fit of drain = on × a + off × b over all intervals. */
    fun rates(intervals: List<DrainInterval>): DrainRates {
        var xx = 0.0
        var yy = 0.0
        var xy = 0.0
        var xd = 0.0
        var yd = 0.0
        var on = 0.0
        var off = 0.0
        var total = 0.0
        for (i in intervals) {
            val x = i.onMillis / HOUR
            val y = i.offMillis / HOUR
            xx += x * x; yy += y * y; xy += x * y; xd += x * i.pct; yd += y * i.pct
            on += x; off += y; total += i.pct
        }
        if (on + off <= 0 || total <= 0) return DrainRates(0.0, 0.0)
        val byRatio = (total / (on * DEFAULT_RATIO + off)).let { DrainRates(it * DEFAULT_RATIO, it) }
        val det = xx * yy - xy * xy
        // Too little of one kind, or both always in the same proportion: nothing to solve.
        if (on < 0.5 || off < 0.5 || det < 0.02 * xx * yy) return byRatio
        val a = (xd * yy - yd * xy) / det
        val b = (yd * xx - xd * xy) / det
        return when {
            b < 0 -> DrainRates(xd / xx, 0.0)
            a < b -> (total / (on + off)).let { DrainRates(it, it) }
            else -> DrainRates(a, b)
        }
    }

    /**
     * Splits each interval's loss into screen-on and screen-off by the measured [rates], then shares
     * the screen-on part among the apps that were in front.
     */
    fun summarize(
        intervals: List<DrainInterval>,
        timeline: Timeline?,
        rates: DrainRates = rates(intervals),
    ): DrainSummary {
        var onPct = 0.0
        var offPct = 0.0
        var onMillis = 0L
        var offMillis = 0L
        val perApp = HashMap<String, Double>()
        for (i in intervals) {
            val onWeight = i.onMillis * rates.onPerHour
            val offWeight = i.offMillis * rates.offPerHour
            val weight = onWeight + offWeight
            val onShare = when {
                weight > 0 -> onWeight / weight
                i.onMillis + i.offMillis > 0 -> i.onMillis.toDouble() / (i.onMillis + i.offMillis)
                else -> 0.0
            }
            val lostOn = i.pct * onShare
            onPct += lostOn
            offPct += i.pct - lostOn
            onMillis += i.onMillis
            offMillis += i.offMillis
            if (timeline == null || lostOn <= 0 || i.onMillis <= 0) continue
            val times = timeline.foreground.mapValues { (_, spans) ->
                spans.sumOf { it.clip(i.start, i.end)?.millis ?: 0L }
            }.filterValues { it > 0 }
            // Split screen can put two apps in front at once: never hand out more than was lost.
            val denominator = maxOf(i.onMillis, times.values.sum())
            times.forEach { (pkg, ms) -> perApp.merge(pkg, lostOn * ms / denominator, Double::plus) }
        }
        return DrainSummary(onPct, offPct, onMillis, offMillis, perApp)
    }
}

/** Whether a change helped: drain per hour before and after it. */
data class Comparison(val before: Double, val after: Double, val screenOff: Boolean) {
    /** Negative when the battery now lasts longer. */
    val changePct: Double get() = if (before > 0) (after - before) / before * 100 else 0.0
}

object HelpCheck {
    private const val WINDOW = 7L * 24 * 60 * 60 * 1000
    const val NEEDED_OFF = 6L * 60 * 60 * 1000
    const val NEEDED_ON = 90L * 60 * 1000

    /** Null until enough time has been measured on both sides of [changedAt]. */
    fun compare(samples: List<Sample>, changedAt: Long, screenOff: Boolean): Comparison? {
        val intervals = Drain.intervals(samples)
        val rates = Drain.rates(intervals)
        val before = intervals.filter { it.end <= changedAt && it.start >= changedAt - WINDOW }
        val after = intervals.filter { it.start >= changedAt && it.end <= changedAt + WINDOW }
        // Each side gets its own rates: the point is to see whether they differ.
        val a = Drain.summarize(before, null, measured(before, rates))
        val b = Drain.summarize(after, null, measured(after, rates))
        val needed = if (screenOff) NEEDED_OFF else NEEDED_ON
        val aMillis = if (screenOff) a.offMillis else a.onMillis
        val bMillis = if (screenOff) b.offMillis else b.onMillis
        if (aMillis < needed || bMillis < needed) return null
        return Comparison(
            before = (if (screenOff) a.offPerHour else a.onPerHour) ?: return null,
            after = (if (screenOff) b.offPerHour else b.onPerHour) ?: return null,
            screenOff = screenOff,
        )
    }

    private fun measured(intervals: List<DrainInterval>, fallback: DrainRates): DrainRates =
        Drain.rates(intervals).takeIf { it.onPerHour > 0 } ?: fallback
}
