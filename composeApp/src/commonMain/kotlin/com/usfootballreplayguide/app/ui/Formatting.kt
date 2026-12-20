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

package com.usfootballreplayguide.app.ui

import com.usfootballreplayguide.core.model.Game
import com.usfootballreplayguide.core.model.GameState
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Small hand-rolled French date formatting: `kotlinx-datetime` has no locale aware formatter, and
 * pulling one in per platform is not worth it for two formats.
 */
object Formatting {

    private val weekDays = listOf("lun.", "mar.", "mer.", "jeu.", "ven.", "sam.", "dim.")
    private val months = listOf(
        "janv.", "févr.", "mars", "avr.", "mai", "juin",
        "juil.", "août", "sept.", "oct.", "nov.", "déc.",
    )

    fun dayAndTime(instant: Instant, timeZone: TimeZone = TimeZone.currentSystemDefault()): String {
        val local = instant.toLocalDateTime(timeZone)
        return "${dayHeader(local.date)} · ${formatTime(local.hour, local.minute)}"
    }

    fun time(instant: Instant, timeZone: TimeZone = TimeZone.currentSystemDefault()): String {
        val local = instant.toLocalDateTime(timeZone)
        return formatTime(local.hour, local.minute)
    }

    private fun formatTime(hour: Int, minute: Int): String =
        "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"

    fun dayHeader(date: LocalDate): String =
        "${weekDays[date.dayOfWeek.ordinal]} ${date.day} ${months[date.month.number - 1]}"

    fun date(instant: Instant, timeZone: TimeZone = TimeZone.currentSystemDefault()): LocalDate =
        instant.toLocalDateTime(timeZone).date

    /** What to show in place of the score while the game is hidden. */
    fun statusLabel(
        game: Game,
        revealed: Boolean = false,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
        now: Instant = Clock.System.now(),
    ): String = when (game.effectiveState(now)) {
        GameState.SCHEDULED -> time(game.kickoff, timeZone)

        GameState.IN_PROGRESS -> buildString {
            append(Strings.inProgress)
            val inOvertime = game.status.wentToOvertime || game.status.period > 4
            // Showing an overtime period/clock while hidden leaks that the game was tied after Q4.
            if (!inOvertime || revealed) {
                game.status.displayClock?.let { clock ->
                    val periodLabel = when {
                        game.status.period <= 4 -> "Q${game.status.period}"
                        game.status.period == 5 -> "OT"
                        else -> "OT${game.status.period - 4}"
                    }
                    append(" · $periodLabel $clock")
                }
            }
        }

        // "(OT)" says the game was tied after four quarters, so it waits for the reveal.
        GameState.FINAL ->
            if (revealed &&
                game.status.wentToOvertime
            ) {
                "${Strings.finished} (OT)"
            } else {
                Strings.finished
            }

        GameState.POSTPONED -> Strings.postponed
    }

    fun hourLabel(hour: Int): String = "${hour.toString().padStart(2, '0')}:00"

    /** Formats a finite number with fixed [decimals] places, falling back to zero on non-finite values. */
    fun decimal(value: Double, decimals: Int = 1): String {
        require(decimals >= 0) { "decimals must be non-negative" }
        if (!value.isFinite()) {
            return if (decimals == 0) "0" else "0.${"0".repeat(decimals)}"
        }
        if (decimals == 0) return value.roundToLong().toString()
        var factor = 1L
        repeat(decimals) { factor *= 10L }
        val scaled = (value * factor).roundToLong()
        val sign = if (scaled < 0L) "-" else ""
        val absScaled = abs(scaled)
        val whole = absScaled / factor
        val frac = (absScaled % factor).toString().padStart(decimals, '0')
        return "$sign$whole.$frac"
    }
}
