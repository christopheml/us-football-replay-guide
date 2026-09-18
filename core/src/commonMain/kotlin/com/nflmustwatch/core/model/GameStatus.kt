package com.nflmustwatch.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class GameState { SCHEDULED, IN_PROGRESS, FINAL, POSTPONED }

/**
 * Progress of a game. Deliberately free of any score information so it can always be rendered,
 * even in spoiler-free mode.
 */
@Serializable
data class GameStatus(
    val state: GameState,
    /** Quarter number, 5+ meaning overtime. Zero before kickoff. */
    val period: Int = 0,
    val displayClock: String? = null,
    val wentToOvertime: Boolean = false,
) {
    val isFinal: Boolean get() = state == GameState.FINAL
    val isLive: Boolean get() = state == GameState.IN_PROGRESS
}
