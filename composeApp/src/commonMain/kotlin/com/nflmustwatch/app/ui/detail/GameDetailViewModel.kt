package com.nflmustwatch.app.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nflmustwatch.core.data.GameRepository
import com.nflmustwatch.core.data.settings.AppPreferences
import com.nflmustwatch.core.data.settings.UserSettings
import com.nflmustwatch.core.model.Game
import com.nflmustwatch.core.model.GameInsights
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class GameDetailViewModel(
    private val repository: GameRepository,
    private val preferences: AppPreferences,
    game: Game,
) : ViewModel() {

    data class UiState(
        val game: Game,
        val insights: GameInsights? = null,
        val loading: Boolean = false,
        val ratingFailed: Boolean = false,
        val settings: UserSettings = UserSettings(),
    ) {
        val revealed: Boolean get() = settings.isRevealed(game.id)
    }

    private val _state = MutableStateFlow(UiState(game = game, loading = game.isRateable))
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            preferences.settings.collect { settings ->
                _state.update { it.copy(settings = settings) }
            }
        }
        if (game.isRateable) {
            viewModelScope.launch { loadRating(game) }
        }
    }

    fun toggleReveal() {
        val gameId = _state.value.game.id
        viewModelScope.launch {
            if (preferences.current().isRevealed(gameId)) {
                preferences.hideAgain(gameId)
            } else {
                preferences.reveal(gameId)
            }
        }
    }

    fun retry() {
        val game = _state.value.game
        if (!game.isRateable) return
        _state.update { it.copy(loading = true, ratingFailed = false) }
        viewModelScope.launch { loadRating(game, refresh = true) }
    }

    private suspend fun loadRating(game: Game, refresh: Boolean = false) {
        repository.rating(game, refresh).fold(
            onSuccess = { rated ->
                _state.update {
                    it.copy(
                        game = it.game.copy(
                            interest = rated.score,
                            actionScore = rated.actionScore,
                        ),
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
