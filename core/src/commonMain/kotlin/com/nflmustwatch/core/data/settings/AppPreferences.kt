package com.nflmustwatch.core.data.settings

import com.nflmustwatch.core.model.ActionVerdict
import com.nflmustwatch.core.model.InterestTier
import kotlinx.coroutines.flow.Flow

/** Which scoring engine drives the UI, shortlist and morning notification. */
enum class ScoringMode {
    /** Original 0-100 weighted-average score. */
    CLASSIC,

    /** Cumulative action score: À voir ★..★★★ / Highlights uniquement / À zapper. */
    ACTION,
}

/** Minimum action-scorer verdict required for a game to appear in the morning notification. */
enum class ActionDigestMinimum(val minimumVerdict: ActionVerdict) {
    THREE_STARS(ActionVerdict.WATCH_THREE_STARS),
    TWO_STARS(ActionVerdict.WATCH_TWO_STARS),
    ONE_STAR(ActionVerdict.WATCH_ONE_STAR),
    HIGHLIGHTS(ActionVerdict.HIGHLIGHTS_ONLY),
    ;

    fun matches(verdict: ActionVerdict): Boolean = verdict.ordinal <= minimumVerdict.ordinal
}

/**
 * User settings. The platform layer supplies the storage (DataStore on Android), `core` only
 * describes what is stored.
 */
interface AppPreferences {

    val settings: Flow<UserSettings>

    suspend fun current(): UserSettings

    suspend fun setSpoilerFree(enabled: Boolean)

    suspend fun setScoringMode(mode: ScoringMode)

    suspend fun setDigestEnabled(enabled: Boolean)

    /** Local hour, 0..23, at which the morning digest is delivered. */
    suspend fun setDigestHour(hour: Int)

    suspend fun setDigestThreshold(threshold: Int)

    suspend fun setActionDigestMinimum(minimum: ActionDigestMinimum)

    /** Remembers that the user chose to see this game's score, so it stays revealed. */
    suspend fun reveal(gameId: String)

    suspend fun hideAgain(gameId: String)
}

data class UserSettings(
    /** Hide every score and outcome until the user asks. On by default: no spoilers, ever. */
    val spoilerFree: Boolean = true,
    val scoringMode: ScoringMode = ScoringMode.ACTION,
    val digestEnabled: Boolean = true,
    val digestHour: Int = 8,
    /** Minimum interest score for a game to make the morning notification in [ScoringMode.CLASSIC]. */
    val digestThreshold: Int = InterestTier.RECOMMENDED_FROM,
    /** Minimum action verdict for a game to make the morning notification in [ScoringMode.ACTION]. */
    val actionDigestMinimum: ActionDigestMinimum = ActionDigestMinimum.ONE_STAR,
    val revealedGameIds: Set<String> = emptySet(),
) {
    fun isRevealed(gameId: String): Boolean = !spoilerFree || gameId in revealedGameIds
}
