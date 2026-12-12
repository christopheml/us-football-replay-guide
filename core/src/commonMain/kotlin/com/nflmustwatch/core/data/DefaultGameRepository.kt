package com.nflmustwatch.core.data

import com.nflmustwatch.core.data.cache.CachedSchedule
import com.nflmustwatch.core.data.cache.GameDataCache
import com.nflmustwatch.core.data.remote.EspnApi
import com.nflmustwatch.core.data.remote.EspnInsightsMapper
import com.nflmustwatch.core.data.remote.EspnScheduleMapper
import com.nflmustwatch.core.domain.SeasonCalendar
import com.nflmustwatch.core.model.Game
import com.nflmustwatch.core.model.SeasonPhase
import com.nflmustwatch.core.model.SeasonWeek
import com.nflmustwatch.core.scoring.ActionScoreCalculator
import com.nflmustwatch.core.suspendRunCatching
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

internal class DefaultGameRepository(
    private val api: EspnApi,
    private val cache: GameDataCache,
    private val actionCalculator: ActionScoreCalculator = ActionScoreCalculator(),
    private val clock: Clock = Clock.System,
) : GameRepository {

    override suspend fun currentWeek(): SeasonWeek = suspendRunCatching {
        val scoreboard = api.currentScoreboard()
        val season = scoreboard.season ?: error("no season in scoreboard")
        val number = scoreboard.week?.number ?: error("no week in scoreboard")
        SeasonWeek(
            year = season.year,
            phase = SeasonPhase.fromEspnSeasonType(season.type),
            number = number,
        )
    }.getOrElse { SeasonCalendar.estimateWeek(clock.now()) }

    override suspend fun schedule(week: SeasonWeek, refresh: Boolean): Result<List<Game>> {
        val cached = cache.schedule(week)
        if (!refresh && cached != null && cached.isFresh()) {
            return Result.success(cached.games.withCachedRatings())
        }
        val fetched = suspendRunCatching {
            val scoreboard = api.scoreboard(week)
            val games = EspnScheduleMapper.toGames(scoreboard, fallbackWeek = week)
            cache.putSchedule(week, games, clock.now())
            games.withCachedRatings()
        }
        if (fetched.isSuccess) return fetched
        // Stale data beats an empty screen; only fail when there is nothing to show.
        val stale = cached?.games?.withCachedRatings()
        return if (stale != null) Result.success(stale) else fetched
    }

    override suspend fun cachedGame(gameId: String): Game? {
        val game = cache.game(gameId) ?: return null
        val cachedRating = cache.rating(gameId)
        return if (cachedRating != null) {
            game.copy(actionScore = cachedRating.actionScore)
        } else {
            game
        }
    }

    override suspend fun rating(game: Game, refresh: Boolean): Result<RatedGame> {
        if (!refresh) {
            cache.rating(game.id)?.let {
                return Result.success(RatedGame(game.id, it.actionScore, it.insights))
            }
        }
        return suspendRunCatching {
            val summary = api.summary(game.id)
            val insights = EspnInsightsMapper.toInsights(game.id, summary, game)
                ?: error("Game ${game.id} has no box score yet")
            val actionScore = actionCalculator.score(insights)
            cache.putRating(game.id, actionScore, insights)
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
        val week = currentWeek()
        // A single NFL day never spans more than two schedule weeks (Thursday and Monday nights
        // belong to different ones), so looking at the current week and the previous one is enough.
        val candidateWeeks = listOfNotNull(week, week.previous())
        val dayStart = date.atStartOfDayIn(timeZone)
        val dayEnd = date.plus(1, DateTimeUnit.DAY).atStartOfDayIn(timeZone)

        return suspendRunCatching {
            val scheduleResults = candidateWeeks.map { schedule(it) }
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
            }.sortedWith(
                compareBy<Game> { it.actionScore?.verdict?.ordinal ?: Int.MAX_VALUE }
                    .thenByDescending { it.actionScore?.value ?: Double.NEGATIVE_INFINITY }
                    .thenByDescending { it.kickoff },
            )
        }
    }

    private fun SeasonWeek.previous(): SeasonWeek? = when {
        number > 1 -> copy(number = number - 1)

        phase == SeasonPhase.POSTSEASON ->
            SeasonWeek(year, SeasonPhase.REGULAR, SeasonCalendar.REGULAR_SEASON_WEEKS)

        else -> null
    }

    private suspend fun List<Game>.withCachedRatings(): List<Game> {
        val ratings = cache.allRatings()
        return map { game ->
            val cached = ratings[game.id]
            if (cached != null) {
                game.copy(actionScore = cached.actionScore)
            } else {
                game
            }
        }
    }

    private fun CachedSchedule.isFresh(): Boolean {
        val age = clock.now() - fetchedAt
        // Finished weeks never change; live ones need refreshing often.
        val hasUnfinishedGame = games.any { !it.status.isFinal }
        return age < if (hasUnfinishedGame) LIVE_TTL else FINISHED_TTL
    }

    private companion object {
        val LIVE_TTL = 2.minutes
        val FINISHED_TTL = 12.hours
        const val MAX_PARALLEL_SUMMARIES = 4
    }
}
