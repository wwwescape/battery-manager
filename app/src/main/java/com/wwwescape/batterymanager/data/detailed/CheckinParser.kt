package com.wwwescape.batterymanager.data.detailed

/** What Android's own battery accounting says about one app (by uid), since the last longer charge. */
data class UidStats(
    val uid: Int,
    val packages: List<String> = emptyList(),
    val mah: Double = 0.0,
    /** Keeping the processor awake while in the background. */
    val backgroundWakeMillis: Long = 0,
    /** The name of the wake lock held longest in the background. */
    val topWakeLock: String? = null,
    val topWakeLockMillis: Long = 0,
    val gpsMillis: Long = 0,
    val gpsBackgroundMillis: Long = 0,
    val bleScanMillis: Long = 0,
    val bleScanBackgroundMillis: Long = 0,
    /** Alarms that woke the phone from sleep. */
    val wakeups: Int = 0,
    val cpuMillis: Long = 0,
    val mobileRadioMillis: Long = 0,
)

data class DetailedStats(
    /** When this accounting began: the last longer charge. */
    val startedAt: Long,
    /** Time on battery since then. */
    val onBatteryMillis: Long,
    val screenOffMillis: Long,
    val capacityMah: Double,
    /** What Android has learned a full charge holds, as the battery ages. Null: not learned yet. */
    val learnedMah: Double?,
    /** What the battery actually lost. */
    val drainedMah: Double,
    /** Battery levels lost with the screen on and off. */
    val screenOnPct: Double,
    val screenOffPct: Double,
    /** mAh per hardware part, by Android's label ("scrn", "cell", "gnss"…). */
    val components: Map<String, Double>,
    val uids: List<UidStats>,
    /** Share of the time with no or poor mobile signal, 0–1. Null when not reported. */
    val poorSignalShare: Double?,
) {
    /** Android starts again at each longer charge. Until some time has passed on battery, the
     * figures say nothing about a normal day and mustn't replace the app's own measurements. */
    val enough: Boolean get() = onBatteryMillis >= ENOUGH_MILLIS

    companion object {
        const val ENOUGH_MILLIS = 60L * 60 * 1000
    }
}

/**
 * Reads `dumpsys batterystats -c`, the compact, comma-separated form of Android's battery
 * accounting. The format is written by `BatteryStats.dumpCheckinLocked`; unknown lines are skipped,
 * so newer Android versions that add lines stay readable.
 */
object CheckinParser {

    private const val GPS_SENSOR = "-10000"
    private const val PER_USER_RANGE = 100_000

    fun parse(lines: Sequence<String>): DetailedStats? {
        val packages = HashMap<Int, MutableList<String>>()
        val uids = LinkedHashMap<Int, UidStats>()
        val components = LinkedHashMap<String, Double>()
        var startedAt = 0L
        var onBattery = 0L
        var onPct = 0.0
        var offPct = 0.0
        var screenOff = 0L
        var capacity = 0.0
        var learned = 0.0
        var drained = 0.0
        var computed = 0.0
        var poorSignal: Double? = null

        fun edit(uid: Int, change: (UidStats) -> UidStats) {
            uids[uid] = change(uids[uid] ?: UidStats(uid))
        }

        for (line in lines) {
            // History lines ("9,h,…") can run to megabytes; nothing here needs them.
            if (line.startsWith("9,h")) continue
            val f = line.split(',')
            if (f.size < 5 || f[0] != "9") continue
            val uid = f[1].toIntOrNull() ?: continue
            if (f[2] == "i") {
                if (f[3] == "uid" && f.size >= 6) {
                    f[4].toIntOrNull()?.let { packages.getOrPut(it) { ArrayList() } += f[5] }
                }
                continue
            }
            if (f[2] != "l") continue
            when (f[3]) {
                "bt" -> {
                    onBattery = f.long(5)
                    startedAt = f.long(9)
                    screenOff = f.long(10)
                    capacity = f.double(12)
                    // Reported in µAh, unlike the estimate before it.
                    learned = f.double(14) / 1000
                }
                "dc" -> {
                    onPct = f.double(6)
                    offPct = f.double(7)
                    drained = f.double(8)
                }
                "pws" -> {
                    if (f.double(4) > 0) capacity = f.double(4)
                    computed = f.double(5)
                }
                "sgt" -> {
                    val times = f.drop(4).mapNotNull { it.toLongOrNull() }
                    val total = times.sum()
                    if (total > 0 && times.size >= 2) poorSignal = (times[0] + times[1]).toDouble() / total
                }
                "pwi" -> if (f[4] == "uid") {
                    edit(uid) { it.copy(mah = f.double(5)) }
                } else if (uid == 0) {
                    components[f[4]] = f.double(5)
                }
                "awl" -> edit(uid) { it.copy(backgroundWakeMillis = f.long(5)) }
                "wl" -> {
                    // name, then groups of: time, kind, count, current, max, total
                    val at = f.indexOf("bp")
                    val millis = if (at > 4) f.long(at + 4) else 0L
                    if (millis > 0) edit(uid) {
                        if (millis > it.topWakeLockMillis) it.copy(topWakeLock = f[4], topWakeLockMillis = millis) else it
                    }
                }
                "sr" -> if (f[4] == GPS_SENSOR) {
                    edit(uid) { it.copy(gpsMillis = f.long(8), gpsBackgroundMillis = f.long(9)) }
                }
                "blem" -> edit(uid) { it.copy(bleScanMillis = f.long(7), bleScanBackgroundMillis = f.long(8)) }
                "wua" -> edit(uid) { it.copy(wakeups = it.wakeups + f.long(5).toInt()) }
                "cpu" -> edit(uid) { it.copy(cpuMillis = f.long(4) + f.long(5)) }
                "nt" -> edit(uid) { it.copy(mobileRadioMillis = f.long(12) / 1000) }
            }
        }
        if (uids.isEmpty() || (capacity <= 0 && computed <= 0)) return null
        return DetailedStats(
            startedAt = startedAt,
            onBatteryMillis = onBattery,
            screenOffMillis = screenOff,
            capacityMah = capacity,
            learnedMah = learned.takeIf { it > 0 },
            drainedMah = if (drained > 0) drained else computed,
            screenOnPct = onPct,
            screenOffPct = offPct,
            components = components.filterValues { it > 0 },
            uids = uids.values.map { it.copy(packages = packages[it.uid % PER_USER_RANGE].orEmpty()) },
            poorSignalShare = poorSignal,
        )
    }

    private fun List<String>.long(i: Int): Long = getOrNull(i)?.toDoubleOrNull()?.toLong() ?: 0L
    private fun List<String>.double(i: Int): Double = getOrNull(i)?.toDoubleOrNull() ?: 0.0
}
