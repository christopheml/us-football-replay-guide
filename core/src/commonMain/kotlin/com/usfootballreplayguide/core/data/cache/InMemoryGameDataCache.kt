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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Instant

/** Default in-memory cache, used by tests. */
class InMemoryGameDataCache : GameDataCache {

    private val mutex = Mutex()
    private val schedules = mutableMapOf<SeasonWeek, CachedSchedule>()
    private val ratings = mutableMapOf<String, CachedRating>()
    private var metadata: FeedMetadata? = null

    override suspend fun schedule(week: SeasonWeek): CachedSchedule? = mutex.withLock {
        schedules[week]
    }

    override suspend fun putSchedule(week: SeasonWeek, games: List<Game>, fetchedAt: Instant) {
        mutex.withLock { schedules[week] = CachedSchedule(games, fetchedAt) }
    }

    override suspend fun putWeek(
        week: SeasonWeek,
        games: List<Game>,
        ratings: Map<String, CachedRating>,
        fetchedAt: Instant,
    ) {
        mutex.withLock {
            schedules[week] = CachedSchedule(games, fetchedAt)
            this.ratings.putAll(ratings)
        }
    }

    override suspend fun game(gameId: String): Game? = mutex.withLock {
        schedules.values.firstNotNullOfOrNull { cached ->
            cached.games.firstOrNull { it.id == gameId }
        }
    }

    override suspend fun rating(gameId: String): CachedRating? = mutex.withLock { ratings[gameId] }

    override suspend fun putRating(
        gameId: String,
        actionScore: ActionScore,
        insights: GameInsights,
        fetchedAt: Instant?,
        schemaVersion: Int,
    ) {
        mutex.withLock {
            ratings[gameId] = CachedRating(
                actionScore = actionScore,
                insights = insights,
                schemaVersion = schemaVersion,
                fetchedAt = fetchedAt,
            )
        }
    }

    override suspend fun allRatings(): Map<String, CachedRating> = mutex.withLock {
        ratings.toMap()
    }

    override suspend fun feedMetadata(): FeedMetadata? = mutex.withLock { metadata }

    override suspend fun putFeedMetadata(metadata: FeedMetadata) {
        mutex.withLock { this.metadata = metadata }
    }

    override suspend fun clear() {
        mutex.withLock {
            schedules.clear()
            ratings.clear()
            metadata = null
        }
    }
}
