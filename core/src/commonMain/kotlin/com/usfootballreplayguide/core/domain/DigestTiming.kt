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

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

object DigestTiming {

    /**
     * Next wall-clock occurrence of [hour] o'clock in [timeZone], strictly after [now].
     *
     * Computed from the local date rather than by adding 24 hours, so the digest keeps firing at
     * the chosen hour across daylight saving time changes.
     */
    fun nextTrigger(hour: Int, now: Instant, timeZone: TimeZone): Instant {
        val time = LocalTime(hour.coerceIn(0, 23), 0)
        val today = now.toLocalDateTime(timeZone).date
        val todayAtHour = LocalDateTime(today, time).toInstant(timeZone)
        if (todayAtHour > now) return todayAtHour
        return LocalDateTime(today.plus(1, DateTimeUnit.DAY), time).toInstant(timeZone)
    }
}
