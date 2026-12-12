package com.nflmustwatch.core.data.remote

import com.nflmustwatch.core.data.remote.dto.ScoreboardDto
import com.nflmustwatch.core.data.remote.dto.SummaryDto
import com.nflmustwatch.core.model.SeasonWeek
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
import io.ktor.client.request.parameter
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json

/**
 * Thin wrapper over ESPN's public NFL endpoints — the same ones espn.com itself calls. No key is
 * required, but they are undocumented, hence the very tolerant JSON configuration.
 */
internal class EspnApi(
    private val client: HttpClient,
    private val baseUrl: String = DEFAULT_BASE_URL,
) : AutoCloseable {

    /** Schedule and live status for one week. */
    suspend fun scoreboard(week: SeasonWeek): ScoreboardDto = client.get("$baseUrl/scoreboard") {
        parameter("dates", week.year)
        parameter("seasontype", week.phase.espnSeasonType)
        parameter("week", week.number)
        parameter("limit", 100)
    }.body()

    /** Scoreboard for whatever ESPN considers the current week; used to locate "today". */
    suspend fun currentScoreboard(): ScoreboardDto = client.get("$baseUrl/scoreboard").body()

    /** Scoreboard for a closed date range, `yyyyMMdd-yyyyMMdd`. */
    suspend fun scoreboardForDates(range: String): ScoreboardDto =
        client.get("$baseUrl/scoreboard") {
            parameter("dates", range)
            parameter("limit", 100)
        }.body()

    /** Box score, scoring plays, drives and win probability for a single game. */
    suspend fun summary(eventId: String): SummaryDto = client.get("$baseUrl/summary") {
        parameter("event", eventId)
    }.body()

    override fun close() = client.close()

    companion object {
        const val DEFAULT_BASE_URL = "https://site.api.espn.com/apis/site/v2/sports/football/nfl"
    }
}

internal val espnJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    explicitNulls = false
    coerceInputValues = true
}

internal fun createEspnHttpClient(engineFactory: HttpClientEngineFactory<*>): HttpClient =
    HttpClient(engineFactory) { configureEspnClient() }

internal fun createEspnHttpClient(engine: HttpClientEngine): HttpClient =
    HttpClient(engine) { configureEspnClient() }

private fun HttpClientConfig<*>.configureEspnClient() {
    expectSuccess = true
    install(ContentNegotiation) {
        // ESPN answers with `application/json;charset=UTF-8`, and sometimes `text/plain`.
        json(espnJson, contentType = ContentType.Application.Json)
        json(espnJson, contentType = ContentType.Text.Plain)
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
        // ESPN rejects requests without a browser-ish user agent from some networks.
        headers[HttpHeaders.UserAgent] = "nfl-must-watch/1.0"
    }
}
