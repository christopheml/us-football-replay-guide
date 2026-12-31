# Copyright (C) 2026 Christophe Michel
# SPDX-License-Identifier: GPL-3.0-or-later
#
# This file is part of US Football Replay Guide.
#
# US Football Replay Guide is free software: you can redistribute it and/or modify
# it under the terms of the GNU General Public License as published by
# the Free Software Foundation, either version 3 of the License, or
# (at your option) any later version.
#
# US Football Replay Guide is distributed in the hope that it will be useful,
# but WITHOUT ANY WARRANTY; without even the implied warranty of
# MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
# GNU General Public License for more details.
#
# You should have received a copy of the GNU General Public License
# along with US Football Replay Guide. If not, see <https://www.gnu.org/licenses/>.

"""Unit tests for the nflverse static JSON feed generator."""

from __future__ import annotations

from datetime import datetime, timezone
import json
from pathlib import Path
import tempfile
import unittest

from data_pipeline.extract import (
    build_season_feed,
    current_nfl_season,
    estimate_week,
    extract_game_insights,
    passer_rating,
)
from data_pipeline.generate import write_site

TEAMS = [
    {
        "team_abbr": "SEA",
        "team_name": "Seattle Seahawks",
        "team_nick": "Seahawks",
        "team_conf": "NFC",
        "team_color": "#002244",
        "team_color2": "#69BE28",
        "team_logo_espn": "https://a.espncdn.com/i/teamlogos/nfl/500/sea.png",
    },
    {
        "team_abbr": "SF",
        "team_name": "San Francisco 49ers",
        "team_nick": "49ers",
        "team_conf": "NFC",
        "team_color": "#AA0000",
        "team_color2": "#B3995D",
        "team_logo_espn": "https://a.espncdn.com/i/teamlogos/nfl/500/sf.png",
    },
    {
        "team_abbr": "KC",
        "team_name": "Kansas City Chiefs",
        "team_nick": "Chiefs",
        "team_conf": "AFC",
        "team_color": "#E31837",
        "team_color2": "#FFB612",
        "team_logo_espn": "https://a.espncdn.com/i/teamlogos/nfl/500/kc.png",
    },
    {
        "team_abbr": "LA",
        "team_name": "Los Angeles Rams",
        "team_nick": "Rams",
        "team_conf": "NFC",
        "team_color": "#003594",
        "team_color2": "#FFD100",
        "team_logo_espn": "https://a.espncdn.com/i/teamlogos/nfl/500/lar.png",
    },
]


class ExtractTests(unittest.TestCase):
    def test_current_nfl_season_and_estimate_week(self) -> None:
        self.assertEqual(2025, current_nfl_season(datetime(2026, 2, 10, 12, 0, tzinfo=timezone.utc)))
        self.assertEqual(2026, current_nfl_season(datetime(2026, 9, 10, 12, 0, tzinfo=timezone.utc)))
        self.assertEqual(
            {"year": 2025, "phase": "POSTSEASON", "number": 5},
            estimate_week(datetime(2026, 5, 1, 12, 0, tzinfo=timezone.utc)),
        )
        self.assertEqual(
            {"year": 2025, "phase": "REGULAR", "number": 1},
            estimate_week(datetime(2025, 8, 15, 12, 0, tzinfo=timezone.utc)),
        )

    def test_relocated_franchise_rows_never_override_current_teams(self) -> None:
        teams = [
            {"team_abbr": "LV", "team_name": "Las Vegas Raiders", "team_nick": "Raiders"},
            {"team_abbr": "OAK", "team_name": "Oakland Raiders", "team_nick": "Raiders"},
            {"team_abbr": "LAC", "team_name": "Los Angeles Chargers", "team_nick": "Chargers"},
            {"team_abbr": "SD", "team_name": "San Diego Chargers", "team_nick": "Chargers"},
            {"team_abbr": "STL", "team_name": "St. Louis Rams", "team_nick": "Rams"},
            {"team_abbr": "LA", "team_name": "Los Angeles Rams", "team_nick": "Rams"},
            # Only the legacy abbreviation is listed: it still fills the gap.
            {"team_abbr": "WSH", "team_name": "Washington Commanders", "team_nick": "Commanders"},
        ]
        schedules = [
            {
                "game_id": f"2025_01_{away}_{home}",
                "season": 2025,
                "game_type": "REG",
                "week": 1,
                "gameday": "2025-09-07",
                "gametime": "13:00",
                "away_team": away,
                "home_team": home,
            }
            for away, home in (("LV", "LAC"), ("LA", "WAS"))
        ]
        _, week_files = build_season_feed(
            season=2025,
            schedule_rows=schedules,
            team_rows=teams,
            now_utc=datetime(2025, 9, 1, tzinfo=timezone.utc),
        )
        names = {
            team["abbreviation"]: team["displayName"]
            for entry in week_files["2025/REG-1.json"]["games"]
            for team in (entry["game"]["home"], entry["game"]["away"])
        }
        self.assertEqual(
            {
                "LV": "Las Vegas Raiders",
                "LAC": "Los Angeles Chargers",
                "LA": "Los Angeles Rams",
                "WAS": "Washington Commanders",
            },
            names,
        )

    def test_passer_rating_matches_nfl_formula(self) -> None:
        # Perfect passer rating: 158.3
        self.assertEqual(158.3, passer_rating(20, 20, 300, 4, 0))
        self.assertIsNone(passer_rating(0, 0, 0, 0, 0))

    def test_extract_game_insights_all_signals_and_swings(self) -> None:
        pbp = [
            # Q1: SF TD (6-0) + XP (7-0), 45-yd pass TD (big play + explosive + long TD)
            {
                "game_id": "2025_03_SF_SEA",
                "play_id": 10,
                "qtr": 1,
                "quarter_seconds_remaining": 600,
                "posteam": "SF",
                "defteam": "SEA",
                "play_type": "pass",
                "yards_gained": 45,
                "touchdown": 1,
                "td_team": "SF",
                "total_home_score": 0,
                "total_away_score": 6,
                "home_wp": 0.42,
            },
            {
                "game_id": "2025_03_SF_SEA",
                "play_id": 11,
                "qtr": 1,
                "quarter_seconds_remaining": 600,
                "posteam": "SF",
                "defteam": "SEA",
                "play_type": "extra_point",
                "extra_point_attempt": 1,
                "total_home_score": 0,
                "total_away_score": 7,
                "home_wp": 0.40,
            },
            # Q2: SEA punt + accepted penalty + sack + pass defended (2 players) + 25-yd run (explosive)
            {
                "game_id": "2025_03_SF_SEA",
                "play_id": 20,
                "qtr": 2,
                "quarter_seconds_remaining": 500,
                "posteam": "SEA",
                "defteam": "SF",
                "play_type": "run",
                "yards_gained": 25,
                "total_home_score": 0,
                "total_away_score": 7,
                "home_wp": 0.45,
            },
            {
                "game_id": "2025_03_SF_SEA",
                "play_id": 21,
                "qtr": 2,
                "quarter_seconds_remaining": 460,
                "posteam": "SEA",
                "defteam": "SF",
                "play_type": "pass",
                "yards_gained": -7,
                "sack": 1,
                "total_home_score": 0,
                "total_away_score": 7,
                "home_wp": 0.38,
            },
            {
                "game_id": "2025_03_SF_SEA",
                "play_id": 22,
                "qtr": 2,
                "quarter_seconds_remaining": 420,
                "posteam": "SEA",
                "defteam": "SF",
                "play_type": "pass",
                "yards_gained": 0,
                "pass_defense_1_player_id": "00-1",
                "pass_defense_2_player_id": "00-2",
                "total_home_score": 0,
                "total_away_score": 7,
                "home_wp": 0.35,
            },
            {
                "game_id": "2025_03_SF_SEA",
                "play_id": 23,
                "qtr": 2,
                "quarter_seconds_remaining": 380,
                "posteam": "SEA",
                "defteam": "SF",
                "play_type": "punt",
                "punt_attempt": 1,
                "penalty": 1,
                "penalty_team": "SF",
                "total_home_score": 0,
                "total_away_score": 7,
                "home_wp": 0.34,
            },
            # Q3: SEA pick-six (return TD, 6-7 -> XP 7-7 -> tie!)
            {
                "game_id": "2025_03_SF_SEA",
                "play_id": 30,
                "qtr": 3,
                "quarter_seconds_remaining": 300,
                "posteam": "SF",
                "defteam": "SEA",
                "play_type": "pass",
                "yards_gained": 0,
                "return_yards": 52,
                "interception": 1,
                "touchdown": 1,
                "return_touchdown": 1,
                "td_team": "SEA",
                "total_home_score": 6,
                "total_away_score": 7,
                "home_wp": 0.50,
            },
            {
                "game_id": "2025_03_SF_SEA",
                "play_id": 31,
                "qtr": 3,
                "quarter_seconds_remaining": 300,
                "posteam": "SEA",
                "defteam": "SF",
                "play_type": "extra_point",
                "extra_point_attempt": 1,
                "total_home_score": 7,
                "total_away_score": 7,
                "home_wp": 0.52,
            },
            # Q3: SEA safety (9-7 -> lead change #1), SF 54-yd FG (9-10 -> lead change #2)
            {
                "game_id": "2025_03_SF_SEA",
                "play_id": 35,
                "qtr": 3,
                "quarter_seconds_remaining": 120,
                "posteam": "SF",
                "defteam": "SEA",
                "play_type": "run",
                "yards_gained": -3,
                "safety": 1,
                "total_home_score": 9,
                "total_away_score": 7,
                "home_wp": 0.62,
            },
            {
                "game_id": "2025_03_SF_SEA",
                "play_id": 36,
                "qtr": 3,
                "quarter_seconds_remaining": 20,
                "posteam": "SF",
                "defteam": "SEA",
                "play_type": "field_goal",
                "field_goal_result": "made",
                "kick_distance": 54,
                "total_home_score": 9,
                "total_away_score": 10,
                "home_wp": 0.44,
            },
            # Q4: SF fumble lost, SF 4th down failed, SEA 4th-and-5 converted (long 4th),
            # SEA 4th-and-1 converted (short, not counted), SEA no_play penalty,
            # SEA winning 51-yd FG with 0:30 left (12-10 -> lead change #3, decidedLate!)
            {
                "game_id": "2025_03_SF_SEA",
                "play_id": 40,
                "qtr": 4,
                "quarter_seconds_remaining": 600,
                "posteam": "SF",
                "defteam": "SEA",
                "play_type": "run",
                "yards_gained": 4,
                "fumble_lost": 1,
                "total_home_score": 9,
                "total_away_score": 10,
                "home_wp": 0.58,
            },
            {
                "game_id": "2025_03_SF_SEA",
                "play_id": 41,
                "qtr": 4,
                "quarter_seconds_remaining": 400,
                "posteam": "SF",
                "defteam": "SEA",
                "play_type": "pass",
                "fourth_down_failed": 1,
                "total_home_score": 9,
                "total_away_score": 10,
                "home_wp": 0.65,
            },
            {
                "game_id": "2025_03_SF_SEA",
                "play_id": 42,
                "qtr": 4,
                "quarter_seconds_remaining": 200,
                "posteam": "SEA",
                "defteam": "SF",
                "play_type": "pass",
                "yards_gained": 8,
                "ydstogo": 5,
                "fourth_down_converted": 1,
                "total_home_score": 9,
                "total_away_score": 10,
                "home_wp": 0.72,
            },
            {
                "game_id": "2025_03_SF_SEA",
                "play_id": 43,
                "qtr": 4,
                "quarter_seconds_remaining": 140,
                "posteam": "SEA",
                "defteam": "SF",
                "play_type": "run",
                "yards_gained": 2,
                "ydstogo": 1,
                "fourth_down_converted": 1,
                "total_home_score": 9,
                "total_away_score": 10,
                "home_wp": 0.78,
            },
            {
                "game_id": "2025_03_SF_SEA",
                "play_id": 44,
                "qtr": 4,
                "quarter_seconds_remaining": 90,
                "posteam": "SEA",
                "defteam": "SF",
                "play_type": "no_play",
                "penalty": 1,
                "penalty_team": "SEA",
                "punt_attempt": 1,  # Nullified punt must not count
                "total_home_score": 9,
                "total_away_score": 10,
                "home_wp": 0.70,
            },
            {
                "game_id": "2025_03_SF_SEA",
                "play_id": 45,
                "qtr": 4,
                "quarter_seconds_remaining": 30,
                "posteam": "SEA",
                "defteam": "SF",
                "play_type": "field_goal",
                "field_goal_result": "made",
                "kick_distance": 51,
                "total_home_score": 12,
                "total_away_score": 10,
                "home_wp": 0.94,
            },
        ]

        player_stats = [
            {
                "season": 2025,
                "week": 3,
                "team": "SEA",
                "player_display_name": "Geno Smith",
                "completions": 26,
                "attempts": 34,
                "passing_yards": 325,
                "passing_tds": 3,
                "passing_interceptions": 0,
            },
            {
                "season": 2025,
                "week": 3,
                "team": "SF",
                "player_display_name": "Brock Purdy",
                "completions": 20,
                "attempts": 35,
                "passing_yards": 310,
                "passing_tds": 2,
                "passing_interceptions": 3,  # Excluded due to 3+ INTs
            },
            {
                "season": 2025,
                "week": 3,
                "team": "SEA",
                "player_display_name": "Devon Witherspoon",
                "def_sacks": 2.5,
                "def_tds": 1,
                "def_tackles_solo": 5,
                "def_tackle_assists": 2,
                "def_interceptions": 2,
            },
        ]

        insights = extract_game_insights(
            game_id="2025_03_SF_SEA",
            home_abbr="SEA",
            away_abbr="SF",
            home_score=12,
            away_score=10,
            went_to_overtime=False,
            is_postseason=False,
            pbp_rows=pbp,
            player_stat_rows=player_stats,
        )

        self.assertEqual(22, insights["totalPoints"])
        self.assertEqual(2, insights["finalMargin"])
        self.assertEqual(3, insights["leadChanges"])
        self.assertEqual(7, insights["largestComeback"])
        self.assertTrue(insights["decidedLate"])
        self.assertEqual(2, insights["touchdowns"])
        self.assertEqual(1, insights["returnTouchdowns"])
        self.assertEqual(1, insights["bigPlays"])
        self.assertEqual(2, insights["explosivePlays"])
        self.assertEqual(2, insights["turnovers"])
        self.assertEqual(1, insights["sacks"])
        self.assertEqual(2, insights["passesDefended"])
        self.assertEqual(1, insights["turnoversOnDowns"])
        self.assertEqual(1, insights["longFourthDownConversions"])
        self.assertEqual(2, insights["longFieldGoals"])
        self.assertEqual(1, insights["safeties"])
        self.assertEqual([1, 1], insights["teamPenalties"])
        self.assertEqual([1, 0], insights["teamPunts"])
        # 5 of 6 Q4 plays are inside [0.10, 0.90]
        self.assertAlmostEqual(5 / 6, insights["competitiveQ4Fraction"], places=4)
        # Geno Smith (135.0) + Devon Witherspoon (deduplicated to highest-rated line)
        self.assertEqual(135.0, insights["bestPasserRating"])
        names = [p["playerName"] for p in insights["standoutPerformances"]]
        self.assertEqual(["Devon Witherspoon", "Geno Smith"], sorted(names))

    def test_pbp_fallback_standouts_when_player_stats_missing(self) -> None:
        pbp = [
            {
                "game_id": "g1",
                "play_id": i,
                "qtr": 1,
                "posteam": "KC",
                "defteam": "SEA",
                "play_type": "pass",
                "pass_attempt": 1,
                "complete_pass": 1,
                "passer_player_name": "P.Mahomes",
                "passing_yards": 25,
                "pass_touchdown": 1 if i <= 3 else 0,
                "receiver_player_name": "T.Kelce",
                "receiving_yards": 25,
                "home_wp": 0.5,
            }
            for i in range(1, 16)
        ]
        insights = extract_game_insights(
            game_id="g1",
            home_abbr="KC",
            away_abbr="SEA",
            home_score=21,
            away_score=14,
            went_to_overtime=False,
            is_postseason=False,
            pbp_rows=pbp,
            player_stat_rows=[],
        )
        self.assertIsNotNone(insights["bestPasserRating"])
        names = {p["playerName"] for p in insights["standoutPerformances"]}
        self.assertIn("P.Mahomes", names)
        self.assertIn("T.Kelce", names)

    def test_build_season_feed_records_postseason_and_site_writing(self) -> None:
        schedules = [
            {
                "game_id": "2025_01_SF_SEA",
                "season": 2025,
                "game_type": "REG",
                "week": 1,
                "gameday": "2025-09-07",
                "gametime": "16:05",
                "away_team": "SF",
                "home_team": "SEA",
                "away_score": 17,
                "home_score": 24,
                "overtime": 0,
                "stadium": "Lumen Field",
            },
            {
                "game_id": "2025_02_KC_LAR",
                "season": 2025,
                "game_type": "REG",
                "week": 2,
                "gameday": "2025-09-14",
                "gametime": "20:20",
                "away_team": "KC",
                "home_team": "LAR",  # Alias -> LA
                "away_score": None,
                "home_score": None,
                "overtime": None,
                "stadium": "SoFi Stadium",
            },
            {
                "game_id": "2025_22_KC_SEA",
                "season": 2025,
                "game_type": "SB",
                "week": 22,
                "gameday": "2026-02-08",
                "gametime": "18:30",
                "away_team": "KC",
                "home_team": "SEA",
                "away_score": None,
                "home_score": None,
                "overtime": None,
                "stadium": "Levi's Stadium",
            },
        ]
        now = datetime(2025, 9, 10, 15, 0, tzinfo=timezone.utc)
        index_payload, week_files = build_season_feed(
            season=2025,
            schedule_rows=schedules,
            team_rows=TEAMS,
            pbp_rows=[],
            player_stat_rows=[],
            now_utc=now,
        )

        self.assertEqual(2025, index_payload["season"])
        self.assertEqual({"year": 2025, "phase": "REGULAR", "number": 1}, index_payload["currentWeek"])
        self.assertIn("2025/REG-1.json", week_files)
        self.assertIn("2025/REG-2.json", week_files)
        self.assertIn("2025/POST-5.json", week_files)

        w1_entry = week_files["2025/REG-1.json"]["games"][0]
        self.assertEqual("FINAL", w1_entry["game"]["status"]["state"])
        self.assertEqual("1-0", w1_entry["game"]["home"]["record"])
        self.assertEqual("0-1", w1_entry["game"]["away"]["record"])
        self.assertNotIn("insights", w1_entry)  # No PBP yet -> omitted

        w2_entry = week_files["2025/REG-2.json"]["games"][0]
        self.assertEqual("LA", w2_entry["game"]["home"]["abbreviation"])
        self.assertEqual("SCHEDULED", w2_entry["game"]["status"]["state"])

        with tempfile.TemporaryDirectory() as tmp:
            out = Path(tmp)
            write_site(out, index_payload, week_files)
            self.assertTrue((out / ".nojekyll").exists())
            self.assertTrue((out / "index.html").exists())
            loaded = json.loads((out / "data" / "index.json").read_text(encoding="utf-8"))
            self.assertEqual(index_payload, loaded)
            self.assertTrue((out / "data" / "2025" / "POST-5.json").exists())

    def test_current_week_switches_on_the_next_week_opener_in_eastern_time(self) -> None:
        def game(game_id: str, week: int, gameday: str) -> dict[str, object]:
            return {
                "game_id": game_id,
                "season": 2025,
                "game_type": "REG",
                "week": week,
                "gameday": gameday,
                "gametime": "20:15",
                "away_team": "SF",
                "home_team": "SEA",
            }

        schedules = [
            game("2025_05_SF_SEA", 5, "2025-10-02"),
            game("2025_05_KC_LA", 5, "2025-10-06"),
            game("2025_06_SF_SEA", 6, "2025-10-09"),
        ]

        def current_week(now: datetime) -> dict[str, object]:
            index_payload, _ = build_season_feed(
                season=2025, schedule_rows=schedules, team_rows=TEAMS, now_utc=now
            )
            return index_payload["currentWeek"]

        week5 = {"year": 2025, "phase": "REGULAR", "number": 5}
        week6 = {"year": 2025, "phase": "REGULAR", "number": 6}
        # Tuesday after Monday night: last week's games stay protected as the current week.
        self.assertEqual(week5, current_week(datetime(2025, 10, 7, 12, 0, tzinfo=timezone.utc)))
        # 02:00Z Thursday is still Wednesday evening in New York.
        self.assertEqual(week5, current_week(datetime(2025, 10, 9, 2, 0, tzinfo=timezone.utc)))
        self.assertEqual(week6, current_week(datetime(2025, 10, 9, 15, 0, tzinfo=timezone.utc)))


if __name__ == "__main__":
    unittest.main()
