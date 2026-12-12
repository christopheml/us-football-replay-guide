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

package com.usfootballreplayguide.core.scoring

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NormalisationTest {

    @Test
    fun `ramp maps values linearly and clamps at floor and ceiling`() {
        assertEquals(0.0, ramp(-5.0, 0.0, 10.0))
        assertEquals(0.0, ramp(0.0, 0.0, 10.0))
        assertEquals(0.5, ramp(5.0, 0.0, 10.0))
        assertEquals(1.0, ramp(10.0, 0.0, 10.0))
        assertEquals(1.0, ramp(25.0, 0.0, 10.0))
        assertEquals(0.5, ramp(5, 0, 10))
    }

    @Test
    fun `ramp handles degenerate ceiling less than or equal to floor`() {
        assertEquals(0.0, ramp(4.9, 5.0, 5.0))
        assertEquals(1.0, ramp(5.0, 5.0, 5.0))
        assertEquals(1.0, ramp(7.0, 5.0, 5.0))

        assertEquals(0.0, ramp(3.0, 10.0, 5.0))
        assertEquals(1.0, ramp(5.0, 10.0, 5.0))
    }

    @Test
    fun `ramp returns zero on non-finite inputs`() {
        assertEquals(0.0, ramp(Double.NaN, 0.0, 10.0))
        assertEquals(0.0, ramp(Double.POSITIVE_INFINITY, 0.0, 10.0))
        assertEquals(0.0, ramp(Double.NEGATIVE_INFINITY, 0.0, 10.0))
        assertEquals(0.0, ramp(5.0, Double.NaN, 10.0))
        assertEquals(0.0, ramp(5.0, 0.0, Double.POSITIVE_INFINITY))
    }

    @Test
    fun `weighted average returns null when empty or all entries are ignored`() {
        assertNull(WeightedAverage().valueOrNull())

        val ignored = WeightedAverage().apply {
            add(0.0, 0.8)
            add(-2.0, 0.8)
            add(Double.NaN, 0.8)
            add(Double.POSITIVE_INFINITY, 0.8)
            add(1.0, null)
            add(1.0, Double.NaN)
            add(1.0, Double.POSITIVE_INFINITY)
            add(1.0, Double.NEGATIVE_INFINITY)
        }
        assertNull(ignored.valueOrNull())
    }

    @Test
    fun `weighted average renormalises over valid entries and clamps values`() {
        val avg = WeightedAverage().apply {
            add(0.25, -0.5) // clamped to 0.0
            add(0.25, 1.8) // clamped to 1.0
            add(0.50, true) // 1.0
            add(0.50, false) // 0.0
            add(0.25, null) // ignored
        }
        // (0.25*0 + 0.25*1 + 0.50*1 + 0.50*0) / 1.50 = 0.75 / 1.50 = 0.5
        val result = avg.valueOrNull()
        assertTrue(result != null && abs(result - 0.5) < 1e-9, "expected 0.5, got $result")
    }
}
