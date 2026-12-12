package com.usfootballreplayguide.core.data.remote

import com.usfootballreplayguide.core.data.remote.dto.AthleteStatsDto
import com.usfootballreplayguide.core.data.remote.dto.BoxScoreTeamDto
import com.usfootballreplayguide.core.data.remote.dto.PlayerStatGroupDto
import com.usfootballreplayguide.core.data.remote.dto.SummaryDto
import com.usfootballreplayguide.core.model.PerformanceCategory
import com.usfootballreplayguide.core.model.StandoutPerformance
import com.usfootballreplayguide.core.scoring.ramp

internal fun BoxScoreTeamDto.statValue(name: String): String? =
    statistics.firstOrNull { it.name.equals(name, ignoreCase = true) }?.displayValue

/**
 * Turns ESPN's label/value box score tables into the handful of individual lines that actually
 * make a game worth watching.
 */
internal object EspnBoxScoreParser {

    fun bestPasserRating(summary: SummaryDto): Double? = summary.boxscore?.players.orEmpty()
        .flatMap { block -> block.statistics.filter { it.name.equals("passing", true) } }
        .flatMap { group -> group.athletes.map { group to it } }
        .mapNotNull { (group, entry) ->
            val attempts = entry.completionsAttempts(group)?.second ?: 0
            val rating = entry.number(group, "RTG")
            if (attempts >= MIN_PASSING_ATTEMPTS) rating else null
        }
        .maxOrNull()

    /** Punts per team from the `punting` player box score table, or null when absent. */
    fun teamPunts(summary: SummaryDto): List<Int>? {
        val blocks = summary.boxscore?.players.orEmpty()
        val hasPuntingTable = blocks.any { block ->
            block.statistics.any { it.name.equals("punting", ignoreCase = true) }
        }
        if (!hasPuntingTable) return null
        return blocks.map { block ->
            block.statistics
                .filter { it.name.equals("punting", ignoreCase = true) }
                .sumOf { group ->
                    group.athletes.sumOf { it.number(group, "NO")?.toInt() ?: 0 }
                }
        }
    }

    /** Total passes defended (including batted balls) across both defenses, or null when absent. */
    fun passesDefended(summary: SummaryDto): Int? {
        val groups = summary.boxscore?.players.orEmpty()
            .flatMap { block ->
                block.statistics.filter { it.name.equals("defensive", ignoreCase = true) }
            }
            .filter { group -> group.labels.any { it.equals("PD", ignoreCase = true) } }
        if (groups.isEmpty()) return null
        return groups.sumOf { group ->
            group.athletes.sumOf { it.number(group, "PD")?.toInt() ?: 0 }
        }
    }

    /** At most one line per player, his best. */
    fun standoutPerformances(summary: SummaryDto): List<StandoutPerformance> =
        summary.boxscore?.players.orEmpty().flatMap { block ->
            val abbreviation = block.team?.abbreviation ?: block.team?.shortDisplayName ?: ""
            block.statistics.flatMap { group ->
                group.athletes.mapNotNull { athlete -> athlete.toPerformance(group, abbreviation) }
            }
        }.sortedByDescending { it.rating }
            // A pick-six shows in both the interception and the defensive tables.
            .distinctBy { it.playerName to it.teamAbbreviation }

    private fun AthleteStatsDto.toPerformance(
        group: PlayerStatGroupDto,
        teamAbbreviation: String,
    ): StandoutPerformance? {
        val name = athlete?.displayName ?: athlete?.shortName ?: return null
        return when (group.name?.lowercase()) {
            "passing" -> passing(group, name, teamAbbreviation)
            "rushing" -> rushing(group, name, teamAbbreviation)
            "receiving" -> receiving(group, name, teamAbbreviation)
            "defensive" -> defensive(group, name, teamAbbreviation)
            "interceptions" -> interceptions(group, name, teamAbbreviation)
            else -> null
        }
    }

    private fun AthleteStatsDto.passing(
        group: PlayerStatGroupDto,
        name: String,
        team: String,
    ): StandoutPerformance? {
        val yards = number(group, "YDS") ?: return null
        val touchdowns = number(group, "TD") ?: 0.0
        val interceptions = number(group, "INT") ?: 0.0
        val rating = number(group, "RTG")
        val attempts = completionsAttempts(group)?.second ?: 0
        val standout = yards >= 300 || touchdowns >= 3 ||
            (rating != null && rating >= 115 && attempts >= MIN_PASSING_ATTEMPTS)
        if (!standout || interceptions >= 3) return null
        val quality = 0.4 * ramp(yards, 250.0, 400.0) +
            0.4 * ramp(touchdowns, 2.0, 5.0) +
            0.2 * (rating?.let { ramp(it, 90.0, 150.0) } ?: 0.0)
        return StandoutPerformance(
            playerName = name,
            teamAbbreviation = team,
            category = PerformanceCategory.PASSING,
            statLine = buildList {
                add("${yards.toInt()} YDS")
                if (touchdowns > 0) add("${touchdowns.toInt()} TD")
                if (interceptions > 0) add("${interceptions.toInt()} INT")
                raw(group, "RTG")?.let { add("$it RTG") }
            }.joinToString(" · "),
            rating = quality,
        )
    }

    private fun AthleteStatsDto.rushing(
        group: PlayerStatGroupDto,
        name: String,
        team: String,
    ): StandoutPerformance? {
        val yards = number(group, "YDS") ?: return null
        val touchdowns = number(group, "TD") ?: 0.0
        if (yards < 100 && touchdowns < 2) return null
        return StandoutPerformance(
            playerName = name,
            teamAbbreviation = team,
            category = PerformanceCategory.RUSHING,
            statLine = buildList {
                add("${yards.toInt()} YDS")
                if (touchdowns > 0) add("${touchdowns.toInt()} TD")
            }.joinToString(" · "),
            rating = 0.6 * ramp(yards, 80.0, 190.0) + 0.4 * ramp(touchdowns, 1.0, 3.0),
        )
    }

    private fun AthleteStatsDto.receiving(
        group: PlayerStatGroupDto,
        name: String,
        team: String,
    ): StandoutPerformance? {
        val yards = number(group, "YDS") ?: return null
        val touchdowns = number(group, "TD") ?: 0.0
        val receptions = number(group, "REC") ?: 0.0
        if (yards < 100 && touchdowns < 2) return null
        return StandoutPerformance(
            playerName = name,
            teamAbbreviation = team,
            category = PerformanceCategory.RECEIVING,
            statLine = buildList {
                if (receptions > 0) add("${receptions.toInt()} REC")
                add("${yards.toInt()} YDS")
                if (touchdowns > 0) add("${touchdowns.toInt()} TD")
            }.joinToString(" · "),
            rating = 0.6 * ramp(yards, 80.0, 190.0) + 0.4 * ramp(touchdowns, 1.0, 3.0),
        )
    }

    private fun AthleteStatsDto.defensive(
        group: PlayerStatGroupDto,
        name: String,
        team: String,
    ): StandoutPerformance? {
        val sacks = number(group, "SACKS") ?: 0.0
        val touchdowns = number(group, "TD") ?: 0.0
        val tackles = number(group, "TOT") ?: 0.0
        if (sacks < 2 && touchdowns < 1) return null
        return StandoutPerformance(
            playerName = name,
            teamAbbreviation = team,
            category = PerformanceCategory.DEFENSE,
            statLine = buildList {
                if (sacks > 0) add("${raw(group, "SACKS") ?: sacks} SACKS")
                if (tackles > 0) add("${tackles.toInt()} TCK")
                if (touchdowns > 0) add("${touchdowns.toInt()} TD")
            }.joinToString(" · "),
            rating = 0.7 * ramp(sacks, 1.0, 3.5) + 0.3 * ramp(touchdowns, 0.0, 1.0),
        )
    }

    private fun AthleteStatsDto.interceptions(
        group: PlayerStatGroupDto,
        name: String,
        team: String,
    ): StandoutPerformance? {
        val picks = number(group, "INT") ?: 0.0
        val touchdowns = number(group, "TD") ?: 0.0
        if (picks < 2 && touchdowns < 1) return null
        return StandoutPerformance(
            playerName = name,
            teamAbbreviation = team,
            category = PerformanceCategory.DEFENSE,
            statLine = buildList {
                if (picks > 0) add("${picks.toInt()} INT")
                if (touchdowns > 0) add("${touchdowns.toInt()} TD")
            }.joinToString(" · "),
            rating = 0.6 * ramp(picks, 1.0, 3.0) + 0.4 * ramp(touchdowns, 0.0, 1.0),
        )
    }

    /** `C/ATT` is reported as `24/35`. */
    private fun AthleteStatsDto.completionsAttempts(group: PlayerStatGroupDto): Pair<Int, Int>? {
        val raw = raw(group, "C/ATT") ?: return null
        val parts = raw.split('/')
        if (parts.size != 2) return null
        val completions = parts[0].trim().toIntOrNull() ?: return null
        val attempts = parts[1].trim().toIntOrNull() ?: return null
        return completions to attempts
    }

    private fun AthleteStatsDto.raw(group: PlayerStatGroupDto, label: String): String? {
        val index = group.labels.indexOfFirst { it.equals(label, ignoreCase = true) }
        if (index < 0) return null
        return stats.getOrNull(index)?.takeIf { it.isNotBlank() && it != "--" }
    }

    private fun AthleteStatsDto.number(group: PlayerStatGroupDto, label: String): Double? =
        raw(group, label)?.replace(",", "")?.toDoubleOrNull()?.takeIf { it.isFinite() }

    private const val MIN_PASSING_ATTEMPTS = 15
}
