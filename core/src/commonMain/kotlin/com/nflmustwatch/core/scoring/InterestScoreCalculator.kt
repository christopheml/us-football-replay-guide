package com.nflmustwatch.core.scoring

import com.nflmustwatch.core.model.CriterionScore
import com.nflmustwatch.core.model.GameInsights
import com.nflmustwatch.core.model.Highlight
import com.nflmustwatch.core.model.HighlightKind
import com.nflmustwatch.core.model.InterestCriterion
import com.nflmustwatch.core.model.InterestScore
import com.nflmustwatch.core.model.InterestTier
import kotlin.math.roundToInt

/**
 * Turns the objective facts of a finished game into a 0-100 "worth watching" score.
 *
 * Every criterion is normalised to 0..1 before being weighted, and each family combines several
 * signals so that missing data degrades the score gracefully instead of breaking it.
 */
class InterestScoreCalculator(
    private val weights: ScoreWeights = ScoreWeights.Default,
) {

    fun score(insights: GameInsights): InterestScore {
        val breakdown = listOfNotNull(
            criterion(InterestCriterion.DRAMA, drama(insights)),
            criterion(InterestCriterion.SCORING, scoring(insights)),
            criterion(InterestCriterion.BIG_PLAYS, bigPlays(insights)),
            criterion(InterestCriterion.DEFENSE, defense(insights)),
            criterion(InterestCriterion.STAR_POWER, starPower(insights)),
            criterion(InterestCriterion.STAKES, stakes(insights)),
        )
        // A criterion ESPN gave us nothing for is left out of the total instead of scored zero,
        // so a game whose play-by-play was never published is not ranked below a genuinely dull
        // one. The score is then a percentage of the weight that could actually be judged.
        val available = breakdown.sumOf { it.max }
        val raw = breakdown.sumOf { it.earned }
        val value =
            if (available <= 0.0) 0 else (raw / available * 100.0).roundToInt().coerceIn(0, 100)
        val judged = breakdown.mapTo(mutableSetOf()) { it.criterion }
        return InterestScore(
            value = value,
            tier = InterestTier.of(value),
            breakdown = breakdown,
            highlights = highlights(insights),
            missingCriteria = InterestCriterion.entries.filterNot { it in judged },
        )
    }

    private fun criterion(criterion: InterestCriterion, ratio: Double?): CriterionScore? {
        if (ratio == null) return null
        val max = weights[criterion]
        return CriterionScore(criterion, earned = ratio.coerceIn(0.0, 1.0) * max, max = max)
    }

    /** Closeness, momentum swings and how late the game stayed undecided. */
    private fun drama(insights: GameInsights): Double? = WeightedAverage().apply {
        add(0.30, insights.excitementIndex?.let { ramp(it, 1.2, 6.0) })
        add(0.24, 1.0 - ramp(insights.finalMargin, 1, 21))
        add(0.16, ramp(insights.leadChanges, 1, 7))
        add(0.10, ramp(insights.timesTied, 1, 5))
        add(0.10, ramp(insights.largestComeback, 7, 21))
        add(0.06, insights.wentToOvertime)
        add(0.04, insights.decidedLate)
        add(0.10, insights.biggestSwing?.let { ramp(it, 0.15, 0.55) })
    }.valueOrNull()

    /** Points and touchdowns: a 45-10 game is loud but not close, so this is only part of it. */
    private fun scoring(insights: GameInsights): Double? = WeightedAverage().apply {
        add(0.55, ramp(insights.totalPoints, 28, 68))
        add(0.45, insights.touchdowns?.let { ramp(it, 3, 9) })
    }.valueOrNull()

    private fun bigPlays(insights: GameInsights): Double? = WeightedAverage().apply {
        add(0.40, insights.bigPlays?.let { ramp(it, 2, 10) })
        add(0.35, insights.longTouchdowns?.let { ramp(it, 0, 4) })
        add(0.25, insights.returnTouchdowns?.let { ramp(it, 0, 2) })
    }.valueOrNull()

    private fun defense(insights: GameInsights): Double? = WeightedAverage().apply {
        add(0.50, insights.sacks?.let { ramp(it, 2, 9) })
        add(0.50, insights.turnovers?.let { ramp(it, 1, 5) })
    }.valueOrNull()

    private fun starPower(insights: GameInsights): Double? = WeightedAverage().apply {
        add(0.45, insights.bestPasserRating?.let { ramp(it, 95.0, 145.0) })
        add(0.35, ramp(insights.standoutPerformances.size, 0, 4))
        add(0.20, insights.standoutPerformances.maxOfOrNull { it.rating })
    }.valueOrNull()

    /** What the game was worth beyond the entertainment: round, slot, quality of the teams. */
    private fun stakes(insights: GameInsights): Double? = WeightedAverage().apply {
        add(0.45, if (insights.isPostseason) 1.0 else if (insights.isConferenceGame) 0.35 else 0.0)
        add(0.30, insights.isPrimetime)
        add(0.25, insights.bothTeamsWinning)
    }.valueOrNull()

    /**
     * True when the game was still in the balance late. The individual signals behind this each
     * describe the ending, so only this unnumbered summary is shown before the reveal.
     */
    private fun GameInsights.hasSuspense(): Boolean =
        wentToOvertime ||
            finalMargin in 1..4 ||
            decidedLate ||
            (biggestSwing ?: 0.0) >= 0.35

    /** The reasons shown to the user once the game is revealed. */
    private fun highlights(insights: GameInsights): List<Highlight> = buildList {
        if (insights.hasSuspense()) add(Highlight(HighlightKind.SUSPENSE))
        if (insights.wentToOvertime) add(Highlight(HighlightKind.OVERTIME))
        if (insights.leadChanges >= 3) {
            add(Highlight(HighlightKind.LEAD_CHANGES, amount = insights.leadChanges))
        }
        if (insights.finalMargin in 1..4 && !insights.wentToOvertime) {
            add(Highlight(HighlightKind.CLOSE_FINISH, amount = insights.finalMargin))
        }
        if (insights.decidedLate) add(Highlight(HighlightKind.DECIDED_LATE))
        if (insights.largestComeback >= 14) {
            add(Highlight(HighlightKind.COMEBACK, amount = insights.largestComeback))
        }
        if (insights.totalPoints >= 55) {
            add(Highlight(HighlightKind.SHOOTOUT, amount = insights.totalPoints))
        }
        insights.bigPlays?.takeIf { it >= 6 }?.let { add(Highlight(HighlightKind.BIG_PLAYS, amount = it)) }
        insights.returnTouchdowns?.takeIf { it >= 1 }
            ?.let { add(Highlight(HighlightKind.RETURN_TOUCHDOWN, amount = it)) }
        insights.turnovers?.takeIf { it >= 4 }
            ?.let { add(Highlight(HighlightKind.TURNOVER_FEST, amount = it)) }
        insights.sacks?.takeIf { it >= 7 }?.let { add(Highlight(HighlightKind.SACK_FEST, amount = it)) }
        insights.biggestSwing?.let { swing ->
            if (swing >= 0.35) {
                add(Highlight(HighlightKind.NAIL_BITER_WIN_PROBABILITY, amount = (swing * 100).roundToInt()))
            }
        }
        if (insights.isPostseason) add(Highlight(HighlightKind.PLAYOFF_GAME))
        else if (insights.isPrimetime) add(Highlight(HighlightKind.PRIMETIME))

        insights.standoutPerformances
            .sortedByDescending { it.rating }
            // A player can stand out in several stat groups; name him once, by his best line.
            .distinctBy { it.playerName to it.teamAbbreviation }
            .take(2)
            .forEach { performance ->
                add(
                    Highlight(
                        kind = HighlightKind.STAR_PERFORMANCE,
                        playerName = performance.playerName,
                        teamAbbreviation = performance.teamAbbreviation,
                        statLine = performance.statLine,
                    ),
                )
            }
        if (insights.finalMargin >= 24) {
            add(Highlight(HighlightKind.BLOWOUT, amount = insights.finalMargin))
        }
    }
}
