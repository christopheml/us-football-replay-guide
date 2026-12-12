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

package com.usfootballreplayguide.core.data.remote

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class KtorBytesFetcherTest {

    @Test
    fun `downloads payload bytes on success`() = runTest {
        val expected = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)
        val engine = MockEngine { request ->
            assertEquals(
                "https://a.espncdn.com/i/teamlogos/nfl/500/sea.png",
                request.url.toString(),
            )
            respond(
                content = expected,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "image/png"),
            )
        }
        val fetcher = KtorBytesFetcher(createAssetHttpClient(engine))
        assertContentEquals(
            expected,
            fetcher.fetch("https://a.espncdn.com/i/teamlogos/nfl/500/sea.png"),
        )
    }

    @Test
    fun `allows nflverse logo hosts on github and wikimedia`() = runTest {
        val expected = byteArrayOf(1, 2, 3)
        val engine = MockEngine {
            respond(
                content = expected,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "image/png"),
            )
        }
        val fetcher = KtorBytesFetcher(createAssetHttpClient(engine))
        assertContentEquals(
            expected,
            fetcher.fetch("https://raw.githubusercontent.com/nflverse/nflverse-pbp/master/SEA.png"),
        )
        assertContentEquals(
            expected,
            fetcher.fetch("https://upload.wikimedia.org/wikipedia/en/sea.png"),
        )
    }

    @Test
    fun `returns null on http error`() = runTest {
        val engine = MockEngine {
            respond(content = "", status = HttpStatusCode.NotFound)
        }
        val fetcher = KtorBytesFetcher(createAssetHttpClient(engine))
        assertNull(fetcher.fetch("https://a.espncdn.com/i/teamlogos/nfl/500/missing.png"))
    }

    @Test
    fun `rejects non-https schemes, credentials, and disallowed hosts without network`() = runTest {
        var calls = 0
        val engine = MockEngine {
            calls++
            respond(content = byteArrayOf(1), status = HttpStatusCode.OK)
        }
        val fetcher = KtorBytesFetcher(createAssetHttpClient(engine))
        assertNull(fetcher.fetch(""))
        assertNull(fetcher.fetch("file:///etc/passwd"))
        assertNull(fetcher.fetch("http://a.espncdn.com/i/teamlogos/nfl/500/sea.png"))
        assertNull(fetcher.fetch("https://user:pass@a.espncdn.com/sea.png"))
        assertNull(fetcher.fetch("https://evil.example.com/sea.png"))
        assertNull(fetcher.fetch("https://notespncdn.com/sea.png"))
        assertNull(fetcher.fetch("https://127.0.0.1/sea.png"))
        assertEquals(0, calls)
    }

    @Test
    fun `enforces streaming size cap at exact boundary and above maxBytes`() = runTest {
        val exact = ByteArray(16) { it.toByte() }
        val over = ByteArray(17) { it.toByte() }
        val engine = MockEngine { request ->
            val bytes = when {
                request.url.encodedPath.endsWith("empty.png") -> ByteArray(0)
                request.url.encodedPath.endsWith("exact.png") -> exact
                else -> over
            }
            // Stream via ByteReadChannel without Content-Length to exercise chunked bounding.
            respond(
                content = ByteReadChannel(bytes),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "image/png"),
            )
        }
        val fetcher = KtorBytesFetcher(createAssetHttpClient(engine), maxBytes = 16)
        assertNull(fetcher.fetch("https://a.espncdn.com/empty.png"))
        assertContentEquals(exact, fetcher.fetch("https://a.espncdn.com/exact.png"))
        assertNull(fetcher.fetch("https://a.espncdn.com/over.png"))
    }

    @Test
    fun `follows redirects to allowed https hosts up to hop limit`() = runTest {
        val expected = byteArrayOf(1, 2, 3, 4)
        val engine = MockEngine { request ->
            when (request.url.toString()) {
                "https://a.espncdn.com/step1.png" -> respond(
                    content = "",
                    status = HttpStatusCode.Found,
                    headers = headersOf(HttpHeaders.Location, "https://b.espncdn.com/step2.png"),
                )

                "https://b.espncdn.com/step2.png" -> respond(
                    content = "",
                    status = HttpStatusCode.MovedPermanently,
                    headers = headersOf(HttpHeaders.Location, "/final.png"),
                )

                "https://b.espncdn.com/final.png" -> respond(
                    content = expected,
                    status = HttpStatusCode.OK,
                )

                else -> respond(content = "", status = HttpStatusCode.NotFound)
            }
        }
        val fetcher = KtorBytesFetcher(createAssetHttpClient(engine))
        assertContentEquals(expected, fetcher.fetch("https://a.espncdn.com/step1.png"))
    }

    @Test
    fun `blocks redirects to disallowed hosts, cleartext http, or exceeding max hops`() = runTest {
        var evilCalls = 0
        val engine = MockEngine { request ->
            when (request.url.toString()) {
                "https://a.espncdn.com/to-evil.png" -> respond(
                    content = "",
                    status = HttpStatusCode.Found,
                    headers = headersOf(HttpHeaders.Location, "https://evil.example.com/logo.png"),
                )

                "https://a.espncdn.com/to-http.png" -> respond(
                    content = "",
                    status = HttpStatusCode.Found,
                    headers = headersOf(HttpHeaders.Location, "http://a.espncdn.com/logo.png"),
                )

                "https://a.espncdn.com/loop.png" -> respond(
                    content = "",
                    status = HttpStatusCode.Found,
                    headers = headersOf(HttpHeaders.Location, "https://a.espncdn.com/loop.png"),
                )

                else -> {
                    evilCalls++
                    respond(content = byteArrayOf(9), status = HttpStatusCode.OK)
                }
            }
        }
        val fetcher = KtorBytesFetcher(createAssetHttpClient(engine), maxRedirects = 3)
        assertNull(fetcher.fetch("https://a.espncdn.com/to-evil.png"))
        assertNull(fetcher.fetch("https://a.espncdn.com/to-http.png"))
        assertNull(fetcher.fetch("https://a.espncdn.com/loop.png"))
        assertEquals(0, evilCalls)
    }

    @Test
    fun `propagates CancellationException`() = runTest {
        val engine = MockEngine {
            throw CancellationException("cancelled")
        }
        val fetcher = KtorBytesFetcher(createAssetHttpClient(engine))
        assertFailsWith<CancellationException> {
            fetcher.fetch("https://a.espncdn.com/sea.png")
        }
    }
}
