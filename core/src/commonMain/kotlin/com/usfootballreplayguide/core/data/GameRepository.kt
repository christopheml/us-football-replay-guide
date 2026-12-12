package com.usfootballreplayguide.core.data

import com.usfootballreplayguide.core.model.ActionScore
import com.usfootballreplayguide.core.model.Game
import com.usfootballreplayguide.core.model.GameInsights
import com.usfootballreplayguide.core.model.SeasonWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

/** Everything the UI and the background worker need from the data layer. */
interface GameRepository : AutoCloseable {

    /** The week ESPN is currently showing, falling back to a local estimate when offline. */
    suspend fun currentWeek(): SeasonWeek

    /** Last resolved current week in memory, if available without triggering I/O. */
    fun cachedCurrentWeek(): SeasonWeek? = null

    /** All games of [week], with cached ratings attached. Served from cache unless [refresh] is true. */
    suspend fun schedule(week: SeasonWeek, refresh: Boolean = false): Result<List<Game>>

    /** Looks up a previously loaded game from the local cache, with any cached rating attached. */
    suspend fun cachedGame(gameId: String): Game? = null

    /** Rates one finished game, using the cached rating when there is one. */
    suspend fun rating(game: Game, refresh: Boolean = false): Result<RatedGame>

    /** Rates every finished game of [week], reporting each rating as it lands. */
    suspend fun rateWeek(
        games: List<Game>,
        refresh: Boolean = false,
        onRated: suspend (RatedGame) -> Unit,
    )

    /** Games that kicked off on [date] (local time), rated. Backs the morning digest. */
    suspend fun ratedGamesOn(date: LocalDate, timeZone: TimeZone): Result<List<Game>>

    override fun close() = Unit
}

data class RatedGame(val gameId: String, val actionScore: ActionScore, val insights: GameInsights)
