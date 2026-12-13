package com.wwwescape.batterymanager.data.health

import android.annotation.SuppressLint
import android.content.Context
import android.os.BatteryManager
import com.wwwescape.batterymanager.data.detailed.DetailedStats
import com.wwwescape.batterymanager.data.history.BatteryNow
import com.wwwescape.batterymanager.data.history.Drain
import com.wwwescape.batterymanager.data.history.Sample

enum class CapacitySource {
    /** Android reports the battery's state of health itself. */
    ANDROID,

    /** Android learned it from full charges (Detailed mode). */
    LEARNED,

    /** Worked out here from the fuel gauge, over many readings. */
    MEASURED,
}

/** How the battery is treated, over the last two weeks of readings. All of it matters for ageing. */
data class ChargingHabits(
    val trackedMillis: Long,
    /** At 40 °C or more. */
    val hotMillis: Long,
    /** Kept on the charger at 100%. */
    val fullOnChargerMillis: Long,
    /** Times it fell to 10% or below. */
    val deepDischarges: Int,
    val above80Share: Double,
    val averageTemperatureC: Float,
    val highestTemperatureC: Float,
) {
    val days: Double get() = trackedMillis / 86_400_000.0
    /** A couple of days before judging anyone's habits. */
    val enough: Boolean get() = trackedMillis >= 2L * 24 * 60 * 60 * 1000
    val hotHoursPerDay: Double get() = if (days > 0) hotMillis / 3_600_000.0 / days else 0.0
    val fullHoursPerDay: Double get() = if (days > 0) fullOnChargerMillis / 3_600_000.0 / days else 0.0
    val deepPerWeek: Double get() = if (days > 0) deepDischarges / days * 7 else 0.0

    val tooHot: Boolean get() = enough && hotHoursPerDay >= 0.5
    val tooFull: Boolean get() = enough && fullHoursPerDay >= 3
    val tooEmpty: Boolean get() = enough && deepPerWeek >= 3

    companion object {
        const val HOT_C = 40f
        private const val WINDOW = 14L * 24 * 60 * 60 * 1000
        private const val MAX_GAP = 3L * 60 * 60 * 1000

        fun of(all: List<Sample>, now: Long): ChargingHabits? {
            val samples = all.filter { it.at > now - WINDOW }
            if (samples.size < 2) return null
            var tracked = 0L
            var hot = 0L
            var full = 0L
            var above80 = 0L
            var deep = 0
            var warmth = 0.0
            for ((a, b) in samples.zipWithNext()) {
                if (b.level <= 10 && a.level > 10) deep++
                val gap = b.at - a.at
                if (gap <= 0 || gap > MAX_GAP) continue
                tracked += gap
                warmth += gap * (a.temperatureC + b.temperatureC) / 2.0
                if (a.temperatureC >= HOT_C && b.temperatureC >= HOT_C) hot += gap
                if (a.charging && b.charging && a.level == 100 && b.level == 100) full += gap
                if (a.level > 80 && b.level > 80) above80 += gap
            }
            if (tracked == 0L) return null
            return ChargingHabits(
                trackedMillis = tracked,
                hotMillis = hot,
                fullOnChargerMillis = full,
                deepDischarges = deep,
                above80Share = above80.toDouble() / tracked,
                averageTemperatureC = (warmth / tracked).toFloat(),
                highestTemperatureC = samples.maxOf { it.temperatureC },
            )
        }
    }
}

data class HealthReport(
    /** What a full charge holds now, in percent of when it was new. Null: can't be told yet. */
    val capacityPct: Int?,
    val source: CapacitySource?,
    val fullMah: Int?,
    val designMah: Int?,
    val cycles: Int?,
    val statusGood: Boolean,
    val habits: ChargingHabits?,
) {
    enum class Grade { GOOD, WORN, REPLACE, UNKNOWN }

    /** 80% is where phone makers, and Android, call a battery worn. */
    val grade: Grade
        get() = when {
            !statusGood -> Grade.REPLACE
            capacityPct == null -> Grade.UNKNOWN
            capacityPct >= 85 -> Grade.GOOD
            capacityPct >= 75 -> Grade.WORN
            else -> Grade.REPLACE
        }
}

object HealthReader {

    /** BatteryManager.BATTERY_PROPERTY_STATE_OF_HEALTH: newer than this app's compile SDK. */
    private const val STATE_OF_HEALTH = 10
    private const val MIN_READINGS = 40

    @Volatile private var design: Double? = null

    fun read(context: Context, battery: BatteryNow, samples: List<Sample>, detailed: DetailedStats?): HealthReport {
        val designMah = designCapacityMah(context) ?: detailed?.capacityMah?.takeIf { it > 0 }
        val stated = runCatching {
            context.getSystemService(BatteryManager::class.java)?.getIntProperty(STATE_OF_HEALTH)
        }.getOrNull()?.takeIf { it in 30..110 }
        return assemble(battery, samples, designMah, stated, detailed?.learnedMah, System.currentTimeMillis())
    }

    /** The decision part, apart from Android so it can be tested. */
    fun assemble(
        battery: BatteryNow,
        samples: List<Sample>,
        designMah: Double?,
        statedPct: Int?,
        learnedMah: Double?,
        now: Long,
    ): HealthReport {
        val gauge = if (samples.size >= MIN_READINGS) Drain.capacityUah(samples)?.let { it / 1000 } else null
        // Some gauges count in other units, or restart from zero: believable values only.
        fun plausible(mah: Double?): Double? =
            mah?.takeIf { designMah != null && it / designMah in 0.4..1.15 }

        val learned = plausible(learnedMah)
        val measured = plausible(gauge)
        val (pct, source) = when {
            statedPct != null -> statedPct to CapacitySource.ANDROID
            learned != null -> percent(learned, designMah!!) to CapacitySource.LEARNED
            measured != null -> percent(measured, designMah!!) to CapacitySource.MEASURED
            else -> null to null
        }
        val full = statedPct?.let { p -> designMah?.let { it * p / 100 } } ?: learned ?: measured
        return HealthReport(
            capacityPct = pct?.coerceAtMost(100),
            source = source,
            fullMah = full?.toInt(),
            designMah = designMah?.toInt(),
            cycles = battery.cycles,
            statusGood = battery.healthGood,
            habits = ChargingHabits.of(samples, now),
        )
    }

    private fun percent(mah: Double, design: Double) = Math.round(mah / design * 100).toInt()

    /**
     * The capacity the maker declared. There is no public way to ask; this class is the one
     * battery apps have always used, and a phone that blocks it simply shows no percentage.
     */
    @SuppressLint("PrivateApi")
    fun designCapacityMah(context: Context): Double? {
        design?.let { return it }
        return runCatching {
            val type = Class.forName("com.android.internal.os.PowerProfile")
            val profile = type.getConstructor(Context::class.java).newInstance(context.applicationContext)
            (type.getMethod("getBatteryCapacity").invoke(profile) as Double).takeIf { it > 500 }
        }.getOrNull()?.also { design = it }
    }
}
