package com.usfootballreplayguide.core.data.remote

/**
 * Trimmed but structurally faithful copies of ESPN's payloads: same field names, same shapes,
 * including the quirks the mappers exist to absorb (scores as strings, timestamps without
 * seconds, `Sacks-Yards Lost` as `4-30`).
 */
internal object EspnFixtures {

    val scoreboard = """
    {
      "season": { "year": 2025, "type": 2 },
      "week": { "number": 3 },
      "events": [
        {
          "id": "401772510",
          "date": "2025-09-21T20:05Z",
          "name": "San Francisco 49ers at Seattle Seahawks",
          "shortName": "SF @ SEA",
          "season": { "year": 2025, "type": 2 },
          "week": { "number": 3 },
          "competitions": [
            {
              "date": "2025-09-21T20:05Z",
              "neutralSite": false,
              "conferenceCompetition": true,
              "venue": { "fullName": "Lumen Field" },
              "broadcasts": [ { "market": "national", "names": ["FOX"] } ],
              "status": {
                "displayClock": "0:00",
                "period": 4,
                "type": {
                  "name": "STATUS_FINAL",
                  "state": "post",
                  "completed": true,
                  "detail": "Final",
                  "shortDetail": "Final"
                }
              },
              "competitors": [
                {
                  "id": "26",
                  "homeAway": "home",
                  "winner": true,
                  "score": "24",
                  "team": {
                    "id": "26",
                    "abbreviation": "SEA",
                    "displayName": "Seattle Seahawks",
                    "shortDisplayName": "Seahawks",
                    "name": "Seahawks",
                    "location": "Seattle",
                    "color": "002244",
                    "alternateColor": "69be28",
                    "logo": "https://a.espncdn.com/i/teamlogos/nfl/500/sea.png"
                  },
                  "records": [ { "name": "overall", "type": "total", "summary": "2-1" } ]
                },
                {
                  "id": "25",
                  "homeAway": "away",
                  "winner": false,
                  "score": "17",
                  "team": {
                    "id": "25",
                    "abbreviation": "SF",
                    "displayName": "San Francisco 49ers",
                    "shortDisplayName": "49ers",
                    "name": "49ers",
                    "location": "San Francisco",
                    "color": "aa0000",
                    "alternateColor": "b3995d",
                    "logo": "https://a.espncdn.com/i/teamlogos/nfl/500/sf.png"
                  },
                  "records": [ { "name": "overall", "type": "total", "summary": "3-0" } ]
                }
              ]
            }
          ]
        },
        {
          "id": "401772511",
          "date": "2025-09-22T00:20:00Z",
          "shortName": "KC @ NYG",
          "season": { "year": 2025, "type": 2 },
          "week": { "number": 3 },
          "competitions": [
            {
              "date": "2025-09-22T00:20:00Z",
              "conferenceCompetition": false,
              "venue": { "fullName": "MetLife Stadium" },
              "broadcasts": [ { "market": "national", "names": ["NBC"] } ],
              "status": {
                "displayClock": "15:00",
                "period": 0,
                "type": {
                  "name": "STATUS_SCHEDULED",
                  "state": "pre",
                  "completed": false,
                  "shortDetail": "9/21 - 8:20 PM EDT"
                }
              },
              "competitors": [
                {
                  "id": "19",
                  "homeAway": "home",
                  "score": "",
                  "team": {
                    "id": "19",
                    "abbreviation": "NYG",
                    "displayName": "New York Giants",
                    "shortDisplayName": "Giants"
                  },
                  "records": [ { "name": "overall", "type": "total", "summary": "0-2" } ]
                },
                {
                  "id": "12",
                  "homeAway": "away",
                  "score": "",
                  "team": {
                    "id": "12",
                    "abbreviation": "KC",
                    "displayName": "Kansas City Chiefs",
                    "shortDisplayName": "Chiefs"
                  },
                  "records": [ { "name": "overall", "type": "total", "summary": "1-1" } ]
                }
              ]
            }
          ]
        }
      ]
    }
    """.trimIndent()

    val summary = """
    {
      "header": {
        "id": "401772510",
        "season": { "year": 2025, "type": 2 },
        "week": 3,
        "competitions": [
          {
            "date": "2025-09-21T20:05Z",
            "conferenceCompetition": true,
            "broadcasts": [ { "market": { "id": "1", "type": "National" }, "names": ["NBC"] } ],
            "status": { "period": 4, "type": { "name": "STATUS_FINAL", "state": "post", "completed": true } },
            "competitors": [
              { "id": "26", "homeAway": "home", "winner": true, "score": "24",
                "team": { "id": "26", "abbreviation": "SEA", "displayName": "Seattle Seahawks" } },
              { "id": "25", "homeAway": "away", "winner": false, "score": "17",
                "team": { "id": "25", "abbreviation": "SF", "displayName": "San Francisco 49ers" } }
            ]
          }
        ]
      },
      "scoringPlays": [
        { "type": { "text": "Field Goal Good", "abbreviation": "FG" }, "scoringType": { "name": "field-goal" },
          "text": "Jake Moody 41 Yd Field Goal", "awayScore": 3, "homeScore": 0,
          "period": { "number": 1 }, "clock": { "displayValue": "8:12", "value": 492.0 },
          "team": { "id": "25" } },
        { "type": { "text": "Rushing Touchdown", "abbreviation": "TD" }, "scoringType": { "name": "touchdown" },
          "text": "Kenneth Walker III 3 Yd Run (Jason Myers Kick)", "awayScore": 3, "homeScore": 7,
          "period": { "number": 1 }, "clock": { "displayValue": "2:04", "value": 124.0 },
          "team": { "id": "26" } },
        { "type": { "text": "Passing Touchdown", "abbreviation": "TD" }, "scoringType": { "name": "touchdown" },
          "text": "George Kittle 52 Yd pass from Brock Purdy (Jake Moody Kick)", "awayScore": 10, "homeScore": 7,
          "period": { "number": 2 }, "clock": { "displayValue": "10:41", "value": 641.0 },
          "team": { "id": "25" } },
        { "type": { "text": "Interception Return Touchdown", "abbreviation": "TD" }, "scoringType": { "name": "touchdown" },
          "text": "Fred Warner 28 Yd Interception Return (Jake Moody Kick)", "awayScore": 17, "homeScore": 7,
          "period": { "number": 2 }, "clock": { "displayValue": "0:58", "value": 58.0 },
          "team": { "id": "25" } },
        { "type": { "text": "Passing Touchdown", "abbreviation": "TD" }, "scoringType": { "name": "touchdown" },
          "text": "Jaxon Smith-Njigba 12 Yd pass from Sam Darnold (Jason Myers Kick)", "awayScore": 17, "homeScore": 14,
          "period": { "number": 3 }, "clock": { "displayValue": "5:22", "value": 322.0 },
          "team": { "id": "26" } },
        { "type": { "text": "Field Goal Good", "abbreviation": "FG" }, "scoringType": { "name": "field-goal" },
          "text": "Jason Myers 36 Yd Field Goal", "awayScore": 17, "homeScore": 17,
          "period": { "number": 4 }, "clock": { "displayValue": "9:03", "value": 543.0 },
          "team": { "id": "26" } },
        { "type": { "text": "Rushing Touchdown", "abbreviation": "TD" }, "scoringType": { "name": "touchdown" },
          "text": "Zach Charbonnet 1 Yd Run (Jason Myers Kick)", "awayScore": 17, "homeScore": 24,
          "period": { "number": 4 }, "clock": { "displayValue": "1:30", "value": 90.0 },
          "team": { "id": "26" } }
      ],
      "winprobability": [
        { "homeWinPercentage": 0.50, "tiePercentage": 0.0, "secondsLeft": 3600 },
        { "homeWinPercentage": 0.62, "tiePercentage": 0.0, "secondsLeft": 3000 },
        { "homeWinPercentage": 0.35, "tiePercentage": 0.0, "secondsLeft": 2400 },
        { "homeWinPercentage": 0.40, "tiePercentage": 0.0, "secondsLeft": 1800 },
        { "homeWinPercentage": 0.75, "tiePercentage": 0.0, "secondsLeft": 600 },
        { "homeWinPercentage": 0.88, "tiePercentage": 0.0, "secondsLeft": 90 }
      ],
      "drives": {
        "previous": [
          {
            "plays": [
              { "type": { "text": "Pass Reception" }, "text": "Sam Darnold pass complete to Jaxon Smith-Njigba for 45 yards",
                "statYardage": 45, "scoringPlay": false, "period": { "number": 2 }, "clock": { "displayValue": "7:12" } },
              { "type": { "text": "Punt" }, "text": "Michael Dickson punts 55 yards", "statYardage": 55,
                "scoringPlay": false, "period": { "number": 2 }, "clock": { "displayValue": "5:02" } }
            ]
          },
          {
            "plays": [
              { "type": { "text": "Rush" }, "text": "Kenneth Walker III rush for 32 yards", "statYardage": 32,
                "scoringPlay": false, "period": { "number": 3 }, "clock": { "displayValue": "11:40" } },
              { "type": { "text": "Rush" }, "text": "Kenneth Walker III rush for 24 yards", "statYardage": 24,
                "scoringPlay": false, "period": { "number": 3 }, "clock": { "displayValue": "11:02" } },
              { "type": { "text": "Kickoff" }, "text": "kickoff returned 34 yards", "statYardage": 34,
                "scoringPlay": false, "period": { "number": 3 }, "clock": { "displayValue": "14:55" } },
              { "type": { "text": "Pass Incompletion" }, "text": "Sam Darnold pass incomplete", "statYardage": 0,
                "scoringPlay": false, "period": { "number": 3 }, "clock": { "displayValue": "9:58" } }
            ]
          }
        ]
      },
      "boxscore": {
        "teams": [
          {
            "team": { "id": "26", "abbreviation": "SEA" },
            "statistics": [
              { "name": "totalYards", "label": "Total Yards", "displayValue": "388" },
              { "name": "turnovers", "label": "Turnovers", "displayValue": "1" },
              { "name": "sacksYardsLost", "label": "Sacks-Yards Lost", "displayValue": "4-30" }
            ]
          },
          {
            "team": { "id": "25", "abbreviation": "SF" },
            "statistics": [
              { "name": "totalYards", "label": "Total Yards", "displayValue": "341" },
              { "name": "turnovers", "label": "Turnovers", "displayValue": "2" },
              { "name": "sacksYardsLost", "label": "Sacks-Yards Lost", "displayValue": "2-14" }
            ]
          }
        ],
        "players": [
          {
            "team": { "id": "26", "abbreviation": "SEA" },
            "statistics": [
              {
                "name": "passing",
                "labels": ["C/ATT", "YDS", "AVG", "TD", "INT", "SACKS", "QBR", "RTG"],
                "athletes": [
                  { "athlete": { "id": "1", "displayName": "Sam Darnold", "shortName": "S. Darnold" },
                    "stats": ["24/33", "318", "9.6", "3", "0", "2", "78.4", "128.6"] }
                ]
              },
              {
                "name": "rushing",
                "labels": ["CAR", "YDS", "AVG", "TD", "LONG"],
                "athletes": [
                  { "athlete": { "id": "2", "displayName": "Kenneth Walker III" },
                    "stats": ["18", "104", "5.8", "1", "32"] }
                ]
              }
            ]
          },
          {
            "team": { "id": "25", "abbreviation": "SF" },
            "statistics": [
              {
                "name": "passing",
                "labels": ["C/ATT", "YDS", "AVG", "TD", "INT", "SACKS", "QBR", "RTG"],
                "athletes": [
                  { "athlete": { "id": "3", "displayName": "Brock Purdy" },
                    "stats": ["19/30", "245", "8.2", "1", "1", "4", "55.1", "88.3"] }
                ]
              },
              {
                "name": "receiving",
                "labels": ["REC", "YDS", "AVG", "TD", "LONG"],
                "athletes": [
                  { "athlete": { "id": "4", "displayName": "George Kittle" },
                    "stats": ["7", "112", "16.0", "1", "52"] },
                  { "athlete": { "id": "5", "displayName": "Jauan Jennings" },
                    "stats": ["3", "28", "9.3", "0", "14"] }
                ]
              },
              {
                "name": "defensive",
                "labels": ["TOT", "SOLO", "SACKS", "TFL", "PD", "QB HTS", "TD"],
                "athletes": [
                  { "athlete": { "id": "6", "displayName": "Fred Warner" },
                    "stats": ["9", "6", "0", "1", "2", "0", "1"] }
                ]
              },
              {
                "name": "interceptions",
                "labels": ["INT", "YDS", "TD"],
                "athletes": [
                  { "athlete": { "id": "6", "displayName": "Fred Warner" },
                    "stats": ["1", "28", "1"] }
                ]
              }
            ]
          }
        ]
      }
    }
    """.trimIndent()
}
