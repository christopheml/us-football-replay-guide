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

package com.usfootballreplayguide.core.scoring

import com.usfootballreplayguide.core.model.ActionScore
import com.usfootballreplayguide.core.model.ActionScoreLine
import com.usfootballreplayguide.core.model.ActionSignal
import com.usfootballreplayguide.core.model.ActionVerdict
import com.usfootballreplayguide.core.model.GameInsights
import kotlin.math.abs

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
        val missing = mutableListOf<ActionSignal>()

        fun addPositive(signal: ActionSignal, count: Int?, schedule: List<Double>) {
            if (count == null) {
                missing += signal
                return
            }
            val pts = diminishingSum(count, schedule)
            if (pts > 0.0) positiveLines += ActionScoreLine(signal, count, pts)
        }

        addPositive(ActionSignal.TOUCHDOWN, insights.touchdowns, config.touchdowns)
        addPositive(
            ActionSignal.DEFENSIVE_OR_RETURN_TD,
            insights.returnTouchdowns,
            config.returnTouchdowns,
        )
        addPositive(ActionSignal.SAFETY, insights.safeties, config.safeties)
        addPositive(ActionSignal.TURNOVER, insights.turnovers, config.turnovers)
        addPositive(
            ActionSignal.FOURTH_DOWN_STOP,
            insights.turnoversOnDowns,
            config.turnoversOnDowns,
        )
        addPositive(
            ActionSignal.LONG_FOURTH_DOWN_CONVERSION,
            insights.longFourthDownConversions,
            config.longFourthDownConversions,
        )
        addPositive(ActionSignal.BIG_PLAY_30_PLUS, insights.bigPlays, config.bigPlays30Plus)
        val mediumExplosive = if (insights.explosivePlays != null && insights.bigPlays != null) {
            (insights.explosivePlays - insights.bigPlays).coerceAtLeast(0)
        } else {
            null
        }
        addPositive(
            ActionSignal.EXPLOSIVE_PLAY_20_TO_29,
            mediumExplosive,
            config.explosivePlays20To29,
        )
        addPositive(ActionSignal.SACK, insights.sacks, config.sacks)
        addPositive(ActionSignal.PASS_DEFENDED, insights.passesDefended, config.passesDefended)
        addPositive(ActionSignal.LONG_FIELD_GOAL, insights.longFieldGoals, config.longFieldGoals)
        addPositive(
            ActionSignal.STANDOUT_PERFORMANCE,
            insights.standoutPerformances.size,
            config.standoutPerformances,
        )

        if (insights.teamPunts == null) {
            missing += ActionSignal.PUNTS
        } else {
            val excessPunts = insights.teamPunts.sumOf {
                (it - config.puntFranchisePerTeam).coerceAtLeast(0)
            }
            if (excessPunts > 0) {
                negativeLines += ActionScoreLine(
                    signal = ActionSignal.PUNTS,
                    count = excessPunts,
                    points = excessPunts * config.excessPuntPenalty,
                    franchise = config.puntFranchisePerTeam,
                )
            }
        }

        if (insights.teamPenalties == null) {
            missing += ActionSignal.PENALTIES
        } else {
            val excessPenalties = insights.teamPenalties.sumOf {
                (it - config.penaltyFranchisePerTeam).coerceAtLeast(0)
            }
            if (excessPenalties > 0) {
                negativeLines += ActionScoreLine(
                    signal = ActionSignal.PENALTIES,
                    count = excessPenalties,
                    points = excessPenalties * config.excessPenaltyPenalty,
                    franchise = config.penaltyFranchisePerTeam,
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

        val rawVerdict = when {
            value >= config.threeStarsThreshold -> ActionVerdict.WATCH_THREE_STARS
            value >= config.twoStarsThreshold -> ActionVerdict.WATCH_TWO_STARS
            value >= config.condensedThreshold -> ActionVerdict.WATCH_ONE_STAR
            value >= config.highlightsThreshold -> ActionVerdict.HIGHLIGHTS_ONLY
            else -> ActionVerdict.SKIP
        }
        val cappedByBlowout = rawVerdict.isFullWatch && isBlowout(insights)
        val verdict = if (cappedByBlowout) ActionVerdict.HIGHLIGHTS_ONLY else rawVerdict

        return ActionScore(
            value = value,
            verdict = verdict,
            positivePoints = positivePoints,
            negativePoints = negativePoints,
            suspenseMultiplier = suspenseMultiplier,
            cappedByBlowout = cappedByBlowout,
            positiveLines = positiveLines,
            negativeLines = negativeLines,
            missingSignals = missing,
        )
    }

    private fun suspenseMultiplier(insights: GameInsights): Double {
        val margin = abs(insights.finalMargin)
        // Without a Q4 win probability, the remaining weights are renormalised.
        val components = listOfNotNull(
            insights.competitiveQ4Fraction?.let { 0.35 to it.coerceIn(0.0, 1.0) },
            0.20 to 1.0 - ramp(margin, 1, 17),
            0.15 to ramp(insights.leadChanges, 1, 6),
            0.10 to ramp(insights.largestComeback, 7, 17),
            0.10 to if (insights.decidedLate) 1.0 else 0.0,
            0.10 to if (insights.wentToOvertime) 1.0 else 0.0,
        )
        val ratio = components.sumOf { (weight, value) -> weight * value } /
            components.sumOf { (weight, _) -> weight }
        return config.minSuspenseMultiplier +
            (config.maxSuspenseMultiplier - config.minSuspenseMultiplier) * ratio
    }

    internal fun isBlowout(insights: GameInsights): Boolean {
        val margin = abs(insights.finalMargin)
        val q4 = insights.competitiveQ4Fraction
        return if (q4 != null) {
            (margin >= 17 && q4 < 0.25) || (margin >= 10 && q4 < 0.10)
        } else {
            margin >= 17
        }
    }
}

/** Maps [value] onto 0.0..1.0, reaching 0 at or below [floor] and 1 at or above [ceiling]. */
internal fun ramp(value: Int, floor: Int, ceiling: Int): Double =
    ((value - floor).toDouble() / (ceiling - floor)).coerceIn(0.0, 1.0)

internal fun diminishingSum(count: Int, schedule: List<Double>): Double {
    if (count <= 0 || schedule.isEmpty()) return 0.0
    val head = minOf(count, schedule.size)
    var total = 0.0
    for (i in 0 until head) {
        total += schedule[i]
    }
    val tail = count - head
    if (tail > 0) {
        total += tail * schedule.last()
    }
    return total
}
