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

package com.usfootballreplayguide.cli

import com.usfootballreplayguide.core.CoreFactory
import com.usfootballreplayguide.core.data.RatedGame
import com.usfootballreplayguide.core.model.ActionScore
import com.usfootballreplayguide.core.model.Game
import com.usfootballreplayguide.core.model.GameInsights
import com.usfootballreplayguide.core.model.GameState
import com.usfootballreplayguide.core.model.SeasonPhase
import com.usfootballreplayguide.core.model.SeasonWeek
import com.usfootballreplayguide.core.model.actionGameComparator
import com.usfootballreplayguide.core.text.Labels
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.system.exitProcess

private const val USAGE =
    "Usage : us-football-replay-guide [--week N] [--spoilers] [--feed-url URL]"

/**
 * Prints the current week's games with their spoiler-free verdict. `--week N` picks another
 * regular-season week of the current season. `--spoilers` adds the results and scoring breakdown.
 */
fun main(args: Array<String>) {
    var spoilers = false
    var weekNumber: Int? = null
    var feedUrl: String? = null
    val remaining = args.iterator()
    while (remaining.hasNext()) {
        when (remaining.next()) {
            "--spoilers" -> spoilers = true

            "--week" ->
                weekNumber =
                    remaining.nextOrNull()?.toIntOrNull()?.takeIf { it > 0 } ?: usage()

            "--feed-url" ->
                feedUrl = remaining.nextOrNull()?.takeIf { it.isNotBlank() } ?: usage()

            else -> usage()
        }
    }

    val exitCode = runBlocking {
        val repository = if (feedUrl != null) {
            CoreFactory.createGameRepository(feedBaseUrl = feedUrl)
        } else {
            CoreFactory.createGameRepository()
        }
        repository.use { repository ->
            val current = repository.currentWeek()
            val week = weekNumber?.let { SeasonWeek(current.year, SeasonPhase.REGULAR, it) }
                ?: current
            val games = repository.schedule(week).getOrElse {
                System.err.println("Impossible de charger le calendrier : ${it.message}")
                return@use 1
            }
            val rated = mutableMapOf<String, RatedGame>()
            repository.rateWeek(games) { rated[it.gameId] = it }

            println("${Labels.week(week)} · saison ${week.year}")
            println()

            games.sortedWith(
                actionGameComparator(
                    revealAllScores = spoilers,
                    newestKickoffFirst = false,
                ) { rated[it.id]?.actionScore },
            )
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
            0
        }
    }
    if (exitCode != 0) exitProcess(exitCode)
}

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
        return String.format(Locale.US, "  %-22s  %-20s  %s", status(game), label, kickoff(game))
    }
    if (!spoilers) {
        return String.format(Locale.US, "  %-22s  %s", Labels.verdict(action.verdict), label)
    }
    val header = String.format(
        Locale.US,
        "  %5.1f  %-22s  %s",
        action.value,
        Labels.verdict(action.verdict),
        label,
    )
    return (listOf(header) + actionDetails(action, insights)).joinToString("\n        ")
}

private fun actionDetails(action: ActionScore, insights: GameInsights?): List<String> {
    val summary = buildString {
        append(
            String.format(
                Locale.US,
                "+%.1f  -%.1f  net %.1f  ×%.2f",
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
        String.format(
            Locale.US,
            "%d %s (+%.1f)",
            it.count,
            Labels.actionSignal(it.signal, it.franchise),
            it.points,
        )
    }
    val negatives = action.negativeLines.joinToString(" · ") {
        String.format(
            Locale.US,
            "%d %s (-%.1f)",
            it.count,
            Labels.actionSignal(it.signal, it.franchise),
            it.points,
        )
    }
    return listOf(summary, positives, negatives).filter { it.isNotEmpty() }
}

private fun status(game: Game): String = when (game.effectiveState()) {
    GameState.SCHEDULED -> "À venir"
    GameState.IN_PROGRESS -> "En cours"
    GameState.FINAL -> "Pas encore noté"
    GameState.POSTPONED -> "Reporté"
}

private fun kickoff(game: Game): String {
    val local = game.kickoff.toLocalDateTime(TimeZone.currentSystemDefault())
    return String.format(
        Locale.US,
        "%02d/%02d %02d:%02d",
        local.day,
        local.month.ordinal + 1,
        local.hour,
        local.minute,
    )
}
