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

import com.usfootballreplayguide.core.data.cache.CachedRating
import com.usfootballreplayguide.core.data.cache.CachedSchedule
import com.usfootballreplayguide.core.data.cache.FeedMetadata
import com.usfootballreplayguide.core.data.cache.GameDataCache
import com.usfootballreplayguide.core.model.ActionScore
import com.usfootballreplayguide.core.model.Game
import com.usfootballreplayguide.core.model.GameInsights
import com.usfootballreplayguide.core.model.SeasonWeek
import com.usfootballreplayguide.core.suspendRunCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.time.Instant

/**
 * Disk cache, so a rating computed once survives restarts — and so the morning digest can run
 * without refetching a whole week of box scores.
 */
class FileGameDataCache(private val file: File) : GameDataCache {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val mutex = Mutex()
    private var snapshot: Snapshot? = null

    @Serializable
    private data class Snapshot(
        val schedules: Map<String, CachedSchedule> = emptyMap(),
        val ratings: Map<String, CachedRating> = emptyMap(),
        val metadata: FeedMetadata? = null,
    )

    override suspend fun schedule(week: SeasonWeek): CachedSchedule? =
        mutex.withLock { load().schedules[week.key()] }

    override suspend fun putSchedule(week: SeasonWeek, games: List<Game>, fetchedAt: Instant) {
        mutex.withLock {
            val current = load()
            save(
                current.copy(
                    schedules = current.schedules + (
                        week.key() to CachedSchedule(
                            games,
                            fetchedAt,
                        )
                        ),
                ),
            )
        }
    }

    override suspend fun putWeek(
        week: SeasonWeek,
        games: List<Game>,
        ratings: Map<String, CachedRating>,
        fetchedAt: Instant,
    ) {
        mutex.withLock {
            val current = load()
            save(
                current.copy(
                    schedules = current.schedules + (
                        week.key() to CachedSchedule(
                            games,
                            fetchedAt,
                        )
                        ),
                    ratings = current.ratings + ratings,
                ),
            )
        }
    }

    override suspend fun game(gameId: String): Game? = mutex.withLock {
        load().schedules.values.firstNotNullOfOrNull { cached ->
            cached.games.firstOrNull { it.id == gameId }
        }
    }

    override suspend fun rating(gameId: String): CachedRating? =
        mutex.withLock { load().ratings[gameId] }

    override suspend fun putRating(
        gameId: String,
        actionScore: ActionScore,
        insights: GameInsights,
        fetchedAt: Instant?,
        schemaVersion: Int,
    ) {
        mutex.withLock {
            val current = load()
            save(
                current.copy(
                    ratings = current.ratings + (
                        gameId to CachedRating(
                            actionScore = actionScore,
                            insights = insights,
                            schemaVersion = schemaVersion,
                            fetchedAt = fetchedAt,
                        )
                        ),
                ),
            )
        }
    }

    override suspend fun allRatings(): Map<String, CachedRating> = mutex.withLock { load().ratings }

    override suspend fun feedMetadata(): FeedMetadata? = mutex.withLock {
        val current = load()
        current.metadata ?: current.schedules.values.maxOfOrNull { it.fetchedAt }?.let {
            FeedMetadata(fetchedAt = it)
        }
    }

    override suspend fun putFeedMetadata(metadata: FeedMetadata) {
        mutex.withLock {
            val current = load()
            save(current.copy(metadata = metadata))
        }
    }

    override suspend fun clear() {
        mutex.withLock {
            snapshot = Snapshot()
            withContext(Dispatchers.IO) { file.delete() }
        }
    }

    private suspend fun load(): Snapshot {
        snapshot?.let { return it }
        val loaded = withContext(Dispatchers.IO) {
            suspendRunCatching {
                if (file.exists()) {
                    json.decodeFromString(Snapshot.serializer(), file.readText())
                } else {
                    Snapshot()
                }
            }.getOrElse {
                // Corrupt or incompatible cache file: drop it so we recover cleanly on next save.
                file.delete()
                Snapshot()
            }
        }
        snapshot = loaded
        return loaded
    }

    private suspend fun save(updated: Snapshot) {
        val pruned = updated.pruneOlderSeasons()
        snapshot = pruned
        val encoded = json.encodeToString(Snapshot.serializer(), pruned).encodeToByteArray()
        withContext(NonCancellable + Dispatchers.IO) {
            suspendRunCatching {
                val parent = file.parentFile ?: File(".")
                parent.mkdirs()
                val tmp = File.createTempFile("game-cache-", ".tmp", parent)
                try {
                    FileOutputStream(tmp).use { stream ->
                        stream.write(encoded)
                        stream.fd.sync()
                    }
                    try {
                        Files.move(
                            tmp.toPath(),
                            file.toPath(),
                            StandardCopyOption.ATOMIC_MOVE,
                            StandardCopyOption.REPLACE_EXISTING,
                        )
                    } catch (_: AtomicMoveNotSupportedException) {
                        Files.move(
                            tmp.toPath(),
                            file.toPath(),
                            StandardCopyOption.REPLACE_EXISTING,
                        )
                    }
                } finally {
                    if (tmp.exists()) tmp.delete()
                }
            }
        }
    }

    private fun Snapshot.pruneOlderSeasons(): Snapshot {
        val latestSeason = schedules.keys
            .mapNotNull { it.substringBefore('-').toIntOrNull() }
            .maxOrNull() ?: return this
        val keptSchedules = schedules.filterKeys { key ->
            val year = key.substringBefore('-').toIntOrNull()
            year == null || year >= latestSeason
        }
        if (keptSchedules.size == schedules.size) {
            val keptRatings = ratings.filterKeys { !it.isFromOlderSeason(latestSeason) }
            return if (keptRatings.size == ratings.size) this else copy(ratings = keptRatings)
        }
        val droppedGameIds = schedules
            .filterKeys { it !in keptSchedules }
            .values
            .flatMap { cached -> cached.games.map { it.id } }
            .toSet()
        val keptRatings = ratings.filterKeys { gameId ->
            gameId !in droppedGameIds && !gameId.isFromOlderSeason(latestSeason)
        }
        return Snapshot(schedules = keptSchedules, ratings = keptRatings, metadata = metadata)
    }

    private fun String.isFromOlderSeason(latestSeason: Int): Boolean {
        if ('_' !in this) return false
        val year = substringBefore('_').toIntOrNull() ?: return false
        return year in 1900..3000 && year < latestSeason
    }

    private fun SeasonWeek.key(): String = "$year-${phase.name}-$number"
}
