package com.wwwescape.batterymanager.data.fixes

import com.wwwescape.batterymanager.data.report.AppReport
import com.wwwescape.batterymanager.data.report.DeviceState
import com.wwwescape.batterymanager.data.report.RangeReport

enum class Impact { HIGH, MEDIUM, LOW }

/**
 * Something the user can change. [setting]: it's a switch whose state can be read, so the app sees
 * for itself when it has been changed. [screenOff]: whether the change should show in the
 * screen-off drain (background work) or in the screen-on drain.
 */
enum class FixKind(val setting: Boolean, val screenOff: Boolean) {
    // Per app
    UNUSED(false, true),
    BACKGROUND_DATA(false, true),
    LOCATION_ALWAYS(true, true),
    LONG_SERVICE(false, true),
    UNRESTRICTED(true, true),
    KEEPS_AWAKE(false, true),
    WAKES_OFTEN(false, true),
    BLUETOOTH_SCANS(false, true),
    HEAVY_USE(false, false),

    // The whole phone
    IDLE_DRAIN(false, true),
    WEAK_SIGNAL(false, true),
    ADAPTIVE_BATTERY_OFF(true, true),
    ALWAYS_ON_DISPLAY(true, true),
    BRIGHTNESS(true, false),
    SCREEN_TIMEOUT(true, false),
    BLUETOOTH_SCANNING(true, true),
    WIFI_SCANNING(true, true),
}

/**
 * What a change is worth, in percent of a full battery a day. [measured]: worked out from what was
 * seen on this phone; otherwise a typical figure, because Android doesn't say how much it costs here.
 */
data class Saving(val pctPerDay: Double, val measured: Boolean)

data class Fix(
    val kind: FixKind,
    val packageName: String? = null,
    val label: String? = null,
    val saving: Saving,
    /** The number the advice is based on; its meaning depends on [kind] (see FixText). */
    val value: Double = 0.0,
    /** How many more pieces of advice there are for the same app, shown on its own page. */
    val more: Int = 0,
) {
    val key: String get() = key(kind, packageName)
    val impact: Impact
        get() = when {
            saving.pctPerDay >= 3 -> Impact.HIGH
            saving.pctPerDay >= 1 -> Impact.MEDIUM
            else -> Impact.LOW
        }

    companion object {
        fun key(kind: FixKind, packageName: String?) = "${kind.name}:${packageName.orEmpty()}"

        fun parseKey(key: String): Pair<FixKind, String?>? {
            val kind = runCatching { FixKind.valueOf(key.substringBefore(':')) }.getOrNull() ?: return null
            return kind to key.substringAfter(':').ifEmpty { null }
        }
    }
}

/** How this phone uses its battery, for turning mA and minutes into percent a day. */
data class Profile(
    val capacityMah: Double = 4500.0,
    /** Percent per hour; null until measured. */
    val perHour: Double? = null,
    val onPerHour: Double? = null,
    val offPerHour: Double? = null,
    val onHoursPerDay: Double = 4.0,
    val screenOnsPerDay: Double = 60.0,
) {
    val offHoursPerDay: Double get() = (24 - onHoursPerDay).coerceAtLeast(0.0)
    val usePerDay: Double? get() = perHour?.let { it * 24 }

    companion object {
        fun of(report: RangeReport, capacityMah: Double?): Profile {
            val default = Profile()
            val timeline = report.timeline
            val onHours = timeline?.screenOn?.sumOf { it.millis }?.let { it / AppReport.HOUR / report.days }
            return Profile(
                capacityMah = capacityMah?.takeIf { it > 500 } ?: default.capacityMah,
                perHour = report.drain?.perHour,
                onPerHour = report.drain?.onPerHour,
                offPerHour = report.drain?.offPerHour,
                onHoursPerDay = onHours?.coerceIn(0.1, 24.0) ?: default.onHoursPerDay,
                screenOnsPerDay = timeline?.screenOn?.size?.let { it / report.days } ?: default.screenOnsPerDay,
            )
        }
    }
}

/**
 * Estimates what each change saves. Times and amounts come from this phone; what a minute of GPS or
 * a megabyte costs is a typical figure for current phones, deliberately on the low side. In
 * Detailed mode an app's savings can never exceed what Android says the app used.
 */
object Savings {

    private const val AWAKE_MA = 30.0
    private const val GPS_MA = 45.0
    private const val BLE_SCAN_MA = 8.0
    private const val SERVICE_MA = 1.5
    private const val ALWAYS_ON_DISPLAY_MA = 10.0
    private const val MAH_PER_WAKEUP = 0.02

    /** Background data comes in small bursts, and each one keeps the radio on for seconds. */
    private const val MAH_PER_MOBILE_MB = 0.8
    private const val MAH_PER_WIFI_MB = 0.1
    private const val MAX_MOBILE_DATA_MAH = 300.0
    private const val MAX_WIFI_DATA_MAH = 100.0

    /** Screen-off drain of a healthy phone with everything on that nobody should expect to beat. */
    private const val BEST_IDLE = 0.4
    private const val GOOD_IDLE = 0.8
    private const val TYPICAL_ON = 10.0
    private const val TYPICAL_OFF = 1.0

    /** One app's background work, in mAh a day. */
    data class Background(
        val data: Double,
        val awake: Double,
        val gps: Double,
        val ble: Double,
        val wakeups: Double,
        val service: Double,
    ) {
        val total: Double get() = data + awake + gps + ble + wakeups + service

        fun capped(max: Double): Background {
            if (total <= max || total <= 0) return this
            val f = max / total
            return Background(data * f, awake * f, gps * f, ble * f, wakeups * f, service * f)
        }
    }

    fun background(app: AppReport, days: Double): Background {
        val d = days.coerceAtLeast(0.25)
        val dd = app.detailDays.coerceAtLeast(0.25)
        val detail = app.detail
        val data = (app.data.mobileBackground / AppReport.MB / d * MAH_PER_MOBILE_MB).coerceAtMost(MAX_MOBILE_DATA_MAH) +
            (app.data.wifiBackground / AppReport.MB / d * MAH_PER_WIFI_MB).coerceAtMost(MAX_WIFI_DATA_MAH)
        fun hours(millis: Long) = millis / AppReport.HOUR / dd
        val all = Background(
            data = data,
            awake = hours(detail?.backgroundWakeMillis ?: 0) * AWAKE_MA,
            gps = hours(detail?.gpsBackgroundMillis ?: 0) * GPS_MA,
            ble = hours(detail?.bleScanBackgroundMillis ?: 0) * BLE_SCAN_MA,
            wakeups = (detail?.wakeups ?: 0) / dd * MAH_PER_WAKEUP,
            // Without Android's accounting, how awake a service keeps the phone isn't known.
            service = if (detail == null) app.serviceMillis / AppReport.HOUR / d * SERVICE_MA else 0.0,
        )
        return if (detail != null) all.capped(detail.mah / dd) else all
    }

    fun forApp(kind: FixKind, app: AppReport, days: Double, profile: Profile): Saving {
        val b = background(app, days)
        fun pct(mah: Double) = mah / profile.capacityMah * 100
        return when (kind) {
            FixKind.UNUSED -> Saving(pct(b.total), true)
            FixKind.BACKGROUND_DATA -> Saving(pct(b.data), true)
            FixKind.LOCATION_ALWAYS -> if (app.detail != null) Saving(pct(b.gps), true) else Saving(0.8, false)
            FixKind.LONG_SERVICE -> Saving(pct(b.service + b.awake + b.gps), true)
            // "Optimized" delays background work rather than stopping it.
            FixKind.UNRESTRICTED -> Saving(pct((b.data + b.awake + b.wakeups + b.service) * 0.4), true)
            FixKind.KEEPS_AWAKE -> Saving(pct(b.awake), true)
            FixKind.WAKES_OFTEN -> Saving(pct(b.wakeups), true)
            FixKind.BLUETOOTH_SCANS -> Saving(pct(b.ble), true)
            // Using the app a third less.
            FixKind.HEAVY_USE -> Saving((app.batteryPct ?: 0.0) / days.coerceAtLeast(0.25) / 3, true)
            else -> Saving(0.0, false)
        }
    }

    fun forDevice(kind: FixKind, value: Double, profile: Profile): Saving {
        val on = profile.onPerHour ?: TYPICAL_ON
        val off = profile.offPerHour ?: TYPICAL_OFF
        return when (kind) {
            FixKind.IDLE_DRAIN -> Saving((off - GOOD_IDLE).coerceAtLeast(0.0) * profile.offHoursPerDay, true)
            FixKind.WEAK_SIGNAL -> Saving(value * 0.04, false)
            FixKind.ADAPTIVE_BATTERY_OFF -> Saving(off * profile.offHoursPerDay * 0.1, false)
            FixKind.ALWAYS_ON_DISPLAY ->
                Saving(ALWAYS_ON_DISPLAY_MA * profile.offHoursPerDay * 0.7 / profile.capacityMah * 100, false)
            // High fixed brightness against automatic, on an average day.
            FixKind.BRIGHTNESS -> Saving(on * profile.onHoursPerDay * 0.15, profile.onPerHour != null)
            // About one in five times the screen is left to switch itself off.
            FixKind.SCREEN_TIMEOUT -> Saving(
                (profile.screenOnsPerDay * 0.2 * (value - 0.5).coerceIn(0.0, 10.0) / 60 * on).coerceAtMost(6.0),
                profile.onPerHour != null,
            )
            FixKind.BLUETOOTH_SCANNING, FixKind.WIFI_SCANNING -> Saving(0.3, false)
            else -> Saving(0.0, false)
        }
    }

    /**
     * What all of [fixes] together could save. Less than their sum: background work can't save more
     * than the phone loses with the screen off, and nothing saves more than half of all use.
     * Finding the cause of idle drain, and using an app less, aren't counted: the first is the same
     * battery as the app fixes, the second is a choice.
     */
    fun total(fixes: List<Fix>, profile: Profile): Double {
        val counted = fixes.filter { it.kind != FixKind.IDLE_DRAIN && it.kind != FixKind.HEAVY_USE }
        var idle = counted.filter { it.kind.screenOff }.sumOf { it.saving.pctPerDay }
        profile.offPerHour?.let { idle = idle.coerceAtMost((it - BEST_IDLE).coerceAtLeast(0.0) * profile.offHoursPerDay) }
        val sum = idle + counted.filterNot { it.kind.screenOff }.sumOf { it.saving.pctPerDay }
        return profile.usePerDay?.let { sum.coerceAtMost(it / 2) } ?: sum
    }

    /** How much longer a full charge lasts when [pctPerDay] less is used. Null until drain is measured. */
    fun extraMillis(pctPerDay: Double, profile: Profile): Long? {
        val perHour = profile.perHour?.takeIf { it > 0 } ?: return null
        val reduced = perHour - (pctPerDay / 24).coerceAtMost(perHour / 2)
        return ((100 / reduced - 100 / perHour) * AppReport.HOUR).toLong()
    }
}

/**
 * The rules behind "Fixes". Plain thresholds on measured facts: each piece of advice can name the
 * number it came from, and nothing is suggested "just in case".
 */
object FixEngine {

    private const val DAY = 24L * 60 * 60 * 1000
    private const val UNUSED_AFTER = 14 * DAY

    /** Everything that applies to one app, biggest saving first. */
    fun forApp(app: AppReport, days: Double, now: Long, profile: Profile): List<Fix> {
        // Parts of Android without an icon aren't something a person should restrict.
        if (!app.launchable) return emptyList()
        // Right after a charge, "per day" figures from a few minutes would be wild guesses.
        val d = days.coerceAtLeast(0.25)
        val dd = app.detailDays.coerceAtLeast(0.25)
        val out = ArrayList<Fix>()
        fun add(kind: FixKind, value: Double = 0.0) {
            out += Fix(kind, app.packageName, app.label, Savings.forApp(kind, app, days, profile), value)
        }

        val mobileMb = app.data.mobileBackground / AppReport.MB / d
        val wifiMb = app.data.wifiBackground / AppReport.MB / d
        val serviceHours = app.serviceMillis / AppReport.HOUR / d
        val foregroundHours = app.foregroundMillis / AppReport.HOUR / d
        val detail = app.detail
        val gpsMinutes = (detail?.gpsBackgroundMillis ?: 0) / 60_000.0 / dd
        val awakeMinutes = (detail?.backgroundWakeMillis ?: 0) / 60_000.0 / dd
        val bleMinutes = (detail?.bleScanBackgroundMillis ?: 0) / 60_000.0 / dd
        val wakeupsPerDay = (detail?.wakeups ?: 0) / dd

        val idleMillis = app.lastUsed?.let { now - it }
        val unused = idleMillis == null || idleMillis > UNUSED_AFTER
        val busy = mobileMb + wifiMb > 5 || serviceHours > 0.5 || app.locationAlways || app.unrestricted
        if (unused && busy && !app.system) add(FixKind.UNUSED, idleMillis?.let { it.toDouble() / DAY } ?: -1.0)
        if (mobileMb >= 20 || wifiMb >= 200) add(FixKind.BACKGROUND_DATA, mobileMb + wifiMb)
        if (app.locationAlways && !app.system) add(FixKind.LOCATION_ALWAYS, gpsMinutes)
        if (serviceHours >= 4 && app.serviceMillis > app.foregroundMillis * 4) add(FixKind.LONG_SERVICE, serviceHours)
        if (app.unrestricted && !app.system) add(FixKind.UNRESTRICTED)
        if (awakeMinutes >= 30) add(FixKind.KEEPS_AWAKE, awakeMinutes)
        if (wakeupsPerDay >= 150) add(FixKind.WAKES_OFTEN, wakeupsPerDay)
        if (bleMinutes >= 30) add(FixKind.BLUETOOTH_SCANS, bleMinutes)

        val pctPerDay = (app.batteryPct ?: 0.0) / d
        if (pctPerDay >= 10 && foregroundHours >= 0.5) add(FixKind.HEAVY_USE, pctPerDay)
        return out.sortedByDescending { it.saving.pctPerDay }
    }

    fun forDevice(state: DeviceState, report: RangeReport, profile: Profile): List<Fix> {
        val out = ArrayList<Fix>()
        fun add(kind: FixKind, value: Double = 0.0) {
            out += Fix(kind, saving = Savings.forDevice(kind, value, profile), value = value)
        }
        val idle = report.drain?.takeIf { it.offMillis >= 3 * 60 * 60 * 1000 }?.offPerHour
        if (idle != null && idle >= 1.5) add(FixKind.IDLE_DRAIN, idle)
        val poor = report.detailed?.poorSignalShare
        if (poor != null && poor >= 0.3) add(FixKind.WEAK_SIGNAL, poor * 100)
        if (state.adaptiveBattery == false) add(FixKind.ADAPTIVE_BATTERY_OFF)
        if (state.alwaysOnDisplay == true) add(FixKind.ALWAYS_ON_DISPLAY)
        state.manualBrightness?.let { if (it >= 0.6f) add(FixKind.BRIGHTNESS, it * 100.0) }
        state.screenTimeoutMillis?.let { if (it >= 2 * 60 * 1000) add(FixKind.SCREEN_TIMEOUT, it / 60_000.0) }
        if (state.bluetoothScanning == true) add(FixKind.BLUETOOTH_SCANNING)
        if (state.wifiScanning == true) add(FixKind.WIFI_SCANNING)
        return out
    }

    /**
     * The list on the Fixes tab: the best advice per app plus the phone-wide ones, biggest saving
     * first. [needed] apps are ones the user said must keep working in the background; [hidden] is
     * advice already done or dismissed.
     */
    fun rank(
        report: RangeReport,
        state: DeviceState,
        profile: Profile,
        needed: Set<String>,
        hidden: Set<String>,
    ): List<Fix> {
        val apps = report.apps.mapNotNull { app ->
            val fixes = forApp(app, report.days, report.end, profile)
                .filter { it.key !in hidden }
                .filter { app.packageName !in needed || !it.kind.screenOff }
            fixes.firstOrNull()?.copy(more = fixes.size - 1)
        }
        return (apps + forDevice(state, report, profile).filter { it.key !in hidden })
            .sortedByDescending { it.saving.pctPerDay }
    }
}
