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

    suspend fun clear()
}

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
        const val CURRENT_SCHEMA_VERSION = 2
    }
}
