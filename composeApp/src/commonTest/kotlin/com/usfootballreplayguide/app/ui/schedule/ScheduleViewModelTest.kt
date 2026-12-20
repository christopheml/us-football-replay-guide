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

package com.usfootballreplayguide.app.ui.schedule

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
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ScheduleViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val week1 = SeasonWeek(2025, SeasonPhase.REGULAR, 1)
    private val week2 = SeasonWeek(2025, SeasonPhase.REGULAR, 2)
    private val week3 = SeasonWeek(2025, SeasonPhase.REGULAR, 3)

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun game(
        id: String,
        week: SeasonWeek,
        state: GameState = GameState.FINAL,
        score: ActionScore? = null,
    ) = Game(
        id = id,
        week = week,
        kickoff = Instant.parse("2025-09-21T17:00:00Z"),
        home = Team("h$id", "SEA", "Seattle Seahawks", "Seahawks"),
        away = Team("a$id", "SF", "San Francisco 49ers", "49ers"),
        status = GameStatus(state = state, period = if (state == GameState.FINAL) 4 else 0),
        actionScore = score,
    )

    private fun rated(gameId: String, value: Double = 80.0): RatedGame = RatedGame(
        gameId = gameId,
        actionScore = ActionScore(
            value = value,
            verdict = ActionVerdict.WATCH_TWO_STARS,
            positivePoints = value,
            negativePoints = 0.0,
            suspenseMultiplier = 1.0,
            isBlowout = false,
            cappedByBlowout = false,
        ),
        insights = GameInsights(gameId = gameId, totalPoints = 40, finalMargin = 3),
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
    fun `cancels stale week load when user selects a newer week`() = runTest(testDispatcher) {
        val slowWeek1 = CompletableDeferred<Result<List<Game>>>()
        val week2Game = game("w2-g1", week2, state = GameState.SCHEDULED)
        val repo = FakeRepository(
            current = week1,
            onSchedule = { week, _ ->
                if (week == week1) slowWeek1.await() else Result.success(listOf(week2Game))
            },
        )

        val vm = ScheduleViewModel(repo, InMemoryAppPreferences())
        // Let init launch and suspend on slowWeek1.
        testScheduler.runCurrent()
        assertEquals(week1, vm.state.value.currentWeek)
        assertEquals(week1, vm.state.value.selectedWeek)
        assertTrue(vm.state.value.loading)

        vm.selectWeek(week2)
        advanceUntilIdle()
        assertEquals(week1, vm.state.value.currentWeek)
        assertEquals(week2, vm.state.value.selectedWeek)
        assertEquals(listOf("w2-g1"), vm.state.value.games.map { it.id })
        assertFalse(vm.state.value.loading)

        // Completing the stale week 1 deferred must not overwrite week 2.
        slowWeek1.complete(Result.success(listOf(game("w1-stale", week1))))
        advanceUntilIdle()
        assertEquals(week2, vm.state.value.selectedWeek)
        assertEquals(listOf("w2-g1"), vm.state.value.games.map { it.id })
    }

    @Test
    fun `resets ratingInProgress when switching from rating week to an upcoming week`() =
        runTest(testDispatcher) {
            val ratingGate = CompletableDeferred<Unit>()
            val week1Final = game("w1-final", week1, state = GameState.FINAL)
            val week3Upcoming = game("w3-upcoming", week3, state = GameState.SCHEDULED)
            val repo = FakeRepository(
                current = week1,
                onSchedule = { week, _ ->
                    when (week) {
                        week1 -> Result.success(listOf(week1Final))
                        else -> Result.success(listOf(week3Upcoming))
                    }
                },
                onRateWeek = { _, _, _ -> ratingGate.await() },
            )

            val vm = ScheduleViewModel(repo, InMemoryAppPreferences())
            testScheduler.runCurrent()
            assertTrue(vm.state.value.ratingInProgress)

            // Switch to an upcoming week with nothing to rate.
            vm.selectWeek(week3)
            advanceUntilIdle()
            assertFalse(
                vm.state.value.ratingInProgress,
                "ratingInProgress must never remain stuck after switching to an upcoming week",
            )
            assertEquals(listOf("w3-upcoming"), vm.state.value.games.map { it.id })
        }

    @Test
    fun `sets failed on network error and recovers on refresh including re-rating`() =
        runTest(testDispatcher) {
            var offline = true
            var rateCalls = 0
            val repo = FakeRepository(
                current = week1,
                onSchedule = { _, _ ->
                    if (offline) {
                        Result.failure(RuntimeException("offline"))
                    } else {
                        Result.success(listOf(game("w1-g1", week1, state = GameState.FINAL)))
                    }
                },
                onRateWeek = { games, _, onRated ->
                    rateCalls++
                    games.forEach { onRated(rated(it.id, 86.0)) }
                },
            )

            val vm = ScheduleViewModel(repo, InMemoryAppPreferences())
            advanceUntilIdle()
            assertTrue(vm.state.value.failed)
            assertFalse(vm.state.value.loading)

            offline = false
            vm.refresh()
            advanceUntilIdle()
            assertFalse(vm.state.value.failed)
            assertFalse(vm.state.value.loading)
            assertFalse(vm.state.value.ratingInProgress)
            assertEquals(1, rateCalls)
            assertNotNull(vm.state.value.games.single().actionScore)
        }

    @Test
    fun `sync picks up newly finished games without flashing loading or overwriting on error`() =
        runTest(testDispatcher) {
            var currentGames = listOf(game("w1-g1", week1, state = GameState.SCHEDULED))
            var failNext = false
            val repo = FakeRepository(
                current = week1,
                onSchedule = { _, refresh ->
                    assertFalse(
                        refresh,
                        "sync must rely on repository cache TTL rather than forcing refresh",
                    )
                    if (failNext) {
                        Result.failure(RuntimeException("offline"))
                    } else {
                        Result.success(currentGames)
                    }
                },
            )

            val vm = ScheduleViewModel(repo, InMemoryAppPreferences())
            advanceUntilIdle()
            assertEquals(GameState.SCHEDULED, vm.state.value.games.single().status.state)

            // Simulate another screen or background digest updating the shared cache overnight.
            val scored = rated("w1-g1", 88.0).actionScore
            currentGames = listOf(game("w1-g1", week1, state = GameState.FINAL, score = scored))
            vm.sync()
            assertFalse(vm.state.value.loading, "sync must not flash a full-screen loader")
            advanceUntilIdle()
            assertEquals(GameState.FINAL, vm.state.value.games.single().status.state)
            assertEquals(scored, vm.state.value.games.single().actionScore)

            // A transient network failure during background sync must keep existing games visible.
            failNext = true
            vm.sync()
            advanceUntilIdle()
            assertFalse(vm.state.value.failed)
            assertEquals(scored, vm.state.value.games.single().actionScore)
        }
}
