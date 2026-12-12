package com.usfootballreplayguide.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class GameState { SCHEDULED, IN_PROGRESS, FINAL, POSTPONED }

/**
 * Progress of a game. Score-free, though [wentToOvertime] and overtime [period] values (`>= 5`)
 * imply the game was tied after regulation and must remain hidden until the game is revealed.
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
}
