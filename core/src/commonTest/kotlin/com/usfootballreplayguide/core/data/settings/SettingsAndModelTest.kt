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

package com.usfootballreplayguide.core.data.settings

import com.usfootballreplayguide.core.model.ActionScore
import com.usfootballreplayguide.core.model.ActionVerdict
import com.usfootballreplayguide.core.model.Game
import com.usfootballreplayguide.core.model.GameState
import com.usfootballreplayguide.core.model.GameStatus
import com.usfootballreplayguide.core.model.SeasonPhase
import com.usfootballreplayguide.core.model.SeasonWeek
import com.usfootballreplayguide.core.model.Team
import com.usfootballreplayguide.core.model.actionGameComparator
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class SettingsAndModelTest {

    @Test
    fun `in-memory preferences updates every field and clamps digest hour`() = runTest {
        val prefs = InMemoryAppPreferences()
        assertEquals(UserSettings(), prefs.current())

        prefs.setDigestEnabled(false)
        prefs.setDigestHour(27)
        assertEquals(23, prefs.current().digestHour)
        prefs.setDigestHour(-4)
        assertEquals(0, prefs.current().digestHour)
        prefs.setDigestHour(7)
        prefs.setActionDigestMinimum(ActionDigestMinimum.THREE_STARS)
        prefs.setLastDigestDate("2025-10-12")
        prefs.reveal("g1")
        prefs.reveal("g2")
        prefs.hideAgain("g1")

        val updated = prefs.current()
        assertFalse(updated.digestEnabled)
        assertEquals(7, updated.digestHour)
        assertEquals(ActionDigestMinimum.THREE_STARS, updated.actionDigestMinimum)
        assertEquals("2025-10-12", updated.lastDigestDate)
        assertEquals(setOf("g2"), updated.revealedGameIds)
        assertEquals(updated, prefs.settings.value)
    }

    @Test
    fun `UserSettings isRevealed hides recent weeks and auto-reveals older weeks`() {
        val currentWeek = SeasonWeek(2025, SeasonPhase.REGULAR, 5)
        fun stubGame(id: String, week: SeasonWeek) = Game(
            id = id,
            week = week,
            kickoff = Instant.parse("2025-10-05T17:00:00Z"),
            home = Team("h", "SEA", "Seattle", "Seahawks"),
            away = Team("a", "SF", "San Francisco", "49ers"),
            status = GameStatus(GameState.FINAL),
        )

        val settings = UserSettings(revealedGameIds = setOf("cur-manual"))
        val currentHidden = stubGame("cur-hidden", SeasonWeek(2025, SeasonPhase.REGULAR, 5))
        val currentManual = stubGame("cur-manual", SeasonWeek(2025, SeasonPhase.REGULAR, 5))
        val prevHidden = stubGame("prev-hidden", SeasonWeek(2025, SeasonPhase.REGULAR, 4))
        val olderAuto = stubGame("older", SeasonWeek(2025, SeasonPhase.REGULAR, 3))

        assertFalse(settings.isRevealed(currentHidden, currentWeek))
        assertTrue(settings.isRevealed(currentManual, currentWeek))
        assertFalse(settings.isRevealed(prevHidden, currentWeek))
        assertTrue(settings.isRevealed(olderAuto, currentWeek))

        // While currentWeek is not yet known, stay conservatively hidden unless manually revealed.
        assertFalse(settings.isRevealed(olderAuto, currentWeek = null))
        assertTrue(settings.isRevealed(currentManual, currentWeek = null))
    }

    @Test
    fun `ActionDigestMinimum matches verdicts using explicit priority`() {
        assertTrue(ActionDigestMinimum.THREE_STARS.matches(ActionVerdict.WATCH_THREE_STARS))
        assertFalse(ActionDigestMinimum.THREE_STARS.matches(ActionVerdict.WATCH_TWO_STARS))
        assertFalse(ActionDigestMinimum.THREE_STARS.matches(ActionVerdict.SKIP))

        assertTrue(ActionDigestMinimum.TWO_STARS.matches(ActionVerdict.WATCH_THREE_STARS))
        assertTrue(ActionDigestMinimum.TWO_STARS.matches(ActionVerdict.WATCH_TWO_STARS))
        assertFalse(ActionDigestMinimum.TWO_STARS.matches(ActionVerdict.WATCH_ONE_STAR))

        assertTrue(ActionDigestMinimum.ONE_STAR.matches(ActionVerdict.WATCH_ONE_STAR))
        assertFalse(ActionDigestMinimum.ONE_STAR.matches(ActionVerdict.HIGHLIGHTS_ONLY))

        assertTrue(ActionDigestMinimum.HIGHLIGHTS.matches(ActionVerdict.HIGHLIGHTS_ONLY))
        assertFalse(ActionDigestMinimum.HIGHLIGHTS.matches(ActionVerdict.SKIP))
    }

    @Test
    fun `actionGameComparator orders by priority and avoids leaking hidden scores`() {
        val week = SeasonWeek(2025, SeasonPhase.REGULAR, 3)
        fun stubGame(id: String, kickoff: String, verdict: ActionVerdict?, score: Double = 0.0) =
            Game(
                id = id,
                week = week,
                kickoff = Instant.parse(kickoff),
                home = Team("h$id", "SEA", "Seattle", "Seahawks"),
                away = Team("a$id", "SF", "San Francisco", "49ers"),
                status = GameStatus(GameState.FINAL),
                actionScore = verdict?.let {
                    ActionScore(
                        value = score,
                        verdict = it,
                        positivePoints = score,
                        negativePoints = 0.0,
                        suspenseMultiplier = 1.0,
                        isBlowout = false,
                        cappedByBlowout = false,
                    )
                },
            )

        val threeStarHigh =
            stubGame("3h", "2025-09-21T17:00:00Z", ActionVerdict.WATCH_THREE_STARS, 95.0)
        val threeStarLow =
            stubGame("3l", "2025-09-21T20:00:00Z", ActionVerdict.WATCH_THREE_STARS, 86.0)
        val hlEarlierHigher =
            stubGame("hl1", "2025-09-21T17:00:00Z", ActionVerdict.HIGHLIGHTS_ONLY, 68.0)
        val hlLaterLower =
            stubGame("hl2", "2025-09-21T20:00:00Z", ActionVerdict.HIGHLIGHTS_ONLY, 52.0)
        val unrated = stubGame("none", "2025-09-21T23:00:00Z", null)

        val input = listOf(unrated, hlEarlierHigher, threeStarLow, hlLaterLower, threeStarHigh)

        // Spoiler-free: full-watch sorted by value, highlights sorted by newest kickoff (no leak).
        val spoilerFree = input.sortedWith(actionGameComparator())
        assertEquals(listOf("3h", "3l", "hl2", "hl1", "none"), spoilerFree.map { it.id })

        // Spoilers enabled + earliest kickoff first (CLI mode): highlights sort by value too.
        val revealed = input.sortedWith(
            actionGameComparator(revealAllScores = true, newestKickoffFirst = false),
        )
        assertEquals(listOf("3h", "3l", "hl1", "hl2", "none"), revealed.map { it.id })
    }

    @Test
    fun `SeasonWeek compareTo orders chronologically across years phases and weeks`() {
        val ordered = listOf(
            SeasonWeek(2024, SeasonPhase.POSTSEASON, 5),
            SeasonWeek(2025, SeasonPhase.PRESEASON, 1),
            SeasonWeek(2025, SeasonPhase.PRESEASON, 3),
            SeasonWeek(2025, SeasonPhase.REGULAR, 1),
            SeasonWeek(2025, SeasonPhase.REGULAR, 18),
            SeasonWeek(2025, SeasonPhase.POSTSEASON, 1),
            SeasonWeek(2025, SeasonPhase.POSTSEASON, 5),
        )
        assertEquals(ordered, ordered.reversed().sorted())
    }

    @Test
    fun `Team parses valid records and rejects malformed or hyphen-less strings`() {
        fun team(record: String?) = Team("1", "SEA", "Seattle", "Seahawks", record = record)

        assertEquals(3, team("3-1").wins)
        assertEquals(1, team("3-1").losses)

        assertEquals(10, team("10-6-1").wins)
        assertEquals(6, team("10-6-1").losses)

        assertEquals(4, team(" 4 - 2 ").wins)
        assertEquals(2, team(" 4 - 2 ").losses)

        for (bad in listOf(null, "", "3", "3-", "-2", "W-L", "3-abc")) {
            assertNull(team(bad).wins, "expected null wins for '$bad'")
            assertNull(team(bad).losses, "expected null losses for '$bad'")
        }
    }

    @Test
    fun `Game effectiveState transitions from scheduled to in-progress then final after 4 hours`() {
        val kickoff = Instant.parse("2025-09-21T17:00:00Z")
        fun stubGame(state: GameState) = Game(
            id = "g1",
            week = SeasonWeek(2025, SeasonPhase.REGULAR, 3),
            kickoff = kickoff,
            home = Team("1", "SEA", "Seattle Seahawks", "Seahawks"),
            away = Team("2", "SF", "San Francisco 49ers", "49ers"),
            status = GameStatus(state = state),
        )

        val scheduled = stubGame(GameState.SCHEDULED)
        assertEquals(
            GameState.SCHEDULED,
            scheduled.effectiveState(Instant.parse("2025-09-21T16:59:59Z")),
        )
        assertEquals(
            GameState.IN_PROGRESS,
            scheduled.effectiveState(Instant.parse("2025-09-21T17:00:00Z")),
        )
        assertEquals(
            GameState.IN_PROGRESS,
            scheduled.effectiveState(Instant.parse("2025-09-21T20:59:59Z")),
        )
        assertEquals(
            GameState.FINAL,
            scheduled.effectiveState(Instant.parse("2025-09-21T21:00:00Z")),
        )
        assertFalse(scheduled.isRateable)

        val finalGame = stubGame(GameState.FINAL)
        assertEquals(
            GameState.FINAL,
            finalGame.effectiveState(Instant.parse("2025-09-21T16:00:00Z")),
        )

        val postponed = stubGame(GameState.POSTPONED)
        assertEquals(
            GameState.POSTPONED,
            postponed.effectiveState(Instant.parse("2025-09-21T22:00:00Z")),
        )
    }
}
