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

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** Non-persistent settings, used by tests. */
class InMemoryAppPreferences(initial: UserSettings = UserSettings()) : AppPreferences {

    private val state = MutableStateFlow(initial)

    override val settings: StateFlow<UserSettings> = state

    override suspend fun current(): UserSettings = state.value

    override suspend fun setDigestEnabled(enabled: Boolean) = state.update {
        it.copy(digestEnabled = enabled)
    }

    override suspend fun setDigestHour(hour: Int) =
        state.update { it.copy(digestHour = hour.coerceIn(0, 23)) }

    override suspend fun setActionDigestMinimum(minimum: ActionDigestMinimum) =
        state.update { it.copy(actionDigestMinimum = minimum) }

    override suspend fun setLastDigestDate(date: String) =
        state.update { it.copy(lastDigestDate = date) }

    override suspend fun reveal(gameId: String) =
        state.update { it.copy(revealedGameIds = it.revealedGameIds + gameId) }

    override suspend fun hideAgain(gameId: String) =
        state.update { it.copy(revealedGameIds = it.revealedGameIds - gameId) }
}
