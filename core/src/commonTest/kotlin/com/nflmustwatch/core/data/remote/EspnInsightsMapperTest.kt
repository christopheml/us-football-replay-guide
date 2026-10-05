package com.nflmustwatch.core.data.remote

import com.nflmustwatch.core.data.remote.dto.SummaryDto
import com.nflmustwatch.core.model.PerformanceCategory
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class EspnInsightsMapperTest {

    private val insights = assertNotNull(
        EspnInsightsMapper.toInsights(
            gameId = "401772510",
            summary = espnJson.decodeFromString(SummaryDto.serializer(), EspnFixtures.summary),
            game = null,
        ),
    )

    @Test
    fun `a summary whose broadcast market is an object still parses`() {
        // `/scoreboard` sends `market` as a string, `/summary` as an object. Before the flexible
        // reader this threw, and since ratings swallow their errors every game silently went unrated.
        val dto = espnJson.decodeFromString(SummaryDto.serializer(), EspnFixtures.summary)
        assertNotNull(dto.header?.competitions?.firstOrNull()?.broadcasts?.firstOrNull()?.market)
    }

    @Test
    fun `reads the final line from the header`() {
        assertEquals(41, insights.totalPoints)
        assertEquals(7, insights.finalMargin)
        assertTrue(!insights.wentToOvertime)
    }

    @Test
    fun `counts lead changes and ties from the scoring plays`() {
        assertEquals(3, insights.leadChanges)
        assertEquals(1, insights.timesTied)
    }

    @Test
    fun `measures the comeback of the winning team`() {
        // Seattle trailed 17-7 before winning, so ten points is the deficit it erased.
        assertEquals(10, insights.largestComeback)
    }

    @Test
    fun `detects a game decided inside the final two minutes`() {
        assertTrue(insights.decidedLate)
    }

    @Test
    fun `counts touchdowns return touchdowns and long touchdowns`() {
        assertEquals(5, insights.touchdowns)
        assertEquals(1, insights.returnTouchdowns)
        assertEquals(1, insights.longTouchdowns)
    }

    @Test
    fun `counts scrimmage big plays and ignores punts and kickoffs`() {
        assertEquals(2, insights.bigPlays)
        assertEquals(3, insights.explosivePlays)
    }

    @Test
    fun `sums sacks and turnovers across both box scores`() {
        assertEquals(6, insights.sacks)
        assertEquals(3, insights.turnovers)
    }

    @Test
    fun `derives the excitement index from win probability`() {
        val excitement = assertNotNull(insights.excitementIndex)
        assertTrue(abs(excitement - 0.92) < 0.001, "excitement index was $excitement")
        val swing = assertNotNull(insights.biggestSwing)
        assertTrue(abs(swing - 0.35) < 0.001, "biggest swing was $swing")
    }

    @Test
    fun `picks out standout individual performances`() {
        val names = insights.standoutPerformances.map { it.playerName }
        assertEquals(4, insights.standoutPerformances.size, "got $names")
        assertTrue("Sam Darnold" in names)
        assertTrue("Kenneth Walker III" in names)
        assertTrue("George Kittle" in names)
        assertTrue("Jauan Jennings" !in names)

        val passer = insights.standoutPerformances.first { it.playerName == "Sam Darnold" }
        assertEquals(PerformanceCategory.PASSING, passer.category)
        assertEquals("318 YDS · 3 TD · 128.6 RTG", passer.statLine)
        assertEquals(128.6, insights.bestPasserRating)
    }

    @Test
    fun `a pick-six counted in two stat tables is one performance`() {
        val warner = insights.standoutPerformances.single { it.playerName == "Fred Warner" }
        assertEquals("1 INT · 1 TD", warner.statLine)
    }

    @Test
    fun `reads the context of the game`() {
        assertTrue(insights.isConferenceGame)
        assertTrue(!insights.isPostseason)
    }
}
