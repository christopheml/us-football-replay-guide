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

package com.usfootballreplayguide.core.data.settings

import com.usfootballreplayguide.core.domain.SeasonCalendar
import com.usfootballreplayguide.core.model.ActionVerdict
import com.usfootballreplayguide.core.model.Game
import com.usfootballreplayguide.core.model.SeasonWeek
import kotlinx.coroutines.flow.Flow

/** Minimum action-scorer verdict required for a game to appear in the morning notification. */
enum class ActionDigestMinimum(val minimumVerdict: ActionVerdict) {
    THREE_STARS(ActionVerdict.WATCH_THREE_STARS),
    TWO_STARS(ActionVerdict.WATCH_TWO_STARS),
    ONE_STAR(ActionVerdict.WATCH_ONE_STAR),
    HIGHLIGHTS(ActionVerdict.HIGHLIGHTS_ONLY),
    ;

    fun matches(verdict: ActionVerdict): Boolean = verdict.priority <= minimumVerdict.priority
}

/**
 * User settings. The platform layer supplies the storage (DataStore on Android), `core` only
 * describes what is stored.
 */
interface AppPreferences {

    val settings: Flow<UserSettings>

    suspend fun current(): UserSettings

    suspend fun setDigestEnabled(enabled: Boolean)

    /** Local hour, 0..23, at which the morning digest is delivered. */
    suspend fun setDigestHour(hour: Int)

    suspend fun setActionDigestMinimum(minimum: ActionDigestMinimum)

    /** Records the local ISO date (`YYYY-MM-DD`) on which a morning digest was last shown. */
    suspend fun setLastDigestDate(date: String)

    /** Remembers that the user chose to see this game's score, so it stays revealed. */
    suspend fun reveal(gameId: String)

    suspend fun hideAgain(gameId: String)
}

data class UserSettings(
    val digestEnabled: Boolean = true,
    val digestHour: Int = 8,
    /** Minimum action verdict for a game to make the morning notification. */
    val actionDigestMinimum: ActionDigestMinimum = ActionDigestMinimum.ONE_STAR,
    val lastDigestDate: String? = null,
    val revealedGameIds: Set<String> = emptySet(),
) {
    fun isRevealed(gameId: String): Boolean = gameId in revealedGameIds

    /**
     * Scores for the current and previous weeks stay hidden unless manually revealed; older weeks
     * are shown automatically. While [currentWeek] is unknown, scores stay hidden conservatively.
     */
    fun isRevealed(game: Game, currentWeek: SeasonWeek?): Boolean = game.id in revealedGameIds ||
        (currentWeek != null && !SeasonCalendar.isSpoilerProtected(game.week, currentWeek))
}
