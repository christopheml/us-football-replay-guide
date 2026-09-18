package com.nflmustwatch.core.scoring

import com.nflmustwatch.core.model.GameInsights
import com.nflmustwatch.core.model.HighlightKind
import com.nflmustwatch.core.model.InterestTier
import com.nflmustwatch.core.model.PerformanceCategory
import com.nflmustwatch.core.model.StandoutPerformance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class InterestScoreCalculatorTest {

    private val calculator = InterestScoreCalculator()

    /** Overtime thriller: close, back and forth, decided at the death. */
    private val thriller = GameInsights(
        gameId = "thriller",
        totalPoints = 61,
        finalMargin = 3,
        wentToOvertime = true,
        leadChanges = 6,
        timesTied = 4,
        largestComeback = 17,
        decidedLate = true,
        touchdowns = 8,
        returnTouchdowns = 1,
        longTouchdowns = 2,
        bigPlays = 9,
        turnovers = 4,
        sacks = 6,
        excitementIndex = 5.4,
        biggestSwing = 0.48,
        bestPasserRating = 132.0,
        standoutPerformances = listOf(
            StandoutPerformance("A. Quarterback", "KC", PerformanceCategory.PASSING, "341 YDS · 4 TD", 0.9),
            StandoutPerformance("B. Receiver", "BUF", PerformanceCategory.RECEIVING, "142 YDS · 2 TD", 0.8),
        ),
        isPostseason = true,
        isPrimetime = true,
        isConferenceGame = true,
        bothTeamsWinning = true,
    )

    /** Grim Sunday afternoon: nothing happened, and it was never close. */
    private val dud = GameInsights(
        gameId = "dud",
        totalPoints = 19,
        finalMargin = 25,
        leadChanges = 0,
        timesTied = 0,
        largestComeback = 0,
        touchdowns = 2,
        returnTouchdowns = 0,
        longTouchdowns = 0,
        bigPlays = 1,
        turnovers = 1,
        sacks = 2,
        excitementIndex = 0.6,
        biggestSwing = 0.05,
        bestPasserRating = 71.0,
    )

    /** Plenty of points, but one team led the whole way. */
    private val shootoutBlowout = dud.copy(
        gameId = "shootout",
        totalPoints = 66,
        finalMargin = 28,
        touchdowns = 9,
        longTouchdowns = 3,
        bigPlays = 8,
        excitementIndex = 1.1,
        biggestSwing = 0.12,
        bestPasserRating = 128.0,
    )

    @Test
    fun `rates an overtime thriller as must watch`() {
        val score = calculator.score(thriller)
        assertEquals(InterestTier.MUST_WATCH, score.tier)
        assertTrue(score.value >= 78, "expected a must-watch score, got ${score.value}")
    }

    @Test
    fun `rates a one sided low scoring game as skippable`() {
        val score = calculator.score(dud)
        assertEquals(InterestTier.SKIPPABLE, score.tier)
        assertTrue(score.value < 40, "expected a low score, got ${score.value}")
    }

    @Test
    fun `ranks drama above volume of points`() {
        val thrillerScore = calculator.score(thriller).value
        val blowoutScore = calculator.score(shootoutBlowout).value
        val dudScore = calculator.score(dud).value
        assertTrue(thrillerScore > blowoutScore, "$thrillerScore should beat $blowoutScore")
        assertTrue(blowoutScore > dudScore, "$blowoutScore should beat $dudScore")
    }

    @Test
    fun `always produces a score between 0 and 100`() {
        val extreme = thriller.copy(
            totalPoints = 200,
            leadChanges = 40,
            timesTied = 30,
            largestComeback = 60,
            touchdowns = 30,
            bigPlays = 50,
            sacks = 30,
            turnovers = 20,
            excitementIndex = 99.0,
            biggestSwing = 1.0,
            bestPasserRating = 158.3,
        )
        listOf(thriller, dud, shootoutBlowout, extreme).forEach {
            val value = calculator.score(it).value
            assertTrue(value in 0..100, "score out of range: $value")
        }
    }

    @Test
    fun `breakdown adds up to the overall score`() {
        val score = calculator.score(thriller)
        val weights = ScoreWeights.Default
        val earned = score.breakdown.sumOf { it.earned }
        val expected = (earned / weights.total * 100).toInt()
        assertTrue(
            kotlin.math.abs(score.value - expected) <= 1,
            "breakdown ${score.value} vs $expected",
        )
        assertEquals(weights.total, score.breakdown.sumOf { it.max })
    }

    @Test
    fun `missing play by play data does not sink the score`() {
        val complete = thriller.copy(standoutPerformances = emptyList())
        val partial = complete.copy(
            bigPlays = null,
            longTouchdowns = null,
            returnTouchdowns = null,
            sacks = null,
            turnovers = null,
            excitementIndex = null,
            biggestSwing = null,
        )
        val completeScore = calculator.score(complete).value
        val partialScore = calculator.score(partial).value
        assertTrue(
            partialScore >= completeScore - 20,
            "partial data dropped the score too far: $partialScore vs $completeScore",
        )
    }

    @Test
    fun `spoiler free highlights never name a player or a margin`() {
        val safe = calculator.score(thriller).highlights(spoilerFree = true)
        assertTrue(safe.isNotEmpty())
        assertTrue(safe.none { it.playerName != null })
        assertTrue(safe.none { it.kind == HighlightKind.STAR_PERFORMANCE })
        assertTrue(safe.none { it.kind == HighlightKind.BLOWOUT })
        assertTrue(safe.any { it.kind == HighlightKind.OVERTIME })
    }

    @Test
    fun `revealed highlights include the star performances`() {
        val all = calculator.score(thriller).highlights(spoilerFree = false)
        assertTrue(all.any { it.kind == HighlightKind.STAR_PERFORMANCE && it.playerName != null })
    }

    @Test
    fun `a blowout is flagged only once revealed`() {
        val score = calculator.score(shootoutBlowout)
        assertTrue(score.highlights(spoilerFree = false).any { it.kind == HighlightKind.BLOWOUT })
        assertTrue(score.highlights(spoilerFree = true).none { it.kind == HighlightKind.BLOWOUT })
    }
}
