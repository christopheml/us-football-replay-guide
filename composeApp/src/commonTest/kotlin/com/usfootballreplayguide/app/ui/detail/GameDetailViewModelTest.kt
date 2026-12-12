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

package com.usfootballreplayguide.app.ui.detail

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
import kotlinx.coroutines.CompletableDeferred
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
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class GameDetailViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val currentWeek = SeasonWeek(2025, SeasonPhase.REGULAR, 5)
    private val previousWeek = SeasonWeek(2025, SeasonPhase.REGULAR, 4)
    private val olderWeek = SeasonWeek(2025, SeasonPhase.REGULAR, 3)

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun game(id: String, week: SeasonWeek) = Game(
        id = id,
        week = week,
        kickoff = Instant.parse("2025-10-05T17:00:00Z"),
        home = Team("h$id", "SEA", "Seattle Seahawks", "Seahawks"),
        away = Team("a$id", "SF", "San Francisco 49ers", "49ers"),
        status = GameStatus(state = GameState.FINAL, period = 4),
    )

    private fun stubRating(gameId: String) = RatedGame(
        gameId = gameId,
        actionScore = ActionScore(
            value = 82.0,
            verdict = ActionVerdict.WATCH_TWO_STARS,
            positivePoints = 82.0,
            negativePoints = 0.0,
            suspenseMultiplier = 1.0,
            isBlowout = false,
            cappedByBlowout = false,
        ),
        insights = GameInsights(gameId = gameId, totalPoints = 41, finalMargin = 3),
    )

    private class FakeRepository(
        private val cachedWeek: SeasonWeek? = null,
        private val resolveWeek: suspend () -> SeasonWeek,
        private val onRating: suspend (Game) -> Result<RatedGame>,
    ) : GameRepository {
        override fun cachedCurrentWeek(): SeasonWeek? = cachedWeek
        override suspend fun currentWeek(): SeasonWeek = resolveWeek()
        override suspend fun schedule(week: SeasonWeek, refresh: Boolean): Result<List<Game>> =
            Result.success(emptyList())
        override suspend fun rating(game: Game, refresh: Boolean): Result<RatedGame> =
            onRating(game)
        override suspend fun rateWeek(
            games: List<Game>,
            refresh: Boolean,
            onRated: suspend (RatedGame) -> Unit,
        ) = Unit
        override suspend fun ratedGamesOn(date: LocalDate, timeZone: TimeZone): Result<List<Game>> =
            Result.success(emptyList())
    }

    @Test
    fun `current and previous weeks start hidden and support manual reveal toggle`() =
        runTest(testDispatcher) {
            val prefs = InMemoryAppPreferences()
            val repo = FakeRepository(
                cachedWeek = currentWeek,
                resolveWeek = { currentWeek },
                onRating = { Result.success(stubRating(it.id)) },
            )

            for (week in listOf(currentWeek, previousWeek)) {
                val g = game("g-${week.number}", week)
                val vm = GameDetailViewModel(repo, prefs, g.id, initialGame = g)
                advanceUntilIdle()

                assertTrue(vm.state.value.spoilerProtected)
                assertFalse(vm.state.value.revealed)

                vm.toggleReveal()
                advanceUntilIdle()
                assertTrue(vm.state.value.revealed)

                vm.toggleReveal()
                advanceUntilIdle()
                assertFalse(vm.state.value.revealed)
            }
        }

    @Test
    fun `older week starts automatically revealed immediately when currentWeek is cached`() =
        runTest(testDispatcher) {
            val prefs = InMemoryAppPreferences()
            val repo = FakeRepository(
                cachedWeek = currentWeek,
                resolveWeek = { currentWeek },
                onRating = { Result.success(stubRating(it.id)) },
            )
            val olderGame = game("g-older", olderWeek)
            val vm = GameDetailViewModel(repo, prefs, olderGame.id, initialGame = olderGame)

            // Already revealed synchronously before coroutines run.
            assertFalse(vm.state.value.spoilerProtected)
            assertTrue(vm.state.value.revealed)

            advanceUntilIdle()
            // toggleReveal is a no-op for auto-revealed older weeks.
            vm.toggleReveal()
            advanceUntilIdle()
            assertTrue(vm.state.value.revealed)
            assertTrue(prefs.current().revealedGameIds.isEmpty())
        }

    @Test
    fun `stays conservatively hidden while currentWeek is still loading`() =
        runTest(testDispatcher) {
            val weekGate = CompletableDeferred<SeasonWeek>()
            val repo = FakeRepository(
                cachedWeek = null,
                resolveWeek = { weekGate.await() },
                onRating = { Result.success(stubRating(it.id)) },
            )
            val olderGame = game("g-older", olderWeek)
            val vm = GameDetailViewModel(
                repo,
                InMemoryAppPreferences(),
                olderGame.id,
                initialGame = olderGame,
            )

            testScheduler.runCurrent()
            assertTrue(vm.state.value.spoilerProtected)
            assertFalse(vm.state.value.revealed)

            weekGate.complete(currentWeek)
            advanceUntilIdle()
            assertFalse(vm.state.value.spoilerProtected)
            assertTrue(vm.state.value.revealed)
        }
}
