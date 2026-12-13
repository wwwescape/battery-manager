package com.wwwescape.batterymanager.data.history

import android.content.Context
import java.io.File
import java.util.Locale

/** One battery reading. Readings are taken about every 15 minutes, and whenever the app opens. */
data class Sample(
    val at: Long,
    /** 0–100. */
    val level: Int,
    /** The fuel gauge's remaining charge in µAh, finer than [level]. Null when not reported. */
    val chargeUah: Long?,
    val charging: Boolean,
    val temperatureC: Float,
    /** How long the screen was on since the previous sample; -1 when that wasn't known. */
    val screenOnMillis: Long,
) {
    fun encode(): String = "$at,$level,${chargeUah ?: ""},${if (charging) 1 else 0}," +
        "${String.format(Locale.ROOT, "%.1f", temperatureC)},$screenOnMillis"

    companion object {
        fun decode(line: String): Sample? {
            val f = line.split(',')
            if (f.size != 6) return null
            return Sample(
                at = f[0].toLongOrNull() ?: return null,
                level = f[1].toIntOrNull()?.takeIf { it in 0..100 } ?: return null,
                chargeUah = f[2].toLongOrNull(),
                charging = f[3] == "1",
                temperatureC = f[4].toFloatOrNull() ?: 0f,
                screenOnMillis = f[5].toLongOrNull() ?: -1L,
            )
        }
    }
}

/**
 * The battery history: one short line per reading in `files/samples.csv`, oldest first. Appending
 * a line is all a background reading costs; old lines are dropped when the file is read by the
 * app. Never backed up (see backup_rules.xml).
 */
object SampleStore {

    private const val FILE_NAME = "samples.csv"
    const val KEEP_MILLIS = 60L * 24 * 60 * 60 * 1000
    private const val TRIM_SLACK = 500
    private val lock = Any()

    fun append(context: Context, sample: Sample) = synchronized(lock) {
        file(context).appendText(sample.encode() + "\n")
    }

    /** Every reading of the last [KEEP_MILLIS], oldest first. */
    fun read(context: Context, now: Long = System.currentTimeMillis()): List<Sample> = synchronized(lock) {
        val file = file(context)
        if (!file.exists()) return emptyList()
        val all = file.useLines { lines -> lines.mapNotNull(Sample::decode).toList() }
        // A clock set forward and back again would leave readings from "the future".
        val kept = all.filter { it.at in (now - KEEP_MILLIS)..now }.sortedBy { it.at }
        if (all.size - kept.size > TRIM_SLACK) {
            val temp = File(file.parentFile, "$FILE_NAME.tmp")
            temp.writeText(kept.joinToString("") { it.encode() + "\n" })
            if (!temp.renameTo(file)) temp.delete()
        }
        kept
    }

    /** The newest reading, without parsing the whole file. */
    fun last(context: Context): Sample? = synchronized(lock) {
        val file = file(context)
        if (!file.exists()) return null
        file.inputStream().use { input ->
            val tail = 256L
            val skip = (file.length() - tail).coerceAtLeast(0)
            input.skip(skip)
            input.readBytes().decodeToString().trim().lines().lastOrNull()?.let(Sample::decode)
        }
    }

    fun clear(context: Context) = synchronized(lock) { file(context).delete() }

    private fun file(context: Context) = File(context.applicationContext.filesDir, FILE_NAME)
}
