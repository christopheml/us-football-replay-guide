package com.nflmustwatch.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nflmustwatch.app.platform.syncDigestSchedule
import com.nflmustwatch.core.data.settings.ActionDigestMinimum
import com.nflmustwatch.core.data.settings.AppPreferences
import com.nflmustwatch.core.data.settings.ScoringMode
import com.nflmustwatch.core.data.settings.UserSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SettingsViewModel(private val preferences: AppPreferences) : ViewModel() {

    private val _state = MutableStateFlow(UserSettings())
    val state: StateFlow<UserSettings> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            preferences.settings.collect { settings ->
                _state.value = settings
                // Keep the background job in step with whatever the user just changed.
                syncDigestSchedule(settings)
            }
        }
    }

    fun setSpoilerFree(enabled: Boolean) = update { preferences.setSpoilerFree(enabled) }

    fun setScoringMode(mode: ScoringMode) = update { preferences.setScoringMode(mode) }

    fun setDigestEnabled(enabled: Boolean) = update { preferences.setDigestEnabled(enabled) }

    fun setDigestHour(hour: Int) = update { preferences.setDigestHour(hour) }

    fun setThreshold(threshold: Int) = update { preferences.setDigestThreshold(threshold) }

    fun setActionDigestMinimum(minimum: ActionDigestMinimum) =
        update { preferences.setActionDigestMinimum(minimum) }

    private fun update(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}
