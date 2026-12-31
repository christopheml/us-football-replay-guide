/*
 * Copyright (C) 2026 Christophe Michel
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * This file is part of US Football Replay Guide.
 *
 * US Football Replay Guide is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * US Football Replay Guide is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with US Football Replay Guide. If not, see <https://www.gnu.org/licenses/>.
 */

package com.usfootballreplayguide.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usfootballreplayguide.app.platform.syncDigestSchedule
import com.usfootballreplayguide.core.data.GameRepository
import com.usfootballreplayguide.core.data.cache.FeedMetadata
import com.usfootballreplayguide.core.data.settings.ActionDigestMinimum
import com.usfootballreplayguide.core.data.settings.AppPreferences
import com.usfootballreplayguide.core.data.settings.UserSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val preferences: AppPreferences,
    private val repository: GameRepository,
) : ViewModel() {

    data class UiState(
        val settings: UserSettings = UserSettings(),
        val feedMetadata: FeedMetadata? = null,
        val loaded: Boolean = false,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            preferences.settings.collect { settings ->
                _state.update { it.copy(settings = settings, loaded = true) }
            }
        }
        viewModelScope.launch {
            val metadata = repository.feedMetadata()
            _state.update { it.copy(feedMetadata = metadata) }
        }
    }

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
