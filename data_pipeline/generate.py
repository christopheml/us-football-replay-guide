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

"""CLI entrypoint that builds the GitHub Pages static site for US Football Replay Guide."""

from __future__ import annotations

import argparse
from datetime import datetime, timezone
from html import escape
import json
import logging
from pathlib import Path
from typing import Any

from data_pipeline.extract import build_season_feed, current_nfl_season
from data_pipeline.nflverse import load_season_datasets


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Generate static NFL week JSON files from nflverse for GitHub Pages.",
    )
    parser.add_argument(
        "--output",
        type=Path,
        default=Path("site"),
        help="Target directory for the generated GitHub Pages site (default: ./site).",
    )
    parser.add_argument(
        "--season",
        type=int,
        default=None,
        help="NFL season year to build (defaults to the current NFL season).",
    )
    return parser.parse_args(argv)


def write_site(
    output_dir: Path,
    index_payload: dict[str, Any],
    week_files: dict[str, dict[str, Any]],
) -> None:
    data_dir = output_dir / "data"
    data_dir.mkdir(parents=True, exist_ok=True)

    _write_json(data_dir / "index.json", index_payload)
    for rel_path, payload in week_files.items():
        target = data_dir / rel_path
        target.parent.mkdir(parents=True, exist_ok=True)
        _write_json(target, payload)

    # Prevent GitHub Pages Jekyll processing so all JSON paths stay clean.
    (output_dir / ".nojekyll").write_text("", encoding="utf-8")
    (output_dir / "index.html").write_text(_render_index_html(index_payload), encoding="utf-8")


def _write_json(path: Path, payload: dict[str, Any]) -> None:
    path.write_text(
        json.dumps(payload, ensure_ascii=False, separators=(",", ":")),
        encoding="utf-8",
    )


def _render_index_html(index_payload: dict[str, Any]) -> str:
    season = escape(str(index_payload["season"]))
    generated = escape(str(index_payload["generatedAt"]))
    current = index_payload["currentWeek"]
    current_label = escape(f"{current['year']} · {current['phase']} {current['number']}")
    weeks_count = len(index_payload["weeks"])
    return f"""<!doctype html>
<html lang="fr">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>US Football Replay Guide — Data Feed</title>
  <style>
    body {{ font-family: system-ui, -apple-system, sans-serif; max-width: 680px; margin: 3rem auto; padding: 0 1.25rem; line-height: 1.6; color: #1f2328; }}
    code {{ background: #f6f8fa; padding: 0.15rem 0.35rem; border-radius: 4px; }}
    a {{ color: #0969da; }}
    footer {{ margin-top: 2.5rem; font-size: 0.9rem; color: #57606a; }}
  </style>
</head>
<body>
  <h1>US Football Replay Guide — Flux statique</h1>
  <p>
    Flux JSON statique généré automatiquement à partir des données
    <a href="https://github.com/nflverse/nflverse-data">nflverse</a> pour l'application
    <a href="https://github.com/christopheml/us-football-replay-guide">US Football Replay Guide</a>.
  </p>
  <ul>
    <li><strong>Saison publiée :</strong> {season} ({weeks_count} journées)</li>
    <li><strong>Semaine courante :</strong> {current_label}</li>
    <li><strong>Dernière génération (UTC) :</strong> <code>{generated}</code></li>
    <li><strong>Manifeste :</strong> <a href="data/index.json"><code>data/index.json</code></a></li>
  </ul>
  <footer>
    Données NFL fournies par <a href="https://nflverse.nflverse.com/">nflverse</a> sous licence
    <a href="https://creativecommons.org/licenses/by/4.0/">CC-BY 4.0</a>.
  </footer>
</body>
</html>
"""


def main(argv: list[str] | None = None) -> int:
    logging.basicConfig(level=logging.INFO, format="%(levelname)s %(message)s")
    args = parse_args(argv)
    now_utc = datetime.now(timezone.utc)
    season = args.season or current_nfl_season(now_utc)

    logging.info("Loading nflverse datasets for season %d...", season)
    schedules, teams, pbp, player_stats = load_season_datasets(season)
    logging.info(
        "Loaded %d schedule rows, %d teams, %d PBP plays, %d player stat rows.",
        len(schedules),
        len(teams),
        len(pbp),
        len(player_stats),
    )

    index_payload, week_files = build_season_feed(
        season=season,
        schedule_rows=schedules,
        team_rows=teams,
        pbp_rows=pbp,
        player_stat_rows=player_stats,
        now_utc=now_utc,
    )
    write_site(args.output, index_payload, week_files)
    logging.info(
        "Published %d week JSON files into %s (currentWeek=%s).",
        len(week_files),
        args.output,
        index_payload["currentWeek"],
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
