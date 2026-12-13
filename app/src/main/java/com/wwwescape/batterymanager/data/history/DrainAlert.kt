package com.wwwescape.batterymanager.data.history

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.wwwescape.batterymanager.MainActivity
import com.wwwescape.batterymanager.R
import com.wwwescape.batterymanager.data.settings.SettingsRepository
import com.wwwescape.batterymanager.util.Format

/** Optional: one quiet notification when the battery falls fast while the phone isn't in use. */
object DrainAlert {

    private const val CHANNEL = "drain"
    private const val NOTIFICATION_ID = 1
    private const val LOOK_BACK = 3L * 60 * 60 * 1000
    private const val QUIET_MILLIS = 45L * 60 * 1000
    private const val THRESHOLD_PER_HOUR = 4.0
    private const val MIN_PCT = 4.0
    private const val AT_MOST_EVERY = 8L * 60 * 60 * 1000

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    suspend fun check(context: Context) {
        val tracking = SettingsRepository.current(context).tracking
        val now = System.currentTimeMillis()
        if (!tracking.drainAlert || !canNotify(context) || now - tracking.lastAlertAt < AT_MOST_EVERY) return
        val samples = SampleStore.read(context, now)
        // Intervals come from the whole history (the fuel gauge's scale needs it), then the last hours.
        val recent = Drain.intervals(samples).filter { it.start > now - LOOK_BACK }
        // Only while still unplugged: a drop that ended on the charger isn't worth a note any more.
        if (samples.lastOrNull()?.charging != false) return
        val fall = unexpectedFall(recent) ?: return
        notify(context, fall)
        SettingsRepository.setLastAlertAt(context, now)
    }

    /** The latest run of idle intervals, when together they lost enough, fast enough. */
    fun unexpectedFall(intervals: List<DrainInterval>): DrainInterval? {
        val idle = intervals.takeLastWhile { it.onMillis <= (it.onMillis + it.offMillis) / 20 }
        if (idle.isEmpty()) return null
        val millis = idle.sumOf { it.offMillis }
        val pct = idle.sumOf { it.pct }
        if (millis < QUIET_MILLIS || pct < MIN_PCT || pct / (millis / 3_600_000.0) < THRESHOLD_PER_HOUR) return null
        return DrainInterval(idle.first().start, idle.last().end, pct, 0, millis)
    }

    private fun notify(context: Context, fall: DrainInterval) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.channel_drain), NotificationManager.IMPORTANCE_LOW)
                .apply { description = context.getString(R.string.channel_drain_description) },
        )
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_APPS, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        manager.notify(
            NOTIFICATION_ID,
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_battery)
                .setContentTitle(context.getString(R.string.alert_title))
                .setContentText(
                    context.getString(R.string.alert_body, Format.pct(fall.pct), Format.duration(context, fall.offMillis)),
                )
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }
}
