package com.usfootballreplayguide.core.data

import com.usfootballreplayguide.core.data.cache.CachedRating
import com.usfootballreplayguide.core.data.cache.CachedSchedule
import com.usfootballreplayguide.core.data.cache.GameDataCache
import com.usfootballreplayguide.core.data.remote.EspnApi
import com.usfootballreplayguide.core.data.remote.EspnInsightsMapper
import com.usfootballreplayguide.core.data.remote.EspnScheduleMapper
import com.usfootballreplayguide.core.domain.SeasonCalendar
import com.usfootballreplayguide.core.model.Game
import com.usfootballreplayguide.core.model.SeasonPhase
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
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlin.concurrent.Volatile
import kotlin.math.abs
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

internal class DefaultGameRepository(
    private val api: EspnApi,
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
            val scoreboard = api.currentScoreboard()
            val season = scoreboard.season ?: error("no season in scoreboard")
            val year = season.year.takeIf { it > 0 } ?: error("invalid season year")
            val phase = SeasonPhase.fromEspnSeasonTypeOrNull(season.type)
                ?: error("unsupported season type ${season.type}")
            val number = scoreboard.week?.number?.takeIf { it > 0 }
                ?: error("no valid week in scoreboard")
            SeasonWeek(year = year, phase = phase, number = number).also {
                cachedCurrentWeek = it to clock.now()
            }
        }.getOrElse { SeasonCalendar.estimateWeek(clock.now(), SeasonCalendar.NflTimeZone) }
    }

    override suspend fun schedule(week: SeasonWeek, refresh: Boolean): Result<List<Game>> =
        withContext(workDispatcher) {
            val cached = cache.schedule(week)
            if (!refresh && cached != null && cached.isFresh()) {
                return@withContext Result.success(cached.games.withCachedRatings())
            }
            val fetched = suspendRunCatching {
                val scoreboard = api.scoreboard(week)
                val games = EspnScheduleMapper.toGames(scoreboard, fallbackWeek = week)
                cache.putSchedule(week, games, clock.now())
                games.withCachedRatings()
            }
            if (fetched.isSuccess) return@withContext fetched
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
                val summary = api.summary(game.id)
                val insights = EspnInsightsMapper.toInsights(game.id, summary, game)
                    ?: error("Game ${game.id} has no box score yet")
                val actionScore = actionCalculator.score(insights)
                cache.putRating(
                    gameId = game.id,
                    actionScore = actionScore,
                    insights = insights,
                    fetchedAt = clock.now(),
                )
                RatedGame(game.id, actionScore, insights)
            }
        }

    override suspend fun rateWeek(
        games: List<Game>,
        refresh: Boolean,
        onRated: suspend (RatedGame) -> Unit,
    ) {
        val rateable = games.filter { it.isRateable }
        if (rateable.isEmpty()) return
        val gate = Semaphore(MAX_PARALLEL_SUMMARIES)
        val callbackMutex = Mutex()
        coroutineScope {
            rateable.map { game ->
                async {
                    val rated = gate.withPermit { rating(game, refresh).getOrNull() }
                    if (rated != null) {
                        callbackMutex.withLock { onRated(rated) }
                    }
                }
            }.awaitAll()
        }
    }

    override suspend fun ratedGamesOn(date: LocalDate, timeZone: TimeZone): Result<List<Game>> {
        val dayStart = date.atStartOfDayIn(timeZone)
        val dayEnd = date.plus(1, DateTimeUnit.DAY).atStartOfDayIn(timeZone)
        // Use ESPN's live week only when querying near today; for historical dates, derive the
        // anchor week from the target day itself so [anchor, previous] covers the full window.
        val anchorWeek = if (abs((clock.now() - dayStart).inWholeDays) <= NEAR_TODAY_DAYS) {
            currentWeek()
        } else {
            SeasonCalendar.estimateWeek(dayEnd, SeasonCalendar.NflTimeZone)
        }
        // A single NFL day never spans more than two schedule weeks (Thursday and Monday nights
        // belong to different ones), so looking at the anchor week and the previous one is enough.
        val candidateWeeks = listOfNotNull(anchorWeek, anchorWeek.previous()).distinct()

        return suspendRunCatching {
            val scheduleResults = coroutineScope {
                candidateWeeks.map { candidate -> async { schedule(candidate) } }.awaitAll()
            }
            if (scheduleResults.all { it.isFailure }) {
                throw scheduleResults.first().exceptionOrNull()
                    ?: IllegalStateException("Failed to load schedules for $date")
            }
            val games = scheduleResults
                .flatMap { it.getOrElse { emptyList() } }
                .distinctBy { it.id }
                .filter { it.kickoff >= dayStart && it.kickoff < dayEnd && it.isRateable }

            val rated = mutableMapOf<String, RatedGame>()
            rateWeek(games) { rated[it.gameId] = it }
            games.map { game ->
                val entry = rated[game.id]
                if (entry != null) {
                    game.copy(actionScore = entry.actionScore)
                } else {
                    game
                }
            }.sortedWith(actionGameComparator())
        }
    }

    override fun close() = api.close()

    private fun SeasonWeek.previous(): SeasonWeek? = SeasonCalendar.previousWeek(this)

    private suspend fun List<Game>.withCachedRatings(): List<Game> {
        val ratings = cache.allRatings()
        return map { game ->
            val cached = ratings[game.id]?.takeIf { it.isValid() }
            if (cached != null) {
                game.copy(actionScore = cached.actionScore)
            } else {
                game
            }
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

    private fun CachedSchedule.isFresh(): Boolean {
        if (games.isEmpty()) return false
        val age = clock.now() - fetchedAt
        if (age < Duration.ZERO) return false
        // Finished weeks never change; live ones need refreshing often.
        val hasUnfinishedGame = games.any { !it.status.isFinal }
        val ttl = if (hasUnfinishedGame) LIVE_TTL else FINISHED_TTL
        return age < ttl
    }

    private companion object {
        val LIVE_TTL = 2.minutes
        val FINISHED_TTL = 12.hours
        val PARTIAL_RATING_TTL = 15.minutes
        val CURRENT_WEEK_TTL = 15.minutes
        const val NEAR_TODAY_DAYS = 3L
        const val MAX_PARALLEL_SUMMARIES = 4
    }
}
