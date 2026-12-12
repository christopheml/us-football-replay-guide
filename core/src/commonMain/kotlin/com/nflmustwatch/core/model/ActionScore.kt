package com.nflmustwatch.core.model

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/**
 * Spoiler-free verdict for the cumulative action scoring system.
 *
 * Ordered from highest to lowest watch priority so ordinals double as a natural sort rank.
 */
@Serializable
enum class ActionVerdict {
    /** 40-minute condensed game: score >= 85. */
    WATCH_THREE_STARS,

    /** 40-minute condensed game: 77 <= score < 85. */
    WATCH_TWO_STARS,

    /** 40-minute condensed game: 70 <= score < 77. */
    WATCH_ONE_STAR,

    /** 6-minute highlights only, shown without further detail when spoiler-free. */
    HIGHLIGHTS_ONLY,

    /** Skip the game. */
    SKIP,
    ;

    val isWatchable: Boolean get() = this != SKIP

    val isFullWatch: Boolean
        get() = this == WATCH_THREE_STARS || this == WATCH_TWO_STARS || this == WATCH_ONE_STAR
}

/** One line of the cumulative action score breakdown, shown only once a game is revealed. */
@Serializable
data class ActionScoreLine(val label: String, val count: Int, val points: Double)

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
    val netBeforeSuspense: Double,
    val suspenseMultiplier: Double,
    val isBlowout: Boolean,
    val cappedByBlowout: Boolean,
    val positiveLines: List<ActionScoreLine> = emptyList(),
    val negativeLines: List<ActionScoreLine> = emptyList(),
    val missingSignals: List<String> = emptyList(),
) {
    val roundedValue: Int get() = if (value.isFinite()) value.roundToInt() else 0
}
