package com.nflmustwatch.core.scoring

import com.nflmustwatch.core.model.ActionScore
import com.nflmustwatch.core.model.ActionScoreLine
import com.nflmustwatch.core.model.ActionVerdict
import com.nflmustwatch.core.model.GameInsights

/**
 * Tunable parameters for [ActionScoreCalculator].
 *
 * Positive actions follow diminishing-returns schedules (the last element acts as the floor for
 * further occurrences). Negative actions apply a linear penalty per unit beyond a per-team
 * franchise.
 */
data class ActionScoreConfig(
    val touchdowns: List<Double> = listOf(5.0, 5.0, 5.0, 5.0, 4.0, 3.0, 2.0, 1.0),
    val returnTouchdowns: List<Double> = listOf(4.0, 3.0, 2.0),
    val safeties: List<Double> = listOf(5.0, 4.0),
    val turnovers: List<Double> = listOf(3.5, 3.5, 3.0, 2.0, 1.5, 1.0),
    val turnoversOnDowns: List<Double> = listOf(2.5, 2.0, 1.5, 1.0),
    val longFourthDownConversions: List<Double> = listOf(3.0, 3.0, 2.0, 1.5),
    val bigPlays30Plus: List<Double> = listOf(3.0, 3.0, 2.5, 2.0, 1.5, 1.0),
    val explosivePlays20To29: List<Double> = listOf(1.5, 1.5, 1.5, 1.0, 1.0, 0.5),
    val sacks: List<Double> = listOf(2.0, 2.0, 2.0, 1.5, 1.5, 1.0, 0.5),
    val passesDefended: List<Double> = listOf(0.75, 0.75, 0.75, 0.5, 0.25),
    val longFieldGoals: List<Double> = listOf(2.5, 2.0, 1.5),
    val standoutPerformances: List<Double> = listOf(3.0, 2.5, 2.0, 1.5),
    val puntFranchisePerTeam: Int = 3,
    val excessPuntPenalty: Double = 2.5,
    val penaltyFranchisePerTeam: Int = 4,
    val excessPenaltyPenalty: Double = 1.5,
    val minSuspenseMultiplier: Double = 0.85,
    val maxSuspenseMultiplier: Double = 1.45,
    val condensedThreshold: Double = 70.0,
    val twoStarsThreshold: Double = 77.0,
    val threeStarsThreshold: Double = 85.0,
    val highlightsThreshold: Double = 50.0,
    val blowoutHighlightsPositiveFloor: Double = 75.0,
) {
    companion object {
        val Default = ActionScoreConfig()
    }
}

/**
 * Alternative, unbounded cumulative scoring engine designed around the 40-minute condensed vs
 * 6-minute highlights vs skip replay decision.
 *
 * Positive plays accumulate with diminishing returns; excess punts and accepted penalties beyond
 * per-team franchises subtract linearly so defensive plays (sacks, passes defended, turnovers)
 * naturally offset the punts they cause. Competitive suspense multiplies positive net scores, while
 * blowouts are capped at 6-minute highlights.
 */
class ActionScoreCalculator(private val config: ActionScoreConfig = ActionScoreConfig.Default) {

    fun score(insights: GameInsights): ActionScore {
        val positiveLines = mutableListOf<ActionScoreLine>()
        val negativeLines = mutableListOf<ActionScoreLine>()
        val missing = mutableListOf<String>()

        fun addPositive(label: String, count: Int?, schedule: List<Double>) {
            if (count == null) {
                missing += label
                return
            }
            val pts = diminishingSum(count, schedule)
            if (pts > 0.0) positiveLines += ActionScoreLine(label, count, pts)
        }

        addPositive("TD", insights.touchdowns, config.touchdowns)
        addPositive("TD déf/ret", insights.returnTouchdowns, config.returnTouchdowns)
        addPositive("Safety", insights.safeties, config.safeties)
        addPositive("Turnover", insights.turnovers, config.turnovers)
        addPositive("4th stop", insights.turnoversOnDowns, config.turnoversOnDowns)
        addPositive("4th >2y", insights.longFourthDownConversions, config.longFourthDownConversions)
        addPositive("30+ yds", insights.bigPlays, config.bigPlays30Plus)
        val mediumExplosive = if (insights.explosivePlays != null && insights.bigPlays != null) {
            (insights.explosivePlays - insights.bigPlays).coerceAtLeast(0)
        } else {
            null
        }
        addPositive("20-29 yds", mediumExplosive, config.explosivePlays20To29)
        addPositive("Sack", insights.sacks, config.sacks)
        addPositive("PD", insights.passesDefended, config.passesDefended)
        addPositive("FG 50+", insights.longFieldGoals, config.longFieldGoals)
        addPositive("Perf", insights.standoutPerformances.size, config.standoutPerformances)

        if (insights.teamPunts == null) {
            missing += "Punts"
        } else {
            val excessPunts = insights.teamPunts.sumOf {
                (it - config.puntFranchisePerTeam).coerceAtLeast(0)
            }
            if (excessPunts > 0) {
                negativeLines += ActionScoreLine(
                    label = "Punts >${config.puntFranchisePerTeam}/éq",
                    count = excessPunts,
                    points = excessPunts * config.excessPuntPenalty,
                )
            }
        }

        if (insights.teamPenalties == null) {
            missing += "Fautes"
        } else {
            val excessPenalties = insights.teamPenalties.sumOf {
                (it - config.penaltyFranchisePerTeam).coerceAtLeast(0)
            }
            if (excessPenalties > 0) {
                negativeLines += ActionScoreLine(
                    label = "Fautes >${config.penaltyFranchisePerTeam}/éq",
                    count = excessPenalties,
                    points = excessPenalties * config.excessPenaltyPenalty,
                )
            }
        }

        val positivePoints = positiveLines.sumOf { it.points }
        val negativePoints = negativeLines.sumOf { it.points }
        val netBeforeSuspense = positivePoints - negativePoints
        val suspenseMultiplier = suspenseMultiplier(insights)
        // Never multiply a negative net score: a close awful game should not become even more
        // negative for being close.
        val value = if (netBeforeSuspense > 0.0) {
            netBeforeSuspense * suspenseMultiplier
        } else {
            netBeforeSuspense
        }

        val blowout = isBlowout(insights)
        val rawVerdict = when {
            value >= config.threeStarsThreshold -> ActionVerdict.WATCH_THREE_STARS

            value >= config.twoStarsThreshold -> ActionVerdict.WATCH_TWO_STARS

            value >= config.condensedThreshold -> ActionVerdict.WATCH_ONE_STAR

            value >= config.highlightsThreshold -> ActionVerdict.HIGHLIGHTS_ONLY

            blowout && positivePoints >= config.blowoutHighlightsPositiveFloor ->
                ActionVerdict.HIGHLIGHTS_ONLY

            else -> ActionVerdict.SKIP
        }
        val cappedByBlowout = blowout && rawVerdict.isFullWatch
        val verdict = if (cappedByBlowout) ActionVerdict.HIGHLIGHTS_ONLY else rawVerdict

        return ActionScore(
            value = value,
            verdict = verdict,
            positivePoints = positivePoints,
            negativePoints = negativePoints,
            netBeforeSuspense = netBeforeSuspense,
            suspenseMultiplier = suspenseMultiplier,
            isBlowout = blowout,
            cappedByBlowout = cappedByBlowout,
            positiveLines = positiveLines,
            negativeLines = negativeLines,
            missingSignals = missing,
        )
    }

    private fun suspenseMultiplier(insights: GameInsights): Double {
        val ratio = WeightedAverage().apply {
            add(0.35, insights.competitiveQ4Fraction)
            add(0.20, 1.0 - ramp(insights.finalMargin, 1, 17))
            add(0.15, ramp(insights.leadChanges, 1, 6))
            add(0.10, ramp(insights.largestComeback, 7, 17))
            add(0.10, insights.decidedLate)
            add(0.10, insights.wentToOvertime)
        }.valueOrNull() ?: 0.0
        return config.minSuspenseMultiplier +
            (config.maxSuspenseMultiplier - config.minSuspenseMultiplier) * ratio
    }

    private fun isBlowout(insights: GameInsights): Boolean {
        val q4 = insights.competitiveQ4Fraction
        return if (q4 != null) {
            (insights.finalMargin >= 17 && q4 < 0.25) || (insights.finalMargin >= 10 && q4 < 0.10)
        } else {
            insights.finalMargin >= 17
        }
    }
}

internal fun diminishingSum(count: Int, schedule: List<Double>): Double {
    if (count <= 0 || schedule.isEmpty()) return 0.0
    var total = 0.0
    for (i in 0 until count) {
        total += schedule[i.coerceAtMost(schedule.lastIndex)]
    }
    return total
}
