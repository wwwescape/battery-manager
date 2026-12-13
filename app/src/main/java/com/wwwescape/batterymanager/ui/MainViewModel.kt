package com.wwwescape.batterymanager.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wwwescape.batterymanager.data.detailed.DetailedResult
import com.wwwescape.batterymanager.data.detailed.DetailedSource
import com.wwwescape.batterymanager.data.detailed.DetailedStats
import com.wwwescape.batterymanager.data.fixes.Fix
import com.wwwescape.batterymanager.data.fixes.FixApplier
import com.wwwescape.batterymanager.data.fixes.FixEngine
import com.wwwescape.batterymanager.data.fixes.FixKind
import com.wwwescape.batterymanager.data.fixes.Profile
import com.wwwescape.batterymanager.data.fixes.Savings
import com.wwwescape.batterymanager.data.health.HealthReader
import com.wwwescape.batterymanager.data.health.HealthReport
import com.wwwescape.batterymanager.data.history.BatteryNow
import com.wwwescape.batterymanager.data.history.BatteryReader
import com.wwwescape.batterymanager.data.history.Comparison
import com.wwwescape.batterymanager.data.history.HelpCheck
import com.wwwescape.batterymanager.data.history.Sample
import com.wwwescape.batterymanager.data.history.SampleJob
import com.wwwescape.batterymanager.data.history.SampleStore
import com.wwwescape.batterymanager.data.history.Sampler
import com.wwwescape.batterymanager.data.report.DeviceState
import com.wwwescape.batterymanager.data.report.DeviceStateReader
import com.wwwescape.batterymanager.data.report.InstalledApp
import com.wwwescape.batterymanager.data.report.Range
import com.wwwescape.batterymanager.data.report.RangeReport
import com.wwwescape.batterymanager.data.report.ReportBuilder
import com.wwwescape.batterymanager.data.settings.AppSettings
import com.wwwescape.batterymanager.data.settings.FixDecisions
import com.wwwescape.batterymanager.data.settings.SettingsRepository
import com.wwwescape.batterymanager.data.usage.UsageReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Everything read from the phone in one go. */
data class Snapshot(
    val hasAccess: Boolean,
    val detailedResult: DetailedResult,
    val samples: List<Sample>,
    val installed: List<InstalledApp>,
    val lastUsed: Map<String, Long>,
    val device: DeviceState,
    val health: HealthReport,
    val profile: Profile,
    /** Three days: long enough to even out a busy day, short enough to notice a change. The advice
     * always comes from this, so it doesn't shift with the range picked for the charts. */
    val base: RangeReport,
    /** The range picked by the user. */
    val shown: RangeReport,
) {
    val detailed: DetailedStats? get() = (detailedResult as? DetailedResult.Ready)?.stats
}

data class DoneFix(
    val key: String,
    val kind: FixKind,
    val packageName: String?,
    val label: String?,
    val at: Long,
    /** Null: not enough measured yet to tell. */
    val comparison: Comparison?,
)

data class FixesState(
    val fixes: List<Fix> = emptyList(),
    val totalPctPerDay: Double = 0.0,
    val totalExtraMillis: Long? = null,
    val done: List<DoneFix> = emptyList(),
    val dismissed: Int = 0,
)

/** A fix was just applied by the app; [previous] is what undo puts back. */
data class Applied(val kind: FixKind, val previous: Int?)

/** Activity-scoped: every tab reads the same snapshot, so numbers always agree. */
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app get() = getApplication<Application>()

    /** Live only while a screen is showing it. */
    val battery: StateFlow<BatteryNow?> = BatteryReader.updates(application).flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(2_000), null)

    val settings: StateFlow<AppSettings> = SettingsRepository.settingsFlow(application)
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val _snapshot = MutableStateFlow<Snapshot?>(null)
    val snapshot: StateFlow<Snapshot?> = _snapshot.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    /** Null until the user picks one: then it follows whether Detailed mode is available. */
    private var pickedRange: Range? = null

    private val appliedChannel = Channel<Applied>(Channel.CONFLATED)
    val applied = appliedChannel.receiveAsFlow()

    private val decisions = settings.map { it.fixes }.distinctUntilChanged()

    val fixes: StateFlow<FixesState> = combine(_snapshot, decisions, ::fixesState)
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FixesState())

    private val loadLock = Mutex()
    private var rangeJob: Job? = null

    /** Reads everything again. Called whenever the app comes to the front. */
    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            loadLock.withLock {
                _loading.value = true
                try {
                    load()
                } finally {
                    _loading.value = false
                }
            }
        }
    }

    private suspend fun load() {
        SampleJob.sync(app)
        if (SettingsRepository.current(app).tracking.enabled) Sampler.capture(app)
        val now = System.currentTimeMillis()
        val samples = SampleStore.read(app, now)
        val installed = ReportBuilder.installedApps(app)
        val lastUsed = UsageReader.lastUsed(app, now)
        val detailedResult = DetailedSource.read(app)
        val detailed = (detailedResult as? DetailedResult.Ready)?.stats
        val health = HealthReader.read(app, BatteryReader.now(app), samples, detailed)
        val base = ReportBuilder.build(app, Range.THREE_DAYS, now, installed, samples, lastUsed, detailed)
        val range = rangeFor(detailed)
        val shown = if (range == Range.THREE_DAYS) base else ReportBuilder.build(app, range, now, installed, samples, lastUsed, detailed)
        val next = Snapshot(
            hasAccess = UsageReader.hasAccess(app),
            detailedResult = detailedResult,
            samples = samples,
            installed = installed,
            lastUsed = lastUsed,
            device = DeviceStateReader.read(app),
            health = health,
            profile = Profile.of(base, (health.fullMah ?: health.designMah)?.toDouble()),
            base = base,
            shown = shown,
        )
        noticeChangedSettings(next)
        _snapshot.value = next
    }

    private fun rangeFor(detailed: DetailedStats?): Range {
        val picked = pickedRange ?: return if (detailed?.enough == true) Range.SINCE_CHARGE else Range.DAY
        return if (picked == Range.SINCE_CHARGE && detailed == null) Range.DAY else picked
    }

    fun setRange(range: Range) {
        pickedRange = range
        rangeJob?.cancel()
        rangeJob = viewModelScope.launch(Dispatchers.IO) {
            loadLock.withLock {
                val s = _snapshot.value ?: return@withLock
                val effective = rangeFor(s.detailed)
                if (s.shown.range == effective) return@withLock
                val report = if (effective == Range.THREE_DAYS) {
                    s.base
                } else {
                    ReportBuilder.build(app, effective, s.base.end, s.installed, s.samples, s.lastUsed, s.detailed)
                }
                _snapshot.value = s.copy(shown = report)
            }
        }
    }

    /** A settings page was opened from a fix, and the switch is now where it should be: that's done. */
    private suspend fun noticeChangedSettings(s: Snapshot) {
        for (key in SettingsRepository.current(app).fixes.opened) {
            val (kind, pkg) = Fix.parseKey(key) ?: continue
            if (!kind.setting) continue
            val stillApplies = if (pkg != null) {
                val installed = s.installed.find { it.packageName == pkg }
                when (kind) {
                    FixKind.LOCATION_ALWAYS -> installed?.locationAlways == true
                    FixKind.UNRESTRICTED -> installed?.unrestricted == true
                    else -> true
                }
            } else {
                FixEngine.forDevice(s.device, s.base, s.profile).any { it.kind == kind }
            }
            if (!stillApplies) SettingsRepository.markFixDone(app, key, System.currentTimeMillis())
        }
    }

    private fun fixesState(s: Snapshot?, decisions: FixDecisions): FixesState {
        if (s == null) return FixesState()
        val now = s.base.end
        // Followed advice stays hidden while the three-day window still contains the time before it.
        // Switches need no such wait: if one is back on, the advice is valid again.
        val recentlyDone = decisions.done.filter { (key, at) ->
            now - at < HIDE_DONE_MILLIS && Fix.parseKey(key)?.first?.setting == false
        }.keys
        val ranked = FixEngine.rank(s.base, s.device, s.profile, decisions.needed, decisions.dismissed + recentlyDone)
        val total = Savings.total(ranked, s.profile)
        val labels = s.installed.associate { it.packageName to it.label }
        val done = decisions.done.entries.sortedByDescending { it.value }.take(MAX_DONE).mapNotNull { (key, at) ->
            val (kind, pkg) = Fix.parseKey(key) ?: return@mapNotNull null
            DoneFix(key, kind, pkg, pkg?.let { labels[it] ?: it }, at, HelpCheck.compare(s.samples, at, kind.screenOff))
        }
        return FixesState(ranked, total, Savings.extraMillis(total, s.profile), done, decisions.dismissed.size)
    }

    /** All advice for one app, including what the Fixes list folds away. */
    fun fixesFor(packageName: String, s: Snapshot): List<Fix> =
        s.base.apps.find { it.packageName == packageName }
            ?.let { FixEngine.forApp(it, s.base.days, s.base.end, s.profile) }
            .orEmpty()

    fun canApply(kind: FixKind): Boolean = FixApplier.canApply(app, kind)

    fun apply(fix: Fix) = io {
        val previous = FixApplier.apply(app, fix.kind)
        if (previous != null) SettingsRepository.markFixDone(app, fix.key, System.currentTimeMillis())
        appliedChannel.send(Applied(fix.kind, previous))
        refresh()
    }

    fun undo(applied: Applied) = io {
        applied.previous?.let { FixApplier.restore(app, applied.kind, it) }
        SettingsRepository.clearFixDone(app, Fix.key(applied.kind, null))
        refresh()
    }

    fun onFixOpened(fix: Fix) = io { SettingsRepository.setFixOpened(app, fix.key) }
    fun markDone(fix: Fix) = io { SettingsRepository.markFixDone(app, fix.key, System.currentTimeMillis()) }
    fun removeDone(key: String) = io { SettingsRepository.clearFixDone(app, key) }
    fun dismiss(fix: Fix) = io { SettingsRepository.dismissFix(app, fix.key) }
    fun restoreDismissed() = io { SettingsRepository.restoreDismissedFixes(app) }
    fun setNeeded(packageName: String, needed: Boolean) = io { SettingsRepository.setNeeded(app, packageName, needed) }

    private fun io(block: suspend () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) { block() }
    }

    private companion object {
        const val HIDE_DONE_MILLIS = 4L * 24 * 60 * 60 * 1000
        const val MAX_DONE = 20
    }
}
