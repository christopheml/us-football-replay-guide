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
enum class GameState { SCHEDULED, IN_PROGRESS, FINAL, POSTPONED }

/**
 * Progress of a game. Score-free, though [wentToOvertime] and overtime [period] values (`>= 5`)
 * imply the game was tied after regulation and must remain hidden until the game is revealed.
 */
@Serializable
data class GameStatus(
    val state: GameState,
    /** Quarter number, 5+ meaning overtime. Zero before kickoff. */
    val period: Int = 0,
    val displayClock: String? = null,
    val wentToOvertime: Boolean = false,
) {
    val isFinal: Boolean get() = state == GameState.FINAL
}
