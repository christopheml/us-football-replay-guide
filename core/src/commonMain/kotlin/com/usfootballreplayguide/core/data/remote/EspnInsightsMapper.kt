package com.usfootballreplayguide.core.data.remote

import com.usfootballreplayguide.core.data.remote.dto.PlayDto
import com.usfootballreplayguide.core.data.remote.dto.ScoringPlayDto
import com.usfootballreplayguide.core.data.remote.dto.SummaryDto
import com.usfootballreplayguide.core.model.Game
import com.usfootballreplayguide.core.model.GameInsights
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
        val hasScoringData = scoringPlays.isNotEmpty() || homeScore + awayScore == 0
        val knownScoringPlays = scoringPlays.takeIf { hasScoringData }
        val plays = collectPlays(summary)
        val period = competition?.status?.period ?: game?.status?.period ?: 4
        val overtime = period > 4 || game?.status?.wentToOvertime == true

        val swings = scoringSwings(scoringPlays)
        val homeWon = homeScore > awayScore
        val margin = abs(homeScore - awayScore)
        val goAheadWasLate = when {
            homeScore > awayScore -> swings.lastHomeGoAheadWasLate
            awayScore > homeScore -> swings.lastAwayGoAheadWasLate
            else -> false
        }

        val touchdowns = knownScoringPlays?.count { it.isTouchdown() }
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
            decidedLate = overtime || goAheadWasLate,
            touchdowns = touchdowns,
            returnTouchdowns = knownScoringPlays?.count { it.isTouchdown() && it.isReturn() },
            longTouchdowns = knownScoringPlays?.count {
                it.isTouchdown() && (yardsOf(it.text) ?: 0) >= LONG_TOUCHDOWN_YARDS
            },
            bigPlays = plays.takeIf { it.isNotEmpty() }
                ?.count { it.isScrimmagePlayOf(BIG_PLAY_YARDS) },
            explosivePlays = plays.takeIf { it.isNotEmpty() }
                ?.count { it.isScrimmagePlayOf(EXPLOSIVE_PLAY_YARDS) },
            turnovers = teamStats
                .mapNotNull { team -> team.statValue("turnovers")?.toIntOrNull() }
                .takeIf { it.isNotEmpty() }
                ?.sum(),
            sacks = teamStats
                .mapNotNull { team ->
                    // Reported as `Sacks-Yards Lost`, e.g. `3-21`.
                    (team.statValue("sacksYardsLost") ?: team.statValue("sacks"))
                        ?.substringBefore('-')?.trim()?.toIntOrNull()
                }
                .takeIf { it.isNotEmpty() }
                ?.sum(),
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
            teamPenalties = teamStats.mapNotNull { team ->
                // Reported as `Penalties-Yards`, e.g. `7-50`.
                team.statValue("totalPenaltiesYards")
                    ?.substringBefore('-')?.trim()?.toIntOrNull()
            }.takeIf { it.isNotEmpty() },
            teamPunts = EspnBoxScoreParser.teamPunts(summary),
            passesDefended = EspnBoxScoreParser.passesDefended(summary),
            turnoversOnDowns = teamStats.mapNotNull { team ->
                // Reported as `Made-Attempted`, e.g. `2-3`.
                team.statValue("fourthDownEff")?.let(::parseEfficiency)
            }.takeIf { it.isNotEmpty() }?.sumOf { (made, attempted) ->
                (attempted - made).coerceAtLeast(0)
            },
            longFourthDownConversions = plays
                .takeIf { list -> list.any { it.start?.down != null } }
                ?.count { it.isLongFourthDownConversion() },
            longFieldGoals = knownScoringPlays?.count {
                it.isFieldGoal() && (yardsOf(it.text) ?: 0) >= LONG_FIELD_GOAL_YARDS
            },
            safeties = knownScoringPlays?.count { it.isSafety() },
            competitiveQ4Fraction = competitiveQ4Fraction(summary, plays),
        )
    }

    private fun collectPlays(summary: SummaryDto): List<PlayDto> {
        val raw = summary.drives?.previous.orEmpty().flatMap { it.plays } +
            summary.drives?.current?.plays.orEmpty()
        val seenIds = mutableSetOf<String>()
        return raw.filter { play ->
            val id = play.id?.takeIf { it.isNotBlank() }
            id == null || seenIds.add(id)
        }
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
        val lastHomeGoAheadWasLate: Boolean,
        val lastAwayGoAheadWasLate: Boolean,
    )

    /**
     * Walks the scoring plays in order, tracking who is ahead. Taking the first lead of the game
     * is not a lead change; going from behind to ahead is. Go-ahead scores from tied or behind are
     * tracked independently so tied walk-offs still register as decided late.
     */
    private fun scoringSwings(plays: List<ScoringPlayDto>): Swings {
        var prevDiff = 0
        var leader = 0
        var leadChanges = 0
        var timesTied = 0
        var largestHomeDeficit = 0
        var largestAwayDeficit = 0
        var lastHomeGoAheadLate = false
        var lastAwayGoAheadLate = false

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
            }
            if (diff > 0 && prevDiff <= 0) {
                lastHomeGoAheadLate = play.isInsideFinalTwoMinutes()
            } else if (diff < 0 && prevDiff >= 0) {
                lastAwayGoAheadLate = play.isInsideFinalTwoMinutes()
            }
            if (newLeader != 0) leader = newLeader
            prevDiff = diff
            if (diff < 0) largestHomeDeficit = max(largestHomeDeficit, -diff)
            if (diff > 0) largestAwayDeficit = max(largestAwayDeficit, diff)
        }
        return Swings(
            leadChanges = leadChanges,
            timesTied = timesTied,
            largestHomeDeficit = largestHomeDeficit,
            largestAwayDeficit = largestAwayDeficit,
            lastHomeGoAheadWasLate = lastHomeGoAheadLate,
            lastAwayGoAheadWasLate = lastAwayGoAheadLate,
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

    /**
     * Share of Q4/OT win-probability samples still inside 10%..90%. Uses `playId` to match plays
     * to their period when available, falling back to `secondsLeft` or the final quarter of samples.
     */
    private fun competitiveQ4Fraction(summary: SummaryDto, plays: List<PlayDto>): Double? {
        val samples = summary.winprobability
        if (samples.size < MIN_WIN_PROBABILITY_SAMPLES) return null

        val periodByPlayId = buildMap {
            plays.forEach { play ->
                val id = play.id ?: return@forEach
                val period = play.period?.number ?: return@forEach
                put(id, period)
            }
        }
        val byPlayId = samples.filter { sample ->
            val period = sample.playId?.let { periodByPlayId[it] } ?: return@filter false
            period >= 4
        }
        val q4Samples = when {
            byPlayId.isNotEmpty() -> byPlayId
            samples.any { it.secondsLeft > 0 } -> samples.filter { it.secondsLeft in 0..900 }
            else -> samples.takeLast((samples.size / 4).coerceAtLeast(1))
        }
        if (q4Samples.isEmpty()) return null
        val competitive = q4Samples.count {
            it.homeWinPercentage in COMPETITIVE_WIN_PROB_MIN..COMPETITIVE_WIN_PROB_MAX
        }
        return competitive.toDouble() / q4Samples.size
    }

    private fun parseEfficiency(raw: String): Pair<Int, Int>? {
        val separator = if ('-' in raw) '-' else '/'
        val parts = raw.split(separator)
        if (parts.size != 2) return null
        val made = parts[0].trim().toIntOrNull() ?: return null
        val attempted = parts[1].trim().toIntOrNull() ?: return null
        return made to attempted
    }

    private fun ScoringPlayDto.isTouchdown(): Boolean =
        scoringType?.name?.equals("touchdown", ignoreCase = true) == true ||
            type?.abbreviation.equals("TD", ignoreCase = true) ||
            type?.text?.contains("Touchdown", ignoreCase = true) == true

    private fun ScoringPlayDto.isFieldGoal(): Boolean {
        if (isTouchdown() || isReturn()) return false
        val typeText = type?.text?.lowercase()
        if (typeText != null && ("missed" in typeText || "blocked" in typeText)) return false
        return scoringType?.name?.equals("field-goal", ignoreCase = true) == true ||
            type?.abbreviation.equals("FG", ignoreCase = true) ||
            typeText?.contains("field goal") == true
    }

    private fun ScoringPlayDto.isSafety(): Boolean =
        scoringType?.name?.equals("safety", ignoreCase = true) == true ||
            type?.abbreviation.equals("SF", ignoreCase = true) ||
            type?.text?.contains("Safety", ignoreCase = true) == true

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

    private fun PlayDto.isLongFourthDownConversion(): Boolean {
        if (isPenalty || isTurnover) return false
        val down = start?.down ?: return false
        val distance = start.distance ?: return false
        if (down != 4 || distance <= LONG_FOURTH_DOWN_MIN_YARDS) return false
        val label = type?.text?.lowercase() ?: return false
        if (NON_SCRIMMAGE_PLAY_KEYWORDS.any { it in label }) return false
        val haystack = listOfNotNull(label, text?.lowercase()).joinToString(" ")
        if (DEFENSIVE_SCORE_KEYWORDS.any { it in haystack }) return false
        val startTeamId = start.team?.id?.takeIf { it.isNotBlank() }
        val endTeamId = end?.team?.id?.takeIf { it.isNotBlank() }
        if (startTeamId != null && endTeamId != null && startTeamId != endTeamId) return false
        if (scoringPlay) return true
        val sameTeam = startTeamId != null && startTeamId == endTeamId
        return end?.down == 1 && (sameTeam || (endTeamId == null && statYardage >= distance))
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

    private val DEFENSIVE_SCORE_KEYWORDS = RETURN_KEYWORDS + listOf(
        "safety",
        "interception",
        "fumble recovery",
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
    private const val LONG_FIELD_GOAL_YARDS = 50
    private const val LONG_FOURTH_DOWN_MIN_YARDS = 2
    private const val BIG_PLAY_YARDS = 30
    private const val EXPLOSIVE_PLAY_YARDS = 20
    private const val FINAL_MINUTES_SECONDS = 120
    private const val MIN_WIN_PROBABILITY_SAMPLES = 5
    private const val COMPETITIVE_WIN_PROB_MIN = 0.10
    private const val COMPETITIVE_WIN_PROB_MAX = 0.90
}
