package com.nflmustwatch.core.data

import com.nflmustwatch.core.data.cache.CachedSchedule
import com.nflmustwatch.core.data.cache.GameDataCache
import com.nflmustwatch.core.data.remote.EspnApi
import com.nflmustwatch.core.data.remote.EspnInsightsMapper
import com.nflmustwatch.core.data.remote.EspnScheduleMapper
import com.nflmustwatch.core.domain.SeasonCalendar
import com.nflmustwatch.core.model.ActionScore
import com.nflmustwatch.core.model.Game
import com.nflmustwatch.core.model.InterestScore
import com.nflmustwatch.core.model.SeasonPhase
import com.nflmustwatch.core.model.SeasonWeek
import com.nflmustwatch.core.scoring.ActionScoreCalculator
import com.nflmustwatch.core.scoring.InterestScoreCalculator
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

internal class DefaultGameRepository(
    private val api: EspnApi,
    private val cache: GameDataCache,
    private val calculator: InterestScoreCalculator = InterestScoreCalculator(),
    private val actionCalculator: ActionScoreCalculator = ActionScoreCalculator(),
    private val clock: Clock = Clock.System,
) : GameRepository {

    override suspend fun currentWeek(): SeasonWeek = runCatching {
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
        return runCatching {
            val scoreboard = api.scoreboard(week)
            val games = EspnScheduleMapper.toGames(scoreboard, fallbackWeek = week)
            cache.putSchedule(week, games, clock.now())
            games.withCachedRatings()
        }.recoverCatching { error ->
            // Stale data beats an empty screen; only fail when there is nothing to show.
            cached?.games?.withCachedRatings() ?: throw error
        }
    }

    override suspend fun rating(game: Game, refresh: Boolean): Result<RatedGame> {
        if (!refresh) {
            // Entries written before the action scorer existed have `actionScore == null` and lack
            // the newer ESPN stats (punts, penalties, PD), so fall through to refresh them once.
            cache.rating(game.id)?.takeIf { it.actionScore != null }?.let {
                return Result.success(RatedGame(game.id, it.score, it.insights, it.actionScore))
            }
        }
        return runCatching {
            val summary = api.summary(game.id)
            val insights = EspnInsightsMapper.toInsights(game.id, summary, game)
                ?: error("Game ${game.id} has no box score yet")
            val score = calculator.score(insights)
            val actionScore = actionCalculator.score(insights)
            cache.putRating(game.id, score, insights, actionScore)
            RatedGame(game.id, score, insights, actionScore)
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
        coroutineScope {
            rateable.map { game ->
                async {
                    gate.withPermit {
                        rating(game, refresh).getOrNull()?.let { onRated(it) }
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
        val dayEnd = dayStart + DAY

        return runCatching {
            val games = candidateWeeks
                .flatMap { schedule(it).getOrElse { emptyList() } }
                .distinctBy { it.id }
                .filter { it.kickoff >= dayStart && it.kickoff < dayEnd && it.isRateable }

            val rated = mutableMapOf<String, RatedGame>()
            rateWeek(games) { rated[it.gameId] = it }
            games.map { game ->
                val entry = rated[game.id]
                if (entry != null) {
                    game.copy(interest = entry.score, actionScore = entry.actionScore)
                } else {
                    game
                }
            }.sortedByDescending { it.interest?.value ?: 0 }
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
            val cached = ratings[game.id]?.takeIf { it.actionScore != null }
            if (cached != null) {
                game.copy(interest = cached.score, actionScore = cached.actionScore)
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
        val DAY = 1.days
        const val MAX_PARALLEL_SUMMARIES = 4
    }
}
