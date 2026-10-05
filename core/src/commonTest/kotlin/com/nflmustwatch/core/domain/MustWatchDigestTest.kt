package com.nflmustwatch.core.domain

import com.nflmustwatch.core.data.GameRepository
import com.nflmustwatch.core.data.RatedGame
import com.nflmustwatch.core.data.settings.InMemoryAppPreferences
import com.nflmustwatch.core.data.settings.UserSettings
import com.nflmustwatch.core.model.Game
import com.nflmustwatch.core.model.GameResult
import com.nflmustwatch.core.model.GameState
import com.nflmustwatch.core.model.GameStatus
import com.nflmustwatch.core.model.InterestScore
import com.nflmustwatch.core.model.InterestTier
import com.nflmustwatch.core.model.SeasonPhase
import com.nflmustwatch.core.model.SeasonWeek
import com.nflmustwatch.core.model.Team
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class MustWatchDigestTest {

    private val timeZone = TimeZone.of("America/New_York")
    private val week = SeasonWeek(2025, SeasonPhase.REGULAR, 3)

    private class FakeRepository(private val games: List<Game>) : GameRepository {
        var requestedDate: LocalDate? = null
        override suspend fun currentWeek() = SeasonWeek(2025, SeasonPhase.REGULAR, 3)
        override suspend fun schedule(week: SeasonWeek, refresh: Boolean) = Result.success(games)
        override suspend fun rating(game: Game, refresh: Boolean): Result<RatedGame> =
            Result.failure(UnsupportedOperationException())
        override suspend fun rateWeek(
            games: List<Game>,
            refresh: Boolean,
            onRated: suspend (RatedGame) -> Unit,
        ) = Unit
        override suspend fun ratedGamesOn(date: LocalDate, timeZone: TimeZone): Result<List<Game>> {
            requestedDate = date
            return Result.success(games)
        }
    }

    private fun game(id: String, score: Int?, home: String, away: String): Game = Game(
        id = id,
        week = week,
        kickoff = Instant.parse("2025-09-21T17:00:00Z"),
        home = Team(
            id = "h$id",
            abbreviation = home,
            displayName = home,
            shortName = home,
            record = "3-0",
        ),
        away = Team(
            id = "a$id",
            abbreviation = away,
            displayName = away,
            shortName = away,
            record = "1-2",
        ),
        status = GameStatus(state = GameState.FINAL, period = 4),
        result = GameResult(homeScore = 31, awayScore = 28, winnerTeamId = "h$id"),
        interest = score?.let { InterestScore(value = it, tier = InterestTier.of(it)) },
    )

    private val games = listOf(
        game("1", 55, "SEA", "SF"),
        game("2", 88, "BUF", "KC"),
        game("3", 72, "DET", "GB"),
        game("4", null, "NYJ", "NE"),
    )

    @Test
    fun `keeps only the games above the threshold best first`() = runTest {
        val digest = MustWatchDigest(
            repository = FakeRepository(games),
            preferences = InMemoryAppPreferences(UserSettings(digestThreshold = 60)),
        ).forDate(LocalDate(2025, 9, 21), timeZone)

        assertEquals(listOf("2", "3"), digest.games.map { it.id })
        assertEquals("KC @ BUF", digest.best?.matchup)
        assertEquals(4, digest.allGamesPlayed)
    }

    @Test
    fun `a notification can never leak a score`() = runTest {
        val digest = MustWatchDigest(
            repository = FakeRepository(games),
            preferences = InMemoryAppPreferences(UserSettings(digestThreshold = 0)),
        ).forDate(LocalDate(2025, 9, 21), timeZone)

        assertTrue(digest.games.isNotEmpty())
        digest.games.forEach { game ->
            assertNull(game.result, "${game.matchup} still carries its score")
            // A 3-0 next to a 1-2 says who won just as loudly as the score does.
            assertNull(game.home.record, "${game.matchup} still carries a record")
            assertNull(game.away.record, "${game.matchup} still carries a record")
        }
    }

    @Test
    fun `a quiet day produces an empty digest`() = runTest {
        val digest = MustWatchDigest(
            repository = FakeRepository(listOf(game("1", 20, "SEA", "SF"))),
            preferences = InMemoryAppPreferences(UserSettings(digestThreshold = 60)),
        ).forDate(LocalDate(2025, 9, 21), timeZone)

        assertTrue(digest.isEmpty)
        assertNull(digest.best)
    }

    @Test
    fun `the morning digest looks at yesterday`() = runTest {
        val repository = FakeRepository(games)
        val clock = object : Clock {
            override fun now(): Instant = Instant.parse("2025-09-22T12:30:00Z")
        }

        MustWatchDigest(repository, InMemoryAppPreferences(), clock).forYesterday(timeZone)

        assertEquals(LocalDate(2025, 9, 21), repository.requestedDate)
    }
}
