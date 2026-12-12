package com.nflmustwatch.core.model

import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
data class Game(
    val id: String,
    val week: SeasonWeek,
    val kickoff: Instant,
    val home: Team,
    val away: Team,
    val status: GameStatus,
    val venue: String? = null,
    val broadcast: String? = null,
    /** National prime time window (Thursday/Sunday/Monday night). Feeds the "stakes" criterion. */
    val isPrimetime: Boolean = false,
    val isConferenceGame: Boolean = false,
    /** Null until the user asks for it, or while spoiler-free mode hides it. */
    val result: GameResult? = null,
    /** Null for games that have not been rated yet (not finished, or still loading). */
    val interest: InterestScore? = null,
    /** Alternative cumulative action score; only [ActionScore.verdict] is spoiler-free. */
    val actionScore: ActionScore? = null,
) {
    /** `SF @ SEA`, the spoiler-free way to name a game. */
    val matchup: String get() = "${away.abbreviation} @ ${home.abbreviation}"

    val isRateable: Boolean get() = status.isFinal
}
