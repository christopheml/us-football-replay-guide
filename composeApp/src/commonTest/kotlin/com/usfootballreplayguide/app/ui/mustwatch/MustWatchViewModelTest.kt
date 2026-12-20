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

package com.usfootballreplayguide.app.ui.mustwatch

import com.usfootballreplayguide.core.data.GameRepository
import com.usfootballreplayguide.core.data.RatedGame
import com.usfootballreplayguide.core.data.settings.InMemoryAppPreferences
import com.usfootballreplayguide.core.model.ActionScore
import com.usfootballreplayguide.core.model.ActionVerdict
import com.usfootballreplayguide.core.model.Game
import com.usfootballreplayguide.core.model.GameInsights
import com.usfootballreplayguide.core.model.GameState
import com.usfootballreplayguide.core.model.GameStatus
import com.usfootballreplayguide.core.model.SeasonPhase
import com.usfootballreplayguide.core.model.SeasonWeek
import com.usfootballreplayguide.core.model.Team
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class MustWatchViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val fixedClock = object : Clock {
        override fun now(): Instant = Instant.parse("2025-09-23T12:00:00Z")
    }
    private val currentWeek = SeasonWeek(2025, SeasonPhase.REGULAR, 3)

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun game(id: String, kickoff: String, state: GameState = GameState.FINAL) = Game(
        id = id,
        week = currentWeek,
        kickoff = Instant.parse(kickoff),
        home = Team("h$id", "SEA", "Seattle Seahawks", "Seahawks"),
        away = Team("a$id", "SF", "San Francisco 49ers", "49ers"),
        status = GameStatus(state = state, period = if (state == GameState.FINAL) 4 else 0),
    )

    private class FakeRepository(
        private val current: SeasonWeek,
        private val onSchedule: suspend (SeasonWeek, Boolean) -> Result<List<Game>>,
        private val onRateWeek: suspend (List<Game>, Boolean, suspend (RatedGame) -> Unit) -> Unit =
            { _, _, _ -> },
    ) : GameRepository {
        override suspend fun currentWeek(): SeasonWeek = current
        override suspend fun schedule(week: SeasonWeek, refresh: Boolean): Result<List<Game>> =
            onSchedule(week, refresh)
        override suspend fun rating(game: Game, refresh: Boolean): Result<RatedGame> =
            Result.failure(UnsupportedOperationException())
        override suspend fun rateWeek(
            games: List<Game>,
            refresh: Boolean,
            onRated: suspend (RatedGame) -> Unit,
        ) = onRateWeek(games, refresh, onRated)
        override suspend fun ratedGamesOn(date: LocalDate, timeZone: TimeZone): Result<List<Game>> =
            Result.success(emptyList())
    }

    @Test
    fun `exposes error when every candidate week fails and recovers on refresh`() =
        runTest(testDispatcher) {
            var offline = true
            val recentFinal = game("recent", "2025-09-21T20:00:00Z", GameState.FINAL)
            val tooOld = game("old", "2025-09-01T20:00:00Z", GameState.FINAL)
            val upcoming = game("upcoming", "2025-09-22T23:00:00Z", GameState.SCHEDULED)

            val repo = FakeRepository(
                current = currentWeek,
                onSchedule = { week, _ ->
                    if (offline) {
                        Result.failure(RuntimeException("offline"))
                    } else if (week == currentWeek) {
                        Result.success(listOf(recentFinal, tooOld, upcoming))
                    } else {
                        Result.success(emptyList())
                    }
                },
                onRateWeek = { games, _, onRated ->
                    games.forEach { g ->
                        onRated(
                            RatedGame(
                                gameId = g.id,
                                actionScore = ActionScore(
                                    value = 90.0,
                                    verdict = ActionVerdict.WATCH_THREE_STARS,
                                    positivePoints = 90.0,
                                    negativePoints = 0.0,
                                    suspenseMultiplier = 1.0,
                                    isBlowout = false,
                                    cappedByBlowout = false,
                                ),
                                insights = GameInsights(g.id, totalPoints = 48, finalMargin = 3),
                            ),
                        )
                    }
                },
            )

            val vm = MustWatchViewModel(repo, InMemoryAppPreferences(), fixedClock)
            advanceUntilIdle()
            assertTrue(vm.state.value.failed)
            assertFalse(vm.state.value.loading)

            offline = false
            vm.refresh()
            advanceUntilIdle()
            assertFalse(vm.state.value.failed)
            assertFalse(vm.state.value.loading)
            // Only the recent finished game passes the 8-day lookback + isRateable filter.
            assertEquals(listOf("recent"), vm.state.value.games.map { it.id })
            assertEquals(
                ActionVerdict.WATCH_THREE_STARS,
                assertNotNull(vm.state.value.games.single().actionScore).verdict,
            )
        }

    @Test
    fun `sync picks up newly finished games without flashing loading or losing games on error`() =
        runTest(testDispatcher) {
            val score1 = ActionScore(
                value = 84.0,
                verdict = ActionVerdict.WATCH_TWO_STARS,
                positivePoints = 84.0,
                negativePoints = 0.0,
                suspenseMultiplier = 1.0,
                isBlowout = false,
                cappedByBlowout = false,
            )
            val score2 = score1.copy(value = 92.0, verdict = ActionVerdict.WATCH_THREE_STARS)
            val firstGame = game("g1", "2025-09-21T20:00:00Z", GameState.FINAL)
                .copy(actionScore = score1)
            val nightGame = game("g2", "2025-09-23T00:15:00Z", GameState.FINAL)
                .copy(actionScore = score2)

            var weekGames = listOf(firstGame)
            var failNext = false
            val repo = FakeRepository(
                current = currentWeek,
                onSchedule = { week, refresh ->
                    assertFalse(refresh, "sync must rely on repository cache TTL")
                    if (failNext) {
                        Result.failure(RuntimeException("offline"))
                    } else if (week == currentWeek) {
                        Result.success(weekGames)
                    } else {
                        Result.success(emptyList())
                    }
                },
            )

            val vm = MustWatchViewModel(repo, InMemoryAppPreferences(), fixedClock)
            advanceUntilIdle()
            assertEquals(listOf("g1"), vm.state.value.games.map { it.id })

            weekGames = listOf(firstGame, nightGame)
            vm.sync()
            assertFalse(vm.state.value.loading, "sync must not flash a loader when games are shown")
            advanceUntilIdle()
            assertEquals(listOf("g2", "g1"), vm.state.value.games.map { it.id })

            failNext = true
            vm.sync()
            advanceUntilIdle()
            assertFalse(vm.state.value.failed)
            assertEquals(listOf("g2", "g1"), vm.state.value.games.map { it.id })
        }
}
