package com.wwwescape.batterymanager.util

import android.content.Context
import android.text.format.DateFormat
import com.wwwescape.batterymanager.R
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Short, consistent wording for numbers across the app. */
object Format {

    /** "3 h 20 min", "45 min", "2 days". */
    fun duration(context: Context, millis: Long): String {
        val minutes = (millis / 60_000).coerceAtLeast(0)
        val hours = minutes / 60
        return when {
            millis in 1 until 60_000 -> context.getString(R.string.duration_under_minute)
            hours >= 48 -> context.getString(R.string.duration_days, (hours / 24.0).roundToInt())
            hours >= 1 && minutes % 60 == 0L -> context.getString(R.string.duration_hours, hours)
            hours >= 1 -> context.getString(R.string.duration_hours_minutes, hours, minutes % 60)
            else -> context.getString(R.string.duration_minutes, minutes)
        }
    }

    /** "12%", "3.4%", "<0.1%". */
    fun pct(value: Double): String = when {
        value <= 0 -> "0%"
        value < 0.1 -> "<0.1%"
        value < 10 -> String.format(Locale.getDefault(), "%.1f%%", value)
        else -> "${value.roundToInt()}%"
    }

    fun bytes(value: Long): String {
        val mb = value / 1_048_576.0
        return when {
            mb >= 1024 -> String.format(Locale.getDefault(), "%.1f GB", mb / 1024)
            mb >= 10 -> "${mb.roundToInt()} MB"
            mb >= 0.1 -> String.format(Locale.getDefault(), "%.1f MB", mb)
            else -> "${(value / 1024.0).roundToInt()} KB"
        }
    }

    fun time(context: Context, at: Long): String = DateFormat.getTimeFormat(context).format(Date(at))

    /** "Tue 14:30". */
    fun dayTime(context: Context, at: Long): String = "${DateFormat.format("EEE", at)} ${time(context, at)}"
}
