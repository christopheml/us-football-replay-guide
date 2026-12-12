package com.nflmustwatch.core.domain

import com.nflmustwatch.core.data.GameRepository
import com.nflmustwatch.core.data.settings.AppPreferences
import com.nflmustwatch.core.data.settings.ScoringMode
import com.nflmustwatch.core.model.Game
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

/**
 * Builds the "what was worth watching yesterday" list that the morning notification shows.
 *
 * The digest is deliberately spoiler-free: it names the matchups and their ratings, never the
 * scores.
 */
class MustWatchDigest(
    private val repository: GameRepository,
    private val preferences: AppPreferences,
    private val clock: Clock = Clock.System,
) {

    suspend fun forYesterday(timeZone: TimeZone = TimeZone.currentSystemDefault()): Digest {
        val today = clock.now().toLocalDateTime(timeZone).date
        val yesterday = (clock.now() - 1.days).toLocalDateTime(timeZone).date
        return forDate(yesterday, timeZone).copy(generatedOn = today)
    }

    suspend fun forDate(
        date: LocalDate,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): Digest {
        val settings = preferences.current()
        val games = repository.ratedGamesOn(date, timeZone).getOrElse { emptyList() }
        val filtered = when (settings.scoringMode) {
            ScoringMode.CLASSIC ->
                games
                    .filter { (it.interest?.value ?: 0) >= settings.digestThreshold }
                    .sortedByDescending { it.interest?.value ?: 0 }

            ScoringMode.ACTION ->
                games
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
        }
        val picks = filtered
            // Drop everything that could spoil a game: the score, and the season records, which
            // give the winner away just as surely.
            .map {
                it.copy(
                    result = null,
                    home = it.home.copy(record = null),
                    away = it.away.copy(record = null),
                )
            }
        return Digest(
            date = date,
            generatedOn = date,
            games = picks,
            allGamesPlayed = games.size,
            scoringMode = settings.scoringMode,
        )
    }

    data class Digest(
        val date: LocalDate,
        val generatedOn: LocalDate,
        /** Games above the user's threshold, best first. Never carries revealed scores. */
        val games: List<Game>,
        val allGamesPlayed: Int,
        val scoringMode: ScoringMode = ScoringMode.ACTION,
    ) {
        val isEmpty: Boolean get() = games.isEmpty()
        val best: Game? get() = games.firstOrNull()
    }
}
