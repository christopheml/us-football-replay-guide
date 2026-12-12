package com.nflmustwatch.cli

import com.nflmustwatch.core.CoreFactory
import com.nflmustwatch.core.data.RatedGame
import com.nflmustwatch.core.model.ActionScore
import com.nflmustwatch.core.model.Game
import com.nflmustwatch.core.model.GameInsights
import com.nflmustwatch.core.model.GameState
import com.nflmustwatch.core.model.SeasonPhase
import com.nflmustwatch.core.model.SeasonWeek
import com.nflmustwatch.core.text.Labels
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToInt
import kotlin.system.exitProcess

private const val USAGE = "Usage : nfl-must-watch [--week N] [--spoilers]"

/**
 * Prints the current week's games with their spoiler-free verdict. `--week N` picks another
 * regular-season week of the current season. `--spoilers` adds the results and scoring breakdown.
 */
fun main(args: Array<String>) {
    var spoilers = false
    var weekNumber: Int? = null
    val remaining = args.iterator()
    while (remaining.hasNext()) {
        when (remaining.next()) {
            "--spoilers" -> spoilers = true

            "--week" ->
                weekNumber =
                    remaining.nextOrNull()?.toIntOrNull()?.takeIf { it > 0 } ?: usage()

            else -> usage()
        }
    }

    runBlocking {
        CoreFactory.createGameRepository().use { repository ->
            val current = repository.currentWeek()
            val week = weekNumber?.let { SeasonWeek(current.year, SeasonPhase.REGULAR, it) }
                ?: current
            val games = repository.schedule(week).getOrElse {
                System.err.println("Impossible de charger le calendrier : ${it.message}")
                exitProcess(1)
            }
            val rated = mutableMapOf<String, RatedGame>()
            repository.rateWeek(games) { rated[it.gameId] = it }

            println("${Labels.week(week)} · saison ${week.year}")
            println()

            games.sortedWith(actionOrder(rated, spoilers))
                .forEach { game ->
                    val entry = rated[game.id]
                    println(
                        actionLine(
                            game = game,
                            action = entry?.actionScore,
                            insights = entry?.insights,
                            spoilers = spoilers,
                        ),
                    )
                }
        }
    }
}

private fun actionOrder(rated: Map<String, RatedGame>, spoilers: Boolean): Comparator<Game> =
    compareBy<Game> { rated[it.id]?.actionScore?.verdict?.ordinal ?: Int.MAX_VALUE }
        .thenByDescending { game ->
            val score = rated[game.id]?.actionScore
            if (score != null && (spoilers || score.verdict.isFullWatch)) {
                score.value
            } else {
                Double.NEGATIVE_INFINITY
            }
        }
        .thenBy { it.kickoff }

private fun usage(): Nothing {
    System.err.println(USAGE)
    exitProcess(2)
}

private fun <T> Iterator<T>.nextOrNull(): T? = if (hasNext()) next() else null

private fun matchup(game: Game, spoilers: Boolean): String {
    val result = game.result
    return if (spoilers && result != null) {
        "${game.away.abbreviation} ${result.awayScore} @ ${game.home.abbreviation} ${result.homeScore}"
    } else {
        game.matchup
    }
}

private fun actionLine(
    game: Game,
    action: ActionScore?,
    insights: GameInsights?,
    spoilers: Boolean,
): String {
    val label = matchup(game, spoilers)
    if (action == null) {
        return "  %-22s  %-20s  %s".format(status(game), label, kickoff(game))
    }
    if (!spoilers) {
        return "  %-22s  %s".format(Labels.verdict(action.verdict), label)
    }
    val header = "  %5.1f  %-22s  %s".format(action.value, Labels.verdict(action.verdict), label)
    return (listOf(header) + actionDetails(action, insights)).joinToString("\n        ")
}

private fun actionDetails(action: ActionScore, insights: GameInsights?): List<String> {
    val summary = buildString {
        append(
            "+%.1f  -%.1f  net %.1f  ×%.2f".format(
                action.positivePoints,
                action.negativePoints,
                action.netBeforeSuspense,
                action.suspenseMultiplier,
            ),
        )
        insights?.competitiveQ4Fraction?.let { append("  Q4=${(it * 100).roundToInt()}%") }
        insights?.teamPunts?.let { append("  punts=$it") }
        insights?.teamPenalties?.let { append("  fautes=$it") }
        if (action.cappedByBlowout) {
            append("  [blowout → highlights]")
        } else if (action.isBlowout) {
            append("  [blowout]")
        }
    }
    val positives = action.positiveLines.joinToString(" · ") {
        "${it.count} ${it.label} (+%.1f)".format(it.points)
    }
    val negatives = action.negativeLines.joinToString(" · ") {
        "${it.count} ${it.label} (-%.1f)".format(it.points)
    }
    return listOf(summary, positives, negatives).filter { it.isNotEmpty() }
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
