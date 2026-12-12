package com.nflmustwatch.core.domain

import com.nflmustwatch.core.data.GameRepository
import com.nflmustwatch.core.data.settings.AppPreferences
import com.nflmustwatch.core.model.ActionVerdict
import com.nflmustwatch.core.model.Game
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/**
 * Builds the "what was worth watching yesterday" list that the morning notification shows.
 *
 * The digest is structurally spoiler-free: [Entry] only carries the matchup and the spoiler-free
 * [ActionVerdict] — never scores, records, overtime indicators, or numeric breakdown values.
 */
class MustWatchDigest(
    private val repository: GameRepository,
    private val preferences: AppPreferences,
    private val clock: Clock = Clock.System,
) {

    suspend fun forYesterday(
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): Result<Digest> {
        val today = clock.now().toLocalDateTime(timeZone).date
        val yesterday = today.minus(1, DateTimeUnit.DAY)
        return forDate(yesterday, timeZone).map { it.copy(generatedOn = today) }
    }

    suspend fun forDate(
        date: LocalDate,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): Result<Digest> {
        val settings = preferences.current()
        return repository.ratedGamesOn(date, timeZone).map { games ->
            val picks = games
                .filter { game ->
                    game.actionScore?.verdict?.let {
                        settings.actionDigestMinimum.matches(it)
                    } == true
                }
                .sortedWith(
                    compareBy<Game> { it.actionScore?.verdict?.ordinal ?: Int.MAX_VALUE }
                        .thenByDescending { game ->
                            if (game.actionScore?.verdict?.isFullWatch == true) {
                                game.actionScore.value
                            } else {
                                0.0
                            }
                        }
                        .thenByDescending { it.kickoff },
                )
                .mapNotNull { game ->
                    val verdict = game.actionScore?.verdict ?: return@mapNotNull null
                    Entry(gameId = game.id, matchup = game.matchup, verdict = verdict)
                }
            Digest(
                date = date,
                generatedOn = date,
                games = picks,
                allGamesPlayed = games.size,
            )
        }
    }

    /** Spoiler-free projection of a rated game for notifications and summaries. */
    data class Entry(val gameId: String, val matchup: String, val verdict: ActionVerdict)

    data class Digest(
        val date: LocalDate,
        val generatedOn: LocalDate,
        /** Games matching the user's minimum verdict, best first. Structurally spoiler-free. */
        val games: List<Entry>,
        val allGamesPlayed: Int,
    ) {
        val isEmpty: Boolean get() = games.isEmpty()
        val best: Entry? get() = games.firstOrNull()
    }
}
