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

package com.usfootballreplayguide.app.ui

import com.usfootballreplayguide.core.model.Game
import com.usfootballreplayguide.core.model.GameState
import com.usfootballreplayguide.core.model.GameStatus
import com.usfootballreplayguide.core.model.SeasonPhase
import com.usfootballreplayguide.core.model.SeasonWeek
import com.usfootballreplayguide.core.model.Team
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Instant

class FormattingTest {

    private val utc = TimeZone.UTC

    private fun stubGame(status: GameStatus, kickoff: String = "2025-09-21T17:05:00Z") = Game(
        id = "g1",
        week = SeasonWeek(2025, SeasonPhase.REGULAR, 3),
        kickoff = Instant.parse(kickoff),
        home = Team("1", "SEA", "Seattle Seahawks", "Seahawks"),
        away = Team("2", "SF", "San Francisco 49ers", "49ers"),
        status = status,
    )

    @Test
    fun `hides live overtime indicator until revealed and formats OT labels cleanly`() {
        val duringGame = Instant.parse("2025-09-21T19:00:00Z")
        val liveQ3 = stubGame(
            GameStatus(state = GameState.IN_PROGRESS, period = 3, displayClock = "05:12"),
        )
        assertEquals(
            "En cours · Q3 05:12",
            Formatting.statusLabel(liveQ3, revealed = false, utc, now = duringGame),
        )

        val liveOt1 = stubGame(
            GameStatus(
                state = GameState.IN_PROGRESS,
                period = 5,
                displayClock = "07:42",
                wentToOvertime = true,
            ),
        )
        val hiddenOt = Formatting.statusLabel(liveOt1, revealed = false, utc, now = duringGame)
        assertEquals("En cours", hiddenOt)
        assertFalse("Q5" in hiddenOt)
        assertFalse("OT" in hiddenOt)
        assertEquals(
            "En cours · OT 07:42",
            Formatting.statusLabel(liveOt1, revealed = true, utc, now = duringGame),
        )

        val liveOt2 = stubGame(
            GameStatus(
                state = GameState.IN_PROGRESS,
                period = 6,
                displayClock = "03:15",
                wentToOvertime = true,
            ),
        )
        assertEquals(
            "En cours",
            Formatting.statusLabel(liveOt2, revealed = false, utc, now = duringGame),
        )
        assertEquals(
            "En cours · OT2 03:15",
            Formatting.statusLabel(liveOt2, revealed = true, utc, now = duringGame),
        )
    }

    @Test
    fun `formats scheduled final and postponed status labels without leaking OT`() {
        val beforeKickoff = Instant.parse("2025-09-21T16:00:00Z")
        val afterKickoff = Instant.parse("2025-09-21T18:00:00Z")
        val afterFourHours = Instant.parse("2025-09-21T21:05:00Z")

        val scheduled = stubGame(GameStatus(state = GameState.SCHEDULED))
        assertEquals(
            "17:05",
            Formatting.statusLabel(scheduled, revealed = false, utc, now = beforeKickoff),
        )
        assertEquals(
            "En cours",
            Formatting.statusLabel(scheduled, revealed = false, utc, now = afterKickoff),
        )
        assertEquals(
            "Terminé",
            Formatting.statusLabel(scheduled, revealed = false, utc, now = afterFourHours),
        )

        val finalOt = stubGame(
            GameStatus(state = GameState.FINAL, period = 5, wentToOvertime = true),
        )
        assertEquals(
            "Terminé",
            Formatting.statusLabel(finalOt, revealed = false, utc, now = afterFourHours),
        )
        assertEquals(
            "Terminé (OT)",
            Formatting.statusLabel(finalOt, revealed = true, utc, now = afterFourHours),
        )

        val finalReg = stubGame(GameStatus(state = GameState.FINAL, period = 4))
        assertEquals(
            "Terminé",
            Formatting.statusLabel(finalReg, revealed = true, utc, now = afterFourHours),
        )

        val postponed = stubGame(GameStatus(state = GameState.POSTPONED))
        assertEquals(
            "Reporté",
            Formatting.statusLabel(postponed, revealed = true, utc, now = afterFourHours),
        )
    }

    @Test
    fun `formats dates times and hours in French`() {
        val instant = Instant.parse("2025-09-21T17:05:00Z") // Sunday 21 Sept 2025
        assertEquals(LocalDate(2025, 9, 21), Formatting.date(instant, utc))
        assertEquals("dim. 21 sept.", Formatting.dayHeader(LocalDate(2025, 9, 21)))
        assertEquals("17:05", Formatting.time(instant, utc))
        assertEquals("dim. 21 sept. · 17:05", Formatting.dayAndTime(instant, utc))
        assertEquals("08:00", Formatting.hourLabel(8))
        assertEquals("12:00", Formatting.hourLabel(12))
    }

    @Test
    fun `formats decimals safely including negatives and non-finite inputs`() {
        assertEquals("84.3", Formatting.decimal(84.26, 1))
        assertEquals("1.05", Formatting.decimal(1.05, 2))
        assertEquals("-12.4", Formatting.decimal(-12.36, 1))
        assertEquals("0.0", Formatting.decimal(-0.04, 1))
        assertEquals("7", Formatting.decimal(6.6, 0))
        assertEquals("0.0", Formatting.decimal(Double.NaN, 1))
        assertEquals("0.00", Formatting.decimal(Double.POSITIVE_INFINITY, 2))
        assertEquals("0", Formatting.decimal(Double.NEGATIVE_INFINITY, 0))
    }
}
