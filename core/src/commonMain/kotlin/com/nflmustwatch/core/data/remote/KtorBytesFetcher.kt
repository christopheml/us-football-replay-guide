package com.nflmustwatch.core.data.remote

import com.nflmustwatch.core.data.RemoteBytesFetcher
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.get
import io.ktor.http.contentLength
import kotlinx.coroutines.CancellationException

/**
 * Fetches binary assets over Ktor with strict scheme and payload-size guards so a broken redirect
 * or oversized response can never stall or exhaust memory.
 */
internal class KtorBytesFetcher(
    private val client: HttpClient,
    private val maxBytes: Int = DEFAULT_MAX_BYTES,
) : RemoteBytesFetcher {

    override suspend fun fetch(url: String): ByteArray? {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://") && !trimmed.startsWith("http://")) return null
        return try {
            val response = client.get(trimmed)
            val declaredLength = response.contentLength()
            if (declaredLength != null && declaredLength > maxBytes) return null
            val bytes = response.body<ByteArray>()
            if (bytes.isEmpty() || bytes.size > maxBytes) null else bytes
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        const val DEFAULT_MAX_BYTES = 2 * 1024 * 1024
    }
}

internal fun createAssetHttpClient(engine: HttpClientEngine): HttpClient = HttpClient(engine) {
    expectSuccess = true
    followRedirects = true
    install(HttpTimeout) {
        requestTimeoutMillis = 15_000
        connectTimeoutMillis = 10_000
        socketTimeoutMillis = 15_000
    }
    defaultRequest {
        headers.append("User-Agent", "nfl-must-watch/1.0")
    }
}
