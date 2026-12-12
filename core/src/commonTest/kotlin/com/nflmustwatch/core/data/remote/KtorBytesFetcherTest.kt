package com.nflmustwatch.core.data.remote

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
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
    fun `returns null on http error`() = runTest {
        val engine = MockEngine {
            respond(content = "", status = HttpStatusCode.NotFound)
        }
        val fetcher = KtorBytesFetcher(createAssetHttpClient(engine))
        assertNull(fetcher.fetch("https://a.espncdn.com/i/teamlogos/nfl/500/missing.png"))
    }

    @Test
    fun `rejects non http urls without touching network`() = runTest {
        var calls = 0
        val engine = MockEngine {
            calls++
            respond(content = byteArrayOf(1), status = HttpStatusCode.OK)
        }
        val fetcher = KtorBytesFetcher(createAssetHttpClient(engine))
        assertNull(fetcher.fetch(""))
        assertNull(fetcher.fetch("file:///etc/passwd"))
        assertEquals(0, calls)
    }

    @Test
    fun `rejects empty and oversized payloads`() = runTest {
        val engine = MockEngine { request ->
            val body = if (request.url.toString().endsWith("empty.png")) {
                ByteArray(0)
            } else {
                ByteArray(32) { 1 }
            }
            respond(content = body, status = HttpStatusCode.OK)
        }
        val fetcher = KtorBytesFetcher(createAssetHttpClient(engine), maxBytes = 16)
        assertNull(fetcher.fetch("https://a.espncdn.com/empty.png"))
        assertNull(fetcher.fetch("https://a.espncdn.com/huge.png"))
    }
}
