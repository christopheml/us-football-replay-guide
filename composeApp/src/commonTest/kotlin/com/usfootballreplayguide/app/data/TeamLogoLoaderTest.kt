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

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.colorspace.ColorSpace
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import com.usfootballreplayguide.core.data.RemoteBytesFetcher
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TeamLogoLoaderTest {

    private class FakeImageBitmap(val tag: String) : ImageBitmap {
        override val width: Int = 64
        override val height: Int = 64
        override val config: ImageBitmapConfig = ImageBitmapConfig.Argb8888
        override val colorSpace: ColorSpace = ColorSpaces.Srgb
        override val hasAlpha: Boolean = true
        override fun readPixels(
            buffer: IntArray,
            startX: Int,
            startY: Int,
            width: Int,
            height: Int,
            bufferOffset: Int,
            stride: Int,
        ) = Unit
        override fun prepareToDraw() = Unit
    }

    private class InMemoryLogoDiskCache : LogoDiskCache {
        val entries = mutableMapOf<String, ByteArray>()
        var readCount = 0
        var writeCount = 0

        override suspend fun read(url: String): ByteArray? {
            readCount++
            return entries[url]
        }

        override suspend fun write(url: String, bytes: ByteArray) {
            writeCount++
            entries[url] = bytes
        }
    }

    private class FakeFetcher(private val handler: suspend (String) -> ByteArray?) :
        RemoteBytesFetcher {
        var fetchCount = 0
        override suspend fun fetch(url: String): ByteArray? {
            fetchCount++
            return handler(url)
        }
        override fun close() = Unit
    }

    @Test
    fun `serves from memory and disk cache and enforces memory eviction`() = runTest {
        val disk = InMemoryLogoDiskCache()
        val fetcher = FakeFetcher { url -> url.encodeToByteArray() }
        val loader = TeamLogoLoader(
            fetcher = fetcher,
            diskCache = disk,
            decode = { bytes, _ -> FakeImageBitmap(bytes.decodeToString()) },
            workDispatcher = Dispatchers.Default,
            maxMemoryEntries = 2,
        )
        loader.use {
            val url1 = "https://a.espncdn.com/1.png"
            val url2 = "https://a.espncdn.com/2.png"
            val url3 = "https://a.espncdn.com/3.png"

            assertNull(it.peek(url1))
            val first = assertNotNull(it.load(url1))
            assertSame(first, it.peek(url1))
            assertSame(first, it.load(url1))
            assertEquals(1, fetcher.fetchCount, "memory hit must not refetch")

            // Evict url1 by loading url2 and url3 with maxMemoryEntries = 2.
            assertNotNull(it.load(url2))
            assertNotNull(it.load(url3))
            assertNull(it.peek(url1), "eldest entry should be evicted from memory")
            assertEquals(3, fetcher.fetchCount)

            // Reloading url1 hits disk cache rather than the network.
            assertNotNull(it.load(url1))
            assertEquals(3, fetcher.fetchCount, "disk hit must not trigger network fetch")
            assertNotNull(it.peek(url1))
        }
    }

    @Test
    fun `deduplicates concurrent in-flight requests for the same URL`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val fetcher = FakeFetcher { url ->
            started.complete(Unit)
            gate.await()
            url.encodeToByteArray()
        }
        val loader = TeamLogoLoader(
            fetcher = fetcher,
            decode = { bytes, _ -> FakeImageBitmap(bytes.decodeToString()) },
            workDispatcher = Dispatchers.Default,
        )
        loader.use {
            val url = "https://a.espncdn.com/dedup.png"
            val first = async { it.load(url) }
            started.await()
            val second = async { it.load(url) }
            gate.complete(Unit)

            val (b1, b2) = awaitAll(first, second)
            assertNotNull(b1)
            assertSame(b1, b2)
            assertEquals(1, fetcher.fetchCount, "in-flight loads must share a single request")
        }
    }

    @Test
    fun `caller cancellation does not poison inFlight map for subsequent loads`() = runTest {
        val firstStarted = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        var attempts = 0
        val fetcher = FakeFetcher { url ->
            val attempt = ++attempts
            if (attempt == 1) {
                firstStarted.complete(Unit)
                releaseFirst.await()
                null
            } else {
                url.encodeToByteArray()
            }
        }
        val loader = TeamLogoLoader(
            fetcher = fetcher,
            decode = { bytes, _ -> FakeImageBitmap(bytes.decodeToString()) },
            workDispatcher = Dispatchers.Default,
        )
        loader.use { logoLoader ->
            val url = "https://a.espncdn.com/cancel.png"
            val cancelledCaller = launch { logoLoader.load(url) }
            firstStarted.await()
            cancelledCaller.cancelAndJoin()
            releaseFirst.complete(Unit)

            // Wait for the background deferred's NonCancellable cleanup to finish and retry cleanly.
            var loaded: ImageBitmap? = null
            repeat(5) {
                loaded = logoLoader.load(url)
                if (loaded != null) return@repeat
                delay(10)
            }
            assertNotNull(loaded, "subsequent load must recover cleanly after caller cancellation")
        }
    }

    @Test
    fun `caps concurrent network loads with the internal semaphore`() = runTest {
        val mutex = Mutex()
        var active = 0
        var maxActive = 0
        val fetcher = FakeFetcher { url ->
            mutex.withLock {
                active++
                if (active > maxActive) maxActive = active
            }
            delay(20)
            mutex.withLock { active-- }
            url.encodeToByteArray()
        }
        val loader = TeamLogoLoader(
            fetcher = fetcher,
            decode = { bytes, _ -> FakeImageBitmap(bytes.decodeToString()) },
            workDispatcher = Dispatchers.Default,
        )
        loader.use {
            val results = (1..16).map { index ->
                async { it.load("https://a.espncdn.com/team-$index.png") }
            }.awaitAll()

            assertEquals(16, results.filterNotNull().size)
            assertTrue(maxActive in 1..6, "expected max concurrent loads <= 6, got $maxActive")
        }
    }
}
