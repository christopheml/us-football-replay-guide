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

"""Loads nflverse datasets via ``nflreadpy`` and selects only the columns needed."""

from __future__ import annotations

import logging
from typing import Any

LOGGER = logging.getLogger(__name__)

SCHEDULE_COLUMNS = (
    "game_id",
    "season",
    "game_type",
    "week",
    "gameday",
    "gametime",
    "away_team",
    "home_team",
    "away_score",
    "home_score",
    "overtime",
    "stadium",
)

TEAM_COLUMNS = (
    "team_abbr",
    "team_name",
    "team_nick",
    "team_color",
    "team_color2",
    "team_logo_espn",
    "team_logo_squared",
    "team_logo_wikipedia",
)

PBP_COLUMNS = (
    "game_id",
    "play_id",
    "qtr",
    "quarter_seconds_remaining",
    "posteam",
    "defteam",
    "play_type",
    "yards_gained",
    "ydstogo",
    "touchdown",
    "pass_touchdown",
    "rush_touchdown",
    "return_touchdown",
    "td_team",
    "td_player_name",
    "interception",
    "interception_player_name",
    "fumble_lost",
    "sack",
    "sack_player_name",
    "half_sack_1_player_name",
    "half_sack_2_player_name",
    "safety",
    "pass_defense_1_player_id",
    "pass_defense_2_player_id",
    "fourth_down_failed",
    "fourth_down_converted",
    "field_goal_result",
    "kick_distance",
    "penalty",
    "penalty_team",
    "punt_attempt",
    "extra_point_attempt",
    "two_point_attempt",
    "total_home_score",
    "total_away_score",
    "home_wp",
    "pass_attempt",
    "complete_pass",
    "passer_player_name",
    "passing_yards",
    "receiver_player_name",
    "receiving_yards",
    "rush_attempt",
    "rusher_player_name",
    "rushing_yards",
)

PLAYER_STAT_COLUMNS = (
    "season",
    "week",
    "team",
    "recent_team",
    "player_display_name",
    "player_name",
    "completions",
    "attempts",
    "passing_yards",
    "passing_tds",
    "passing_interceptions",
    "interceptions",
    "rushing_yards",
    "rushing_tds",
    "receptions",
    "receiving_yards",
    "receiving_tds",
    "def_sacks",
    "def_interceptions",
    "def_tds",
    "def_tackles_solo",
    "def_tackle_assists",
)


def load_season_datasets(
    season: int,
) -> tuple[
    list[dict[str, Any]],
    list[dict[str, Any]],
    list[dict[str, Any]],
    list[dict[str, Any]],
]:
    """Fetches schedules, teams, play-by-play, and player stats for ``season``.

    Play-by-play is allowed to be unavailable only when no game in the schedule has a score yet
    (e.g. before Week 1 of a new season). Once scores exist, a play-by-play failure is re-raised
    so the job does not publish a feed without verdicts. Player stats remain optional because the
    extractor can fall back to PBP player stats.
    """
    import nflreadpy as nfl

    schedules_df = nfl.load_schedules([season])
    schedule_rows = _select_existing(schedules_df, SCHEDULE_COLUMNS)
    teams_df = nfl.load_teams()

    try:
        pbp_df = nfl.load_pbp([season])
        pbp_rows = _select_existing(pbp_df, PBP_COLUMNS)
    except Exception as exc:  # noqa: BLE001 - nflreadpy raises varied HTTP/IO errors on 404
        if _has_scored_games(schedule_rows):
            raise
        LOGGER.warning("Play-by-play unavailable for season %d (%s); continuing without PBP.", season, exc)
        pbp_rows = []

    try:
        stats_df = nfl.load_player_stats([season])
        player_stat_rows = _select_existing(stats_df, PLAYER_STAT_COLUMNS)
    except Exception as exc:  # noqa: BLE001 - optional dataset before season starts
        LOGGER.warning(
            "Player stats unavailable for season %d (%s); falling back to PBP player stats.",
            season,
            exc,
        )
        player_stat_rows = []

    return (
        schedule_rows,
        _select_existing(teams_df, TEAM_COLUMNS),
        pbp_rows,
        player_stat_rows,
    )


def _has_scored_games(schedule_rows: list[dict[str, Any]]) -> bool:
    for row in schedule_rows:
        for key in ("home_score", "away_score"):
            value = row.get(key)
            if value is not None and value != "" and value == value:
                return True
    return False


def _select_existing(df: Any, wanted: tuple[str, ...]) -> list[dict[str, Any]]:
    available = set(df.columns)
    cols = [col for col in wanted if col in available]
    return df.select(cols).to_dicts()
