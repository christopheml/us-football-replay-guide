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
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

@Serializable
data class Game(
    val id: String,
    val week: SeasonWeek,
    val kickoff: Instant,
    val home: Team,
    val away: Team,
    val status: GameStatus,
    val venue: String? = null,
    val broadcast: String? = null,
    /** National prime time window (Thursday/Sunday/Monday night). Feeds the "stakes" criterion. */
    val isPrimetime: Boolean = false,
    val isConferenceGame: Boolean = false,
    /** Null until the user asks for it, or while spoiler-free mode hides it. */
    val result: GameResult? = null,
    /** Cumulative action score; only [ActionScore.verdict] is spoiler-free. */
    val actionScore: ActionScore? = null,
) {
    /** `SF @ SEA`, the spoiler-free way to name a game. */
    val matchup: String get() = "${away.abbreviation} @ ${home.abbreviation}"

    val isRateable: Boolean get() = status.isFinal

    /**
     * Display state of the game at [now].
     *
     * Because the static nflverse feed is not polled live, a game whose kickoff has passed is
     * shown as [GameState.IN_PROGRESS] for [IN_PROGRESS_WINDOW], then as [GameState.FINAL] while
     * waiting for feed results. [status] and [isRateable] remain strictly driven by feed data.
     */
    fun effectiveState(now: Instant = Clock.System.now()): GameState = when (status.state) {
        GameState.FINAL, GameState.POSTPONED -> status.state

        GameState.SCHEDULED, GameState.IN_PROGRESS -> when {
            now < kickoff -> GameState.SCHEDULED
            now < kickoff + IN_PROGRESS_WINDOW -> GameState.IN_PROGRESS
            else -> GameState.FINAL
        }
    }

    companion object {
        val IN_PROGRESS_WINDOW = 4.hours
    }
}
