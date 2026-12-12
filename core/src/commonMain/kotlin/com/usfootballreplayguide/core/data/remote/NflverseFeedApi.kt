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

import com.usfootballreplayguide.core.data.remote.dto.FeedIndexDto
import com.usfootballreplayguide.core.data.remote.dto.WeekFeedDto
import com.usfootballreplayguide.core.model.SeasonPhase
import com.usfootballreplayguide.core.model.SeasonWeek
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.get
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json

/**
 * Fetches static JSON files generated from nflverse datasets and published on GitHub Pages.
 *
 * One week file carries both the schedule and every finished game's [GameInsights], keeping
 * refreshes down to a single lightweight HTTP GET.
 */
internal class NflverseFeedApi(
    private val client: HttpClient,
    private val baseUrl: String = DEFAULT_BASE_URL,
) : AutoCloseable {

    private val normalizedBaseUrl = baseUrl.trimEnd('/')

    /** Manifest listing the published season and current NFL week. */
    suspend fun index(): FeedIndexDto = client.get("$normalizedBaseUrl/index.json").body()

    /** Schedule and pre-extracted play-by-play insights for one week. */
    suspend fun week(week: SeasonWeek): WeekFeedDto =
        client.get("$normalizedBaseUrl/${weekPath(week)}").body()

    override fun close() = client.close()

    companion object {
        const val DEFAULT_BASE_URL =
            "https://christopheml.github.io/us-football-replay-guide/data"

        fun weekPath(week: SeasonWeek): String {
            val phaseCode = when (week.phase) {
                SeasonPhase.PRESEASON -> "PRE"
                SeasonPhase.REGULAR -> "REG"
                SeasonPhase.POSTSEASON -> "POST"
            }
            return "${week.year}/$phaseCode-${week.number}.json"
        }
    }
}

internal val feedJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    explicitNulls = false
    coerceInputValues = true
}

internal fun createFeedHttpClient(engineFactory: HttpClientEngineFactory<*>): HttpClient =
    HttpClient(engineFactory) { configureFeedClient() }

internal fun createFeedHttpClient(engine: HttpClientEngine): HttpClient =
    HttpClient(engine) { configureFeedClient() }

private fun HttpClientConfig<*>.configureFeedClient() {
    expectSuccess = true
    install(ContentNegotiation) {
        json(feedJson, contentType = ContentType.Application.Json)
        json(feedJson, contentType = ContentType.Text.Plain)
    }
    install(HttpTimeout) {
        requestTimeoutMillis = 20_000
        connectTimeoutMillis = 10_000
        socketTimeoutMillis = 20_000
    }
    install(HttpRequestRetry) {
        maxRetries = 3
        retryIf { request, response ->
            request.method == HttpMethod.Get &&
                (
                    response.status == HttpStatusCode.TooManyRequests ||
                        response.status.value in 500..599
                    )
        }
        retryOnExceptionIf { request, cause ->
            request.method == HttpMethod.Get &&
                cause !is CancellationException &&
                cause !is ResponseException
        }
        exponentialDelay(
            base = 2.0,
            baseDelayMs = 500L,
            maxDelayMs = 5_000L,
            randomizationMs = 500L,
            respectRetryAfterHeader = true,
        )
    }
    defaultRequest {
        headers[HttpHeaders.UserAgent] = "us-football-replay-guide/1.0"
    }
}
