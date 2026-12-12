package com.usfootballreplayguide.core.data.cache

import com.usfootballreplayguide.core.model.ActionScore
import com.usfootballreplayguide.core.model.Game
import com.usfootballreplayguide.core.model.GameInsights
import com.usfootballreplayguide.core.model.SeasonWeek
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Instant

/** Default in-memory cache, used by tests and the CLI. */
class InMemoryGameDataCache : GameDataCache {

    private val mutex = Mutex()
    private val schedules = mutableMapOf<SeasonWeek, CachedSchedule>()
    private val ratings = mutableMapOf<String, CachedRating>()

    override suspend fun schedule(week: SeasonWeek): CachedSchedule? = mutex.withLock {
        schedules[week]
    }

    override suspend fun putSchedule(week: SeasonWeek, games: List<Game>, fetchedAt: Instant) {
        mutex.withLock { schedules[week] = CachedSchedule(games, fetchedAt) }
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

    override suspend fun clear() {
        mutex.withLock {
            schedules.clear()
            ratings.clear()
        }
    }
}
