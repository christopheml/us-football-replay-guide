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

import com.usfootballreplayguide.core.model.SeasonPhase
import com.usfootballreplayguide.core.model.SeasonWeek
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * Locates "now" in the NFL calendar without a network call. The repository prefers the feed's
 * manifest when reachable and falls back to this, which is also used offline.
 */
object SeasonCalendar {

    const val REGULAR_SEASON_WEEKS = 18

    /** Kickoff times and NFL week boundaries are defined in US Eastern time. */
    val NflTimeZone: TimeZone = TimeZone.of("America/New_York")

    /** Postseason rounds: Wild Card (1), Divisional (2), Conference (3), Super Bowl (5). */
    private val POSTSEASON_ROUNDS = listOf(1, 2, 3, 5)

    /**
     * The season labelled 2025 runs from September 2025 to February 2026. Between March and June
     * the most recent completed season is the interesting one.
     */
    fun currentSeasonYear(now: Instant, timeZone: TimeZone = TimeZone.currentSystemDefault()): Int {
        val date = now.toLocalDateTime(timeZone).date
        return if (date.month.number >= 7) date.year else date.year - 1
    }

    fun weeksOf(year: Int): List<SeasonWeek> =
        (1..REGULAR_SEASON_WEEKS).map { SeasonWeek(year, SeasonPhase.REGULAR, it) } +
            POSTSEASON_ROUNDS.map { SeasonWeek(year, SeasonPhase.POSTSEASON, it) }

    /**
     * Week 1 kicks off on the Thursday after Labor Day (the first Monday of September), and every
     * week runs Thursday to Wednesday.
     */
    fun week1Kickoff(year: Int): LocalDate {
        val september1 = LocalDate(year, 9, 1)
        val daysToMonday =
            (DayOfWeek.MONDAY.isoDayNumber - september1.dayOfWeek.isoDayNumber + 7) % 7
        val laborDay = september1.plus(daysToMonday, DateTimeUnit.DAY)
        return laborDay.plus(3, DateTimeUnit.DAY)
    }

    /**
     * Best guess of the week being played on [now]. Dates before the opener map to week 1, and
     * dates past week 18 map to the postseason rounds in order.
     */
    fun estimateWeek(
        now: Instant,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): SeasonWeek {
        val year = currentSeasonYear(now, timeZone)
        val today = now.toLocalDateTime(timeZone).date
        val opener = week1Kickoff(year)
        val daysSinceOpener = opener.daysUntil(today)
        if (daysSinceOpener < 0) return SeasonWeek(year, SeasonPhase.REGULAR, 1)

        val weekIndex = daysSinceOpener / 7 + 1
        if (weekIndex <= REGULAR_SEASON_WEEKS) {
            return SeasonWeek(year, SeasonPhase.REGULAR, weekIndex)
        }
        val postseasonIndex = (weekIndex - REGULAR_SEASON_WEEKS - 1)
            .coerceIn(0, POSTSEASON_ROUNDS.lastIndex)
        return SeasonWeek(year, SeasonPhase.POSTSEASON, POSTSEASON_ROUNDS[postseasonIndex])
    }

    /** Previous playable week in the same season, skipping Pro Bowl week 4. */
    fun previousWeek(week: SeasonWeek): SeasonWeek? = when {
        week.phase == SeasonPhase.POSTSEASON && week.number == 5 -> week.copy(number = 3)

        week.number > 1 -> week.copy(number = week.number - 1)

        week.phase == SeasonPhase.POSTSEASON ->
            SeasonWeek(week.year, SeasonPhase.REGULAR, REGULAR_SEASON_WEEKS)

        else -> null
    }

    /**
     * Whether [week] hides scores by default relative to [currentWeek]: only the current week,
     * the immediately preceding playable week, and future weeks are protected; older weeks reveal
     * their scores automatically.
     */
    fun isSpoilerProtected(week: SeasonWeek, currentWeek: SeasonWeek): Boolean {
        val earliestProtected = previousWeek(currentWeek) ?: currentWeek
        return week >= earliestProtected
    }

    private val DayOfWeek.isoDayNumber: Int get() = ordinal + 1
}
