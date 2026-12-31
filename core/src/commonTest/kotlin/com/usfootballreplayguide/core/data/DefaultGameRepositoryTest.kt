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

package com.usfootballreplayguide.core.data

import com.usfootballreplayguide.core.data.cache.CachedRating
import com.usfootballreplayguide.core.data.cache.InMemoryGameDataCache
import com.usfootballreplayguide.core.data.remote.NflverseFeedApi
import com.usfootballreplayguide.core.data.remote.NflverseFeedFixtures
import com.usfootballreplayguide.core.data.remote.createFeedHttpClient
import com.usfootballreplayguide.core.data.settings.ActionDigestMinimum
import com.usfootballreplayguide.core.data.settings.InMemoryAppPreferences
import com.usfootballreplayguide.core.data.settings.UserSettings
import com.usfootballreplayguide.core.domain.MustWatchDigest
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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class DefaultGameRepositoryTest {

    private val week = SeasonWeek(2025, SeasonPhase.REGULAR, 3)

    private class MutableClock(var current: Instant) : Clock {
        override fun now(): Instant = current
    }

    private class Backend(
        var indexBody: String = NflverseFeedFixtures.indexJson,
        var weekBody: String = NflverseFeedFixtures.week3Json,
    ) {
        var indexCalls = 0
        var weekCalls = 0
        var offline = false

        fun engine() = MockEngine { request ->
            val path = request.url.encodedPath
            when {
                offline -> respondError(HttpStatusCode.ServiceUnavailable)

                path.endsWith("/index.json") -> {
                    indexCalls++
                    respond(indexBody, HttpStatusCode.OK, jsonHeaders)
                }

                else -> {
                    weekCalls++
                    respond(weekBody, HttpStatusCode.OK, jsonHeaders)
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
        return DefaultGameRepository(api = NflverseFeedApi(client), cache = cache, clock = clock)
    }

    @Test
    fun `loads a week with ratings in one request then serves it from cache`() = runTest {
        val backend = Backend()
        val repository = repository(backend)

        val first = repository.schedule(week).getOrThrow()
        val second = repository.schedule(week).getOrThrow()

        assertEquals(2, first.size)
        assertEquals(first.map { it.id }, second.map { it.id })
        assertNotNull(first.first { it.isRateable }.actionScore)
        assertEquals(1, backend.weekCalls, "the second read should not hit the network")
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
    fun `reuses rating already cached by schedule without extra network calls`() = runTest {
        val backend = Backend()
        val repository = repository(backend)
        val game = repository.schedule(week).getOrThrow().first { it.isRateable }
        assertEquals(1, backend.weekCalls)

        val rated = repository.rating(game).getOrThrow()
        val again = repository.rating(game).getOrThrow()

        assertEquals(rated.actionScore, again.actionScore)
        assertEquals(
            1,
            backend.weekCalls,
            "week JSON already contained insights, so rating must hit cache",
        )
        assertTrue(rated.actionScore.value > 0.0)
        assertEquals(5, rated.insights.touchdowns)
    }

    @Test
    fun `rating fails cleanly when PBP insights have not landed yet and succeeds on refresh`() =
        runTest {
            val backend = Backend(weekBody = NflverseFeedFixtures.week3FinalWithoutInsightsJson)
            val repository = repository(backend)
            val game = repository.schedule(week).getOrThrow().single()

            assertTrue(repository.rating(game).isFailure)

            backend.weekBody = NflverseFeedFixtures.week3Json
            val rated = repository.rating(game, refresh = true).getOrThrow()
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
        assertEquals("2025_03_SF_SEA", rated.single().gameId)
        assertEquals(1, backend.weekCalls, "cached ratings from schedule should avoid refetches")
    }

    @Test
    fun `collects the rated games in a given window`() = runTest {
        val backend = Backend()
        val repository = repository(backend)

        val games = repository.ratedGamesOn(
            from = Instant.parse("2025-09-21T04:00:00Z"),
            until = Instant.parse("2025-09-22T04:00:00Z"),
        ).getOrThrow()

        assertEquals(1, games.size)
        val actionScore = assertNotNull(games.single().actionScore)
        assertTrue(actionScore.value > 0.0)
    }

    @Test
    fun `morning digest in Paris includes a 00_20Z night game from the same morning`() = runTest {
        val paris = TimeZone.of("Europe/Paris")
        // Monday 08:00 CEST in Paris; SNF kicked off at 00:20Z (02:20 Monday in Paris).
        val clock = MutableClock(Instant.parse("2025-09-22T06:00:00Z"))
        val nightGameJson = NflverseFeedFixtures.week3Json
            .replace("2025-09-21T20:05:00Z", "2025-09-22T00:20:00Z")
        val repository = repository(Backend(weekBody = nightGameJson), clock = clock)

        val digest = MustWatchDigest(
            repository = repository,
            preferences = InMemoryAppPreferences(
                UserSettings(actionDigestMinimum = ActionDigestMinimum.HIGHLIGHTS),
            ),
            clock = clock,
        ).forYesterday(paris).getOrThrow()

        assertEquals(LocalDate(2025, 9, 22), digest.generatedOn)
        assertEquals(LocalDate(2025, 9, 21), digest.date)
        assertEquals(1, digest.allGamesPlayed)
        assertEquals(listOf("2025_03_SF_SEA"), digest.games.map { it.gameId })
    }

    @Test
    fun `ratedGamesOn fails when every candidate week schedule fails`() = runTest {
        val backend = Backend().apply { offline = true }
        val result = repository(backend).ratedGamesOn(
            from = Instant.parse("2025-09-21T04:00:00Z"),
            until = Instant.parse("2025-09-22T04:00:00Z"),
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun `ratedGamesOn fails instead of falling back to stale cache when network is down`() =
        runTest {
            val clock = MutableClock(Instant.parse("2025-09-21T21:00:00Z"))
            val backend = Backend()
            val repo = repository(backend, clock = clock)
            // Populate cache while the week still has an upcoming game (2-minute live TTL).
            repo.schedule(week).getOrThrow()

            // Advance past the live TTL and go offline.
            clock.current += 10.minutes
            backend.offline = true

            val result = repo.ratedGamesOn(
                from = Instant.parse("2025-09-21T04:00:00Z"),
                until = Instant.parse("2025-09-22T04:00:00Z"),
            )
            assertTrue(result.isFailure, "digest must fail rather than use stale cached schedules")
        }

    @Test
    fun `ratedGamesOn fails when a final game in the window has no rating yet`() = runTest {
        val backend = Backend(weekBody = NflverseFeedFixtures.week3FinalWithoutInsightsJson)
        val result = repository(backend).ratedGamesOn(
            from = Instant.parse("2025-09-21T04:00:00Z"),
            until = Instant.parse("2025-09-22T04:00:00Z"),
        )
        assertTrue(result.isFailure, "digest must fail when a final game has no insights yet")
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
    fun `reads currentWeek from feed manifest and caches it briefly in memory`() = runTest {
        val clock = MutableClock(Instant.parse("2025-09-21T20:00:00Z"))
        val backend = Backend()
        val repo = repository(backend, clock = clock)

        assertEquals(null, repo.cachedCurrentWeek())
        assertEquals(week, repo.currentWeek())
        assertEquals(week, repo.cachedCurrentWeek())
        assertEquals(1, backend.indexCalls)

        // Within 15-minute TTL: served from memory.
        clock.current += 10.minutes
        assertEquals(week, repo.currentWeek())
        assertEquals(1, backend.indexCalls)

        // Past TTL: re-fetched.
        clock.current += 10.minutes
        assertEquals(week, repo.currentWeek())
        assertEquals(2, backend.indexCalls)
    }

    @Test
    fun `falls back to SeasonCalendar when manifest omits or invalidates currentWeek`() = runTest {
        val offseasonClock = MutableClock(Instant.parse("2026-05-02T12:00:00Z"))
        val emptyManifest = """{"schemaVersion":1,"weeks":[]}"""
        val emptyRepo = repository(
            backend = Backend(indexBody = emptyManifest),
            clock = offseasonClock,
        )
        assertEquals(
            SeasonWeek(2025, SeasonPhase.POSTSEASON, 5),
            emptyRepo.currentWeek(),
        )

        val invalidManifest =
            """{"schemaVersion":1,"currentWeek":{"year":0,"phase":"REGULAR","number":0}}"""
        val invalidRepo = repository(
            backend = Backend(indexBody = invalidManifest),
            clock = offseasonClock,
        )
        assertEquals(
            SeasonWeek(2025, SeasonPhase.POSTSEASON, 5),
            invalidRepo.currentWeek(),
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
            api = NflverseFeedApi(cancellingClient),
            cache = InMemoryGameDataCache(),
        )
        val game = repository(Backend()).schedule(week).getOrThrow().first { it.isRateable }

        assertFailsWith<CancellationException> { repo.currentWeek() }
        assertFailsWith<CancellationException> { repo.schedule(week) }
        assertFailsWith<CancellationException> { repo.rating(game) }
    }

    @Test
    fun `rateWeek serializes onRated callbacks across concurrent weeks`() = runTest {
        val backend = Backend()
        val repo = repository(backend)
        val template = repo.schedule(week).getOrThrow().first { it.isRateable }
        val manyGames = (1..6).map { index ->
            template.copy(week = SeasonWeek(2025, SeasonPhase.REGULAR, index))
        }

        var activeCallbacks = 0
        var maxConcurrentCallbacks = 0
        var count = 0

        repo.rateWeek(manyGames, refresh = true) {
            activeCallbacks++
            if (activeCallbacks > maxConcurrentCallbacks) {
                maxConcurrentCallbacks = activeCallbacks
            }
            yield()
            delay(1)
            count++
            activeCallbacks--
        }

        assertEquals(6, count)
        assertEquals(1, maxConcurrentCallbacks, "onRated must never overlap concurrently")
    }

    @Test
    fun `expires live schedules after TTL and handles backward clock skew`() = runTest {
        val clock = MutableClock(Instant.parse("2025-09-21T20:00:00Z"))
        val backend = Backend()
        val repo = repository(backend, clock = clock)

        repo.schedule(week).getOrThrow()
        assertEquals(1, backend.weekCalls)

        // Within 2-minute live TTL (fixture has one scheduled game): cache hit.
        clock.current += 1.minutes
        repo.schedule(week).getOrThrow()
        assertEquals(1, backend.weekCalls)

        // Past 2-minute live TTL: refetches.
        clock.current += 2.minutes
        repo.schedule(week).getOrThrow()
        assertEquals(2, backend.weekCalls)

        // Backward clock skew: never treated as fresh.
        clock.current -= 10.minutes
        repo.schedule(week).getOrThrow()
        assertEquals(3, backend.weekCalls)
    }

    @Test
    fun `never caches empty schedules as fresh`() = runTest {
        val clock = MutableClock(Instant.parse("2025-09-21T20:00:00Z"))
        val emptyWeek =
            """{"schemaVersion":1,"week":{"year":2025,"phase":"REGULAR","number":3},"games":[]}"""
        val backend = Backend(weekBody = emptyWeek)
        val repo = repository(backend, clock = clock)

        assertTrue(repo.schedule(week).getOrThrow().isEmpty())
        assertTrue(repo.schedule(week).getOrThrow().isEmpty())
        assertEquals(2, backend.weekCalls, "empty schedules must not stay cached as fresh")
    }

    @Test
    fun `invalidates cached ratings when schemaVersion changes`() = runTest {
        val clock = MutableClock(Instant.parse("2025-09-21T22:00:00Z"))
        val cache = InMemoryGameDataCache()
        val backend = Backend()
        val repo = repository(backend, cache = cache, clock = clock)
        val game = repo.schedule(week).getOrThrow().first { it.isRateable }
        assertEquals(1, backend.weekCalls)

        val first = repo.rating(game).getOrThrow()
        assertEquals(1, backend.weekCalls)

        // Overwrite with an outdated schema version.
        cache.putRating(
            gameId = game.id,
            actionScore = first.actionScore,
            insights = first.insights,
            fetchedAt = clock.current,
            schemaVersion = CachedRating.CURRENT_SCHEMA_VERSION - 1,
        )

        repo.rating(game).getOrThrow()
        assertEquals(2, backend.weekCalls, "outdated schemaVersion must trigger a recompute")
    }

    @Test
    fun `refreshes partial ratings after PARTIAL_RATING_TTL`() = runTest {
        val clock = MutableClock(Instant.parse("2025-09-21T22:00:00Z"))
        val cache = InMemoryGameDataCache()
        val backend = Backend()
        val repo = repository(backend, cache = cache, clock = clock)
        val game = repo.schedule(week).getOrThrow().first { it.isRateable }
        val first = repo.rating(game).getOrThrow()
        assertEquals(1, backend.weekCalls)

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
        assertEquals(1, backend.weekCalls)

        // Past 15-minute partial TTL: re-fetched.
        clock.current += 10.minutes
        repo.rating(game).getOrThrow()
        assertEquals(2, backend.weekCalls, "partial ratings must expire after TTL")
    }

    @Test
    fun `feed http client retries transient 503 responses`() = runTest {
        var attempts = 0
        val engine = MockEngine {
            attempts++
            if (attempts == 1) {
                respondError(HttpStatusCode.ServiceUnavailable)
            } else {
                respond(
                    NflverseFeedFixtures.week3Json,
                    HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            }
        }
        val repo = DefaultGameRepository(
            api = NflverseFeedApi(createFeedHttpClient(engine)),
            cache = InMemoryGameDataCache(),
        )
        repo.use {
            val games = it.schedule(week).getOrThrow()
            assertEquals(2, games.size)
            assertEquals(2, attempts)
        }
    }

    @Test
    fun `feed http client does not retry network exceptions`() = runTest {
        var attempts = 0
        val engine = MockEngine {
            attempts++
            throw RuntimeException("connect timeout")
        }
        val repo = DefaultGameRepository(
            api = NflverseFeedApi(createFeedHttpClient(engine)),
            cache = InMemoryGameDataCache(),
        )
        repo.use {
            assertTrue(it.schedule(week).isFailure)
            assertEquals(1, attempts)
        }
    }

    @Test
    fun `records feed download and generation timestamps in metadata`() = runTest {
        val clock = MutableClock(Instant.parse("2025-09-22T06:15:00Z"))
        val cache = InMemoryGameDataCache()
        val backend = Backend()
        val repo = repository(backend, cache = cache, clock = clock)

        assertNull(repo.feedMetadata())

        repo.currentWeek()
        val afterIndex = repo.feedMetadata()
        assertNotNull(afterIndex)
        assertEquals(Instant.parse("2025-09-22T06:15:00Z"), afterIndex.fetchedAt)
        assertEquals(Instant.parse("2025-09-22T05:00:00Z"), afterIndex.generatedAt)

        clock.current = Instant.parse("2025-09-22T06:20:00Z")
        repo.schedule(week).getOrThrow()
        val afterWeek = repo.feedMetadata()
        assertNotNull(afterWeek)
        assertEquals(Instant.parse("2025-09-22T06:20:00Z"), afterWeek.fetchedAt)
        assertEquals(Instant.parse("2025-09-22T05:00:00Z"), afterWeek.generatedAt)
    }
}
