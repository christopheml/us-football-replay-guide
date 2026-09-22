package com.nflmustwatch.core.scoring

import com.nflmustwatch.core.model.InterestCriterion

/**
 * Weight of each criterion family, in points out of 100. Exposed as data so the weights can be
 * tuned (or, later, personalised per user) without touching the engine.
 */
data class ScoreWeights(
    val drama: Double = 22.0,
    val scoring: Double = 20.0,
    val bigPlays: Double = 20.0,
    val defense: Double = 14.0,
    val starPower: Double = 14.0,
    val stakes: Double = 10.0,
) {
    val total: Double get() = drama + scoring + bigPlays + defense + starPower + stakes

    operator fun get(criterion: InterestCriterion): Double = when (criterion) {
        InterestCriterion.DRAMA -> drama
        InterestCriterion.SCORING -> scoring
        InterestCriterion.BIG_PLAYS -> bigPlays
        InterestCriterion.DEFENSE -> defense
        InterestCriterion.STAR_POWER -> starPower
        InterestCriterion.STAKES -> stakes
    }

    companion object {
        val Default = ScoreWeights()
    }
}
