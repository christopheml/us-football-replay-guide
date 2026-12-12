package com.usfootballreplayguide.core.data

import com.usfootballreplayguide.core.data.cache.CachedRating
import com.usfootballreplayguide.core.data.cache.InMemoryGameDataCache
import com.usfootballreplayguide.core.data.remote.EspnApi
import com.usfootballreplayguide.core.data.remote.EspnFixtures
import com.usfootballreplayguide.core.data.remote.createEspnHttpClient
import com.usfootballreplayguide.core.model.ActionSignal
import com.usfootballreplayguide.core.model.SeasonPhase
import com.usfootballreplayguide.core.model.SeasonWeek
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
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class DefaultGameRepositoryTest {

    private val week = SeasonWeek(2025, SeasonPhase.REGULAR, 3)
    private val newYork = TimeZone.of("America/New_York")

    private class MutableClock(var current: Instant) : Clock {
        override fun now(): Instant = current
    }

    private class Backend(
        var scoreboardBody: String = EspnFixtures.scoreboard,
        var summaryBody: String = EspnFixtures.summary,
    ) {
        var scoreboardCalls = 0
        var summaryCalls = 0
        var offline = false

        fun engine() = MockEngine { request ->
            val path = request.url.encodedPath
            when {
                offline -> respondError(HttpStatusCode.ServiceUnavailable)

                path.endsWith("/summary") -> {
                    summaryCalls++
                    respond(summaryBody, HttpStatusCode.OK, jsonHeaders)
                }

                else -> {
                    scoreboardCalls++
                    respond(scoreboardBody, HttpStatusCode.OK, jsonHeaders)
                }
            }
        }

        private val jsonHeaders =
            headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
    }

    private fun repository(
        backend: Backend,
        cache: InMemoryGameDataCache = InMemoryGameDataCache(),
        clock: Clock = Clock.System,
    ): DefaultGameRepository {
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
        return DefaultGameRepository(api = EspnApi(client), cache = cache, clock = clock)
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
    fun `asks ESPN which week is current and caches it briefly in memory`() = runTest {
        val clock = MutableClock(Instant.parse("2025-09-21T20:00:00Z"))
        val backend = Backend()
        val repo = repository(backend, clock = clock)

        assertEquals(null, repo.cachedCurrentWeek())
        assertEquals(week, repo.currentWeek())
        assertEquals(week, repo.cachedCurrentWeek())
        assertEquals(1, backend.scoreboardCalls)

        // Within 15-minute TTL: served from memory.
        clock.current += 10.minutes
        assertEquals(week, repo.currentWeek())
        assertEquals(1, backend.scoreboardCalls)

        // Past TTL: re-fetched.
        clock.current += 10.minutes
        assertEquals(week, repo.currentWeek())
        assertEquals(2, backend.scoreboardCalls)
    }

    @Test
    fun `falls back to SeasonCalendar when ESPN returns offseason or zero-default currentWeek`() =
        runTest {
            val offseasonClock = MutableClock(Instant.parse("2026-05-02T12:00:00Z"))
            val offseasonPayload =
                """{"season":{"year":2026,"type":4},"week":{"number":1},"events":[]}"""
            val offseasonRepo = repository(
                backend = Backend(scoreboardBody = offseasonPayload),
                clock = offseasonClock,
            )
            assertEquals(
                SeasonWeek(2025, SeasonPhase.POSTSEASON, 5),
                offseasonRepo.currentWeek(),
            )

            val zeroPayload = """{"season":{"year":0,"type":2},"week":{"number":0},"events":[]}"""
            val zeroRepo = repository(
                backend = Backend(scoreboardBody = zeroPayload),
                clock = offseasonClock,
            )
            assertEquals(
                SeasonWeek(2025, SeasonPhase.POSTSEASON, 5),
                zeroRepo.currentWeek(),
            )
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

    @Test
    fun `expires live schedules after TTL and handles backward clock skew`() = runTest {
        val clock = MutableClock(Instant.parse("2025-09-21T20:00:00Z"))
        val backend = Backend()
        val repo = repository(backend, clock = clock)

        repo.schedule(week).getOrThrow()
        assertEquals(1, backend.scoreboardCalls)

        // Within 2-minute live TTL (fixture has one scheduled game): cache hit.
        clock.current += 1.minutes
        repo.schedule(week).getOrThrow()
        assertEquals(1, backend.scoreboardCalls)

        // Past 2-minute live TTL: refetches.
        clock.current += 2.minutes
        repo.schedule(week).getOrThrow()
        assertEquals(2, backend.scoreboardCalls)

        // Backward clock skew: never treated as fresh.
        clock.current -= 10.minutes
        repo.schedule(week).getOrThrow()
        assertEquals(3, backend.scoreboardCalls)
    }

    @Test
    fun `never caches empty schedules as fresh`() = runTest {
        val clock = MutableClock(Instant.parse("2025-09-21T20:00:00Z"))
        val emptyScoreboard =
            """{"season":{"year":2025,"type":2},"week":{"number":3},"events":[]}"""
        val backend = Backend(scoreboardBody = emptyScoreboard)
        val repo = repository(backend, clock = clock)

        assertTrue(repo.schedule(week).getOrThrow().isEmpty())
        assertTrue(repo.schedule(week).getOrThrow().isEmpty())
        assertEquals(2, backend.scoreboardCalls, "empty schedules must not stay cached as fresh")
    }

    @Test
    fun `invalidates cached ratings when schemaVersion changes`() = runTest {
        val clock = MutableClock(Instant.parse("2025-09-21T22:00:00Z"))
        val cache = InMemoryGameDataCache()
        val backend = Backend()
        val repo = repository(backend, cache = cache, clock = clock)
        val game = repo.schedule(week).getOrThrow().first { it.isRateable }

        val first = repo.rating(game).getOrThrow()
        assertEquals(1, backend.summaryCalls)

        // Overwrite with an outdated schema version.
        cache.putRating(
            gameId = game.id,
            actionScore = first.actionScore,
            insights = first.insights,
            fetchedAt = clock.current,
            schemaVersion = CachedRating.CURRENT_SCHEMA_VERSION - 1,
        )

        repo.rating(game).getOrThrow()
        assertEquals(2, backend.summaryCalls, "outdated schemaVersion must trigger a recompute")
    }

    @Test
    fun `refreshes partial ratings after PARTIAL_RATING_TTL`() = runTest {
        val clock = MutableClock(Instant.parse("2025-09-21T22:00:00Z"))
        val cache = InMemoryGameDataCache()
        val backend = Backend()
        val repo = repository(backend, cache = cache, clock = clock)
        val game = repo.schedule(week).getOrThrow().first { it.isRateable }

        val first = repo.rating(game).getOrThrow()
        // Simulate a partial rating cached right after the final whistle.
        cache.putRating(
            gameId = game.id,
            actionScore = first.actionScore.copy(missingSignals = listOf(ActionSignal.PUNTS)),
            insights = first.insights,
            fetchedAt = clock.current,
        )

        // Within 15-minute partial TTL: still reused.
        clock.current += 10.minutes
        repo.rating(game).getOrThrow()
        assertEquals(1, backend.summaryCalls)

        // Past 15-minute partial TTL: re-fetched.
        clock.current += 10.minutes
        repo.rating(game).getOrThrow()
        assertEquals(2, backend.summaryCalls, "partial ratings must expire after TTL")
    }

    @Test
    fun `espn http client retries transient 503 responses`() = runTest {
        var attempts = 0
        val engine = MockEngine {
            attempts++
            if (attempts == 1) {
                respondError(HttpStatusCode.ServiceUnavailable)
            } else {
                respond(
                    EspnFixtures.scoreboard,
                    HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            }
        }
        val repo = DefaultGameRepository(
            api = EspnApi(createEspnHttpClient(engine)),
            cache = InMemoryGameDataCache(),
        )
        repo.use {
            val games = it.schedule(week).getOrThrow()
            assertEquals(2, games.size)
            assertEquals(2, attempts)
        }
    }
}
