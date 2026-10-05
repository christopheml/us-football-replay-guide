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
        /**
         * Band floors, read off the observed spread rather than off the 0-100 range: no single
         * game maxes out every criterion at once, so in practice even a classic lands in the
         * fifties. Measured over the 2026 opening weeks and the 2025 playoffs.
         */
        const val MUST_WATCH_FROM = 47
        const val RECOMMENDED_FROM = 38
        const val DECENT_FROM = 27

        fun of(value: Int): InterestTier = when {
            value >= MUST_WATCH_FROM -> MUST_WATCH
            value >= RECOMMENDED_FROM -> RECOMMENDED
            value >= DECENT_FROM -> DECENT
            else -> SKIPPABLE
        }
    }
}

/**
 * Reasons behind a score. Most of them describe how the game unfolded, so like the breakdown they
 * are only shown once the user reveals the game.
 */
@Serializable
enum class HighlightKind {
    /** Sums up every "it stayed tight" signal below. */
    SUSPENSE,
    SHOOTOUT,
    BIG_PLAYS,
    RETURN_TOUCHDOWN,
    TURNOVER_FEST,
    SACK_FEST,
    PLAYOFF_GAME,
    PRIMETIME,
    OVERTIME,
    LEAD_CHANGES,
    CLOSE_FINISH,
    DECIDED_LATE,
    COMEBACK,
    NAIL_BITER_WIN_PROBABILITY,
    STAR_PERFORMANCE,
    BLOWOUT,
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
)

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
 * How much a finished game is worth watching, on a 0-100 scale. Showing [value] and [tier] is not
 * a spoiler: they say the game was good, never who won. The [breakdown] and [highlights] describe
 * how it unfolded, so they belong with the revealed result.
 */
@Serializable
data class InterestScore(
    val value: Int,
    val tier: InterestTier,
    val breakdown: List<CriterionScore> = emptyList(),
    val highlights: List<Highlight> = emptyList(),
    /** Criteria ESPN published no data for; they were excluded from the score rather than zeroed. */
    val missingCriteria: List<InterestCriterion> = emptyList(),
) {
    /** The score was judged on part of the criteria only, so it deserves a caveat next to it. */
    val hasPartialStats: Boolean get() = missingCriteria.isNotEmpty()
}
