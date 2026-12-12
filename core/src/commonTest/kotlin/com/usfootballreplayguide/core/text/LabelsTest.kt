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

package com.usfootballreplayguide.core.text

import com.usfootballreplayguide.core.model.ActionSignal
import com.usfootballreplayguide.core.model.ActionVerdict
import com.usfootballreplayguide.core.model.SeasonPhase
import com.usfootballreplayguide.core.model.SeasonWeek
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LabelsTest {

    @Test
    fun `formats every action verdict in spoiler-free French`() {
        assertEquals("À voir ★★★", Labels.verdict(ActionVerdict.WATCH_THREE_STARS))
        assertEquals("À voir ★★", Labels.verdict(ActionVerdict.WATCH_TWO_STARS))
        assertEquals("À voir ★", Labels.verdict(ActionVerdict.WATCH_ONE_STAR))
        assertEquals("Highlights uniquement", Labels.verdict(ActionVerdict.HIGHLIGHTS_ONLY))
        assertEquals("À zapper", Labels.verdict(ActionVerdict.SKIP))
    }

    @Test
    fun `formats weeks across preseason regular and postseason rounds with safe fallback`() {
        assertEquals("Présaison 1", Labels.week(SeasonWeek(2025, SeasonPhase.PRESEASON, 1)))
        assertEquals("Présaison 3", Labels.week(SeasonWeek(2025, SeasonPhase.PRESEASON, 3)))
        assertEquals("Semaine 1", Labels.week(SeasonWeek(2025, SeasonPhase.REGULAR, 1)))
        assertEquals("Semaine 18", Labels.week(SeasonWeek(2025, SeasonPhase.REGULAR, 18)))

        assertEquals("Wild Card", Labels.week(SeasonWeek(2025, SeasonPhase.POSTSEASON, 1)))
        assertEquals("Tour de division", Labels.week(SeasonWeek(2025, SeasonPhase.POSTSEASON, 2)))
        assertEquals(
            "Finales de conférence",
            Labels.week(SeasonWeek(2025, SeasonPhase.POSTSEASON, 3)),
        )
        assertEquals("Pro Bowl", Labels.week(SeasonWeek(2025, SeasonPhase.POSTSEASON, 4)))
        assertEquals("Super Bowl", Labels.week(SeasonWeek(2025, SeasonPhase.POSTSEASON, 5)))
        assertEquals("Playoffs 0", Labels.week(SeasonWeek(2025, SeasonPhase.POSTSEASON, 0)))
        assertEquals("Playoffs 6", Labels.week(SeasonWeek(2025, SeasonPhase.POSTSEASON, 6)))
    }

    @Test
    fun `formats every action signal with and without franchise allowances`() {
        assertEquals("TD", Labels.actionSignal(ActionSignal.TOUCHDOWN))
        assertEquals("TD déf/ret", Labels.actionSignal(ActionSignal.DEFENSIVE_OR_RETURN_TD))
        assertEquals("Safety", Labels.actionSignal(ActionSignal.SAFETY))
        assertEquals("Turnover", Labels.actionSignal(ActionSignal.TURNOVER))
        assertEquals("4th stop", Labels.actionSignal(ActionSignal.FOURTH_DOWN_STOP))
        assertEquals("4th >2y", Labels.actionSignal(ActionSignal.LONG_FOURTH_DOWN_CONVERSION))
        assertEquals("30+ yds", Labels.actionSignal(ActionSignal.BIG_PLAY_30_PLUS))
        assertEquals("20-29 yds", Labels.actionSignal(ActionSignal.EXPLOSIVE_PLAY_20_TO_29))
        assertEquals("Sack", Labels.actionSignal(ActionSignal.SACK))
        assertEquals("PD", Labels.actionSignal(ActionSignal.PASS_DEFENDED))
        assertEquals("FG 50+", Labels.actionSignal(ActionSignal.LONG_FIELD_GOAL))
        assertEquals("Perf", Labels.actionSignal(ActionSignal.STANDOUT_PERFORMANCE))

        // Without franchise (missing-signal labels).
        assertEquals("Punts", Labels.actionSignal(ActionSignal.PUNTS))
        assertEquals("Fautes", Labels.actionSignal(ActionSignal.PENALTIES))

        // With franchise (negative breakdown lines).
        assertEquals("Punts >3/éq", Labels.actionSignal(ActionSignal.PUNTS, franchise = 3))
        assertEquals("Fautes >4/éq", Labels.actionSignal(ActionSignal.PENALTIES, franchise = 4))
        assertEquals("TD", Labels.actionSignal(ActionSignal.TOUCHDOWN, franchise = 2))

        ActionSignal.entries.forEach { signal ->
            assertTrue(Labels.actionSignal(signal).isNotBlank(), "blank label for $signal")
        }
    }
}
