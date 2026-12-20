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

"""Unit tests for the nflverse dataset loader."""

from __future__ import annotations

import sys
import types
import unittest
from typing import Any
from unittest.mock import patch

from data_pipeline.nflverse import load_season_datasets


class _FakeDataFrame:
    def __init__(self, rows: list[dict[str, Any]]) -> None:
        self._rows = rows
        self.columns = list(rows[0].keys()) if rows else []

    def select(self, cols: list[str]) -> _FakeDataFrame:
        return _FakeDataFrame([{col: row.get(col) for col in cols} for row in self._rows])

    def to_dicts(self) -> list[dict[str, Any]]:
        return list(self._rows)


class NflverseLoaderTests(unittest.TestCase):
    def _fake_nflreadpy(
        self,
        schedule_rows: list[dict[str, Any]],
        pbp_error: Exception | None = None,
    ) -> types.ModuleType:
        module = types.ModuleType("nflreadpy")
        module.load_schedules = lambda seasons: _FakeDataFrame(schedule_rows)
        module.load_teams = lambda: _FakeDataFrame([{"team_abbr": "SEA", "team_name": "Seattle Seahawks"}])

        def _load_pbp(seasons: list[int]) -> _FakeDataFrame:
            if pbp_error is not None:
                raise pbp_error
            return _FakeDataFrame([{"game_id": "2025_01_SF_SEA", "play_id": 1}])

        module.load_pbp = _load_pbp
        module.load_player_stats = lambda seasons: _FakeDataFrame([])
        return module

    def test_reraises_pbp_error_when_schedule_has_scores(self) -> None:
        fake_nfl = self._fake_nflreadpy(
            schedule_rows=[
                {"game_id": "2025_01_SF_SEA", "home_score": 0, "away_score": 21},
            ],
            pbp_error=RuntimeError("network timeout"),
        )
        with patch.dict(sys.modules, {"nflreadpy": fake_nfl}):
            with self.assertRaisesRegex(RuntimeError, "network timeout"):
                load_season_datasets(2025)

    def test_allows_missing_pbp_before_any_game_has_score(self) -> None:
        fake_nfl = self._fake_nflreadpy(
            schedule_rows=[
                {"game_id": "2026_01_SF_SEA", "home_score": None, "away_score": None},
            ],
            pbp_error=RuntimeError("404 not found"),
        )
        with patch.dict(sys.modules, {"nflreadpy": fake_nfl}):
            schedules, teams, pbp, player_stats = load_season_datasets(2026)

        self.assertEqual(1, len(schedules))
        self.assertEqual(1, len(teams))
        self.assertEqual([], pbp)
        self.assertEqual([], player_stats)


if __name__ == "__main__":
    unittest.main()
