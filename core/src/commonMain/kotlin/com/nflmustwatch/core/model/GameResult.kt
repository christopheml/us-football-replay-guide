package com.nflmustwatch.core.model

import kotlinx.serialization.Serializable

/**
 * Everything that spoils a game. Kept in a dedicated type so the UI can simply refuse to render
 * this object while spoiler-free mode is on: no score can leak from [Game] itself.
 */
@Serializable
data class GameResult(
    val homeScore: Int,
    val awayScore: Int,
    val winnerTeamId: String?,
) {
    val totalPoints: Int get() = homeScore + awayScore
    val margin: Int get() = (homeScore - awayScore).let { if (it < 0) -it else it }
    val isTie: Boolean get() = homeScore == awayScore
}
