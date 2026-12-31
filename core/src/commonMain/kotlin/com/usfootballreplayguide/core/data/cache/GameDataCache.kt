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

package com.usfootballreplayguide.core.data.cache

import com.usfootballreplayguide.core.model.ActionScore
import com.usfootballreplayguide.core.model.Game
import com.usfootballreplayguide.core.model.GameInsights
import com.usfootballreplayguide.core.model.SeasonWeek
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/**
 * Persistence contract for everything the app fetches. Implemented in memory here and backed by
 * a file on Android, which keeps `core` free of any platform storage API.
 *
 * Rating a finished game costs one extra request per game, so a cache is what makes the season
 * view usable — a final score never changes, its rating never needs recomputing.
 */
interface GameDataCache {

    suspend fun schedule(week: SeasonWeek): CachedSchedule?

    suspend fun putSchedule(week: SeasonWeek, games: List<Game>, fetchedAt: Instant)

    suspend fun putWeek(
        week: SeasonWeek,
        games: List<Game>,
        ratings: Map<String, CachedRating>,
        fetchedAt: Instant,
    )

    suspend fun game(gameId: String): Game?

    suspend fun rating(gameId: String): CachedRating?

    suspend fun putRating(
        gameId: String,
        actionScore: ActionScore,
        insights: GameInsights,
        fetchedAt: Instant? = null,
        schemaVersion: Int = CachedRating.CURRENT_SCHEMA_VERSION,
    )

    suspend fun allRatings(): Map<String, CachedRating>

    suspend fun feedMetadata(): FeedMetadata? = null

    suspend fun putFeedMetadata(metadata: FeedMetadata) = Unit

    suspend fun clear()
}

@Serializable
data class FeedMetadata(val fetchedAt: Instant? = null, val generatedAt: Instant? = null)

@Serializable
data class CachedSchedule(val games: List<Game>, val fetchedAt: Instant)

@Serializable
data class CachedRating(
    val actionScore: ActionScore,
    val insights: GameInsights,
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val fetchedAt: Instant? = null,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 3
    }
}
