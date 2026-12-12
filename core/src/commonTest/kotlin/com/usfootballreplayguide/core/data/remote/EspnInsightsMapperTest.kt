package com.usfootballreplayguide.core.data.remote

import com.usfootballreplayguide.core.data.remote.dto.SummaryDto
import com.usfootballreplayguide.core.model.Game
import com.usfootballreplayguide.core.model.GameResult
import com.usfootballreplayguide.core.model.GameState
import com.usfootballreplayguide.core.model.GameStatus
import com.usfootballreplayguide.core.model.PerformanceCategory
import com.usfootballreplayguide.core.model.SeasonPhase
import com.usfootballreplayguide.core.model.SeasonWeek
import com.usfootballreplayguide.core.model.Team
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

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

    @Test
    fun `extracts penalties punts passes defended fourth downs long fgs and safeties`() {
        val payload = """
        {
          "header": {
            "id": "999",
            "competitions": [{
              "status": { "period": 4, "type": { "state": "post", "completed": true } },
              "competitors": [
                { "id": "1", "homeAway": "home", "score": "19" },
                { "id": "2", "homeAway": "away", "score": "13" }
              ]
            }]
          },
          "scoringPlays": [
            { "type": { "text": "Field Goal Good", "abbreviation": "FG" },
              "scoringType": { "name": "field-goal" },
              "text": "Kicker 54 Yd Field Goal", "homeScore": 3, "awayScore": 0,
              "period": { "number": 1 }, "clock": { "displayValue": "5:00" } },
            { "type": { "text": "Safety", "abbreviation": "SF" },
              "scoringType": { "name": "safety" },
              "text": "QB sacked in end zone for a Safety", "homeScore": 5, "awayScore": 0,
              "period": { "number": 2 }, "clock": { "displayValue": "2:00" } }
          ],
          "winprobability": [
            { "homeWinPercentage": 0.50, "playId": "p1" },
            { "homeWinPercentage": 0.60, "playId": "p2" },
            { "homeWinPercentage": 0.70, "playId": "p3" },
            { "homeWinPercentage": 0.75, "playId": "p4" },
            { "homeWinPercentage": 0.85, "playId": "p5" },
            { "homeWinPercentage": 0.96, "playId": "p6" }
          ],
          "drives": {
            "previous": [{
              "plays": [
                { "id": "p1", "period": { "number": 1 }, "type": { "text": "Rush" }, "statYardage": 5,
                  "start": { "down": 1, "distance": 10, "team": { "id": "1" } },
                  "end": { "down": 2, "distance": 5, "team": { "id": "1" } } },
                { "id": "p2", "period": { "number": 2 }, "type": { "text": "Pass Reception" }, "statYardage": 9,
                  "start": { "down": 4, "distance": 6, "team": { "id": "1" } },
                  "end": { "down": 1, "distance": 10, "team": { "id": "1" } } },
                { "id": "p3", "period": { "number": 3 }, "type": { "text": "Rush" }, "statYardage": 2,
                  "start": { "down": 4, "distance": 1, "team": { "id": "1" } },
                  "end": { "down": 1, "distance": 10, "team": { "id": "1" } } },
                { "id": "p4", "period": { "number": 4 }, "type": { "text": "Punt" }, "statYardage": 45,
                  "start": { "down": 4, "distance": 8, "team": { "id": "2" } },
                  "end": { "down": 1, "distance": 10, "team": { "id": "1" } } },
                { "id": "p5", "period": { "number": 4 }, "type": { "text": "Pass Incompletion" }, "statYardage": 0,
                  "start": { "down": 4, "distance": 5, "team": { "id": "2" } },
                  "end": { "down": 1, "distance": 10, "team": { "id": "1" } } },
                { "id": "p6", "period": { "number": 4 }, "type": { "text": "Rush" }, "statYardage": 1,
                  "start": { "down": 1, "distance": 10, "team": { "id": "1" } },
                  "end": { "down": 2, "distance": 9, "team": { "id": "1" } } }
              ]
            }]
          },
          "boxscore": {
            "teams": [
              { "statistics": [
                { "name": "totalPenaltiesYards", "displayValue": "7-55" },
                { "name": "fourthDownEff", "displayValue": "2-3" }
              ] },
              { "statistics": [
                { "name": "totalPenaltiesYards", "displayValue": "5-40" },
                { "name": "fourthDownEff", "displayValue": "0-2" }
              ] }
            ],
            "players": [
              { "statistics": [
                { "name": "punting", "labels": ["NO", "YDS"], "athletes": [{ "stats": ["4", "180"] }] },
                { "name": "defensive", "labels": ["TOT", "PD"], "athletes": [{ "stats": ["5", "3"] }] }
              ] },
              { "statistics": [
                { "name": "punting", "labels": ["NO", "YDS"], "athletes": [{ "stats": ["6", "260"] }] },
                { "name": "defensive", "labels": ["TOT", "PD"], "athletes": [{ "stats": ["4", "2"] }] }
              ] }
            ]
          }
        }
        """.trimIndent()

        val parsed = assertNotNull(
            EspnInsightsMapper.toInsights(
                gameId = "999",
                summary = espnJson.decodeFromString(SummaryDto.serializer(), payload),
                game = null,
            ),
        )

        assertEquals(listOf(7, 5), parsed.teamPenalties)
        assertEquals(listOf(4, 6), parsed.teamPunts)
        assertEquals(5, parsed.passesDefended)
        assertEquals(3, parsed.turnoversOnDowns)
        // Only p2 (4th & 6 converted by team 1) counts; p3 is 4th & 1, p4 is a punt, p5 failed.
        assertEquals(1, parsed.longFourthDownConversions)
        assertEquals(1, parsed.longFieldGoals)
        assertEquals(1, parsed.safeties)
        // Q4 plays are p4 (0.75), p5 (0.85), p6 (0.96) -> 2/3 competitive.
        val q4 = assertNotNull(parsed.competitiveQ4Fraction)
        assertTrue(abs(q4 - (2.0 / 3.0)) < 0.001, "expected 2/3, got $q4")
        // Absent team stat keys must stay null instead of defaulting to 0.
        assertNull(parsed.turnovers)
        assertNull(parsed.sacks)
    }

    @Test
    fun `detects walk-off decidedLate after a tie even without a lead change`() {
        val payload = """
        {
          "header": {
            "id": "walkoff",
            "competitions": [{
              "status": { "period": 4, "type": { "state": "post", "completed": true } },
              "competitors": [
                { "id": "1", "homeAway": "home", "score": "24" },
                { "id": "2", "homeAway": "away", "score": "21" }
              ]
            }]
          },
          "scoringPlays": [
            { "type": { "text": "Passing Touchdown", "abbreviation": "TD" },
              "homeScore": 21, "awayScore": 14,
              "period": { "number": 3 }, "clock": { "displayValue": "4:00", "value": 240.0 } },
            { "type": { "text": "Rushing Touchdown", "abbreviation": "TD" },
              "homeScore": 21, "awayScore": 21,
              "period": { "number": 4 }, "clock": { "displayValue": "3:15", "value": 195.0 } },
            { "type": { "text": "Field Goal Good", "abbreviation": "FG" },
              "text": "Kicker 44 Yd Field Goal",
              "homeScore": 24, "awayScore": 21,
              "period": { "number": 4 }, "clock": { "displayValue": "0:03", "value": 3.0 } }
          ]
        }
        """.trimIndent()

        val parsed = assertNotNull(
            EspnInsightsMapper.toInsights(
                gameId = "walkoff",
                summary = espnJson.decodeFromString(SummaryDto.serializer(), payload),
                game = null,
            ),
        )
        assertEquals(0, parsed.leadChanges)
        assertEquals(1, parsed.timesTied)
        assertTrue(parsed.decidedLate, "a tied walk-off must count as decidedLate")
    }

    @Test
    fun `treats 0-0 tie scoring stats as zero rather than missing`() {
        val payload = """
        {
          "header": {
            "id": "nil-nil",
            "competitions": [{
              "status": { "period": 5, "type": { "state": "post", "completed": true } },
              "competitors": [
                { "id": "1", "homeAway": "home", "score": "0" },
                { "id": "2", "homeAway": "away", "score": "0" }
              ]
            }]
          },
          "scoringPlays": []
        }
        """.trimIndent()

        val parsed = assertNotNull(
            EspnInsightsMapper.toInsights(
                gameId = "nil-nil",
                summary = espnJson.decodeFromString(SummaryDto.serializer(), payload),
                game = null,
            ),
        )
        assertEquals(0, parsed.touchdowns)
        assertEquals(0, parsed.returnTouchdowns)
        assertEquals(0, parsed.longTouchdowns)
        assertEquals(0, parsed.longFieldGoals)
        assertEquals(0, parsed.safeties)
    }

    @Test
    fun `merges drives current and filters defensive fourth downs and blocked fg returns`() {
        val payload = """
        {
          "header": {
            "id": "edges",
            "competitions": [{
              "status": { "period": 4, "type": { "state": "post", "completed": true } },
              "competitors": [
                { "id": "1", "homeAway": "home", "score": "14" },
                { "id": "2", "homeAway": "away", "score": "7" }
              ]
            }]
          },
          "scoringPlays": [
            { "type": { "text": "Blocked Field Goal Return", "abbreviation": "TD" },
              "scoringType": { "name": "touchdown" },
              "text": "Defender 65 Yd Return of Blocked Field Goal",
              "homeScore": 7, "awayScore": 0,
              "period": { "number": 2 }, "clock": { "displayValue": "5:00" } },
            { "type": { "text": "Missed Field Goal Return" },
              "text": "Returner 105 Yd Missed Field Goal Return",
              "homeScore": 14, "awayScore": 0,
              "period": { "number": 3 }, "clock": { "displayValue": "1:00" } }
          ],
          "drives": {
            "previous": [{
              "plays": [
                { "id": "dup1", "period": { "number": 4 }, "type": { "text": "Pass Reception" },
                  "statYardage": 35,
                  "start": { "down": 4, "distance": 5, "team": { "id": "1" } },
                  "end": { "down": 1, "distance": 10, "team": { "id": "2" } } },
                { "id": "pick6", "period": { "number": 4 },
                  "type": { "text": "Interception Return Touchdown" },
                  "scoringPlay": true, "statYardage": 40,
                  "start": { "down": 4, "distance": 7, "team": { "id": "1" } },
                  "end": { "down": 1, "distance": 10, "team": { "id": "2" } } }
              ]
            }],
            "current": {
              "plays": [
                { "id": "dup1", "period": { "number": 4 }, "type": { "text": "Pass Reception" },
                  "statYardage": 35,
                  "start": { "down": 4, "distance": 5, "team": { "id": "1" } },
                  "end": { "down": 1, "distance": 10, "team": { "id": "2" } } },
                { "id": "cur1", "period": { "number": 4 }, "type": { "text": "Rush" },
                  "statYardage": 38,
                  "start": { "down": 4, "distance": 4, "team": { "id": "1" } },
                  "end": { "down": 1, "distance": 10, "team": { "id": "1" } } }
              ]
            }
          }
        }
        """.trimIndent()

        val parsed = assertNotNull(
            EspnInsightsMapper.toInsights(
                gameId = "edges",
                summary = espnJson.decodeFromString(SummaryDto.serializer(), payload),
                game = null,
            ),
        )
        // dup1 (35), pick6 (40), cur1 (38) — dup1 counted once, cur1 included from drives.current.
        assertEquals(3, parsed.bigPlays)
        // Only cur1 is a real offensive 4th-down conversion; dup1 changed possession, pick6 is a defensive TD.
        assertEquals(1, parsed.longFourthDownConversions)
        // Blocked and missed field goal returns must not be counted as 50+ yard made field goals.
        assertEquals(0, parsed.longFieldGoals)
        assertFalse(parsed.decidedLate)
    }

    @Test
    fun `uses non-null game context for fallbacks and bothTeamsWinning`() {
        val emptyHeaderPayload = """{"scoringPlays":[]}"""
        val summary = espnJson.decodeFromString(SummaryDto.serializer(), emptyHeaderPayload)

        val winningGame = Game(
            id = "ctx-1",
            week = SeasonWeek(2025, SeasonPhase.POSTSEASON, 3),
            kickoff = Instant.parse("2026-01-25T20:00:00Z"),
            home = Team("1", "KC", "Chiefs", "Chiefs", record = "14-3"),
            away = Team("2", "BUF", "Bills", "Bills", record = "13-4"),
            status = GameStatus(state = GameState.FINAL, period = 5, wentToOvertime = true),
            isPrimetime = true,
            isConferenceGame = true,
            result = GameResult(homeScore = 30, awayScore = 27, winnerTeamId = "1"),
        )

        val parsed = assertNotNull(
            EspnInsightsMapper.toInsights(gameId = "ctx-1", summary = summary, game = winningGame),
        )
        assertEquals(57, parsed.totalPoints)
        assertEquals(3, parsed.finalMargin)
        assertTrue(parsed.wentToOvertime)
        assertTrue(parsed.decidedLate)
        assertTrue(parsed.isPostseason)
        assertTrue(parsed.isPrimetime)
        assertTrue(parsed.isConferenceGame)
        assertTrue(parsed.bothTeamsWinning)

        val nonWinningGame = winningGame.copy(
            away = winningGame.away.copy(record = "8-9"),
        )
        val parsedNonWinning = assertNotNull(
            EspnInsightsMapper.toInsights("ctx-1", summary, nonWinningGame),
        )
        assertFalse(parsedNonWinning.bothTeamsWinning)
    }

    @Test
    fun `box score parser applies passing filters defensive standouts and multi-punter sums`() {
        val payload = """
        {
          "header": {
            "id": "box",
            "competitions": [{
              "status": { "period": 4, "type": { "state": "post", "completed": true } },
              "competitors": [
                { "id": "1", "homeAway": "home", "score": "27" },
                { "id": "2", "homeAway": "away", "score": "20" }
              ]
            }]
          },
          "boxscore": {
            "players": [
              {
                "team": { "abbreviation": "KC" },
                "statistics": [
                  {
                    "name": "passing",
                    "labels": ["C/ATT", "YDS", "TD", "INT", "RTG"],
                    "athletes": [
                      { "athlete": { "id": "1", "displayName": "Trick Passer" }, "stats": ["2/2", "45", "1", "0", "158.3"] },
                      { "athlete": { "id": "2", "displayName": "Reckless QB" }, "stats": ["28/45", "365", "3", "3", "84.0"] },
                      { "athlete": { "id": "3", "displayName": "Efficient QB" }, "stats": ["16/20", "210", "2", "0", "126.5"] }
                    ]
                  },
                  {
                    "name": "defensive",
                    "labels": ["TOT", "SACKS", "TD", "PD"],
                    "athletes": [
                      { "athlete": { "id": "4", "displayName": "Edge Rusher" }, "stats": ["6", "2.5", "0", "1"] },
                      { "athlete": { "id": "5", "displayName": "Quiet LB" }, "stats": ["7", "1.0", "0", "0"] }
                    ]
                  },
                  {
                    "name": "interceptions",
                    "labels": ["INT", "TD"],
                    "athletes": [
                      { "athlete": { "id": "6", "displayName": "Ballhawk CB" }, "stats": ["2", "0"] },
                      { "athlete": { "id": "7", "displayName": "Single Pick" }, "stats": ["1", "0"] }
                    ]
                  },
                  {
                    "name": "punting",
                    "labels": ["NO", "YDS"],
                    "athletes": [
                      { "athlete": { "id": "8", "displayName": "Punter One" }, "stats": ["3", "140"] },
                      { "athlete": { "id": "9", "displayName": "Backup Punter" }, "stats": ["2", "85"] }
                    ]
                  }
                ]
              },
              {
                "team": { "abbreviation": "BUF" },
                "statistics": [
                  {
                    "name": "punting",
                    "labels": ["NO", "YDS"],
                    "athletes": [
                      { "athlete": { "id": "10", "displayName": "Away Punter" }, "stats": ["4", "190"] }
                    ]
                  }
                ]
              }
            ]
          }
        }
        """.trimIndent()

        val parsed = assertNotNull(
            EspnInsightsMapper.toInsights(
                gameId = "box",
                summary = espnJson.decodeFromString(SummaryDto.serializer(), payload),
                game = null,
            ),
        )

        // Trick Passer (<15 attempts) must not skew bestPasserRating or standout list.
        assertEquals(126.5, parsed.bestPasserRating)
        val names = parsed.standoutPerformances.map { it.playerName }.toSet()
        assertTrue("Efficient QB" in names)
        assertTrue("Edge Rusher" in names)
        assertTrue("Ballhawk CB" in names)
        assertFalse("Trick Passer" in names, "< 15 attempts must not qualify via rating")
        assertFalse("Reckless QB" in names, ">= 3 INT must disqualify passing standout")
        assertFalse("Quiet LB" in names)
        assertFalse("Single Pick" in names)

        // Multi-punter sum on KC: 3 + 2 = 5, BUF = 4.
        assertEquals(listOf(5, 4), parsed.teamPunts)
    }

    @Test
    fun `competitiveQ4Fraction falls back to secondsLeft and tail 25 percent`() {
        val secondsLeftPayload = """
        {
          "header": {
            "id": "sec",
            "competitions": [{
              "status": { "period": 4, "type": { "state": "post", "completed": true } },
              "competitors": [
                { "id": "1", "homeAway": "home", "score": "21" },
                { "id": "2", "homeAway": "away", "score": "17" }
              ]
            }]
          },
          "winprobability": [
            { "homeWinPercentage": 0.50, "secondsLeft": 3000 },
            { "homeWinPercentage": 0.60, "secondsLeft": 2000 },
            { "homeWinPercentage": 0.70, "secondsLeft": 900 },
            { "homeWinPercentage": 0.85, "secondsLeft": 400 },
            { "homeWinPercentage": 0.95, "secondsLeft": 10 }
          ]
        }
        """.trimIndent()
        val parsedSec = assertNotNull(
            EspnInsightsMapper.toInsights(
                "sec",
                espnJson.decodeFromString(SummaryDto.serializer(), secondsLeftPayload),
                null,
            ),
        )
        // secondsLeft in 0..900 -> 0.70, 0.85, 0.95 -> 2/3 competitive.
        val q4Sec = assertNotNull(parsedSec.competitiveQ4Fraction)
        assertTrue(abs(q4Sec - (2.0 / 3.0)) < 0.001, "expected 2/3, got $q4Sec")

        val tailPayload = """
        {
          "header": {
            "id": "tail",
            "competitions": [{
              "status": { "period": 4, "type": { "state": "post", "completed": true } },
              "competitors": [
                { "id": "1", "homeAway": "home", "score": "21" },
                { "id": "2", "homeAway": "away", "score": "17" }
              ]
            }]
          },
          "winprobability": [
            { "homeWinPercentage": 0.50 },
            { "homeWinPercentage": 0.50 },
            { "homeWinPercentage": 0.50 },
            { "homeWinPercentage": 0.50 },
            { "homeWinPercentage": 0.50 },
            { "homeWinPercentage": 0.50 },
            { "homeWinPercentage": 0.80 },
            { "homeWinPercentage": 0.95 }
          ]
        }
        """.trimIndent()
        val parsedTail = assertNotNull(
            EspnInsightsMapper.toInsights(
                "tail",
                espnJson.decodeFromString(SummaryDto.serializer(), tailPayload),
                null,
            ),
        )
        // 8 samples -> tail 25% = last 2 samples (0.80, 0.95) -> 1/2 competitive.
        val q4Tail = assertNotNull(parsedTail.competitiveQ4Fraction)
        assertTrue(abs(q4Tail - 0.5) < 0.001, "expected 0.5, got $q4Tail")
    }
}
