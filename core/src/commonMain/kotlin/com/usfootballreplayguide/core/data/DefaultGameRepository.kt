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
import com.usfootballreplayguide.core.data.cache.CachedSchedule
import com.usfootballreplayguide.core.data.cache.FeedMetadata
import com.usfootballreplayguide.core.data.cache.GameDataCache
import com.usfootballreplayguide.core.data.remote.NflverseFeedApi
import com.usfootballreplayguide.core.domain.SeasonCalendar
import com.usfootballreplayguide.core.model.Game
import com.usfootballreplayguide.core.model.SeasonWeek
import com.usfootballreplayguide.core.model.actionGameComparator
import com.usfootballreplayguide.core.scoring.ActionScoreCalculator
import com.usfootballreplayguide.core.suspendRunCatching
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile
import kotlin.math.abs
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

internal class DefaultGameRepository(
    private val api: NflverseFeedApi,
    private val cache: GameDataCache,
    private val actionCalculator: ActionScoreCalculator = ActionScoreCalculator(),
    private val clock: Clock = Clock.System,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : GameRepository {

    @Volatile
    private var cachedCurrentWeek: Pair<SeasonWeek, Instant>? = null

    override fun cachedCurrentWeek(): SeasonWeek? = cachedCurrentWeek?.first

    override suspend fun currentWeek(): SeasonWeek = withContext(workDispatcher) {
        val now = clock.now()
        cachedCurrentWeek?.let { (week, fetchedAt) ->
            val age = now - fetchedAt
            if (age >= Duration.ZERO && age < CURRENT_WEEK_TTL) return@withContext week
        }
        suspendRunCatching {
            val manifest = api.index()
            val fetchedAt = clock.now()
            recordFeedMetadata(fetchedAt, manifest.generatedAt)
            val week = manifest.currentWeek ?: error("no currentWeek in feed manifest")
            require(week.year > 0 && week.number > 0) { "invalid currentWeek $week" }
            week.also { cachedCurrentWeek = it to fetchedAt }
        }.getOrElse { SeasonCalendar.estimateWeek(clock.now(), SeasonCalendar.NflTimeZone) }
    }

    override suspend fun schedule(week: SeasonWeek, refresh: Boolean): Result<List<Game>> =
        loadSchedule(week, refresh = refresh, allowStaleFallback = true)

    private suspend fun loadSchedule(
        week: SeasonWeek,
        refresh: Boolean,
        allowStaleFallback: Boolean,
    ): Result<List<Game>> = withContext(workDispatcher) {
        val cached = cache.schedule(week)
        val ratings = if (!refresh && cached != null) cache.allRatings() else null
        if (!refresh && cached != null && ratings != null && cached.isFresh(ratings)) {
            return@withContext Result.success(cached.games.withRatings(ratings))
        }
        val fetched = suspendRunCatching {
            val (games, weekRatings) = fetchAndCacheWeek(week)
            games.map { game ->
                val rated = weekRatings[game.id]
                if (rated != null) game.copy(actionScore = rated.actionScore) else game
            }.withCachedRatings()
        }
        if (fetched.isSuccess) return@withContext fetched
        if (!allowStaleFallback) return@withContext fetched
        // Stale data beats an empty screen; only fail when there is nothing to show.
        val stale = cached?.games?.withCachedRatings()
        if (stale != null) Result.success(stale) else fetched
    }

    override suspend fun cachedGame(gameId: String): Game? = withContext(workDispatcher) {
        val game = cache.game(gameId) ?: return@withContext null
        val cachedRating = cache.rating(gameId)?.takeIf { it.isValid() }
        if (cachedRating != null) {
            game.copy(actionScore = cachedRating.actionScore)
        } else {
            game
        }
    }

    override suspend fun rating(game: Game, refresh: Boolean): Result<RatedGame> =
        withContext(workDispatcher) {
            if (!refresh) {
                cache.rating(game.id)?.takeIf { it.isValid() }?.let {
                    return@withContext Result.success(
                        RatedGame(game.id, it.actionScore, it.insights),
                    )
                }
            }
            suspendRunCatching {
                val (_, weekRatings) = fetchAndCacheWeek(game.week)
                weekRatings[game.id]
                    ?: error("Game ${game.id} has no play-by-play insights yet")
            }
        }

    override suspend fun rateWeek(
        games: List<Game>,
        refresh: Boolean,
        onRated: suspend (RatedGame) -> Unit,
    ) {
        val rateable = games.filter { it.isRateable }
        if (rateable.isEmpty()) return
        val callbackMutex = Mutex()
        val byWeek = rateable.groupBy { it.week }

        coroutineScope {
            byWeek.map { (week, weekGames) ->
                async(workDispatcher) {
                    val pending = if (refresh) {
                        weekGames
                    } else {
                        val cachedRatings = cache.allRatings()
                        val remaining = mutableListOf<Game>()
                        for (game in weekGames) {
                            val cached = cachedRatings[game.id]?.takeIf { it.isValid() }
                            if (cached != null) {
                                val rated = RatedGame(game.id, cached.actionScore, cached.insights)
                                callbackMutex.withLock { onRated(rated) }
                            } else {
                                remaining += game
                            }
                        }
                        remaining
                    }
                    if (pending.isEmpty()) return@async
                    val fetchedRatings = suspendRunCatching {
                        fetchAndCacheWeek(week).second
                    }.getOrNull() ?: return@async
                    for (game in pending) {
                        val rated = fetchedRatings[game.id] ?: continue
                        callbackMutex.withLock { onRated(rated) }
                    }
                }
            }.awaitAll()
        }
    }

    override suspend fun ratedGamesOn(from: Instant, until: Instant): Result<List<Game>> {
        // Use the feed's live week only when querying near today; for historical windows, derive
        // the anchor week from the window end so [anchor, previous] covers the full span.
        val anchorWeek = if (abs((clock.now() - from).inWholeDays) <= NEAR_TODAY_DAYS) {
            currentWeek()
        } else {
            SeasonCalendar.estimateWeek(until, SeasonCalendar.NflTimeZone)
        }
        // A 24-hour window never spans more than two schedule weeks (Thursday and Monday nights
        // belong to different ones), so looking at the anchor week and the previous one is enough.
        val candidateWeeks = listOfNotNull(anchorWeek, anchorWeek.previous()).distinct()

        return suspendRunCatching {
            val scheduleResults = coroutineScope {
                candidateWeeks.map { candidate ->
                    async { loadSchedule(candidate, refresh = false, allowStaleFallback = false) }
                }.awaitAll()
            }
            scheduleResults.firstOrNull { it.isFailure }?.let { failed ->
                throw failed.exceptionOrNull()
                    ?: IllegalStateException("Failed to load schedules for $from..$until")
            }
            val games = scheduleResults
                .flatMap { it.getOrElse { emptyList() } }
                .distinctBy { it.id }
                .filter { it.kickoff >= from && it.kickoff < until && it.isRateable }

            val rated = mutableMapOf<String, RatedGame>()
            rateWeek(games) { rated[it.gameId] = it }
            val ratedGames = games.map { game ->
                val entry = rated[game.id]
                if (entry != null) {
                    game.copy(actionScore = entry.actionScore)
                } else {
                    game
                }
            }
            val unrated = ratedGames.firstOrNull { it.actionScore == null }
            if (unrated != null) {
                throw IllegalStateException("Game ${unrated.id} is final but has no rating yet")
            }
            ratedGames.sortedWith(actionGameComparator())
        }
    }

    override suspend fun feedMetadata(): FeedMetadata? =
        withContext(workDispatcher) { cache.feedMetadata() }

    override fun close() = api.close()

    private suspend fun recordFeedMetadata(fetchedAt: Instant, rawGeneratedAt: String?) {
        val parsedGeneratedAt = rawGeneratedAt?.let { raw ->
            runCatching { Instant.parse(raw) }.getOrNull()
        }
        val existing = cache.feedMetadata()
        cache.putFeedMetadata(
            FeedMetadata(
                fetchedAt = fetchedAt,
                generatedAt = parsedGeneratedAt ?: existing?.generatedAt,
            ),
        )
    }

    private suspend fun fetchAndCacheWeek(
        week: SeasonWeek,
    ): Pair<List<Game>, Map<String, RatedGame>> {
        val feed = api.week(week)
        val now = clock.now()
        val ordered = feed.games.sortedBy { it.game.kickoff }
        val games = ordered.map { it.game.copy(actionScore = null) }
        val ratedById = mutableMapOf<String, RatedGame>()
        val cachedRatings = mutableMapOf<String, CachedRating>()

        for (entry in ordered) {
            val insights = entry.insights ?: continue
            val actionScore = actionCalculator.score(insights)
            cachedRatings[entry.game.id] = CachedRating(
                actionScore = actionScore,
                insights = insights,
                fetchedAt = now,
            )
            ratedById[entry.game.id] = RatedGame(entry.game.id, actionScore, insights)
        }
        cache.putWeek(week, games, cachedRatings, now)
        recordFeedMetadata(now, feed.generatedAt)
        return games to ratedById
    }

    private fun SeasonWeek.previous(): SeasonWeek? = SeasonCalendar.previousWeek(this)

    private suspend fun List<Game>.withCachedRatings(): List<Game> = withRatings(cache.allRatings())

    private fun List<Game>.withRatings(ratings: Map<String, CachedRating>): List<Game> =
        map { game ->
            val cached = ratings[game.id]?.takeIf { it.isValid() }
            if (cached != null) {
                game.copy(actionScore = cached.actionScore)
            } else {
                game
            }
        }

    private fun CachedRating.isValid(): Boolean {
        if (schemaVersion != CachedRating.CURRENT_SCHEMA_VERSION) return false
        if (actionScore.missingSignals.isNotEmpty()) {
            val timestamp = fetchedAt ?: return false
            val age = clock.now() - timestamp
            return age >= Duration.ZERO && age < PARTIAL_RATING_TTL
        }
        return true
    }

    private fun CachedSchedule.isFresh(ratings: Map<String, CachedRating>): Boolean {
        if (games.isEmpty()) return false
        val age = clock.now() - fetchedAt
        if (age < Duration.ZERO) return false
        // Finished, fully rated weeks never change; live or awaiting-PBP ones refresh quickly.
        val hasPendingGame = games.any { game ->
            !game.status.isFinal || ratings[game.id]?.takeIf { it.isValid() } == null
        }
        val ttl = if (hasPendingGame) LIVE_TTL else FINISHED_TTL
        return age < ttl
    }

    private companion object {
        val LIVE_TTL = 2.minutes
        val FINISHED_TTL = 12.hours
        val PARTIAL_RATING_TTL = 15.minutes
        val CURRENT_WEEK_TTL = 15.minutes
        const val NEAR_TODAY_DAYS = 3L
    }
}
