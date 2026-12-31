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

package com.usfootballreplayguide.core.data

import com.usfootballreplayguide.core.data.cache.FeedMetadata
import com.usfootballreplayguide.core.model.ActionScore
import com.usfootballreplayguide.core.model.Game
import com.usfootballreplayguide.core.model.GameInsights
import com.usfootballreplayguide.core.model.SeasonWeek
import kotlin.time.Instant

/** Everything the UI and the background worker need from the data layer. */
interface GameRepository : AutoCloseable {

    /** The week the feed currently points to, falling back to a local estimate when offline. */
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

    /** Games that kicked off in `[from, until)`, rated and sorted best-first. Backs the morning digest. */
    suspend fun ratedGamesOn(from: Instant, until: Instant): Result<List<Game>>

    /** Timestamps of the last feed download and the feed's own generation, if cached. */
    suspend fun feedMetadata(): FeedMetadata? = null

    override fun close() = Unit
}

data class RatedGame(val gameId: String, val actionScore: ActionScore, val insights: GameInsights)
