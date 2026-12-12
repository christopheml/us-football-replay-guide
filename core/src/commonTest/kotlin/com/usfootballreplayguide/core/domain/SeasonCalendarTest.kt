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

import com.usfootballreplayguide.core.model.SeasonPhase
import com.usfootballreplayguide.core.model.SeasonWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class SeasonCalendarTest {

    private val newYork = TimeZone.of("America/New_York")

    @Test
    fun `september to december belong to the season of that year`() {
        assertEquals(
            2025,
            SeasonCalendar.currentSeasonYear(instant("2025-09-10T12:00:00Z"), newYork),
        )
        assertEquals(
            2025,
            SeasonCalendar.currentSeasonYear(instant("2025-12-28T12:00:00Z"), newYork),
        )
    }

    @Test
    fun `january playoffs still belong to the previous season`() {
        assertEquals(
            2025,
            SeasonCalendar.currentSeasonYear(instant("2026-01-18T12:00:00Z"), newYork),
        )
        assertEquals(
            2025,
            SeasonCalendar.currentSeasonYear(instant("2026-02-08T12:00:00Z"), newYork),
        )
    }

    @Test
    fun `the offseason shows the season that just ended`() {
        assertEquals(
            2025,
            SeasonCalendar.currentSeasonYear(instant("2026-05-02T12:00:00Z"), newYork),
        )
        assertEquals(
            2026,
            SeasonCalendar.currentSeasonYear(instant("2026-07-02T12:00:00Z"), newYork),
        )
    }

    @Test
    fun `week 1 opens on the thursday after labor day`() {
        // Labor Day 2025 is Monday 1 September, so the opener is Thursday 4 September.
        assertEquals(LocalDate(2025, 9, 4), SeasonCalendar.week1Kickoff(2025))
        // Labor Day 2026 is Monday 7 September, opener Thursday 10 September.
        assertEquals(LocalDate(2026, 9, 10), SeasonCalendar.week1Kickoff(2026))
    }

    @Test
    fun `estimates the week being played`() {
        val opener = SeasonCalendar.estimateWeek(instant("2025-09-05T12:00:00Z"), newYork)
        assertEquals(1, opener.number)
        assertEquals(SeasonPhase.REGULAR, opener.phase)

        val week3 = SeasonCalendar.estimateWeek(instant("2025-09-21T18:00:00Z"), newYork)
        assertEquals(3, week3.number)

        val preseason = SeasonCalendar.estimateWeek(instant("2025-08-20T18:00:00Z"), newYork)
        assertEquals(1, preseason.number)
    }

    @Test
    fun `january maps to the postseason rounds`() {
        val wildCard = SeasonCalendar.estimateWeek(instant("2026-01-11T18:00:00Z"), newYork)
        assertEquals(SeasonPhase.POSTSEASON, wildCard.phase)
        assertEquals(1, wildCard.number)

        val superBowl = SeasonCalendar.estimateWeek(instant("2026-02-08T18:00:00Z"), newYork)
        assertEquals(SeasonPhase.POSTSEASON, superBowl.phase)
        assertEquals(5, superBowl.number)
    }

    @Test
    fun `a season lists eighteen regular weeks and four playoff rounds`() {
        val weeks = SeasonCalendar.weeksOf(2025)
        assertEquals(22, weeks.size)
        assertEquals(18, weeks.count { it.phase == SeasonPhase.REGULAR })
        assertEquals(4, weeks.count { it.phase == SeasonPhase.POSTSEASON })
    }

    @Test
    fun `previousWeek skips Pro Bowl week 4 and bridges postseason to week 18`() {
        assertEquals(
            SeasonWeek(2025, SeasonPhase.POSTSEASON, 3),
            SeasonCalendar.previousWeek(SeasonWeek(2025, SeasonPhase.POSTSEASON, 5)),
        )
        assertEquals(
            SeasonWeek(2025, SeasonPhase.REGULAR, 18),
            SeasonCalendar.previousWeek(SeasonWeek(2025, SeasonPhase.POSTSEASON, 1)),
        )
        assertEquals(
            SeasonWeek(2025, SeasonPhase.REGULAR, 2),
            SeasonCalendar.previousWeek(SeasonWeek(2025, SeasonPhase.REGULAR, 3)),
        )
        assertNull(SeasonCalendar.previousWeek(SeasonWeek(2025, SeasonPhase.REGULAR, 1)))
    }

    @Test
    fun `isSpoilerProtected protects only current, previous, and future weeks`() {
        val current = SeasonWeek(2025, SeasonPhase.REGULAR, 5)
        assertTrue(
            SeasonCalendar.isSpoilerProtected(SeasonWeek(2025, SeasonPhase.REGULAR, 6), current),
        )
        assertTrue(
            SeasonCalendar.isSpoilerProtected(SeasonWeek(2025, SeasonPhase.REGULAR, 5), current),
        )
        assertTrue(
            SeasonCalendar.isSpoilerProtected(SeasonWeek(2025, SeasonPhase.REGULAR, 4), current),
        )
        assertFalse(
            SeasonCalendar.isSpoilerProtected(SeasonWeek(2025, SeasonPhase.REGULAR, 3), current),
        )
        assertFalse(
            SeasonCalendar.isSpoilerProtected(SeasonWeek(2025, SeasonPhase.REGULAR, 1), current),
        )
        assertFalse(
            SeasonCalendar.isSpoilerProtected(SeasonWeek(2024, SeasonPhase.POSTSEASON, 5), current),
        )
    }

    @Test
    fun `isSpoilerProtected bridges wild card to week 18 and super bowl to conference round`() {
        val wildCard = SeasonWeek(2025, SeasonPhase.POSTSEASON, 1)
        assertTrue(SeasonCalendar.isSpoilerProtected(wildCard, wildCard))
        assertTrue(
            SeasonCalendar.isSpoilerProtected(SeasonWeek(2025, SeasonPhase.REGULAR, 18), wildCard),
        )
        assertFalse(
            SeasonCalendar.isSpoilerProtected(SeasonWeek(2025, SeasonPhase.REGULAR, 17), wildCard),
        )

        val superBowl = SeasonWeek(2025, SeasonPhase.POSTSEASON, 5)
        assertTrue(SeasonCalendar.isSpoilerProtected(superBowl, superBowl))
        assertTrue(
            SeasonCalendar.isSpoilerProtected(
                SeasonWeek(2025, SeasonPhase.POSTSEASON, 3),
                superBowl,
            ),
        )
        assertFalse(
            SeasonCalendar.isSpoilerProtected(
                SeasonWeek(2025, SeasonPhase.POSTSEASON, 2),
                superBowl,
            ),
        )

        val week1 = SeasonWeek(2025, SeasonPhase.REGULAR, 1)
        assertTrue(SeasonCalendar.isSpoilerProtected(week1, week1))
        assertFalse(
            SeasonCalendar.isSpoilerProtected(SeasonWeek(2025, SeasonPhase.PRESEASON, 3), week1),
        )
        assertFalse(
            SeasonCalendar.isSpoilerProtected(SeasonWeek(2024, SeasonPhase.POSTSEASON, 5), week1),
        )
    }

    private fun instant(iso: String) = Instant.parse(iso)
}
