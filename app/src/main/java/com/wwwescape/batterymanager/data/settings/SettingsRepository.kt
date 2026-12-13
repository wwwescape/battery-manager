package com.wwwescape.batterymanager.data.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

/** Mirrors [ThemeMode] outside DataStore, which is Flow-only/async. [MainActivity] reads this
 * synchronously in `attachBaseContext`, before any Compose or DataStore code can run, so the
 * window's initial (pre-Compose) theme resolution honors the user's choice instead of always
 * following the raw system day/night setting. */
const val THEME_PREFS_NAME = "theme_prefs_sync"
const val THEME_MODE_PREF_KEY = "theme_mode"

object SettingsRepository {

    private val THEME_MODE_KEY = stringPreferencesKey("theme_mode")
    private val DYNAMIC_COLOR_KEY = booleanPreferencesKey("dynamic_color")
    private val COLOR_THEME_KEY = stringPreferencesKey("color_theme")
    private val THEME_CONTRAST_KEY = stringPreferencesKey("theme_contrast")
    private val PURE_DARK_KEY = booleanPreferencesKey("pure_dark")
    private val ABSOLUTE_DARK_KEY = booleanPreferencesKey("absolute_dark")
    private val TRACKING_KEY = booleanPreferencesKey("tracking")
    private val DRAIN_ALERT_KEY = booleanPreferencesKey("drain_alert")
    private val LAST_ALERT_KEY = longPreferencesKey("last_alert_at")

    /** "key|time" entries: DataStore has no map type. */
    private val FIXES_DONE_KEY = stringSetPreferencesKey("fixes_done")
    private val FIXES_DISMISSED_KEY = stringSetPreferencesKey("fixes_dismissed")
    private val FIXES_OPENED_KEY = stringSetPreferencesKey("fixes_opened")
    private val NEEDED_APPS_KEY = stringSetPreferencesKey("needed_apps")

    fun settingsFlow(context: Context): Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[THEME_MODE_KEY].toEnumOrDefault(ThemeMode.SYSTEM),
            useDynamicColor = prefs[DYNAMIC_COLOR_KEY] ?: true,
            colorTheme = prefs[COLOR_THEME_KEY].toEnumOrDefault(ColorTheme.DEFAULT),
            themeContrast = prefs[THEME_CONTRAST_KEY].toEnumOrDefault(ThemeContrast.STANDARD),
            pureDark = prefs[PURE_DARK_KEY] ?: false,
            absoluteDark = prefs[ABSOLUTE_DARK_KEY] ?: false,
            tracking = TrackingSettings(
                enabled = prefs[TRACKING_KEY] ?: true,
                drainAlert = prefs[DRAIN_ALERT_KEY] ?: false,
                lastAlertAt = prefs[LAST_ALERT_KEY] ?: 0L,
            ),
            fixes = FixDecisions(
                done = prefs[FIXES_DONE_KEY].orEmpty().mapNotNull(::decodeDone).toMap(),
                dismissed = prefs[FIXES_DISMISSED_KEY].orEmpty(),
                opened = prefs[FIXES_OPENED_KEY].orEmpty(),
                needed = prefs[NEEDED_APPS_KEY].orEmpty(),
            ),
        )
    }

    suspend fun current(context: Context): AppSettings = settingsFlow(context).first()

    suspend fun setThemeMode(context: Context, mode: ThemeMode) {
        context.settingsDataStore.edit { it[THEME_MODE_KEY] = mode.name }
        context.getSharedPreferences(THEME_PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(THEME_MODE_PREF_KEY, mode.name).apply()
    }

    suspend fun setDynamicColor(context: Context, enabled: Boolean) = put(context, DYNAMIC_COLOR_KEY, enabled)
    suspend fun setColorTheme(context: Context, theme: ColorTheme) = put(context, COLOR_THEME_KEY, theme.name)
    suspend fun setThemeContrast(context: Context, contrast: ThemeContrast) = put(context, THEME_CONTRAST_KEY, contrast.name)
    suspend fun setPureDark(context: Context, enabled: Boolean) = put(context, PURE_DARK_KEY, enabled)
    suspend fun setAbsoluteDark(context: Context, enabled: Boolean) = put(context, ABSOLUTE_DARK_KEY, enabled)
    suspend fun setTracking(context: Context, enabled: Boolean) = put(context, TRACKING_KEY, enabled)
    suspend fun setDrainAlert(context: Context, enabled: Boolean) = put(context, DRAIN_ALERT_KEY, enabled)
    suspend fun setLastAlertAt(context: Context, at: Long) = put(context, LAST_ALERT_KEY, at)

    suspend fun markFixDone(context: Context, key: String, at: Long) {
        context.settingsDataStore.edit { prefs ->
            prefs[FIXES_DONE_KEY] = prefs[FIXES_DONE_KEY].orEmpty().without(key) + "$key|$at"
            prefs[FIXES_OPENED_KEY] = prefs[FIXES_OPENED_KEY].orEmpty() - key
        }
    }

    suspend fun clearFixDone(context: Context, key: String) = change(context, FIXES_DONE_KEY) { it.without(key) }
    suspend fun setFixOpened(context: Context, key: String) = change(context, FIXES_OPENED_KEY) { it + key }
    suspend fun dismissFix(context: Context, key: String) = change(context, FIXES_DISMISSED_KEY) { it + key }
    suspend fun restoreDismissedFixes(context: Context) = change(context, FIXES_DISMISSED_KEY) { emptySet() }
    suspend fun setNeeded(context: Context, packageName: String, needed: Boolean) =
        change(context, NEEDED_APPS_KEY) { if (needed) it + packageName else it - packageName }

    private fun Set<String>.without(key: String): Set<String> = filterNot { it.substringBeforeLast('|') == key }.toSet()

    private fun decodeDone(entry: String): Pair<String, Long>? =
        entry.substringAfterLast('|').toLongOrNull()?.let { entry.substringBeforeLast('|') to it }

    private suspend fun change(context: Context, key: Preferences.Key<Set<String>>, transform: (Set<String>) -> Set<String>) {
        context.settingsDataStore.edit { it[key] = transform(it[key].orEmpty()) }
    }

    private suspend fun <T> put(context: Context, key: Preferences.Key<T>, value: T) {
        context.settingsDataStore.edit { it[key] = value }
    }

    private inline fun <reified T : Enum<T>> String?.toEnumOrDefault(default: T): T =
        this?.let { name -> runCatching { enumValueOf<T>(name) }.getOrNull() } ?: default
}
