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

package com.usfootballreplayguide.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class SeasonPhase {
    PRESEASON,
    REGULAR,
    POSTSEASON,
}

/** Identifies one week of one NFL season, which is how the schedule is paginated. */
@Serializable
data class SeasonWeek(val year: Int, val phase: SeasonPhase, val number: Int) :
    Comparable<SeasonWeek> {

    override fun compareTo(other: SeasonWeek): Int = when {
        year != other.year -> year.compareTo(other.year)
        phase != other.phase -> phase.ordinal.compareTo(other.phase.ordinal)
        else -> number.compareTo(other.number)
    }
}
