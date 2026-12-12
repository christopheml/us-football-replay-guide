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

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import com.usfootballreplayguide.app.platform.decodeImageBitmap
import com.usfootballreplayguide.core.data.RemoteBytesFetcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile

/**
 * Team logo loader with a bounded in-memory [ImageBitmap] cache, persistent disk byte cache,
 * bounded parallel fetches/decodes, and in-flight request deduplication.
 *
 * [peek] reads the in-memory snapshot without blocking or suspending so composables scrolling back
 * into view render cached crests on the very first frame without flashing the fallback badge.
 */
class TeamLogoLoader(
    private val fetcher: RemoteBytesFetcher,
    private val diskCache: LogoDiskCache = NoOpLogoDiskCache,
    private val decode: (ByteArray, Int) -> ImageBitmap? = ::decodeImageBitmap,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val maxMemoryEntries: Int = DEFAULT_MAX_MEMORY_ENTRIES,
    private val maxSizePx: Int = DEFAULT_MAX_SIZE_PX,
) : AutoCloseable {

    private val scope = CoroutineScope(SupervisorJob() + workDispatcher)
    private val loadGate = Semaphore(MAX_CONCURRENT_LOADS)
    private val memoryMutex = Mutex()
    private val memoryOrder = LinkedHashMap<String, ImageBitmap>()

    @Volatile
    private var memorySnapshot: Map<String, ImageBitmap> = emptyMap()

    private val inFlightMutex = Mutex()
    private val inFlight = mutableMapOf<String, Deferred<ImageBitmap?>>()

    /** Synchronous, thread-safe lookup in the decoded memory cache. */
    fun peek(url: String): ImageBitmap? {
        val key = url.trim()
        if (key.isEmpty()) return null
        return memorySnapshot[key]
    }

    /**
     * Resolves [url] from memory, disk cache, or the network. Failures are not cached so logos
     * recover automatically once connectivity returns.
     */
    suspend fun load(url: String): ImageBitmap? {
        val key = url.trim()
        if (key.isEmpty()) return null
        memorySnapshot[key]?.let { return it }

        val deferred = inFlightMutex.withLock {
            memorySnapshot[key]?.let { return it }
            inFlight[key] ?: scope.async(start = CoroutineStart.LAZY) {
                try {
                    val bitmap = loadGate.withPermit { loadFromDiskOrNetwork(key) }
                    if (bitmap != null) {
                        putInMemory(key, bitmap)
                    }
                    bitmap
                } finally {
                    withContext(NonCancellable) {
                        inFlightMutex.withLock { inFlight.remove(key) }
                    }
                }
            }.also { inFlight[key] = it }
        }
        return deferred.await()
    }

    override fun close() {
        scope.cancel()
        fetcher.close()
    }

    private suspend fun loadFromDiskOrNetwork(url: String): ImageBitmap? {
        val cachedBytes = diskCache.read(url)
        if (cachedBytes != null) {
            val decoded = decode(cachedBytes, maxSizePx)
            if (decoded != null) return decoded
        }

        val remoteBytes = fetcher.fetch(url) ?: return null
        val decoded = decode(remoteBytes, maxSizePx) ?: return null
        diskCache.write(url, remoteBytes)
        return decoded
    }

    private suspend fun putInMemory(url: String, bitmap: ImageBitmap) {
        memoryMutex.withLock {
            memoryOrder.remove(url)
            memoryOrder[url] = bitmap
            while (memoryOrder.size > maxMemoryEntries) {
                val eldest = memoryOrder.keys.firstOrNull() ?: break
                memoryOrder.remove(eldest)
            }
            memorySnapshot = LinkedHashMap(memoryOrder)
        }
    }

    companion object {
        /** Holds all 32 NFL franchises plus light/dark variants with room to spare. */
        const val DEFAULT_MAX_MEMORY_ENTRIES = 64

        /** Crisp even at 4x density for the 60.dp detail crest while keeping bitmap RAM low. */
        const val DEFAULT_MAX_SIZE_PX = 256

        private const val MAX_CONCURRENT_LOADS = 6
    }
}

/** Provides the shared [TeamLogoLoader] to UI components; null in previews falls back cleanly. */
val LocalTeamLogoLoader = staticCompositionLocalOf<TeamLogoLoader?> { null }
