package com.nflmustwatch.core.data.cache

import com.nflmustwatch.core.model.ActionScore
import com.nflmustwatch.core.model.Game
import com.nflmustwatch.core.model.GameInsights
import com.nflmustwatch.core.model.InterestScore
import com.nflmustwatch.core.model.SeasonWeek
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

    suspend fun rating(gameId: String): CachedRating?

    suspend fun putRating(
        gameId: String,
        score: InterestScore,
        insights: GameInsights,
        actionScore: ActionScore? = null,
    )

    suspend fun allRatings(): Map<String, CachedRating>

    suspend fun clear()
}

@Serializable
data class CachedSchedule(val games: List<Game>, val fetchedAt: Instant)

@Serializable
data class CachedRating(
    val score: InterestScore,
    val insights: GameInsights,
    val actionScore: ActionScore? = null,
)
