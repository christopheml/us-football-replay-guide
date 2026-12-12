package com.usfootballreplayguide.app.data

import com.usfootballreplayguide.core.data.cache.CachedRating
import com.usfootballreplayguide.core.data.cache.CachedSchedule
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
        snapshot = updated
        val encoded = json.encodeToString(Snapshot.serializer(), updated).encodeToByteArray()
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

    private fun SeasonWeek.key(): String = "$year-${phase.name}-$number"
}
