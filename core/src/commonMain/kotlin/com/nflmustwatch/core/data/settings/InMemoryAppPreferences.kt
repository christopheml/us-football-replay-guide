package com.nflmustwatch.core.data.settings

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** Non-persistent settings, used by tests and as the iOS placeholder. */
class InMemoryAppPreferences(initial: UserSettings = UserSettings()) : AppPreferences {

    private val state = MutableStateFlow(initial)

    override val settings: StateFlow<UserSettings> = state

    override suspend fun current(): UserSettings = state.value

    override suspend fun setSpoilerFree(enabled: Boolean) = state.update {
        it.copy(spoilerFree = enabled)
    }

    override suspend fun setScoringMode(mode: ScoringMode) = state.update {
        it.copy(scoringMode = mode)
    }

    override suspend fun setDigestEnabled(enabled: Boolean) = state.update {
        it.copy(digestEnabled = enabled)
    }

    override suspend fun setDigestHour(hour: Int) =
        state.update { it.copy(digestHour = hour.coerceIn(0, 23)) }

    override suspend fun setDigestThreshold(threshold: Int) =
        state.update { it.copy(digestThreshold = threshold.coerceIn(0, 100)) }

    override suspend fun setActionDigestMinimum(minimum: ActionDigestMinimum) =
        state.update { it.copy(actionDigestMinimum = minimum) }

    override suspend fun reveal(gameId: String) =
        state.update { it.copy(revealedGameIds = it.revealedGameIds + gameId) }

    override suspend fun hideAgain(gameId: String) =
        state.update { it.copy(revealedGameIds = it.revealedGameIds - gameId) }
}
