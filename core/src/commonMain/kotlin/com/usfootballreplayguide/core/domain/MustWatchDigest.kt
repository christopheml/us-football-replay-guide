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

import com.usfootballreplayguide.core.data.GameRepository
import com.usfootballreplayguide.core.data.settings.AppPreferences
import com.usfootballreplayguide.core.model.ActionVerdict
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours

/**
 * Builds the "what was worth watching yesterday" list that the morning notification shows.
 *
 * The digest is structurally spoiler-free: [Entry] only carries the matchup and the spoiler-free
 * [ActionVerdict] — never scores, records, overtime indicators, or numeric breakdown values.
 */
class MustWatchDigest(
    private val repository: GameRepository,
    private val preferences: AppPreferences,
    private val clock: Clock = Clock.System,
) {

    suspend fun forYesterday(
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): Result<Digest> {
        val now = clock.now()
        val minimum = preferences.current().actionDigestMinimum
        return repository.ratedGamesOn(from = now - 24.hours, until = now).map { games ->
            Digest(
                generatedOn = now.toLocalDateTime(timeZone).date,
                games = games.mapNotNull { game ->
                    game.actionScore?.verdict
                        ?.takeIf(minimum::matches)
                        ?.let { Entry(matchup = game.matchup, verdict = it) }
                },
                allGamesPlayed = games.size,
            )
        }
    }

    /** Spoiler-free projection of a rated game for notifications and summaries. */
    data class Entry(val matchup: String, val verdict: ActionVerdict)

    data class Digest(
        val generatedOn: LocalDate,
        /** Games matching the user's minimum verdict, best first. Structurally spoiler-free. */
        val games: List<Entry>,
        val allGamesPlayed: Int,
    ) {
        val isEmpty: Boolean get() = games.isEmpty()
    }
}
