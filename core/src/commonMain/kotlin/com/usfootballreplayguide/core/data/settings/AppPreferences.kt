package com.usfootballreplayguide.core.data.settings

import com.usfootballreplayguide.core.domain.SeasonCalendar
import com.usfootballreplayguide.core.model.ActionVerdict
import com.usfootballreplayguide.core.model.Game
import com.usfootballreplayguide.core.model.SeasonWeek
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
    val digestEnabled: Boolean = true,
    val digestHour: Int = 8,
    /** Minimum action verdict for a game to make the morning notification. */
    val actionDigestMinimum: ActionDigestMinimum = ActionDigestMinimum.ONE_STAR,
    val lastDigestDate: String? = null,
    val revealedGameIds: Set<String> = emptySet(),
) {
    fun isRevealed(gameId: String): Boolean = gameId in revealedGameIds

    /**
     * Scores for the current and previous weeks stay hidden unless manually revealed; older weeks
     * are shown automatically. While [currentWeek] is unknown, scores stay hidden conservatively.
     */
    fun isRevealed(game: Game, currentWeek: SeasonWeek?): Boolean = game.id in revealedGameIds ||
        (currentWeek != null && !SeasonCalendar.isSpoilerProtected(game.week, currentWeek))
}
