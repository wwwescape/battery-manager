package com.wwwescape.batterymanager.data.report

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import com.wwwescape.batterymanager.data.detailed.DetailedStats
import com.wwwescape.batterymanager.data.history.Drain
import com.wwwescape.batterymanager.data.history.Sample
import com.wwwescape.batterymanager.data.usage.DataUse
import com.wwwescape.batterymanager.data.usage.UsageReader
import com.wwwescape.batterymanager.data.usage.totalMillis

/** What is installed and what it's allowed to do; the same for every range, so read once. */
data class InstalledApp(
    val packageName: String,
    val label: String,
    val uid: Int,
    val system: Boolean,
    val launchable: Boolean,
    val locationAlways: Boolean,
    val unrestricted: Boolean,
)

/** Brings the readings, the timeline, data use and (if allowed) Android's accounting together. */
object ReportBuilder {

    fun installedApps(context: Context): List<InstalledApp> {
        val pm = context.packageManager
        val power = context.getSystemService(PowerManager::class.java)
        val launchable = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .mapTo(HashSet()) { it.activityInfo.packageName }
        return pm.getInstalledApplications(0).filter { it.packageName != context.packageName }.map { info ->
            val pkg = info.packageName
            InstalledApp(
                packageName = pkg,
                label = info.loadLabel(pm).toString(),
                uid = info.uid,
                system = info.flags and ApplicationInfo.FLAG_SYSTEM != 0,
                launchable = pkg in launchable,
                locationAlways = pkg in launchable && readsLocationAlways(pm, pkg),
                unrestricted = runCatching { power?.isIgnoringBatteryOptimizations(pkg) }.getOrNull() == true,
            )
        }
    }

    private fun readsLocationAlways(pm: PackageManager, pkg: String): Boolean {
        fun has(permission: String) = pm.checkPermission(permission, pkg) == PackageManager.PERMISSION_GRANTED
        val location = has(Manifest.permission.ACCESS_COARSE_LOCATION) || has(Manifest.permission.ACCESS_FINE_LOCATION)
        // Before Android 10 there was only "allowed", which included the background.
        return location && (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || has(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
    }

    fun build(
        context: Context,
        range: Range,
        now: Long,
        installed: List<InstalledApp>,
        samples: List<Sample>,
        lastUsed: Map<String, Long>,
        detailed: DetailedStats?,
    ): RangeReport {
        val stats = detailed.takeIf { range == Range.SINCE_CHARGE }
        val start = if (range == Range.SINCE_CHARGE) {
            (stats?.startedAt ?: 0L).takeIf { it in 1 until now } ?: (now - Range.DAY.millis)
        } else {
            now - range.millis
        }
        val timeline = UsageReader.timeline(context, start, now)
        val data = UsageReader.dataUse(context, start, now)
        val intervals = Drain.intervals(samples)
        // Rates come from the whole history: more readings, a steadier split.
        val rates = Drain.rates(intervals)
        val drain = intervals.filter { it.start >= start }.takeIf { it.isNotEmpty() }
            ?.let { Drain.summarize(it, timeline, rates) }

        // Data use and Android's accounting are per uid. A few apps share one: its app with an icon,
        // or else the most used, stands for all of them.
        val owners = installed.groupBy { it.uid }.mapValues { (_, apps) ->
            apps.maxWith(
                compareBy<InstalledApp> { it.launchable }
                    .thenBy { timeline?.foreground?.get(it.packageName)?.totalMillis() ?: 0L },
            ).packageName
        }
        val detailDays = (detailed?.onBatteryMillis ?: 0L) / 86_400_000.0
        // Too little time on battery would cap every saving near zero: only used when asked for.
        val usable = detailed?.takeIf { it.enough || stats != null }
        val detailByUid = usable?.uids.orEmpty().associateBy { it.uid }

        val apps = installed.mapNotNull { app ->
            val owns = owners[app.uid] == app.packageName
            val detail = if (owns) detailByUid[app.uid] else null
            val foreground = timeline?.foreground?.get(app.packageName)?.totalMillis() ?: 0L
            val service = timeline?.services?.get(app.packageName)?.totalMillis() ?: 0L
            val use = if (owns) data[app.uid] ?: DataUse() else DataUse()
            val pct = if (stats != null) detail?.let { pctOf(it.mah, stats) } else drain?.perApp?.get(app.packageName)
            // Parts of Android with nothing to show would only bury the apps.
            val quiet = foreground == 0L && service == 0L && use.total == 0L && (pct ?: 0.0) < 0.05
            if (quiet && !app.launchable) return@mapNotNull null
            AppReport(
                packageName = app.packageName,
                label = app.label,
                uid = app.uid,
                system = app.system,
                launchable = app.launchable,
                foregroundMillis = foreground,
                serviceMillis = service,
                data = use,
                locationAlways = app.locationAlways,
                unrestricted = app.unrestricted,
                lastUsed = lastUsed[app.packageName]?.takeIf { it > 0 },
                batteryPct = pct,
                detail = detail,
                detailDays = detailDays,
            )
        }
        return RangeReport(range, start, now, apps, drain, timeline, detailed)
    }

    fun pctOf(mah: Double, stats: DetailedStats): Double =
        if (stats.capacityMah > 0) mah / stats.capacityMah * 100 else 0.0
}
