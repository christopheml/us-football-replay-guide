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

package com.usfootballreplayguide.core.data.cache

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
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class SerializationCompatibilityTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun `round-trips CachedSchedule CachedRating ActionScore and all ActionSignals`() {
        val actionScore = ActionScore(
            value = 88.4,
            verdict = ActionVerdict.WATCH_THREE_STARS,
            positivePoints = 72.0,
            negativePoints = 8.0,
            suspenseMultiplier = 1.38,
            isBlowout = false,
            cappedByBlowout = false,
            positiveLines = listOf(
                ActionScoreLine(ActionSignal.TOUCHDOWN, count = 6, points = 27.0),
                ActionScoreLine(ActionSignal.DEFENSIVE_OR_RETURN_TD, count = 1, points = 4.0),
            ),
            negativeLines = listOf(
                ActionScoreLine(ActionSignal.PUNTS, count = 2, points = 5.0, franchise = 3),
                ActionScoreLine(ActionSignal.PENALTIES, count = 2, points = 3.0, franchise = 4),
            ),
            missingSignals = ActionSignal.entries.toList(),
        )
        val insights = GameInsights(
            gameId = "401772510",
            totalPoints = 41,
            finalMargin = 3,
            touchdowns = 5,
            teamPunts = listOf(3, 5),
            teamPenalties = listOf(4, 6),
        )
        val rating = CachedRating(
            actionScore = actionScore,
            insights = insights,
            schemaVersion = CachedRating.CURRENT_SCHEMA_VERSION,
            fetchedAt = Instant.parse("2025-09-22T01:00:00Z"),
        )
        val encodedRating = json.encodeToString(CachedRating.serializer(), rating)
        val decodedRating = json.decodeFromString(CachedRating.serializer(), encodedRating)
        assertEquals(rating, decodedRating)
        assertEquals(64.0, decodedRating.actionScore.netBeforeSuspense)

        val schedule = CachedSchedule(
            games = listOf(
                Game(
                    id = "401772510",
                    week = SeasonWeek(2025, SeasonPhase.REGULAR, 3),
                    kickoff = Instant.parse("2025-09-21T20:05:00Z"),
                    home = Team(
                        id = "26",
                        abbreviation = "SEA",
                        displayName = "Seattle Seahawks",
                        shortName = "Seahawks",
                        record = "2-1",
                    ),
                    away = Team(
                        id = "25",
                        abbreviation = "SF",
                        displayName = "San Francisco 49ers",
                        shortName = "49ers",
                        record = "1-2",
                    ),
                    status = GameStatus(state = GameState.FINAL, period = 4),
                    result = GameResult(homeScore = 24, awayScore = 17, winnerTeamId = "26"),
                    actionScore = actionScore,
                ),
            ),
            fetchedAt = Instant.parse("2025-09-22T01:00:00Z"),
        )
        val encodedSchedule = json.encodeToString(CachedSchedule.serializer(), schedule)
        val decodedSchedule = json.decodeFromString(CachedSchedule.serializer(), encodedSchedule)
        assertEquals(schedule, decodedSchedule)
    }

    @Test
    fun `decodes minimal payloads missing optional fields and containing unknown keys`() {
        val raw = """
        {
          "actionScore": {
            "value": 74.0,
            "verdict": "WATCH_ONE_STAR",
            "positivePoints": 65.0,
            "negativePoints": 5.0,
            "netBeforeSuspense": 999.0,
            "suspenseMultiplier": 1.23,
            "isBlowout": false,
            "cappedByBlowout": false,
            "positiveLines": [
              { "signal": "TOUCHDOWN", "count": 4, "points": 20.0 }
            ],
            "legacyExtraField": "ignored"
          },
          "insights": {
            "gameId": "g1",
            "totalPoints": 34,
            "finalMargin": 4,
            "futureMetric": 123
          },
          "unknownEnvelopeField": true
        }
        """.trimIndent()

        val decoded = json.decodeFromString(CachedRating.serializer(), raw)
        assertEquals(CachedRating.CURRENT_SCHEMA_VERSION, decoded.schemaVersion)
        assertNull(decoded.fetchedAt)
        assertEquals(60.0, decoded.actionScore.netBeforeSuspense)
        assertEquals(1, decoded.actionScore.positiveLines.size)
        assertNull(decoded.actionScore.positiveLines.single().franchise)
        assertEquals(emptyList(), decoded.actionScore.negativeLines)
        assertEquals(emptyList(), decoded.actionScore.missingSignals)
    }
}
