package com.nflmustwatch.core.data.settings

import com.nflmustwatch.core.model.ActionVerdict
import kotlinx.coroutines.flow.Flow

/** Minimum action-scorer verdict required for a game to appear in the morning notification. */
enum class ActionDigestMinimum(val minimumVerdict: ActionVerdict) {
    THREE_STARS(ActionVerdict.WATCH_THREE_STARS),
    TWO_STARS(ActionVerdict.WATCH_TWO_STARS),
    ONE_STAR(ActionVerdict.WATCH_ONE_STAR),
    HIGHLIGHTS(ActionVerdict.HIGHLIGHTS_ONLY),
    ;

    fun matches(verdict: ActionVerdict): Boolean = verdict.priority <= minimumVerdict.priority
}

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

    suspend fun setActionDigestMinimum(minimum: ActionDigestMinimum)

    /** Records the local ISO date (`YYYY-MM-DD`) on which a morning digest was last shown. */
    suspend fun setLastDigestDate(date: String)

    /** Remembers that the user chose to see this game's score, so it stays revealed. */
    suspend fun reveal(gameId: String)

    suspend fun hideAgain(gameId: String)
}

data class UserSettings(
    /** Hide every score and outcome until the user asks. On by default: no spoilers, ever. */
    val spoilerFree: Boolean = true,
    val digestEnabled: Boolean = true,
    val digestHour: Int = 8,
    /** Minimum action verdict for a game to make the morning notification. */
    val actionDigestMinimum: ActionDigestMinimum = ActionDigestMinimum.ONE_STAR,
    val lastDigestDate: String? = null,
    val revealedGameIds: Set<String> = emptySet(),
) {
    fun isRevealed(gameId: String): Boolean = !spoilerFree || gameId in revealedGameIds
}
