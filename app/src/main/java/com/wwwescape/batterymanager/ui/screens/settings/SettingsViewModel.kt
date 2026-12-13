package com.wwwescape.batterymanager.ui.screens.settings

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wwwescape.batterymanager.data.history.SampleJob
import com.wwwescape.batterymanager.data.history.SampleStore
import com.wwwescape.batterymanager.data.settings.AppSettings
import com.wwwescape.batterymanager.data.settings.ColorTheme
import com.wwwescape.batterymanager.data.settings.SettingsRepository
import com.wwwescape.batterymanager.data.settings.ThemeContrast
import com.wwwescape.batterymanager.data.settings.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    val settings: StateFlow<AppSettings> = SettingsRepository.settingsFlow(application)
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private fun save(block: suspend (Context) -> Unit) {
        viewModelScope.launch { block(getApplication()) }
    }

    fun setThemeMode(mode: ThemeMode) = save { SettingsRepository.setThemeMode(it, mode) }
    fun setDynamicColor(enabled: Boolean) = save { SettingsRepository.setDynamicColor(it, enabled) }
    fun setColorTheme(theme: ColorTheme) = save { SettingsRepository.setColorTheme(it, theme) }
    fun setThemeContrast(contrast: ThemeContrast) = save { SettingsRepository.setThemeContrast(it, contrast) }
    fun setPureDark(enabled: Boolean) = save { SettingsRepository.setPureDark(it, enabled) }
    fun setAbsoluteDark(enabled: Boolean) = save { SettingsRepository.setAbsoluteDark(it, enabled) }

    fun setTracking(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            SettingsRepository.setTracking(getApplication(), enabled)
            SampleJob.sync(getApplication())
        }
    }

    fun setDrainAlert(enabled: Boolean) = save { SettingsRepository.setDrainAlert(it, enabled) }

    fun clearHistory(onCleared: () -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { SampleStore.clear(getApplication()) }
            onCleared()
        }
    }
}
