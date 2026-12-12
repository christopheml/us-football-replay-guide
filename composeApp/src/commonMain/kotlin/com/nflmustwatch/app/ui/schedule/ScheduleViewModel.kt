package com.nflmustwatch.app.ui.schedule

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nflmustwatch.core.data.GameRepository
import com.nflmustwatch.core.data.settings.AppPreferences
import com.nflmustwatch.core.data.settings.UserSettings
import com.nflmustwatch.core.domain.SeasonCalendar
import com.nflmustwatch.core.model.Game
import com.nflmustwatch.core.model.SeasonWeek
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
        val selectedWeek: SeasonWeek? = null,
        val games: List<Game> = emptyList(),
        val loading: Boolean = true,
        val ratingInProgress: Boolean = false,
        val failed: Boolean = false,
        val settings: UserSettings = UserSettings(),
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var ratingJob: Job? = null

    init {
        viewModelScope.launch {
            preferences.settings.collect { settings ->
                _state.update { it.copy(settings = settings) }
            }
        }
        viewModelScope.launch {
            val current = repository.currentWeek()
            _state.update {
                it.copy(weeks = SeasonCalendar.weeksOf(current.year), selectedWeek = current)
            }
            load(current, refresh = false)
        }
    }

    fun selectWeek(week: SeasonWeek) {
        if (week == _state.value.selectedWeek) return
        _state.update {
            it.copy(selectedWeek = week, games = emptyList(), loading = true, failed = false)
        }
        viewModelScope.launch { load(week, refresh = false) }
    }

    fun refresh() {
        val week = _state.value.selectedWeek ?: return
        viewModelScope.launch { load(week, refresh = true) }
    }

    fun toggleReveal(game: Game) {
        viewModelScope.launch {
            val settings = preferences.current()
            if (settings.isRevealed(
                    game.id,
                )
            ) {
                preferences.hideAgain(game.id)
            } else {
                preferences.reveal(game.id)
            }
        }
    }

    private suspend fun load(week: SeasonWeek, refresh: Boolean) {
        _state.update { it.copy(loading = true, failed = false) }
        val result = repository.schedule(week, refresh)
        result.fold(
            onSuccess = { games ->
                _state.update { it.copy(games = games, loading = false, failed = false) }
                rate(games, refresh)
            },
            onFailure = {
                _state.update { it.copy(loading = false, failed = true) }
            },
        )
    }

    /** Ratings land one by one, so the list stays usable while the box scores are fetched. */
    private fun rate(games: List<Game>, refresh: Boolean) {
        ratingJob?.cancel()
        val pending = games.filter {
            it.isRateable &&
                (it.interest == null || it.actionScore == null)
        }
        if (pending.isEmpty()) return
        _state.update { it.copy(ratingInProgress = true) }
        ratingJob = viewModelScope.launch {
            repository.rateWeek(pending, refresh) { rated ->
                _state.update { state ->
                    state.copy(
                        games = state.games.map { game ->
                            if (game.id == rated.gameId) {
                                game.copy(interest = rated.score, actionScore = rated.actionScore)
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
