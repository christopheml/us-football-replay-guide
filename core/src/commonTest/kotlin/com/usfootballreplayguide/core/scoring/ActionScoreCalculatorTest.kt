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

import com.usfootballreplayguide.core.model.ActionSignal
import com.usfootballreplayguide.core.model.ActionVerdict
import com.usfootballreplayguide.core.model.GameInsights
import com.usfootballreplayguide.core.model.PerformanceCategory
import com.usfootballreplayguide.core.model.StandoutPerformance
import com.usfootballreplayguide.core.text.Labels
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ActionScoreCalculatorTest {

    private val calculator = ActionScoreCalculator()

    @Test
    fun `diminishing returns follow the touchdown schedule`() {
        val schedule = ActionScoreConfig.Default.touchdowns
        assertEquals(0.0, diminishingSum(0, schedule))
        assertEquals(20.0, diminishingSum(4, schedule))
        assertEquals(24.0, diminishingSum(5, schedule))
        assertEquals(27.0, diminishingSum(6, schedule))
        assertEquals(29.0, diminishingSum(7, schedule))
        assertEquals(30.0, diminishingSum(8, schedule))
        assertEquals(32.0, diminishingSum(10, schedule))
    }

    @Test
    fun `applies punt and penalty franchises independently per team`() {
        val base = GameInsights(
            gameId = "franchises",
            totalPoints = 21,
            finalMargin = 7,
            touchdowns = 3,
            teamPunts = listOf(0, 7),
            teamPenalties = listOf(2, 8),
        )
        val score = calculator.score(base)
        // Team A: 0 excess punts, 0 excess penalties. Team B: 4 excess punts (4 * 2.5 = 10) and
        // 4 excess penalties (4 * 1.5 = 6).
        assertEquals(16.0, score.negativePoints)
    }

    @Test
    fun `defensive plays offset punts so a defensive battle beats an offensive slog`() {
        val slog = GameInsights(
            gameId = "slog",
            totalPoints = 16,
            finalMargin = 4,
            touchdowns = 1,
            returnTouchdowns = 0,
            safeties = 0,
            turnovers = 1,
            turnoversOnDowns = 0,
            longFourthDownConversions = 0,
            bigPlays = 0,
            explosivePlays = 1,
            sacks = 2,
            passesDefended = 4,
            longFieldGoals = 0,
            teamPunts = listOf(6, 6),
            teamPenalties = listOf(9, 9),
            competitiveQ4Fraction = 0.8,
        )
        val defensiveBattle = slog.copy(
            gameId = "defensive-battle",
            totalPoints = 29,
            finalMargin = 3,
            leadChanges = 4,
            largestComeback = 10,
            wentToOvertime = true,
            decidedLate = true,
            touchdowns = 3,
            returnTouchdowns = 1,
            turnovers = 4,
            turnoversOnDowns = 2,
            bigPlays = 2,
            explosivePlays = 6,
            sacks = 8,
            passesDefended = 12,
            longFieldGoals = 1,
            teamPunts = listOf(5, 5),
            teamPenalties = listOf(5, 5),
            standoutPerformances = listOf(
                StandoutPerformance("Edge", "BAL", PerformanceCategory.DEFENSE, "3 SACKS", 0.9),
            ),
        )

        val slogScore = calculator.score(slog)
        val battleScore = calculator.score(defensiveBattle)

        assertEquals(ActionVerdict.SKIP, slogScore.verdict)
        assertTrue(slogScore.netBeforeSuspense < 0.0)
        // A close awful game must never become more negative from the suspense multiplier.
        assertEquals(slogScore.netBeforeSuspense, slogScore.value)
        assertTrue(
            battleScore.verdict.isFullWatch,
            "expected full watch, got ${battleScore.verdict}",
        )
    }

    @Test
    fun `explosive blowout is capped at 6-minute highlights instead of 40-minute condensed`() {
        val blowout = GameInsights(
            gameId = "blowout",
            totalPoints = 58,
            finalMargin = 32,
            touchdowns = 9,
            returnTouchdowns = 1,
            safeties = 0,
            turnovers = 4,
            turnoversOnDowns = 2,
            longFourthDownConversions = 1,
            bigPlays = 5,
            explosivePlays = 10,
            sacks = 6,
            passesDefended = 8,
            longFieldGoals = 1,
            teamPunts = listOf(1, 4),
            teamPenalties = listOf(4, 6),
            competitiveQ4Fraction = 0.0,
            standoutPerformances = listOf(
                StandoutPerformance(
                    "QB",
                    "BUF",
                    PerformanceCategory.PASSING,
                    "340 YDS · 4 TD",
                    0.9,
                ),
                StandoutPerformance(
                    "WR",
                    "BUF",
                    PerformanceCategory.RECEIVING,
                    "140 YDS · 2 TD",
                    0.8,
                ),
            ),
        )

        val score = calculator.score(blowout)
        assertTrue(score.isBlowout)
        assertTrue(score.cappedByBlowout)
        assertEquals(ActionVerdict.HIGHLIGHTS_ONLY, score.verdict)
    }

    @Test
    fun `garbage time comeback still flags as blowout when Q4 was not competitive`() {
        val garbageTime = GameInsights(
            gameId = "garbage-time",
            totalPoints = 54,
            finalMargin = 10,
            touchdowns = 7,
            returnTouchdowns = 0,
            safeties = 0,
            turnovers = 2,
            turnoversOnDowns = 1,
            longFourthDownConversions = 1,
            bigPlays = 3,
            explosivePlays = 7,
            sacks = 4,
            passesDefended = 6,
            longFieldGoals = 1,
            teamPunts = listOf(3, 4),
            teamPenalties = listOf(4, 4),
            competitiveQ4Fraction = 0.05,
        )

        val score = calculator.score(garbageTime)
        assertTrue(score.isBlowout)
        assertEquals(ActionVerdict.HIGHLIGHTS_ONLY, score.verdict)
    }

    @Test
    fun `maps star bands cleanly and exposes spoiler-free French verdicts`() {
        fun verdictForValue(target: Double): ActionVerdict {
            val fixed = ActionScoreCalculator(
                ActionScoreConfig(
                    touchdowns = listOf(target),
                    minSuspenseMultiplier = 1.0,
                    maxSuspenseMultiplier = 1.0,
                ),
            )
            return fixed.score(
                GameInsights(
                    gameId = "band-$target",
                    totalPoints = 28,
                    finalMargin = 3,
                    touchdowns = 1,
                    competitiveQ4Fraction = 0.8,
                ),
            ).verdict
        }

        assertEquals(ActionVerdict.SKIP, verdictForValue(49.9))
        assertEquals(ActionVerdict.HIGHLIGHTS_ONLY, verdictForValue(50.0))
        assertEquals(ActionVerdict.HIGHLIGHTS_ONLY, verdictForValue(69.9))
        assertEquals(ActionVerdict.WATCH_ONE_STAR, verdictForValue(70.0))
        assertEquals(ActionVerdict.WATCH_ONE_STAR, verdictForValue(76.9))
        assertEquals(ActionVerdict.WATCH_TWO_STARS, verdictForValue(77.0))
        assertEquals(ActionVerdict.WATCH_TWO_STARS, verdictForValue(84.9))
        assertEquals(ActionVerdict.WATCH_THREE_STARS, verdictForValue(85.0))

        assertEquals("À voir ★", Labels.verdict(ActionVerdict.WATCH_ONE_STAR))
        assertEquals("À voir ★★", Labels.verdict(ActionVerdict.WATCH_TWO_STARS))
        assertEquals("À voir ★★★", Labels.verdict(ActionVerdict.WATCH_THREE_STARS))
        assertEquals("Highlights uniquement", Labels.verdict(ActionVerdict.HIGHLIGHTS_ONLY))
        assertEquals("À zapper", Labels.verdict(ActionVerdict.SKIP))
    }

    @Test
    fun `rewards safeties long field goals and long fourth down conversions`() {
        val base = GameInsights(
            gameId = "extras-base",
            totalPoints = 20,
            finalMargin = 4,
            touchdowns = 2,
            safeties = 0,
            longFieldGoals = 0,
            longFourthDownConversions = 0,
            turnoversOnDowns = 0,
            competitiveQ4Fraction = 0.0,
        )
        val enriched = base.copy(
            gameId = "extras-enriched",
            safeties = 1,
            longFieldGoals = 1,
            longFourthDownConversions = 1,
            turnoversOnDowns = 1,
        )

        val diff = calculator.score(enriched).positivePoints - calculator.score(base).positivePoints
        // 5.0 (safety) + 2.5 (50+ FG) + 3.0 (4th >2y) + 2.5 (4th stop) = 13.0
        assertTrue(abs(diff - 13.0) < 0.001, "expected +13.0, got $diff")
        assertFalse(calculator.score(enriched).isBlowout)
    }

    @Test
    fun `guards against NaN and non-finite inputs without crashing or producing NaN`() {
        val withNaN = GameInsights(
            gameId = "nan-game",
            totalPoints = 42,
            finalMargin = -3,
            touchdowns = 6,
            bigPlays = 4,
            explosivePlays = 8,
            sacks = 5,
            turnovers = 3,
            competitiveQ4Fraction = Double.NaN,
        )
        val score = calculator.score(withNaN)
        assertTrue(score.value.isFinite(), "score must stay finite, got ${score.value}")
        assertTrue(score.suspenseMultiplier.isFinite())
        assertFalse(score.isBlowout, "abs(-3) must not look like a blowout")
        assertEquals(0.0, ramp(Double.NaN, 0.0, 10.0))
        assertEquals(0.0, ramp(Double.POSITIVE_INFINITY, 0.0, 10.0))

        val avg = WeightedAverage().apply {
            add(0.5, Double.NaN)
            add(-1.0, 0.8)
            add(0.0, 0.8)
            add(0.5, 0.6)
        }
        assertEquals(0.6, avg.valueOrNull())
    }

    @Test
    fun `rejects invalid ActionScoreConfig parameters`() {
        assertFailsWith<IllegalArgumentException> {
            ActionScoreConfig(touchdowns = listOf(Double.NaN))
        }
        assertFailsWith<IllegalArgumentException> {
            ActionScoreConfig(minSuspenseMultiplier = 1.5, maxSuspenseMultiplier = 1.0)
        }
        assertFailsWith<IllegalArgumentException> {
            ActionScoreConfig(condensedThreshold = 80.0, twoStarsThreshold = 75.0)
        }
    }

    @Test
    fun `sloppy blowout does not outrank a closer game with identical action stats`() {
        val sloppyBlowout = GameInsights(
            gameId = "sloppy-blowout",
            totalPoints = 45,
            finalMargin = 24,
            touchdowns = 8,
            returnTouchdowns = 1,
            longFieldGoals = 1,
            bigPlays = 6,
            explosivePlays = 10,
            sacks = 6,
            turnovers = 5,
            teamPunts = listOf(8, 8),
            teamPenalties = listOf(10, 10),
            competitiveQ4Fraction = 0.0,
        )
        val sloppyClose = sloppyBlowout.copy(
            gameId = "sloppy-close",
            finalMargin = 3,
            competitiveQ4Fraction = 0.7,
        )
        val blowoutScore = calculator.score(sloppyBlowout)
        val closeScore = calculator.score(sloppyClose)

        assertTrue(
            blowoutScore.positivePoints >= ActionScoreConfig.Default.blowoutHighlightsPositiveFloor,
        )
        assertTrue(blowoutScore.netBeforeSuspense < ActionScoreConfig.Default.highlightsThreshold)
        assertEquals(ActionVerdict.SKIP, blowoutScore.verdict)
        assertTrue(blowoutScore.verdict.priority >= closeScore.verdict.priority)
    }

    @Test
    fun `isBlowout respects exact margin and competitive Q4 boundaries`() {
        fun blowoutFor(margin: Int, q4: Double?): Boolean = calculator.score(
            GameInsights(
                gameId = "b-$margin-$q4",
                totalPoints = 30,
                finalMargin = margin,
                touchdowns = 4,
                competitiveQ4Fraction = q4,
            ),
        ).isBlowout

        // Margin 16/17 with Q4 0.24/0.25 boundary.
        assertFalse(blowoutFor(16, 0.24))
        assertTrue(blowoutFor(17, 0.24))
        assertFalse(blowoutFor(17, 0.25))

        // Margin 9/10 with Q4 0.09/0.10 boundary.
        assertFalse(blowoutFor(9, 0.09))
        assertTrue(blowoutFor(10, 0.09))
        assertFalse(blowoutFor(10, 0.10))

        // Null Q4 falls back to margin >= 17.
        assertFalse(blowoutFor(16, null))
        assertTrue(blowoutFor(17, null))
    }

    @Test
    fun `records missing ActionSignals accurately and attaches franchises to penalty lines`() {
        val sparse = calculator.score(
            GameInsights(
                gameId = "sparse",
                totalPoints = 14,
                finalMargin = 7,
                touchdowns = 2,
                bigPlays = 1,
                explosivePlays = null,
            ),
        )
        assertTrue(ActionSignal.TOUCHDOWN !in sparse.missingSignals)
        assertTrue(ActionSignal.BIG_PLAY_30_PLUS !in sparse.missingSignals)
        assertTrue(ActionSignal.EXPLOSIVE_PLAY_20_TO_29 in sparse.missingSignals)
        assertTrue(ActionSignal.PUNTS in sparse.missingSignals)
        assertTrue(ActionSignal.PENALTIES in sparse.missingSignals)
        assertTrue(ActionSignal.SACK in sparse.missingSignals)

        val complete = calculator.score(
            GameInsights(
                gameId = "complete",
                totalPoints = 30,
                finalMargin = 3,
                touchdowns = 3,
                returnTouchdowns = 0,
                safeties = 0,
                turnovers = 2,
                turnoversOnDowns = 1,
                longFourthDownConversions = 0,
                bigPlays = 2,
                explosivePlays = 4,
                sacks = 4,
                passesDefended = 6,
                longFieldGoals = 1,
                teamPunts = listOf(5, 2),
                teamPenalties = listOf(6, 3),
            ),
        )
        assertEquals(emptyList(), complete.missingSignals)
        val puntLine = complete.negativeLines.single { it.signal == ActionSignal.PUNTS }
        assertEquals(2, puntLine.count)
        assertEquals(ActionScoreConfig.Default.puntFranchisePerTeam, puntLine.franchise)
        val penaltyLine = complete.negativeLines.single { it.signal == ActionSignal.PENALTIES }
        assertEquals(2, penaltyLine.count)
        assertEquals(ActionScoreConfig.Default.penaltyFranchisePerTeam, penaltyLine.franchise)
    }

    @Test
    fun `diminishingSum handles negative counts empty schedules and huge counts in O(schedule)`() {
        val schedule = listOf(5.0, 3.0, 1.0)
        assertEquals(0.0, diminishingSum(-5, schedule))
        assertEquals(0.0, diminishingSum(0, schedule))
        assertEquals(0.0, diminishingSum(10, emptyList()))
        // 5 + 3 + 1 + 999_997 * 1.0 = 1_000_006.0
        assertEquals(1_000_006.0, diminishingSum(1_000_000, schedule))
    }
}
