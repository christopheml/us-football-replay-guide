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

/**
 * A franchise as returned by the schedule endpoint.
 *
 * [record] carries the team's season record from the feed, which updates once a game goes final,
 * so UI layers must hide [record] until the user reveals the game: on upcoming games it already
 * includes the results of the weeks before.
 */
@Serializable
data class Team(
    val id: String,
    val abbreviation: String,
    val displayName: String,
    val shortName: String,
    val logoUrl: String? = null,
    /** Dark-surface variant when the feed supplies one (e.g. ESPN's `rel: ["dark"]` logo). */
    val darkLogoUrl: String? = null,
    /** Hex colour without the leading `#`, e.g. `002244`. */
    val primaryColor: String? = null,
    val secondaryColor: String? = null,
    /** Season record such as `3-1`, when the source provides it. */
    val record: String? = null,
) {
    /** Wins parsed from [record], or null when unknown or malformed. */
    val wins: Int? get() = parsedRecord()?.first

    /** Losses parsed from [record], or null when unknown or malformed. */
    val losses: Int? get() = parsedRecord()?.second

    private fun parsedRecord(): Pair<Int, Int>? {
        val parts = record?.split('-') ?: return null
        if (parts.size < 2) return null
        val w = parts[0].trim().toIntOrNull() ?: return null
        val l = parts[1].trim().toIntOrNull() ?: return null
        return w to l
    }
}
