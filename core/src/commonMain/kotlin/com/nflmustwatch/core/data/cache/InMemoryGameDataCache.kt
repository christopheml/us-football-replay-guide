package com.nflmustwatch.core.data.cache

import com.nflmustwatch.core.model.ActionScore
import com.nflmustwatch.core.model.Game
import com.nflmustwatch.core.model.GameInsights
import com.nflmustwatch.core.model.InterestScore
import com.nflmustwatch.core.model.SeasonWeek
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Instant

/** Default cache: good enough for tests and for iOS until a persistent one is wired in. */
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

    override suspend fun rating(gameId: String): CachedRating? = mutex.withLock { ratings[gameId] }

    override suspend fun putRating(
        gameId: String,
        score: InterestScore,
        insights: GameInsights,
        actionScore: ActionScore?,
    ) {
        mutex.withLock { ratings[gameId] = CachedRating(score, insights, actionScore) }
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
