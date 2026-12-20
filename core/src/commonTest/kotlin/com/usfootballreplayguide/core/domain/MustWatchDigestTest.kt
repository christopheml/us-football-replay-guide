/*
 * Copyright (C) 2026 Christophe Michel
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * This file is part of US Football Replay Guide.
 *
 * US Football Replay Guide is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * US Football Replay Guide is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with US Football Replay Guide. If not, see <https://www.gnu.org/licenses/>.
 */

package com.usfootballreplayguide.core.domain

import com.usfootballreplayguide.core.data.GameRepository
import com.usfootballreplayguide.core.data.RatedGame
import com.usfootballreplayguide.core.data.settings.ActionDigestMinimum
import com.usfootballreplayguide.core.data.settings.InMemoryAppPreferences
import com.usfootballreplayguide.core.data.settings.UserSettings
import com.usfootballreplayguide.core.model.ActionScore
import com.usfootballreplayguide.core.model.ActionVerdict
import com.usfootballreplayguide.core.model.Game
import com.usfootballreplayguide.core.model.GameResult
import com.usfootballreplayguide.core.model.GameState
import com.usfootballreplayguide.core.model.GameStatus
import com.usfootballreplayguide.core.model.SeasonPhase
import com.usfootballreplayguide.core.model.SeasonWeek
import com.usfootballreplayguide.core.model.Team
import com.usfootballreplayguide.core.model.actionGameComparator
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

    private class FakeRepository(
        private val games: List<Game>,
        private val failure: Throwable? = null,
    ) : GameRepository {
        var requestedFrom: Instant? = null
        var requestedUntil: Instant? = null
        override suspend fun currentWeek() = SeasonWeek(2025, SeasonPhase.REGULAR, 3)
        override suspend fun schedule(week: SeasonWeek, refresh: Boolean) = Result.success(games)
        override suspend fun rating(game: Game, refresh: Boolean): Result<RatedGame> =
            Result.failure(UnsupportedOperationException())
        override suspend fun rateWeek(
            games: List<Game>,
            refresh: Boolean,
            onRated: suspend (RatedGame) -> Unit,
        ) = Unit
        override suspend fun ratedGamesOn(from: Instant, until: Instant): Result<List<Game>> {
            requestedFrom = from
            requestedUntil = until
            return failure?.let { Result.failure(it) }
                ?: Result.success(games.sortedWith(actionGameComparator()))
        }
    }

    private fun game(
        id: String,
        home: String,
        away: String,
        actionVerdict: ActionVerdict?,
        actionValue: Double = 0.0,
    ): Game = Game(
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
        actionScore = actionVerdict?.let {
            ActionScore(
                value = actionValue,
                verdict = it,
                positivePoints = actionValue,
                negativePoints = 0.0,
                suspenseMultiplier = 1.0,
                isBlowout = false,
                cappedByBlowout = false,
            )
        },
    )

    private val games = listOf(
        game("1", "SEA", "SF", ActionVerdict.HIGHLIGHTS_ONLY, 60.0),
        game("2", "BUF", "KC", ActionVerdict.WATCH_THREE_STARS, 92.0),
        game("3", "DET", "GB", ActionVerdict.WATCH_ONE_STAR, 73.0),
        game("4", "NYJ", "NE", null),
        game("5", "MIA", "LV", ActionVerdict.SKIP, 25.0),
    )

    @Test
    fun `filters by action verdict tier best first`() = runTest {
        val watchOnly = MustWatchDigest(
            repository = FakeRepository(games),
            preferences = InMemoryAppPreferences(
                UserSettings(actionDigestMinimum = ActionDigestMinimum.ONE_STAR),
            ),
        ).forDate(LocalDate(2025, 9, 21), timeZone).getOrThrow()

        assertEquals(listOf("2", "3"), watchOnly.games.map { it.gameId })
        assertEquals("KC @ BUF", watchOnly.best?.matchup)
        assertEquals(ActionVerdict.WATCH_THREE_STARS, watchOnly.best?.verdict)
        assertEquals(5, watchOnly.allGamesPlayed)

        val withHighlights = MustWatchDigest(
            repository = FakeRepository(games),
            preferences = InMemoryAppPreferences(
                UserSettings(actionDigestMinimum = ActionDigestMinimum.HIGHLIGHTS),
            ),
        ).forDate(LocalDate(2025, 9, 21), timeZone).getOrThrow()

        assertEquals(listOf("2", "3", "1"), withHighlights.games.map { it.gameId })
    }

    @Test
    fun `entries only expose spoiler-free matchup and verdict`() = runTest {
        val digest = MustWatchDigest(
            repository = FakeRepository(games),
            preferences = InMemoryAppPreferences(
                UserSettings(actionDigestMinimum = ActionDigestMinimum.HIGHLIGHTS),
            ),
        ).forDate(LocalDate(2025, 9, 21), timeZone).getOrThrow()

        assertEquals(
            listOf(
                MustWatchDigest.Entry("2", "KC @ BUF", ActionVerdict.WATCH_THREE_STARS),
                MustWatchDigest.Entry("3", "GB @ DET", ActionVerdict.WATCH_ONE_STAR),
                MustWatchDigest.Entry("1", "SF @ SEA", ActionVerdict.HIGHLIGHTS_ONLY),
            ),
            digest.games,
        )
    }

    @Test
    fun `a quiet day produces an empty digest`() = runTest {
        val digest = MustWatchDigest(
            repository = FakeRepository(
                listOf(game("1", "SEA", "SF", ActionVerdict.SKIP, 20.0)),
            ),
            preferences = InMemoryAppPreferences(
                UserSettings(actionDigestMinimum = ActionDigestMinimum.ONE_STAR),
            ),
        ).forDate(LocalDate(2025, 9, 21), timeZone).getOrThrow()

        assertTrue(digest.isEmpty)
        assertNull(digest.best)
    }

    @Test
    fun `the morning digest looks at the previous 24 hours`() = runTest {
        val repository = FakeRepository(games)
        val clock = object : Clock {
            override fun now(): Instant = Instant.parse("2025-09-22T12:30:00Z")
        }

        val digest = MustWatchDigest(repository, InMemoryAppPreferences(), clock)
            .forYesterday(timeZone)
            .getOrThrow()

        assertEquals(LocalDate(2025, 9, 22), digest.generatedOn)
        assertEquals(LocalDate(2025, 9, 21), digest.date)
        assertEquals(Instant.parse("2025-09-21T12:30:00Z"), repository.requestedFrom)
        assertEquals(Instant.parse("2025-09-22T12:30:00Z"), repository.requestedUntil)
    }

    @Test
    fun `forYesterday uses calendar days for metadata across DST fall-back`() = runTest {
        val repository = FakeRepository(games)
        // Nov 2, 2025 is a 25-hour DST fall-back Sunday in America/New_York.
        // At 23:30 EST (2025-11-03T04:30:00Z), subtracting 24h still lands on Nov 2.
        val clock = object : Clock {
            override fun now(): Instant = Instant.parse("2025-11-03T04:30:00Z")
        }

        val digest = MustWatchDigest(repository, InMemoryAppPreferences(), clock)
            .forYesterday(timeZone)
            .getOrThrow()

        assertEquals(LocalDate(2025, 11, 2), digest.generatedOn)
        assertEquals(LocalDate(2025, 11, 1), digest.date)
        assertEquals(Instant.parse("2025-11-02T04:30:00Z"), repository.requestedFrom)
        assertEquals(Instant.parse("2025-11-03T04:30:00Z"), repository.requestedUntil)
    }

    @Test
    fun `propagates repository failures so the worker can retry`() = runTest {
        val repository = FakeRepository(games, failure = RuntimeException("network down"))
        val digest = MustWatchDigest(repository, InMemoryAppPreferences())
            .forDate(LocalDate(2025, 9, 21), timeZone)

        assertTrue(digest.isFailure)
    }
}
