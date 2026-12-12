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

package com.usfootballreplayguide.app.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.usfootballreplayguide.core.data.GameRepository
import com.usfootballreplayguide.core.data.settings.AppPreferences
import com.usfootballreplayguide.core.data.settings.UserSettings
import com.usfootballreplayguide.core.domain.SeasonCalendar
import com.usfootballreplayguide.core.model.Game
import com.usfootballreplayguide.core.model.GameInsights
import com.usfootballreplayguide.core.model.SeasonWeek
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class GameDetailViewModel(
    private val repository: GameRepository,
    private val preferences: AppPreferences,
    private val gameId: String,
    initialGame: Game? = null,
) : ViewModel() {

    data class UiState(
        val game: Game? = null,
        val currentWeek: SeasonWeek? = null,
        val insights: GameInsights? = null,
        val loading: Boolean = false,
        val ratingFailed: Boolean = false,
        val notFound: Boolean = false,
        val settings: UserSettings = UserSettings(),
    ) {
        val spoilerProtected: Boolean
            get() = game == null ||
                currentWeek == null ||
                SeasonCalendar.isSpoilerProtected(game.week, currentWeek)

        val revealed: Boolean get() = game != null && settings.isRevealed(game, currentWeek)
    }

    private val _state = MutableStateFlow(
        UiState(
            game = initialGame,
            currentWeek = repository.cachedCurrentWeek(),
            loading = initialGame?.isRateable ?: true,
        ),
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var ratingJob: Job? = null

    init {
        viewModelScope.launch {
            preferences.settings.collect { settings ->
                _state.update { it.copy(settings = settings) }
            }
        }
        if (_state.value.currentWeek == null) {
            viewModelScope.launch {
                val week = repository.currentWeek()
                _state.update { it.copy(currentWeek = week) }
            }
        }
        ratingJob = viewModelScope.launch {
            val resolved = initialGame ?: repository.cachedGame(gameId)
            if (resolved == null) {
                _state.update { it.copy(loading = false, notFound = true) }
                return@launch
            }
            if (initialGame == null) {
                _state.update { it.copy(game = resolved, loading = resolved.isRateable) }
            }
            if (resolved.isRateable) {
                loadRating(resolved, refresh = false)
            }
        }
    }

    fun toggleReveal() {
        val currentState = _state.value
        val id = currentState.game?.id ?: return
        if (!currentState.spoilerProtected) return
        viewModelScope.launch {
            if (preferences.current().isRevealed(id)) {
                preferences.hideAgain(id)
            } else {
                preferences.reveal(id)
            }
        }
    }

    fun retry() {
        val game = _state.value.game ?: return
        if (!game.isRateable) return
        ratingJob?.cancel()
        _state.update { it.copy(loading = true, ratingFailed = false) }
        ratingJob = viewModelScope.launch { loadRating(game, refresh = true) }
    }

    private suspend fun loadRating(game: Game, refresh: Boolean = false) {
        repository.rating(game, refresh).fold(
            onSuccess = { rated ->
                _state.update {
                    it.copy(
                        game = it.game?.copy(actionScore = rated.actionScore),
                        insights = rated.insights,
                        loading = false,
                        ratingFailed = false,
                    )
                }
            },
            onFailure = {
                _state.update { it.copy(loading = false, ratingFailed = true) }
            },
        )
    }
}
