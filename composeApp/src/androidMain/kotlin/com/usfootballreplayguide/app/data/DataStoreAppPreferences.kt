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

package com.usfootballreplayguide.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.usfootballreplayguide.core.data.settings.ActionDigestMinimum
import com.usfootballreplayguide.core.data.settings.AppPreferences
import com.usfootballreplayguide.core.data.settings.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class DataStoreAppPreferences(context: Context) : AppPreferences {

    private val store = context.applicationContext.dataStore

    override val settings: Flow<UserSettings> = store.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { it.toSettings() }

    override suspend fun current(): UserSettings = settings.first()

    override suspend fun setDigestEnabled(enabled: Boolean) {
        store.edit { it[Keys.digestEnabled] = enabled }
    }

    override suspend fun setDigestHour(hour: Int) {
        store.edit { it[Keys.digestHour] = hour.coerceIn(0, 23) }
    }

    override suspend fun setActionDigestMinimum(minimum: ActionDigestMinimum) {
        store.edit { it[Keys.actionDigestMinimum] = minimum.name }
    }

    override suspend fun setLastDigestDate(date: String) {
        store.edit { it[Keys.lastDigestDate] = date }
    }

    override suspend fun reveal(gameId: String) {
        store.edit { preferences ->
            preferences[Keys.revealed] = preferences[Keys.revealed].orEmpty() + gameId
        }
    }

    override suspend fun hideAgain(gameId: String) {
        store.edit { preferences ->
            preferences[Keys.revealed] = preferences[Keys.revealed].orEmpty() - gameId
        }
    }

    private fun Preferences.toSettings(): UserSettings {
        val defaults = UserSettings()
        val actionMinimum = this[Keys.actionDigestMinimum]
            ?.let { raw -> ActionDigestMinimum.entries.firstOrNull { it.name == raw } }
            ?: defaults.actionDigestMinimum
        return UserSettings(
            digestEnabled = this[Keys.digestEnabled] ?: defaults.digestEnabled,
            digestHour = (this[Keys.digestHour] ?: defaults.digestHour).coerceIn(0, 23),
            actionDigestMinimum = actionMinimum,
            lastDigestDate = this[Keys.lastDigestDate],
            revealedGameIds = this[Keys.revealed].orEmpty(),
        )
    }

    private object Keys {
        val digestEnabled = booleanPreferencesKey("digest_enabled")
        val digestHour = intPreferencesKey("digest_hour")
        val actionDigestMinimum = stringPreferencesKey("action_digest_minimum")
        val lastDigestDate = stringPreferencesKey("last_digest_date")
        val revealed = stringSetPreferencesKey("revealed_games")
    }
}
