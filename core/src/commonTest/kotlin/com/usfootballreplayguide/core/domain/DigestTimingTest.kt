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

import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class DigestTimingTest {

    private val paris = TimeZone.of("Europe/Paris")

    @Test
    fun `fires later today when the hour has not passed yet`() {
        assertEquals(
            Instant.parse("2026-12-14T07:00:00Z"),
            DigestTiming.nextTrigger(8, Instant.parse("2026-12-14T05:30:00Z"), paris),
        )
    }

    @Test
    fun `fires tomorrow once the hour has passed or is exactly now`() {
        assertEquals(
            Instant.parse("2026-12-15T07:00:00Z"),
            DigestTiming.nextTrigger(8, Instant.parse("2026-12-14T07:00:00Z"), paris),
        )
        assertEquals(
            Instant.parse("2026-12-15T07:00:00Z"),
            DigestTiming.nextTrigger(8, Instant.parse("2026-12-14T09:58:00Z"), paris),
        )
    }

    @Test
    fun `keeps the local hour across daylight saving time changes`() {
        // Clocks go forward in Paris on 2027-03-28: 8:00 local becomes 06:00 UTC.
        assertEquals(
            Instant.parse("2027-03-28T06:00:00Z"),
            DigestTiming.nextTrigger(8, Instant.parse("2027-03-27T08:00:00Z"), paris),
        )
        // Clocks go back on 2027-10-31: 8:00 local becomes 07:00 UTC again.
        assertEquals(
            Instant.parse("2027-10-31T07:00:00Z"),
            DigestTiming.nextTrigger(8, Instant.parse("2027-10-30T07:00:00Z"), paris),
        )
    }

    @Test
    fun `clamps out of range hours`() {
        assertEquals(
            Instant.parse("2026-12-14T22:00:00Z"),
            DigestTiming.nextTrigger(42, Instant.parse("2026-12-14T09:00:00Z"), paris),
        )
    }
}
