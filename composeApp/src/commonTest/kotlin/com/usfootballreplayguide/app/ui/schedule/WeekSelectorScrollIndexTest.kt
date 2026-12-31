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

import com.usfootballreplayguide.core.model.SeasonPhase
import com.usfootballreplayguide.core.model.SeasonWeek
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WeekSelectorScrollIndexTest {

    private val weeks = listOf(
        SeasonWeek(2025, SeasonPhase.REGULAR, 1),
        SeasonWeek(2025, SeasonPhase.REGULAR, 2),
        SeasonWeek(2025, SeasonPhase.REGULAR, 3),
        SeasonWeek(2025, SeasonPhase.REGULAR, 4),
    )

    @Test
    fun `positions previous week first so selected week is second visible`() {
        assertEquals(0, weekSelectorScrollIndex(weeks, weeks[1]))
        assertEquals(1, weekSelectorScrollIndex(weeks, weeks[2]))
        assertEquals(2, weekSelectorScrollIndex(weeks, weeks[3]))
    }

    @Test
    fun `clamps to index zero when first week is selected`() {
        assertEquals(0, weekSelectorScrollIndex(weeks, weeks[0]))
    }

    @Test
    fun `returns null when selection is null or absent from list`() {
        assertNull(weekSelectorScrollIndex(weeks, null))
        assertNull(weekSelectorScrollIndex(weeks, SeasonWeek(2025, SeasonPhase.POSTSEASON, 1)))
        assertNull(weekSelectorScrollIndex(emptyList(), weeks[0]))
    }
}
