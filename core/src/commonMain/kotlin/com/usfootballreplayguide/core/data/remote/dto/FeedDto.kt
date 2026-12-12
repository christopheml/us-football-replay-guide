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

package com.usfootballreplayguide.core.data.remote.dto

import com.usfootballreplayguide.core.model.Game
import com.usfootballreplayguide.core.model.GameInsights
import com.usfootballreplayguide.core.model.SeasonWeek
import kotlinx.serialization.Serializable

/** Top-level manifest served at `<baseUrl>/index.json`. */
@Serializable
internal data class FeedIndexDto(
    val schemaVersion: Int = 1,
    val generatedAt: String? = null,
    val season: Int? = null,
    val currentWeek: SeasonWeek? = null,
    val weeks: List<FeedWeekRefDto> = emptyList(),
)

@Serializable
internal data class FeedWeekRefDto(
    val year: Int,
    val phase: String,
    val number: Int,
    val path: String,
)

/** Per-week payload served at `<baseUrl>/<year>/<PHASE>-<number>.json`. */
@Serializable
internal data class WeekFeedDto(
    val schemaVersion: Int = 1,
    val generatedAt: String? = null,
    val week: SeasonWeek? = null,
    val games: List<FeedGameEntryDto> = emptyList(),
)

@Serializable
internal data class FeedGameEntryDto(val game: Game, val insights: GameInsights? = null)
