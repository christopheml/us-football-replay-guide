package com.nflmustwatch.core.data.remote

import com.nflmustwatch.core.data.remote.dto.PlayDto
import com.nflmustwatch.core.data.remote.dto.ScoringPlayDto
import com.nflmustwatch.core.data.remote.dto.SummaryDto
import com.nflmustwatch.core.model.Game
import com.nflmustwatch.core.model.GameInsights
import kotlin.math.abs
import kotlin.math.max

/**
 * Extracts the objective facts of a finished game from ESPN's summary payload.
 *
 * Anything the payload does not contain is reported as `null` rather than `0`, so the scoring
 * engine can renormalise instead of penalising the game for a gap in the feed.
 */
internal object EspnInsightsMapper {

    fun toInsights(gameId: String, summary: SummaryDto, game: Game?): GameInsights? {
        val competition = summary.header?.competitions?.firstOrNull()
        val home = competition?.competitors?.firstOrNull { it.homeAway == "home" }
        val away = competition?.competitors?.firstOrNull { it.homeAway == "away" }

        val homeScore = home?.score?.toIntOrNull() ?: game?.result?.homeScore
        val awayScore = away?.score?.toIntOrNull() ?: game?.result?.awayScore
        if (homeScore == null || awayScore == null) return null

        val scoringPlays = summary.scoringPlays
        val plays = summary.drives?.previous.orEmpty().flatMap { it.plays }
        val period = competition?.status?.period ?: game?.status?.period ?: 4
        val overtime = period > 4 || game?.status?.wentToOvertime == true

        val swings = scoringSwings(scoringPlays)
        val homeWon = homeScore > awayScore
        val margin = abs(homeScore - awayScore)

        val touchdowns = scoringPlays.takeIf { it.isNotEmpty() }?.count { it.isTouchdown() }
        val teamStats = summary.boxscore?.teams.orEmpty()
        val performances = EspnBoxScoreParser.standoutPerformances(summary)

        return GameInsights(
            gameId = gameId,
            totalPoints = homeScore + awayScore,
            finalMargin = margin,
            wentToOvertime = overtime,
            leadChanges = swings.leadChanges,
            timesTied = swings.timesTied,
            largestComeback = when {
                homeScore == awayScore -> max(swings.largestHomeDeficit, swings.largestAwayDeficit)
                homeWon -> swings.largestHomeDeficit
                else -> swings.largestAwayDeficit
            },
            decidedLate = overtime || swings.lastLeadChangeWasLate,
            touchdowns = touchdowns,
            returnTouchdowns = scoringPlays.takeIf { it.isNotEmpty() }
                ?.count { it.isTouchdown() && it.isReturn() },
            longTouchdowns = scoringPlays.takeIf { it.isNotEmpty() }
                ?.count { it.isTouchdown() && (yardsOf(it.text) ?: 0) >= LONG_TOUCHDOWN_YARDS },
            bigPlays = plays.takeIf { it.isNotEmpty() }
                ?.count { it.isScrimmagePlayOf(BIG_PLAY_YARDS) },
            explosivePlays = plays.takeIf { it.isNotEmpty() }
                ?.count { it.isScrimmagePlayOf(EXPLOSIVE_PLAY_YARDS) },
            turnovers = teamStats.takeIf { it.isNotEmpty() }
                ?.sumOf { team -> team.statValue("turnovers")?.toIntOrNull() ?: 0 },
            sacks = teamStats.takeIf { it.isNotEmpty() }?.sumOf { team ->
                // Reported as `Sacks-Yards Lost`, e.g. `3-21`.
                (team.statValue("sacksYardsLost") ?: team.statValue("sacks"))
                    ?.substringBefore('-')?.trim()?.toIntOrNull() ?: 0
            },
            excitementIndex = excitementIndex(summary),
            biggestSwing = biggestSwing(summary),
            bestPasserRating = EspnBoxScoreParser.bestPasserRating(summary),
            standoutPerformances = performances,
            isPostseason = game?.week?.phase?.espnSeasonType == 3 ||
                summary.header?.season?.type == 3,
            isPrimetime = game?.isPrimetime
                ?: EspnScheduleMapper.parseInstant(
                    competition?.date,
                )?.let(EspnScheduleMapper::isPrimetime)
                ?: false,
            isConferenceGame =
            game?.isConferenceGame ?: competition?.conferenceCompetition ?: false,
            bothTeamsWinning = game?.let { hasWinningRecord(it) } ?: false,
        )
    }

    private fun hasWinningRecord(game: Game): Boolean {
        val homeWins = game.home.wins ?: return false
        val homeLosses = game.home.losses ?: return false
        val awayWins = game.away.wins ?: return false
        val awayLosses = game.away.losses ?: return false
        return homeWins > homeLosses && awayWins > awayLosses
    }

    private data class Swings(
        val leadChanges: Int,
        val timesTied: Int,
        val largestHomeDeficit: Int,
        val largestAwayDeficit: Int,
        val lastLeadChangeWasLate: Boolean,
    )

    /**
     * Walks the scoring plays in order, tracking who is ahead. Taking the first lead of the game
     * is not a lead change; going from behind to ahead is.
     */
    private fun scoringSwings(plays: List<ScoringPlayDto>): Swings {
        var leader = 0
        var leadChanges = 0
        var timesTied = 0
        var largestHomeDeficit = 0
        var largestAwayDeficit = 0
        var lastLeadChangeLate = false

        plays.forEach { play ->
            val diff = play.homeScore - play.awayScore
            val newLeader = when {
                diff > 0 -> 1
                diff < 0 -> -1
                else -> 0
            }
            if (newLeader == 0 && leader != 0) timesTied++
            if (newLeader != 0 && leader != 0 && newLeader != leader) {
                leadChanges++
                lastLeadChangeLate = play.isInsideFinalTwoMinutes()
            }
            if (newLeader != 0) leader = newLeader
            if (diff < 0) largestHomeDeficit = max(largestHomeDeficit, -diff)
            if (diff > 0) largestAwayDeficit = max(largestAwayDeficit, diff)
        }
        return Swings(
            leadChanges = leadChanges,
            timesTied = timesTied,
            largestHomeDeficit = largestHomeDeficit,
            largestAwayDeficit = largestAwayDeficit,
            lastLeadChangeWasLate = lastLeadChangeLate,
        )
    }

    /** ESPN's excitement index: the total amount of win probability that changed hands. */
    private fun excitementIndex(summary: SummaryDto): Double? {
        val samples = summary.winprobability
        if (samples.size < MIN_WIN_PROBABILITY_SAMPLES) return null
        return samples.zipWithNext { a, b -> abs(b.homeWinPercentage - a.homeWinPercentage) }.sum()
    }

    private fun biggestSwing(summary: SummaryDto): Double? {
        val samples = summary.winprobability
        if (samples.size < MIN_WIN_PROBABILITY_SAMPLES) return null
        return samples.zipWithNext { a, b ->
            abs(b.homeWinPercentage - a.homeWinPercentage)
        }.maxOrNull()
    }

    private fun ScoringPlayDto.isTouchdown(): Boolean =
        scoringType?.name?.equals("touchdown", ignoreCase = true) == true ||
            type?.abbreviation.equals("TD", ignoreCase = true) ||
            type?.text?.contains("Touchdown", ignoreCase = true) == true

    private fun ScoringPlayDto.isReturn(): Boolean {
        val haystack = listOfNotNull(type?.text, text).joinToString(" ").lowercase()
        return RETURN_KEYWORDS.any { it in haystack }
    }

    private fun ScoringPlayDto.isInsideFinalTwoMinutes(): Boolean {
        val quarter = period?.number ?: return false
        if (quarter < 4) return false
        if (quarter > 4) return true
        val seconds = clock?.value?.toInt() ?: clockSeconds(clock?.displayValue) ?: return false
        return seconds <= FINAL_MINUTES_SECONDS
    }

    private fun PlayDto.isScrimmagePlayOf(yards: Int): Boolean {
        if (statYardage < yards) return false
        val label = type?.text?.lowercase() ?: return false
        return NON_SCRIMMAGE_PLAY_KEYWORDS.none { it in label }
    }

    /** `1:23` -> 83 seconds. */
    fun clockSeconds(display: String?): Int? {
        val parts = display?.split(':') ?: return null
        if (parts.size != 2) return null
        val minutes = parts[0].toIntOrNull() ?: return null
        val seconds = parts[1].toIntOrNull() ?: return null
        return minutes * 60 + seconds
    }

    /** `Terry McLaurin 52 Yd pass from Jayden Daniels` -> 52. */
    fun yardsOf(text: String?): Int? =
        text?.let { YARDS.find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() }

    private val YARDS = Regex("""(\d+)\s*(?:Yd|Yds|yard|yards)\b""", RegexOption.IGNORE_CASE)

    private val RETURN_KEYWORDS = listOf(
        "interception return",
        "fumble return",
        "punt return",
        "kickoff return",
        "blocked",
        "pick-six",
    )

    private val NON_SCRIMMAGE_PLAY_KEYWORDS = listOf(
        "punt",
        "kickoff",
        "field goal",
        "penalty",
        "timeout",
        "end of",
        "two-minute",
        "extra point",
    )

    private const val LONG_TOUCHDOWN_YARDS = 40
    private const val BIG_PLAY_YARDS = 30
    private const val EXPLOSIVE_PLAY_YARDS = 20
    private const val FINAL_MINUTES_SECONDS = 120
    private const val MIN_WIN_PROBABILITY_SAMPLES = 5
}
