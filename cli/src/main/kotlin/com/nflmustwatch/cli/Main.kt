package com.nflmustwatch.cli

import com.nflmustwatch.core.CoreFactory
import com.nflmustwatch.core.model.Game
import com.nflmustwatch.core.model.GameState
import com.nflmustwatch.core.model.InterestScore
import com.nflmustwatch.core.text.Labels
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.system.exitProcess

private const val USAGE = "Usage : nfl-must-watch [--spoilers]"

/**
 * Prints the current week's games with their rating and tier. `--spoilers` adds the results and the
 * detailed rating: the points per criterion and the reasons behind them.
 */
fun main(args: Array<String>) {
    val spoilers = when {
        args.isEmpty() -> false

        args.toList() == listOf("--spoilers") -> true

        else -> {
            System.err.println(USAGE)
            exitProcess(2)
        }
    }

    runBlocking {
        val repository = CoreFactory.createGameRepository()
        val week = repository.currentWeek()
        val games = repository.schedule(week).getOrElse {
            System.err.println("Impossible de charger le calendrier : ${it.message}")
            exitProcess(1)
        }
        val ratings = mutableMapOf<String, InterestScore>()
        repository.rateWeek(games) { ratings[it.gameId] = it.score }

        println("${Labels.week(week)} · saison ${week.year}")
        println()
        // Best games first, then whatever has no rating yet, in kickoff order.
        games.sortedWith(
            compareByDescending<Game> { ratings[it.id]?.value ?: -1 }.thenBy { it.kickoff },
        ).forEach { game -> println(line(game, ratings[game.id], spoilers)) }
    }
}

private fun line(game: Game, score: InterestScore?, spoilers: Boolean): String {
    val result = game.result
    val matchup = if (spoilers && result != null) {
        "${game.away.abbreviation} ${result.awayScore} @ ${game.home.abbreviation} ${result.homeScore}"
    } else {
        game.matchup
    }
    if (score == null) {
        return "  --  %-16s  %-20s  %s".format(status(game), matchup, kickoff(game))
    }
    val summary = "  %2d  %-16s  %s".format(score.value, Labels.tier(score.tier), matchup)
    if (!spoilers) return summary
    // The detailed rating describes how the game unfolded, so it only comes with the result.
    val breakdown = score.breakdown.joinToString(" · ") {
        "${Labels.criterion(it.criterion)} ${it.earned.toInt()}/${it.max.toInt()}"
    }
    val reasons = score.highlights.joinToString(", ") { Labels.highlight(it) }
    return listOf(summary, breakdown, reasons).filter { it.isNotEmpty() }.joinToString("\n      ")
}

private fun status(game: Game): String = when (game.status.state) {
    GameState.SCHEDULED -> "À venir"
    GameState.IN_PROGRESS -> "En direct"
    GameState.FINAL -> "Pas encore noté"
    GameState.POSTPONED -> "Reporté"
}

private fun kickoff(game: Game): String {
    val local = game.kickoff.toLocalDateTime(TimeZone.currentSystemDefault())
    return "%02d/%02d %02d:%02d".format(
        local.day,
        local.month.ordinal + 1,
        local.hour,
        local.minute,
    )
}
