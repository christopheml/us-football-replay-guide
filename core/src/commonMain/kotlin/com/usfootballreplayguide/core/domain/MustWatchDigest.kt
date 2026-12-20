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
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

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
        val today = now.toLocalDateTime(timeZone).date
        val yesterday = today.minus(1, DateTimeUnit.DAY)
        return forWindow(
            from = now - 24.hours,
            until = now,
            date = yesterday,
            generatedOn = today,
        )
    }

    suspend fun forDate(
        date: LocalDate,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): Result<Digest> = forWindow(
        from = date.atStartOfDayIn(timeZone),
        until = date.plus(1, DateTimeUnit.DAY).atStartOfDayIn(timeZone),
        date = date,
        generatedOn = date,
    )

    private suspend fun forWindow(
        from: Instant,
        until: Instant,
        date: LocalDate,
        generatedOn: LocalDate,
    ): Result<Digest> {
        val settings = preferences.current()
        return repository.ratedGamesOn(from, until).map { games ->
            val picks = games
                .filter { game ->
                    game.actionScore?.verdict?.let {
                        settings.actionDigestMinimum.matches(it)
                    } == true
                }
                .mapNotNull { game ->
                    val verdict = game.actionScore?.verdict ?: return@mapNotNull null
                    Entry(gameId = game.id, matchup = game.matchup, verdict = verdict)
                }
            Digest(
                date = date,
                generatedOn = generatedOn,
                games = picks,
                allGamesPlayed = games.size,
            )
        }
    }

    /** Spoiler-free projection of a rated game for notifications and summaries. */
    data class Entry(val gameId: String, val matchup: String, val verdict: ActionVerdict)

    data class Digest(
        val date: LocalDate,
        val generatedOn: LocalDate,
        /** Games matching the user's minimum verdict, best first. Structurally spoiler-free. */
        val games: List<Entry>,
        val allGamesPlayed: Int,
    ) {
        val isEmpty: Boolean get() = games.isEmpty()
        val best: Entry? get() = games.firstOrNull()
    }
}
