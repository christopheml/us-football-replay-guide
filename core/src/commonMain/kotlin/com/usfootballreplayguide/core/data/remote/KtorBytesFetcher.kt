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

import com.usfootballreplayguide.core.data.RemoteBytesFetcher
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.http.parseUrl
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.cancel
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException

/**
 * Fetches binary assets over Ktor with strict HTTPS, host-allowlist, redirect, and streaming
 * payload-size guards so a broken redirect or oversized response can never stall or exhaust memory.
 */
internal class KtorBytesFetcher(
    private val client: HttpClient,
    private val maxBytes: Int = DEFAULT_MAX_BYTES,
    private val allowedHostSuffixes: Set<String> = DEFAULT_ALLOWED_HOST_SUFFIXES,
    private val maxRedirects: Int = DEFAULT_MAX_REDIRECTS,
) : RemoteBytesFetcher {

    private sealed interface Outcome {
        data class Done(val bytes: ByteArray?) : Outcome
        data class Redirect(val nextUrl: Url) : Outcome
    }

    override suspend fun fetch(url: String): ByteArray? {
        var currentUrl = parseAllowedUrl(url) ?: return null
        return try {
            for (hop in 0..maxRedirects) {
                val outcome = client.prepareGet(currentUrl).execute { response ->
                    val status = response.status
                    if (status.value in REDIRECT_STATUS_CODES) {
                        val location = response.headers[HttpHeaders.Location]
                            ?: return@execute Outcome.Done(null)
                        val nextUrl = resolveRedirect(currentUrl, location)
                            ?: return@execute Outcome.Done(null)
                        return@execute Outcome.Redirect(nextUrl)
                    }
                    if (!status.isSuccess()) {
                        return@execute Outcome.Done(null)
                    }
                    val declaredLength = response.contentLength()
                    if (declaredLength != null &&
                        (declaredLength <= 0L || declaredLength > maxBytes)
                    ) {
                        return@execute Outcome.Done(null)
                    }
                    Outcome.Done(readBounded(response.bodyAsChannel(), maxBytes))
                }
                when (outcome) {
                    is Outcome.Done -> return outcome.bytes

                    is Outcome.Redirect -> {
                        if (hop == maxRedirects) return null
                        currentUrl = outcome.nextUrl
                    }
                }
            }
            null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    private fun parseAllowedUrl(raw: String): Url? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val parsed = parseUrl(trimmed) ?: return null
        return parsed.takeIf(::isAllowedUrl)
    }

    private fun resolveRedirect(current: Url, location: String): Url? {
        val trimmed = location.trim()
        if (trimmed.isEmpty()) return null
        val resolved = when {
            trimmed.startsWith("//") -> parseUrl("${current.protocol.name}:$trimmed")

            trimmed.contains("://") -> parseUrl(trimmed)

            trimmed.startsWith(
                "/",
            ) -> parseUrl("${current.protocol.name}://${current.host}$trimmed")

            else -> null
        } ?: return null
        return resolved.takeIf(::isAllowedUrl)
    }

    private fun isAllowedUrl(url: Url): Boolean {
        if (url.protocol != URLProtocol.HTTPS) return false
        if (url.port != URLProtocol.HTTPS.defaultPort) return false
        if (url.user != null || url.password != null) return false
        val host = url.host.lowercase().trimEnd('.')
        if (host.isEmpty()) return false
        return allowedHostSuffixes.any { suffix ->
            val normalized = suffix.lowercase().trimStart('.').trimEnd('.')
            normalized.isNotEmpty() && (host == normalized || host.endsWith(".$normalized"))
        }
    }

    private suspend fun readBounded(channel: ByteReadChannel, maxBytes: Int): ByteArray? {
        val chunks = mutableListOf<ByteArray>()
        var total = 0
        val buffer = ByteArray(minOf(CHUNK_SIZE, maxBytes + 1))
        while (true) {
            val read = channel.readAvailable(buffer, 0, buffer.size)
            if (read == -1) break
            if (read == 0) continue
            total += read
            if (total > maxBytes) {
                channel.cancel()
                return null
            }
            chunks += buffer.copyOf(read)
        }
        if (total == 0) return null
        val result = ByteArray(total)
        var offset = 0
        for (chunk in chunks) {
            chunk.copyInto(result, destinationOffset = offset)
            offset += chunk.size
        }
        return result
    }

    override fun close() = client.close()

    companion object {
        const val DEFAULT_MAX_BYTES = 2 * 1024 * 1024
        const val DEFAULT_MAX_REDIRECTS = 3
        private const val CHUNK_SIZE = 16 * 1024
        val DEFAULT_ALLOWED_HOST_SUFFIXES = setOf(
            "espncdn.com",
            "raw.githubusercontent.com",
            "upload.wikimedia.org",
        )
        private val REDIRECT_STATUS_CODES = setOf(301, 302, 303, 307, 308)
    }
}

internal fun createAssetHttpClient(engineFactory: HttpClientEngineFactory<*>): HttpClient =
    HttpClient(engineFactory) { configureAssetClient() }

internal fun createAssetHttpClient(engine: HttpClientEngine): HttpClient =
    HttpClient(engine) { configureAssetClient() }

private fun HttpClientConfig<*>.configureAssetClient() {
    expectSuccess = false
    followRedirects = false
    install(HttpTimeout) {
        requestTimeoutMillis = 15_000
        connectTimeoutMillis = 10_000
        socketTimeoutMillis = 15_000
    }
    defaultRequest {
        headers[HttpHeaders.UserAgent] = "us-football-replay-guide/1.0"
    }
}
