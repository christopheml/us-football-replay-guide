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

package com.usfootballreplayguide.core.text

import com.usfootballreplayguide.core.model.ActionSignal
import com.usfootballreplayguide.core.model.ActionVerdict
import com.usfootballreplayguide.core.model.SeasonPhase
import com.usfootballreplayguide.core.model.SeasonWeek

/**
 * Wording shared by every front end (the app and the command line), so a verdict reads the same
 * everywhere without revealing a result.
 */
object Labels {

    /** Spoiler-free verdict wording for the cumulative action scorer. */
    fun verdict(verdict: ActionVerdict): String = when (verdict) {
        ActionVerdict.WATCH_THREE_STARS -> "À voir ★★★"
        ActionVerdict.WATCH_TWO_STARS -> "À voir ★★"
        ActionVerdict.WATCH_ONE_STAR -> "À voir ★"
        ActionVerdict.HIGHLIGHTS_ONLY -> "Highlights uniquement"
        ActionVerdict.SKIP -> "À zapper"
    }

    /** Display label for an [ActionSignal] line or missing-signal notice. */
    fun actionSignal(signal: ActionSignal, franchise: Int? = null): String = when (signal) {
        ActionSignal.TOUCHDOWN -> "TD"
        ActionSignal.DEFENSIVE_OR_RETURN_TD -> "TD déf/ret"
        ActionSignal.SAFETY -> "Safety"
        ActionSignal.TURNOVER -> "Turnover"
        ActionSignal.FOURTH_DOWN_STOP -> "4th stop"
        ActionSignal.LONG_FOURTH_DOWN_CONVERSION -> "4th >2y"
        ActionSignal.BIG_PLAY_30_PLUS -> "30+ yds"
        ActionSignal.EXPLOSIVE_PLAY_20_TO_29 -> "20-29 yds"
        ActionSignal.SACK -> "Sack"
        ActionSignal.PASS_DEFENDED -> "PD"
        ActionSignal.LONG_FIELD_GOAL -> "FG 50+"
        ActionSignal.STANDOUT_PERFORMANCE -> "Perf"
        ActionSignal.PUNTS -> franchise?.let { "Punts >$it/éq" } ?: "Punts"
        ActionSignal.PENALTIES -> franchise?.let { "Fautes >$it/éq" } ?: "Fautes"
    }

    fun week(week: SeasonWeek): String = when (week.phase) {
        SeasonPhase.PRESEASON -> "Présaison ${week.number}"

        SeasonPhase.REGULAR -> "Semaine ${week.number}"

        SeasonPhase.POSTSEASON -> when (week.number) {
            1 -> "Wild Card"
            2 -> "Tour de division"
            3 -> "Finales de conférence"
            4 -> "Pro Bowl"
            5 -> "Super Bowl"
            else -> "Playoffs ${week.number}"
        }
    }
}
