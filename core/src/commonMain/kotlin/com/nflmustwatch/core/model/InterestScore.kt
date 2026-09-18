package com.nflmustwatch.core.model

import kotlinx.serialization.Serializable

/** The five families of criteria that make up the 0-100 interest score. */
@Serializable
enum class InterestCriterion { DRAMA, SCORING, BIG_PLAYS, DEFENSE, STAR_POWER, STAKES }

@Serializable
enum class InterestTier {
    /** Clear the evening. */
    MUST_WATCH,
    RECOMMENDED,
    DECENT,
    SKIPPABLE,
    ;

    companion object {
        fun of(value: Int): InterestTier = when {
            value >= 78 -> MUST_WATCH
            value >= 60 -> RECOMMENDED
            value >= 40 -> DECENT
            else -> SKIPPABLE
        }
    }
}

/**
 * Reasons behind a score. [spoilerSafe] entries reveal nothing about who won or by how much, so
 * they can be shown next to an unrevealed game; the others are held back until the user reveals
 * the game.
 */
@Serializable
enum class HighlightKind(val spoilerSafe: Boolean) {
    OVERTIME(true),
    LEAD_CHANGES(true),
    CLOSE_FINISH(true),
    DECIDED_LATE(true),
    COMEBACK(true),
    SHOOTOUT(true),
    BIG_PLAYS(true),
    RETURN_TOUCHDOWN(true),
    TURNOVER_FEST(true),
    SACK_FEST(true),
    NAIL_BITER_WIN_PROBABILITY(true),
    PLAYOFF_GAME(true),
    PRIMETIME(true),
    /** Names a player and his line, which hints at the outcome. */
    STAR_PERFORMANCE(false),
    BLOWOUT(false),
}

/**
 * A single reason, kept structured rather than pre-formatted so the UI owns the wording and the
 * localisation.
 */
@Serializable
data class Highlight(
    val kind: HighlightKind,
    val amount: Int? = null,
    val playerName: String? = null,
    val teamAbbreviation: String? = null,
    val statLine: String? = null,
) {
    val spoilerSafe: Boolean get() = kind.spoilerSafe
}

@Serializable
data class CriterionScore(
    val criterion: InterestCriterion,
    /** Weighted points earned, out of [max]. */
    val earned: Double,
    val max: Double,
) {
    /** 0f..1f, handy for progress indicators. */
    val ratio: Float get() = if (max <= 0.0) 0f else (earned / max).toFloat().coerceIn(0f, 1f)
}

/**
 * How much a finished game is worth watching, on a 0-100 scale. Showing this value is not a
 * spoiler: it says the game was good, never who won.
 */
@Serializable
data class InterestScore(
    val value: Int,
    val tier: InterestTier,
    val breakdown: List<CriterionScore> = emptyList(),
    val highlights: List<Highlight> = emptyList(),
) {
    fun highlights(spoilerFree: Boolean): List<Highlight> =
        if (spoilerFree) highlights.filter { it.spoilerSafe } else highlights
}
