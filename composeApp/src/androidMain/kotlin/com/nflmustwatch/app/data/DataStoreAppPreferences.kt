package com.nflmustwatch.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nflmustwatch.core.data.settings.ActionDigestMinimum
import com.nflmustwatch.core.data.settings.AppPreferences
import com.nflmustwatch.core.data.settings.ScoringMode
import com.nflmustwatch.core.data.settings.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class DataStoreAppPreferences(context: Context) : AppPreferences {

    private val store = context.applicationContext.dataStore

    override val settings: Flow<UserSettings> = store.data.map { it.toSettings() }

    override suspend fun current(): UserSettings = settings.first()

    override suspend fun setSpoilerFree(enabled: Boolean) {
        store.edit { it[Keys.spoilerFree] = enabled }
    }

    override suspend fun setScoringMode(mode: ScoringMode) {
        store.edit { it[Keys.scoringMode] = mode.name }
    }

    override suspend fun setDigestEnabled(enabled: Boolean) {
        store.edit { it[Keys.digestEnabled] = enabled }
    }

    override suspend fun setDigestHour(hour: Int) {
        store.edit { it[Keys.digestHour] = hour.coerceIn(0, 23) }
    }

    override suspend fun setDigestThreshold(threshold: Int) {
        store.edit { it[Keys.digestThreshold] = threshold.coerceIn(0, 100) }
    }

    override suspend fun setActionDigestMinimum(minimum: ActionDigestMinimum) {
        store.edit { it[Keys.actionDigestMinimum] = minimum.name }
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
        val scoringMode = this[Keys.scoringMode]
            ?.let { raw -> ScoringMode.entries.firstOrNull { it.name == raw } }
            ?: defaults.scoringMode
        val actionMinimum = this[Keys.actionDigestMinimum]
            ?.let { raw -> ActionDigestMinimum.entries.firstOrNull { it.name == raw } }
            ?: defaults.actionDigestMinimum
        return UserSettings(
            spoilerFree = this[Keys.spoilerFree] ?: defaults.spoilerFree,
            scoringMode = scoringMode,
            digestEnabled = this[Keys.digestEnabled] ?: defaults.digestEnabled,
            digestHour = this[Keys.digestHour] ?: defaults.digestHour,
            digestThreshold = this[Keys.digestThreshold] ?: defaults.digestThreshold,
            actionDigestMinimum = actionMinimum,
            revealedGameIds = this[Keys.revealed].orEmpty(),
        )
    }

    private object Keys {
        val spoilerFree = booleanPreferencesKey("spoiler_free")
        val scoringMode = stringPreferencesKey("scoring_mode")
        val digestEnabled = booleanPreferencesKey("digest_enabled")
        val digestHour = intPreferencesKey("digest_hour")
        val digestThreshold = intPreferencesKey("digest_threshold")
        val actionDigestMinimum = stringPreferencesKey("action_digest_minimum")
        val revealed = stringSetPreferencesKey("revealed_games")
    }
}
