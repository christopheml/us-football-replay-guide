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

package com.usfootballreplayguide.app.data

import com.usfootballreplayguide.core.data.cache.CachedRating
import com.usfootballreplayguide.core.data.cache.FeedMetadata
import com.usfootballreplayguide.core.model.ActionScore
import com.usfootballreplayguide.core.model.ActionScoreLine
import com.usfootballreplayguide.core.model.ActionSignal
import com.usfootballreplayguide.core.model.ActionVerdict
import com.usfootballreplayguide.core.model.Game
import com.usfootballreplayguide.core.model.GameInsights
import com.usfootballreplayguide.core.model.GameResult
import com.usfootballreplayguide.core.model.GameState
import com.usfootballreplayguide.core.model.GameStatus
import com.usfootballreplayguide.core.model.SeasonPhase
import com.usfootballreplayguide.core.model.SeasonWeek
import com.usfootballreplayguide.core.model.Team
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class FileGameDataCacheTest {

    private val week = SeasonWeek(2025, SeasonPhase.REGULAR, 3)
    private val fetchedAt = Instant.parse("2025-09-22T01:00:00Z")

    private fun sampleGame(id: String = "401772510") = Game(
        id = id,
        week = week,
        kickoff = Instant.parse("2025-09-21T20:05:00Z"),
        home = Team("26", "SEA", "Seattle Seahawks", "Seahawks", record = "2-1"),
        away = Team("25", "SF", "San Francisco 49ers", "49ers", record = "1-2"),
        status = GameStatus(GameState.FINAL, period = 4),
        result = GameResult(24, 17, "26"),
    )

    private fun sampleScore() = ActionScore(
        value = 82.5,
        verdict = ActionVerdict.WATCH_TWO_STARS,
        positivePoints = 70.0,
        negativePoints = 5.0,
        suspenseMultiplier = 1.27,
        isBlowout = false,
        cappedByBlowout = false,
        positiveLines = listOf(ActionScoreLine(ActionSignal.TOUCHDOWN, 5, 24.0)),
        negativeLines = listOf(ActionScoreLine(ActionSignal.PUNTS, 2, 5.0, franchise = 3)),
    )

    private fun sampleInsights(gameId: String = "401772510") = GameInsights(
        gameId = gameId,
        totalPoints = 41,
        finalMargin = 7,
        touchdowns = 5,
    )

    private fun withTempDir(block: suspend (File) -> Unit) = runTest {
        val dir = Files.createTempDirectory("nfl-cache-test").toFile()
        try {
            block(dir)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `persists schedules and ratings atomically across instances with no leftover tmp files`() =
        withTempDir { dir ->
            val file = File(dir, "game-cache.json")
            val writer = FileGameDataCache(file)
            val game = sampleGame()
            val score = sampleScore()
            val insights = sampleInsights()

            writer.putSchedule(week, listOf(game), fetchedAt)
            writer.putRating(game.id, score, insights, fetchedAt)

            // No temporary files should remain after atomic rename.
            val tmpFiles = dir.listFiles()?.filter { it.name.endsWith(".tmp") }.orEmpty()
            assertEquals(emptyList(), tmpFiles)

            val reader = FileGameDataCache(file)
            val restoredSchedule = assertNotNull(reader.schedule(week))
            assertEquals(listOf(game), restoredSchedule.games)
            assertEquals(fetchedAt, restoredSchedule.fetchedAt)
            assertEquals(game, reader.game(game.id))

            val restoredRating = assertNotNull(reader.rating(game.id))
            assertEquals(score, restoredRating.actionScore)
            assertEquals(insights, restoredRating.insights)
            assertEquals(1, reader.allRatings().size)

            reader.clear()
            assertNull(reader.schedule(week))
            assertNull(reader.rating(game.id))
            assertTrue(!file.exists())
        }

    @Test
    fun `recovers cleanly from corrupt json without crashing and allows subsequent writes`() =
        withTempDir { dir ->
            val file = File(dir, "game-cache.json")
            file.writeText("{not valid json!!!")

            val cache = FileGameDataCache(file)
            assertNull(cache.schedule(week))
            assertTrue(cache.allRatings().isEmpty())

            val game = sampleGame()
            cache.putSchedule(week, listOf(game), fetchedAt)
            assertEquals(listOf(game), FileGameDataCache(file).schedule(week)?.games)
        }

    @Test
    fun `does not corrupt or wipe an existing cache file when a caller is cancelled`() =
        withTempDir { dir ->
            val file = File(dir, "game-cache.json")
            val initial = FileGameDataCache(file)
            val game = sampleGame()
            initial.putSchedule(week, listOf(game), fetchedAt)
            initial.putRating(game.id, sampleScore(), sampleInsights(), fetchedAt)

            val freshReader = FileGameDataCache(file)
            val cancelledJob = Job().apply { cancel(CancellationException("caller cancelled")) }
            assertFailsWith<CancellationException> {
                withContext(cancelledJob) {
                    freshReader.schedule(week)
                }
            }

            // Cancelling one caller must propagate CancellationException and leave disk intact.
            assertTrue(file.exists(), "cache file must not be deleted on cancellation")
            val restored = assertNotNull(freshReader.rating(game.id))
            assertEquals(ActionVerdict.WATCH_TWO_STARS, restored.actionScore.verdict)
            assertEquals(listOf(game), freshReader.schedule(week)?.games)
        }

    @Test
    fun `putWeek persists schedule and ratings together and prunes older seasons`() =
        withTempDir { dir ->
            val file = File(dir, "game-cache.json")
            val cache = FileGameDataCache(file)

            val oldWeek = SeasonWeek(2024, SeasonPhase.REGULAR, 18)
            val oldGame = sampleGame(id = "2024_18_SF_SEA").copy(week = oldWeek)
            cache.putWeek(
                week = oldWeek,
                games = listOf(oldGame),
                ratings = mapOf(
                    oldGame.id to CachedRating(
                        actionScore = sampleScore(),
                        insights = sampleInsights(oldGame.id),
                        fetchedAt = fetchedAt,
                    ),
                ),
                fetchedAt = fetchedAt,
            )
            assertNotNull(cache.schedule(oldWeek))
            assertNotNull(cache.rating(oldGame.id))

            val newGame1 = sampleGame(id = "2025_03_SF_SEA")
            val newGame2 = sampleGame(id = "2025_03_KC_BUF")
            cache.putWeek(
                week = week,
                games = listOf(newGame1, newGame2),
                ratings = mapOf(
                    newGame1.id to CachedRating(
                        actionScore = sampleScore(),
                        insights = sampleInsights(newGame1.id),
                        fetchedAt = fetchedAt,
                    ),
                    newGame2.id to CachedRating(
                        actionScore = sampleScore(),
                        insights = sampleInsights(newGame2.id),
                        fetchedAt = fetchedAt,
                    ),
                ),
                fetchedAt = fetchedAt,
            )

            val reader = FileGameDataCache(file)
            assertNull(reader.schedule(oldWeek), "older season schedule must be pruned")
            assertNull(reader.rating(oldGame.id), "older season rating must be pruned")
            assertEquals(listOf(newGame1, newGame2), reader.schedule(week)?.games)
            assertEquals(setOf(newGame1.id, newGame2.id), reader.allRatings().keys)
        }

    @Test
    fun `persists feed metadata and falls back to schedule fetchedAt when absent`() =
        withTempDir { dir ->
            val file = File(dir, "game-cache.json")
            val writer = FileGameDataCache(file)
            writer.putSchedule(week, listOf(sampleGame()), fetchedAt)

            val legacyReader = FileGameDataCache(file)
            assertEquals(
                FeedMetadata(fetchedAt = fetchedAt, generatedAt = null),
                legacyReader.feedMetadata(),
            )

            val generatedAt = Instant.parse("2025-09-22T00:45:00Z")
            val updated = FeedMetadata(fetchedAt = fetchedAt, generatedAt = generatedAt)
            writer.putFeedMetadata(updated)

            val reader = FileGameDataCache(file)
            assertEquals(updated, reader.feedMetadata())
        }
}
