package com.nflmustwatch.app.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nflmustwatch.core.data.GameRepository
import com.nflmustwatch.core.data.settings.AppPreferences
import com.nflmustwatch.core.data.settings.UserSettings
import com.nflmustwatch.core.model.Game
import com.nflmustwatch.core.model.GameInsights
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
        val insights: GameInsights? = null,
        val loading: Boolean = false,
        val ratingFailed: Boolean = false,
        val notFound: Boolean = false,
        val settings: UserSettings = UserSettings(),
    ) {
        val revealed: Boolean get() = game != null && settings.isRevealed(game.id)
    }

    private val _state = MutableStateFlow(
        UiState(
            game = initialGame,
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
        val id = _state.value.game?.id ?: return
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
