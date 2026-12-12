package com.nflmustwatch.core.data

import com.nflmustwatch.core.data.cache.InMemoryGameDataCache
import com.nflmustwatch.core.data.remote.EspnApi
import com.nflmustwatch.core.data.remote.EspnFixtures
import com.nflmustwatch.core.model.SeasonPhase
import com.nflmustwatch.core.model.SeasonWeek
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DefaultGameRepositoryTest {

    private val week = SeasonWeek(2025, SeasonPhase.REGULAR, 3)
    private val newYork = TimeZone.of("America/New_York")

    private class Backend {
        var scoreboardCalls = 0
        var summaryCalls = 0
        var offline = false

        fun engine() = MockEngine { request ->
            val path = request.url.encodedPath
            when {
                offline -> respondError(HttpStatusCode.ServiceUnavailable)

                path.endsWith("/summary") -> {
                    summaryCalls++
                    respond(EspnFixtures.summary, HttpStatusCode.OK, jsonHeaders)
                }

                else -> {
                    scoreboardCalls++
                    respond(EspnFixtures.scoreboard, HttpStatusCode.OK, jsonHeaders)
                }
            }
        }

        private val jsonHeaders =
            headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
    }

    private fun repository(backend: Backend): DefaultGameRepository {
        val client = HttpClient(backend.engine()) {
            expectSuccess = true
            install(ContentNegotiation) {
                json(
                    Json {
                        ignoreUnknownKeys = true
                        isLenient = true
                        explicitNulls = false
                    },
                )
            }
        }
        return DefaultGameRepository(api = EspnApi(client), cache = InMemoryGameDataCache())
    }

    @Test
    fun `loads a week from the network then serves it from cache`() = runTest {
        val backend = Backend()
        val repository = repository(backend)

        val first = repository.schedule(week).getOrThrow()
        val second = repository.schedule(week).getOrThrow()

        assertEquals(2, first.size)
        assertEquals(first.map { it.id }, second.map { it.id })
        assertEquals(1, backend.scoreboardCalls, "the second read should not hit the network")
    }

    @Test
    fun `falls back to cached games when the network is down`() = runTest {
        val backend = Backend()
        val repository = repository(backend)
        repository.schedule(week).getOrThrow()

        backend.offline = true
        val stale = repository.schedule(week, refresh = true)

        assertTrue(stale.isSuccess, "stale data beats an empty screen")
        assertEquals(2, stale.getOrThrow().size)
    }

    @Test
    fun `fails when there is neither network nor cache`() = runTest {
        val backend = Backend().apply { offline = true }
        assertTrue(repository(backend).schedule(week).isFailure)
    }

    @Test
    fun `rates a finished game once and reuses the rating`() = runTest {
        val backend = Backend()
        val repository = repository(backend)
        val game = repository.schedule(week).getOrThrow().first { it.isRateable }

        val rated = repository.rating(game).getOrThrow()
        val again = repository.rating(game).getOrThrow()

        assertEquals(rated.actionScore, again.actionScore)
        assertEquals(
            1,
            backend.summaryCalls,
            "a final score never changes, so neither does its rating",
        )
        assertTrue(rated.actionScore.value > 0.0)
        assertEquals(5, rated.insights.touchdowns)
    }

    @Test
    fun `rates only the finished games of a week`() = runTest {
        val backend = Backend()
        val repository = repository(backend)
        val games = repository.schedule(week).getOrThrow()

        val rated = mutableListOf<RatedGame>()
        repository.rateWeek(games) { rated += it }

        assertEquals(1, rated.size, "the upcoming game must not be rated")
        assertEquals("401772510", rated.single().gameId)
    }

    @Test
    fun `collects the rated games of a given day`() = runTest {
        val backend = Backend()
        val repository = repository(backend)

        val games = repository.ratedGamesOn(LocalDate(2025, 9, 21), newYork).getOrThrow()

        assertEquals(1, games.size)
        val actionScore = assertNotNull(games.single().actionScore)
        assertTrue(actionScore.value > 0.0)
    }

    @Test
    fun `ratedGamesOn fails when every candidate week schedule fails`() = runTest {
        val backend = Backend().apply { offline = true }
        val result = repository(backend).ratedGamesOn(LocalDate(2025, 9, 21), newYork)
        assertTrue(result.isFailure)
    }

    @Test
    fun `cachedGame restores a cached game with its cached rating`() = runTest {
        val backend = Backend()
        val repository = repository(backend)
        val game = repository.schedule(week).getOrThrow().first { it.isRateable }
        val rated = repository.rating(game).getOrThrow()

        val restored = assertNotNull(repository.cachedGame(game.id))
        assertEquals(game.id, restored.id)
        assertEquals(rated.actionScore, restored.actionScore)
    }

    @Test
    fun `asks ESPN which week is current`() = runTest {
        assertEquals(week, repository(Backend()).currentWeek())
    }

    @Test
    fun `propagates cancellation instead of swallowing it as fallback`() = runTest {
        val cancellingClient = HttpClient(
            MockEngine {
                throw CancellationException("cancelled mid-request")
            },
        ) {
            expectSuccess = true
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
        }
        val repo = DefaultGameRepository(
            api = EspnApi(cancellingClient),
            cache = InMemoryGameDataCache(),
        )
        val game = repository(Backend()).schedule(week).getOrThrow().first { it.isRateable }

        assertFailsWith<CancellationException> { repo.currentWeek() }
        assertFailsWith<CancellationException> { repo.schedule(week) }
        assertFailsWith<CancellationException> { repo.rating(game) }
    }

    @Test
    fun `rateWeek serializes onRated callbacks across concurrent requests`() = runTest {
        val backend = Backend()
        val repo = repository(backend)
        val template = repo.schedule(week).getOrThrow().first { it.isRateable }
        val manyGames = (1..8).map { index -> template.copy(id = "game-$index") }

        var activeCallbacks = 0
        var maxConcurrentCallbacks = 0
        val received = mutableSetOf<String>()

        repo.rateWeek(manyGames) { rated ->
            activeCallbacks++
            if (activeCallbacks > maxConcurrentCallbacks) {
                maxConcurrentCallbacks = activeCallbacks
            }
            yield()
            delay(1)
            received += rated.gameId
            activeCallbacks--
        }

        assertEquals(8, received.size)
        assertEquals(1, maxConcurrentCallbacks, "onRated must never overlap concurrently")
    }
}
