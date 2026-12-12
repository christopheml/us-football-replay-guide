package com.nflmustwatch.core.model

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/**
 * Spoiler-free verdict for the cumulative action scoring system.
 *
 * [priority] defines the explicit watch-priority rank from highest (`0`) to lowest (`4`), so
 * sorting and threshold checks never rely on enum ordinals.
 */
@Serializable
enum class ActionVerdict(val priority: Int) {
    /** 40-minute condensed game: score >= 85. */
    WATCH_THREE_STARS(priority = 0),

    /** 40-minute condensed game: 77 <= score < 85. */
    WATCH_TWO_STARS(priority = 1),

    /** 40-minute condensed game: 70 <= score < 77. */
    WATCH_ONE_STAR(priority = 2),

    /** 6-minute highlights only, shown without further detail when spoiler-free. */
    HIGHLIGHTS_ONLY(priority = 3),

    /** Skip the game. */
    SKIP(priority = 4),
    ;

    val isWatchable: Boolean get() = this != SKIP

    val isFullWatch: Boolean
        get() = this == WATCH_THREE_STARS || this == WATCH_TWO_STARS || this == WATCH_ONE_STAR
}

/**
 * Typed identifier for a positive, negative, or missing signal in an [ActionScore].
 *
 * Persisted in caches instead of localized display strings so UI wording can evolve freely.
 */
@Serializable
enum class ActionSignal {
    TOUCHDOWN,
    DEFENSIVE_OR_RETURN_TD,
    SAFETY,
    TURNOVER,
    FOURTH_DOWN_STOP,
    LONG_FOURTH_DOWN_CONVERSION,
    BIG_PLAY_30_PLUS,
    EXPLOSIVE_PLAY_20_TO_29,
    SACK,
    PASS_DEFENDED,
    LONG_FIELD_GOAL,
    STANDOUT_PERFORMANCE,
    PUNTS,
    PENALTIES,
}

/** One line of the cumulative action score breakdown, shown only once a game is revealed. */
@Serializable
data class ActionScoreLine(
    val signal: ActionSignal,
    val count: Int,
    val points: Double,
    val franchise: Int? = null,
)

/**
 * Unbounded cumulative score produced by the action scorer.
 *
 * Only [verdict] is safe to show in spoiler-free mode; every numeric field and breakdown line
 * describes how the game unfolded and must remain hidden until the user reveals the game.
 */
@Serializable
data class ActionScore(
    val value: Double,
    val verdict: ActionVerdict,
    val positivePoints: Double,
    val negativePoints: Double,
    val suspenseMultiplier: Double,
    val isBlowout: Boolean,
    val cappedByBlowout: Boolean,
    val positiveLines: List<ActionScoreLine> = emptyList(),
    val negativeLines: List<ActionScoreLine> = emptyList(),
    val missingSignals: List<ActionSignal> = emptyList(),
) {
    val netBeforeSuspense: Double get() = positivePoints - negativePoints

    val roundedValue: Int get() = if (value.isFinite()) value.roundToInt() else 0
}

/**
 * Shared ordering for games by action verdict priority, best first.
 *
 * Within a verdict tier, full-watch games (and all tiers when [revealAllScores] is true) sort by
 * descending score; otherwise tiers tie on score so numeric nuance never leaks among
 * `HIGHLIGHTS_ONLY` or `SKIP` games. Remaining ties break by [Game.kickoff].
 */
fun actionGameComparator(
    revealAllScores: Boolean = false,
    newestKickoffFirst: Boolean = true,
    scoreOf: (Game) -> ActionScore? = { it.actionScore },
): Comparator<Game> = Comparator { a, b ->
    val scoreA = scoreOf(a)
    val scoreB = scoreOf(b)
    val priorityCmp = (scoreA?.verdict?.priority ?: Int.MAX_VALUE)
        .compareTo(scoreB?.verdict?.priority ?: Int.MAX_VALUE)
    if (priorityCmp != 0) return@Comparator priorityCmp

    val valueA = scoreA?.takeIf { revealAllScores || it.verdict.isFullWatch }?.value
        ?: Double.NEGATIVE_INFINITY
    val valueB = scoreB?.takeIf { revealAllScores || it.verdict.isFullWatch }?.value
        ?: Double.NEGATIVE_INFINITY
    val valueCmp = valueB.compareTo(valueA)
    if (valueCmp != 0) return@Comparator valueCmp

    if (newestKickoffFirst) {
        b.kickoff.compareTo(a.kickoff)
    } else {
        a.kickoff.compareTo(b.kickoff)
    }
}
