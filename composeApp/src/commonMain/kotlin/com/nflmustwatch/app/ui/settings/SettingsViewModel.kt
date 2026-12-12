package com.nflmustwatch.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nflmustwatch.app.platform.syncDigestSchedule
import com.nflmustwatch.core.data.settings.ActionDigestMinimum
import com.nflmustwatch.core.data.settings.AppPreferences
import com.nflmustwatch.core.data.settings.UserSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SettingsViewModel(private val preferences: AppPreferences) : ViewModel() {

    data class UiState(val settings: UserSettings = UserSettings(), val loaded: Boolean = false)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            preferences.settings.collect { settings ->
                _state.value = UiState(settings = settings, loaded = true)
            }
        }
    }

    fun setSpoilerFree(enabled: Boolean) = update { preferences.setSpoilerFree(enabled) }

    fun setDigestEnabled(enabled: Boolean) = update {
        preferences.setDigestEnabled(enabled)
        syncDigestSchedule(preferences.current())
    }

    fun setDigestHour(hour: Int) = update {
        preferences.setDigestHour(hour)
        syncDigestSchedule(preferences.current())
    }

    fun setActionDigestMinimum(minimum: ActionDigestMinimum) =
        update { preferences.setActionDigestMinimum(minimum) }

    private fun update(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}
