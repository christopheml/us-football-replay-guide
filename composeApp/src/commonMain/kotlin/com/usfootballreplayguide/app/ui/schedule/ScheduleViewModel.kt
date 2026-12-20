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

package com.usfootballreplayguide.app.ui.schedule

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usfootballreplayguide.core.data.GameRepository
import com.usfootballreplayguide.core.data.settings.AppPreferences
import com.usfootballreplayguide.core.data.settings.UserSettings
import com.usfootballreplayguide.core.domain.SeasonCalendar
import com.usfootballreplayguide.core.model.Game
import com.usfootballreplayguide.core.model.SeasonWeek
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ScheduleViewModel(
    private val repository: GameRepository,
    private val preferences: AppPreferences,
) : ViewModel() {

    data class UiState(
        val weeks: List<SeasonWeek> = emptyList(),
        val currentWeek: SeasonWeek? = null,
        val selectedWeek: SeasonWeek? = null,
        val games: List<Game> = emptyList(),
        val loading: Boolean = true,
        val ratingInProgress: Boolean = false,
        val failed: Boolean = false,
        val settings: UserSettings = UserSettings(),
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var ratingJob: Job? = null

    init {
        viewModelScope.launch {
            preferences.settings.collect { settings ->
                _state.update { it.copy(settings = settings) }
            }
        }
        loadJob = viewModelScope.launch {
            val current = repository.currentWeek()
            _state.update {
                it.copy(
                    weeks = SeasonCalendar.weeksOf(current.year),
                    currentWeek = current,
                    selectedWeek = current,
                )
            }
            load(current, refresh = false)
        }
    }

    fun selectWeek(week: SeasonWeek) {
        if (week == _state.value.selectedWeek) return
        loadJob?.cancel()
        ratingJob?.cancel()
        _state.update {
            it.copy(
                selectedWeek = week,
                games = emptyList(),
                loading = true,
                ratingInProgress = false,
                failed = false,
            )
        }
        loadJob = viewModelScope.launch { load(week, refresh = false) }
    }

    fun refresh() {
        val week = _state.value.selectedWeek ?: return
        loadJob?.cancel()
        ratingJob?.cancel()
        _state.update { it.copy(ratingInProgress = false) }
        loadJob = viewModelScope.launch { load(week, refresh = true) }
    }

    /**
     * Re-reads the selected week from the repository without flashing a loading state when games
     * are already on screen, picking up updates written by other screens or the background digest.
     */
    fun sync() {
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            val current = repository.currentWeek()
            val existingSelected = _state.value.selectedWeek
            val targetWeek = existingSelected ?: current
            _state.update { state ->
                val weeks = if (state.weeks.isEmpty() || state.currentWeek?.year != current.year) {
                    SeasonCalendar.weeksOf(current.year)
                } else {
                    state.weeks
                }
                state.copy(
                    weeks = weeks,
                    currentWeek = current,
                    selectedWeek = targetWeek,
                )
            }
            load(targetWeek, refresh = false, silent = _state.value.games.isNotEmpty())
        }
    }

    private suspend fun load(week: SeasonWeek, refresh: Boolean, silent: Boolean = false) {
        if (!silent) {
            _state.update { it.copy(loading = true, failed = false) }
        }
        val result = repository.schedule(week, refresh)
        result.fold(
            onSuccess = { games ->
                _state.update { it.copy(games = games, loading = false, failed = false) }
                rate(games, refresh)
            },
            onFailure = {
                if (!silent || _state.value.games.isEmpty()) {
                    _state.update { it.copy(loading = false, failed = true) }
                }
            },
        )
    }

    /** Ratings land one by one, so the list stays usable while the box scores are fetched. */
    private fun rate(games: List<Game>, refresh: Boolean) {
        ratingJob?.cancel()
        val pending = games.filter { it.isRateable && (refresh || it.actionScore == null) }
        if (pending.isEmpty()) {
            _state.update { it.copy(ratingInProgress = false) }
            return
        }
        _state.update { it.copy(ratingInProgress = true) }
        ratingJob = viewModelScope.launch {
            repository.rateWeek(pending, refresh) { rated ->
                _state.update { state ->
                    state.copy(
                        games = state.games.map { game ->
                            if (game.id == rated.gameId) {
                                game.copy(actionScore = rated.actionScore)
                            } else {
                                game
                            }
                        },
                    )
                }
            }
            _state.update { it.copy(ratingInProgress = false) }
        }
    }
}
