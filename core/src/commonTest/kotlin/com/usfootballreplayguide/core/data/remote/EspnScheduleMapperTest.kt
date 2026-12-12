package com.usfootballreplayguide.core.data.remote

import com.usfootballreplayguide.core.data.remote.dto.LogoDto
import com.usfootballreplayguide.core.data.remote.dto.ScoreboardDto
import com.usfootballreplayguide.core.data.remote.dto.TeamDto
import com.usfootballreplayguide.core.model.GameState
import com.usfootballreplayguide.core.model.SeasonPhase
import com.usfootballreplayguide.core.model.SeasonWeek
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class EspnScheduleMapperTest {

    private val games = EspnScheduleMapper.toGames(
        espnJson.decodeFromString(ScoreboardDto.serializer(), EspnFixtures.scoreboard),
    )

    @Test
    fun `maps every event of the scoreboard`() {
        assertEquals(2, games.size)
        assertEquals(listOf("SF @ SEA", "KC @ NYG"), games.map { it.matchup })
    }

    @Test
    fun `reads teams venue and broadcast`() {
        val game = games.first()
        assertEquals("SEA", game.home.abbreviation)
        assertEquals("San Francisco 49ers", game.away.displayName)
        assertEquals("002244", game.home.primaryColor)
        assertEquals("Lumen Field", game.venue)
        assertEquals("FOX", game.broadcast)
        assertEquals("2-1", game.home.record)
        assertEquals(3, game.away.wins)
        assertEquals(0, game.away.losses)
    }

    @Test
    fun `accepts timestamps without seconds`() {
        assertEquals(Instant.parse("2025-09-21T20:05:00Z"), games.first().kickoff)
        assertEquals(Instant.parse("2025-09-22T00:20:00Z"), games[1].kickoff)
    }

    @Test
    fun `identifies the week`() {
        assertEquals(2025, games.first().week.year)
        assertEquals(SeasonPhase.REGULAR, games.first().week.phase)
        assertEquals(3, games.first().week.number)
    }

    @Test
    fun `keeps the result of finished games and nothing for upcoming ones`() {
        val finished = games.first()
        assertEquals(GameState.FINAL, finished.status.state)
        val result = assertNotNull(finished.result)
        assertEquals(24, result.homeScore)
        assertEquals(17, result.awayScore)
        assertEquals("26", result.winnerTeamId)

        val upcoming = games[1]
        assertEquals(GameState.SCHEDULED, upcoming.status.state)
        assertNull(upcoming.result)
    }

    @Test
    fun `flags prime time kickoffs from eastern time`() {
        // 20:05 UTC is 16:05 in New York: a late Sunday afternoon game, not prime time.
        assertTrue(!games.first().isPrimetime)
        // 00:20 UTC the next day is 20:20 in New York: Sunday Night Football.
        assertTrue(games[1].isPrimetime)
    }

    @Test
    fun `marks conference games`() {
        assertTrue(games.first().isConferenceGame)
        assertTrue(!games[1].isConferenceGame)
    }

    @Test
    fun `maps team logo urls including dark variants from logos list`() {
        val game = games.first()
        assertEquals("https://a.espncdn.com/i/teamlogos/nfl/500/sea.png", game.home.logoUrl)
        assertNull(game.home.darkLogoUrl)
        assertNull(games[1].home.logoUrl)

        val withLogoList = with(EspnScheduleMapper) {
            TeamDto(
                id = "13",
                abbreviation = "LV",
                displayName = "Las Vegas Raiders",
                logos = listOf(
                    LogoDto(
                        href = "https://a.espncdn.com/i/teamlogos/nfl/500-dark/lv.png",
                        rel = listOf("full", "dark"),
                    ),
                    LogoDto(
                        href = "https://a.espncdn.com/i/teamlogos/nfl/500/lv.png",
                        rel = listOf("full", "default"),
                    ),
                ),
            ).toTeam()
        }
        assertEquals("https://a.espncdn.com/i/teamlogos/nfl/500/lv.png", withLogoList.logoUrl)
        assertEquals(
            "https://a.espncdn.com/i/teamlogos/nfl/500-dark/lv.png",
            withLogoList.darkLogoUrl,
        )

        val withBlankLogo = with(EspnScheduleMapper) {
            TeamDto(id = "1", abbreviation = "ATL", logo = "   ").toTeam()
        }
        assertNull(withBlankLogo.logoUrl)
    }

    @Test
    fun `handles JsonNull ids and zero-default season or week fields via fallbackWeek`() {
        val payload = """
        {
          "season": { "year": 0, "type": 4 },
          "week": { "number": 0 },
          "events": [
            {
              "id": null,
              "date": "2025-09-21T20:05Z",
              "competitions": [{
                "competitors": [
                  { "id": "1", "homeAway": "home", "team": { "id": "1", "abbreviation": "SEA" } },
                  { "id": "2", "homeAway": "away", "team": { "id": "2", "abbreviation": "SF" } }
                ]
              }]
            },
            {
              "id": 401999,
              "date": "2025-09-21T20:05Z",
              "season": { "year": 0, "type": 4 },
              "week": { "number": 0 },
              "competitions": [{
                "competitors": [
                  { "id": "1", "homeAway": "home", "score": null, "team": { "id": "1", "abbreviation": "SEA" } },
                  { "id": "2", "homeAway": "away", "score": null, "team": { "id": "2", "abbreviation": "SF" } }
                ]
              }]
            }
          ]
        }
        """.trimIndent()

        val fallback = SeasonWeek(2025, SeasonPhase.POSTSEASON, 5)
        val parsed = EspnScheduleMapper.toGames(
            scoreboard = espnJson.decodeFromString(ScoreboardDto.serializer(), payload),
            fallbackWeek = fallback,
        )

        assertEquals(1, parsed.size, "events with null/blank ids must be dropped")
        assertEquals("401999", parsed.single().id)
        assertEquals(fallback, parsed.single().week)
    }
}
