package com.nflmustwatch.core.data.settings

import com.nflmustwatch.core.model.InterestTier
import kotlinx.coroutines.flow.Flow

/**
 * User settings. The platform layer supplies the storage (DataStore on Android), `core` only
 * describes what is stored.
 */
interface AppPreferences {

    val settings: Flow<UserSettings>

    suspend fun current(): UserSettings

    suspend fun setSpoilerFree(enabled: Boolean)

    suspend fun setDigestEnabled(enabled: Boolean)

    /** Local hour, 0..23, at which the morning digest is delivered. */
    suspend fun setDigestHour(hour: Int)

    suspend fun setDigestThreshold(threshold: Int)

    /** Remembers that the user chose to see this game's score, so it stays revealed. */
    suspend fun reveal(gameId: String)

    suspend fun hideAgain(gameId: String)
}

data class UserSettings(
    /** Hide every score and outcome until the user asks. On by default: no spoilers, ever. */
    val spoilerFree: Boolean = true,
    val digestEnabled: Boolean = true,
    val digestHour: Int = 8,
    /** Minimum interest score for a game to make the morning notification. */
    val digestThreshold: Int = InterestTier.RECOMMENDED_FROM,
    val revealedGameIds: Set<String> = emptySet(),
) {
    fun isRevealed(gameId: String): Boolean = !spoilerFree || gameId in revealedGameIds
}
