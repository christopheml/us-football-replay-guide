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

package com.usfootballreplayguide.app.ui.mustwatch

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
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

/**
 * The shortlist: everything played over the past week, best first. This is the screen the morning
 * notification opens onto.
 */
class MustWatchViewModel(
    private val repository: GameRepository,
    private val preferences: AppPreferences,
    private val clock: Clock = Clock.System,
) : ViewModel() {

    data class UiState(
        val currentWeek: SeasonWeek? = null,
        val games: List<Game> = emptyList(),
        val loading: Boolean = true,
        val failed: Boolean = false,
        val settings: UserSettings = UserSettings(),
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            preferences.settings.collect { settings ->
                _state.update { it.copy(settings = settings) }
            }
        }
        load(refresh = false)
    }

    fun refresh() = load(refresh = true)

    /**
     * Re-reads recent games from the repository without flashing a full-screen loader when games
     * are already displayed, keeping this tab in sync with Schedule and the morning digest.
     */
    fun sync() {
        if (loadJob?.isActive == true) return
        load(refresh = false, silent = _state.value.games.isNotEmpty())
    }

    private fun load(refresh: Boolean, silent: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (!silent) {
                _state.update { it.copy(loading = true, failed = false) }
            }
            val current = repository.currentWeek()
            _state.update { it.copy(currentWeek = current) }
            val weeks = listOfNotNull(current, current.previous())
            val since = clock.now() - LOOKBACK

            val results = weeks.map { repository.schedule(it, refresh) }
            if (results.all { it.isFailure }) {
                if (!silent || _state.value.games.isEmpty()) {
                    _state.update { it.copy(loading = false, failed = true) }
                }
                return@launch
            }

            val games = results
                .mapNotNull { it.getOrNull() }
                .flatten()
                .distinctBy { it.id }
                .filter { it.isRateable && it.kickoff >= since }

            if (games.isEmpty()) {
                _state.update { it.copy(games = emptyList(), loading = false, failed = false) }
                return@launch
            }

            _state.update {
                it.copy(
                    games = games.sortedByDescending { game -> game.kickoff },
                    failed = false,
                )
            }

            // Stay in the loading state until every rating has landed, otherwise the screen
            // flashes "nothing to watch" while the box scores are still being fetched.
            val pending = games.filter { refresh || it.actionScore == null }
            if (pending.isNotEmpty()) {
                repository.rateWeek(pending, refresh = refresh) { rated ->
                    _state.update { state ->
                        val updated = state.games.map { game ->
                            if (game.id == rated.gameId) {
                                game.copy(actionScore = rated.actionScore)
                            } else {
                                game
                            }
                        }
                        state.copy(games = updated)
                    }
                }
            }
            _state.update { it.copy(loading = false) }
        }
    }

    private fun SeasonWeek.previous(): SeasonWeek? = SeasonCalendar.previousWeek(this)

    private companion object {
        val LOOKBACK = 8.days
    }
}
