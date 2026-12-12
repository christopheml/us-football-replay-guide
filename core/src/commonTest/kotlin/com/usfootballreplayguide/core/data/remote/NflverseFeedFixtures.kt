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

package com.usfootballreplayguide.core.data.remote

internal object NflverseFeedFixtures {

    val indexJson: String = """
    {
      "schemaVersion": 1,
      "generatedAt": "2025-09-22T05:00:00Z",
      "season": 2025,
      "currentWeek": {
        "year": 2025,
        "phase": "REGULAR",
        "number": 3
      },
      "weeks": [
        { "year": 2025, "phase": "REGULAR", "number": 3, "path": "2025/REG-3.json" }
      ]
    }
    """.trimIndent()

    val week3Json: String = """
    {
      "schemaVersion": 1,
      "generatedAt": "2025-09-22T05:00:00Z",
      "week": { "year": 2025, "phase": "REGULAR", "number": 3 },
      "games": [
        {
          "game": {
            "id": "2025_03_SF_SEA",
            "week": { "year": 2025, "phase": "REGULAR", "number": 3 },
            "kickoff": "2025-09-21T20:05:00Z",
            "home": {
              "id": "SEA",
              "abbreviation": "SEA",
              "displayName": "Seattle Seahawks",
              "shortName": "Seahawks",
              "logoUrl": "https://a.espncdn.com/i/teamlogos/nfl/500/sea.png",
              "primaryColor": "002244",
              "secondaryColor": "69BE28",
              "record": "2-1"
            },
            "away": {
              "id": "SF",
              "abbreviation": "SF",
              "displayName": "San Francisco 49ers",
              "shortName": "49ers",
              "logoUrl": "https://a.espncdn.com/i/teamlogos/nfl/500/sf.png",
              "primaryColor": "AA0000",
              "secondaryColor": "B3995D",
              "record": "1-2"
            },
            "status": {
              "state": "FINAL",
              "period": 4,
              "wentToOvertime": false
            },
            "venue": "Lumen Field",
            "isPrimetime": false,
            "isConferenceGame": true,
            "result": {
              "homeScore": 24,
              "awayScore": 21,
              "winnerTeamId": "SEA"
            }
          },
          "insights": {
            "gameId": "2025_03_SF_SEA",
            "totalPoints": 45,
            "finalMargin": 3,
            "wentToOvertime": false,
            "leadChanges": 4,
            "timesTied": 2,
            "largestComeback": 10,
            "decidedLate": true,
            "touchdowns": 5,
            "returnTouchdowns": 1,
            "longTouchdowns": 1,
            "bigPlays": 3,
            "explosivePlays": 7,
            "turnovers": 2,
            "sacks": 5,
            "excitementIndex": 2.45,
            "biggestSwing": 0.34,
            "bestPasserRating": 118.4,
            "standoutPerformances": [
              {
                "playerName": "Geno Smith",
                "teamAbbreviation": "SEA",
                "category": "PASSING",
                "statLine": "312 YDS · 3 TD · 118.4 RTG",
                "rating": 0.72
              }
            ],
            "isPostseason": false,
            "isPrimetime": false,
            "isConferenceGame": true,
            "bothTeamsWinning": false,
            "teamPenalties": [5, 4],
            "teamPunts": [3, 4],
            "passesDefended": 8,
            "turnoversOnDowns": 1,
            "longFourthDownConversions": 1,
            "longFieldGoals": 1,
            "safeties": 0,
            "competitiveQ4Fraction": 0.85
          }
        },
        {
          "game": {
            "id": "2025_03_KC_BUF",
            "week": { "year": 2025, "phase": "REGULAR", "number": 3 },
            "kickoff": "2025-09-22T00:20:00Z",
            "home": {
              "id": "BUF",
              "abbreviation": "BUF",
              "displayName": "Buffalo Bills",
              "shortName": "Bills",
              "primaryColor": "00338D",
              "secondaryColor": "C60C30",
              "record": "2-0"
            },
            "away": {
              "id": "KC",
              "abbreviation": "KC",
              "displayName": "Kansas City Chiefs",
              "shortName": "Chiefs",
              "primaryColor": "E31837",
              "secondaryColor": "FFB612",
              "record": "2-0"
            },
            "status": {
              "state": "SCHEDULED",
              "period": 0,
              "wentToOvertime": false
            },
            "venue": "Highmark Stadium",
            "isPrimetime": true,
            "isConferenceGame": true
          }
        }
      ]
    }
    """.trimIndent()

    val week3FinalWithoutInsightsJson: String = """
    {
      "schemaVersion": 1,
      "generatedAt": "2025-09-22T01:00:00Z",
      "week": { "year": 2025, "phase": "REGULAR", "number": 3 },
      "games": [
        {
          "game": {
            "id": "2025_03_SF_SEA",
            "week": { "year": 2025, "phase": "REGULAR", "number": 3 },
            "kickoff": "2025-09-21T20:05:00Z",
            "home": {
              "id": "SEA",
              "abbreviation": "SEA",
              "displayName": "Seattle Seahawks",
              "shortName": "Seahawks"
            },
            "away": {
              "id": "SF",
              "abbreviation": "SF",
              "displayName": "San Francisco 49ers",
              "shortName": "49ers"
            },
            "status": { "state": "FINAL", "period": 4, "wentToOvertime": false },
            "result": { "homeScore": 24, "awayScore": 21, "winnerTeamId": "SEA" }
          }
        }
      ]
    }
    """.trimIndent()
}
