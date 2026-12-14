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

"""Pure-Python extraction from nflverse datasets to the app's static JSON feed.

Kept free of third-party dependencies so unit tests run directly with the Python standard
library and CI does not need heavy data libraries to verify extraction logic.
"""

from __future__ import annotations

from collections import defaultdict
from datetime import date, datetime, timedelta, timezone
import math
from typing import Any, Iterable
from zoneinfo import ZoneInfo

SCHEMA_VERSION = 1
NFL_TIMEZONE = ZoneInfo("America/New_York")

REGULAR_SEASON_WEEKS = 18
POSTSEASON_ROUNDS = (1, 2, 3, 5)
PHASE_ORDER = {"PRESEASON": 1, "REGULAR": 2, "POSTSEASON": 3}
PHASE_CODE = {"PRESEASON": "PRE", "REGULAR": "REG", "POSTSEASON": "POST"}

GAME_TYPE_TO_WEEK = {
    "WC": ("POSTSEASON", 1),
    "DIV": ("POSTSEASON", 2),
    "CON": ("POSTSEASON", 3),
    "SB": ("POSTSEASON", 5),
}

TEAM_ABBR_ALIASES = {
    "LAR": "LA",
    "OAK": "LV",
    "SD": "LAC",
    "STL": "LA",
    "WSH": "WAS",
}

MIN_PASSING_ATTEMPTS = 15
MIN_WIN_PROBABILITY_SAMPLES = 5
COMPETITIVE_WIN_PROB_MIN = 0.10
COMPETITIVE_WIN_PROB_MAX = 0.90
LONG_TOUCHDOWN_YARDS = 40
LONG_FIELD_GOAL_YARDS = 50
LONG_FOURTH_DOWN_MIN_YARDS = 2
BIG_PLAY_YARDS = 30
EXPLOSIVE_PLAY_YARDS = 20
FINAL_MINUTES_SECONDS = 120
IN_PROGRESS_WINDOW = timedelta(hours=4)


def current_nfl_season(now_utc: datetime) -> int:
    """Returns the NFL season year for ``now_utc`` (mirrors SeasonCalendar.currentSeasonYear)."""
    local = now_utc.astimezone(NFL_TIMEZONE)
    return local.year if local.month >= 7 else local.year - 1


def week1_kickoff(year: int) -> date:
    """Thursday after Labor Day (first Monday of September)."""
    sept1 = date(year, 9, 1)
    days_to_monday = (0 - sept1.weekday()) % 7
    labor_day = sept1 + timedelta(days=days_to_monday)
    return labor_day + timedelta(days=3)


def estimate_week(now_utc: datetime) -> dict[str, Any]:
    """Calendar fallback matching SeasonCalendar.estimateWeek."""
    year = current_nfl_season(now_utc)
    today = now_utc.astimezone(NFL_TIMEZONE).date()
    days_since_opener = (today - week1_kickoff(year)).days
    if days_since_opener < 0:
        return {"year": year, "phase": "REGULAR", "number": 1}
    week_index = days_since_opener // 7 + 1
    if week_index <= REGULAR_SEASON_WEEKS:
        return {"year": year, "phase": "REGULAR", "number": week_index}
    post_index = min(max(week_index - REGULAR_SEASON_WEEKS - 1, 0), len(POSTSEASON_ROUNDS) - 1)
    return {"year": year, "phase": "POSTSEASON", "number": POSTSEASON_ROUNDS[post_index]}


def week_path(year: int, phase: str, number: int) -> str:
    return f"{year}/{PHASE_CODE[phase]}-{number}.json"


def week_sort_key(week: dict[str, Any]) -> tuple[int, int, int]:
    return (int(week["year"]), PHASE_ORDER[week["phase"]], int(week["number"]))


def normalize_team_abbr(raw: Any) -> str:
    text = _clean_str(raw)
    if not text:
        return ""
    upper = text.upper()
    return TEAM_ABBR_ALIASES.get(upper, upper)


def build_season_feed(
    season: int,
    schedule_rows: Iterable[dict[str, Any]],
    team_rows: Iterable[dict[str, Any]],
    pbp_rows: Iterable[dict[str, Any]] = (),
    player_stat_rows: Iterable[dict[str, Any]] = (),
    now_utc: datetime | None = None,
) -> tuple[dict[str, Any], dict[str, dict[str, Any]]]:
    """Builds ``index.json`` and all ``{year}/{PHASE}-{N}.json`` payloads for ``season``."""
    now = (now_utc or datetime.now(timezone.utc)).astimezone(timezone.utc)
    generated_at = _format_iso_utc(now)

    teams_by_abbr = _index_teams(team_rows)
    pbp_by_game = _group_pbp_by_game(pbp_rows)
    player_stats_by_week_team = _group_player_stats(player_stat_rows, season)

    season_games = [
        row for row in schedule_rows
        if _to_int(row.get("season")) == season and _schedule_week(row) is not None
    ]
    season_games.sort(key=_schedule_sort_key)

    pre_records, display_records = _compute_team_records(season_games)

    entries_by_week: dict[tuple[int, str, int], list[dict[str, Any]]] = defaultdict(list)
    week_start_dates: dict[tuple[int, str, int], date] = {}

    for row in season_games:
        week = _schedule_week(row)
        if week is None:
            continue
        game_id = _clean_str(row.get("game_id"))
        if not game_id:
            continue
        kickoff_utc, kickoff_et = _parse_kickoff(row.get("gameday"), row.get("gametime"))
        if kickoff_utc is None or kickoff_et is None:
            continue

        week_key = (week["year"], week["phase"], week["number"])
        game_date = kickoff_et.date()
        if week_key not in week_start_dates or game_date < week_start_dates[week_key]:
            week_start_dates[week_key] = game_date

        home_abbr = normalize_team_abbr(row.get("home_team"))
        away_abbr = normalize_team_abbr(row.get("away_team"))
        if not home_abbr or not away_abbr:
            continue

        home_score = _to_int(row.get("home_score"))
        away_score = _to_int(row.get("away_score"))
        is_final = home_score is not None and away_score is not None

        game_pbp = pbp_by_game.get(game_id, [])
        max_qtr = max((_to_int(p.get("qtr")) or 0 for p in game_pbp), default=0)
        went_to_overtime = bool(
            is_final and (_is_flag(row.get("overtime")) or max_qtr > 4)
        )

        if is_final:
            status = {
                "state": "FINAL",
                "period": max(5, max_qtr) if went_to_overtime else 4,
                "wentToOvertime": went_to_overtime,
            }
            winner_id = (
                home_abbr if home_score > away_score
                else (away_abbr if away_score > home_score else None)
            )
            result = {
                "homeScore": home_score,
                "awayScore": away_score,
                "winnerTeamId": winner_id,
            }
        elif kickoff_utc <= now < kickoff_utc + IN_PROGRESS_WINDOW:
            status = {"state": "IN_PROGRESS", "period": 0, "wentToOvertime": False}
            result = None
        else:
            status = {"state": "SCHEDULED", "period": 0, "wentToOvertime": False}
            result = None

        home_meta = teams_by_abbr.get(home_abbr, {})
        away_meta = teams_by_abbr.get(away_abbr, {})
        home_team = _build_team(home_abbr, home_meta, display_records.get((game_id, home_abbr)))
        away_team = _build_team(away_abbr, away_meta, display_records.get((game_id, away_abbr)))

        home_conf = _clean_str(home_meta.get("team_conf"))
        away_conf = _clean_str(away_meta.get("team_conf"))
        is_conference_game = bool(home_conf and away_conf and home_conf == away_conf)
        is_primetime = kickoff_et.hour >= 19

        game_obj: dict[str, Any] = {
            "id": game_id,
            "week": week,
            "kickoff": _format_iso_utc(kickoff_utc),
            "home": home_team,
            "away": away_team,
            "status": status,
            "isPrimetime": is_primetime,
            "isConferenceGame": is_conference_game,
        }
        venue = _clean_str(row.get("stadium"))
        if venue:
            game_obj["venue"] = venue
        if result is not None:
            game_obj["result"] = result

        insights = None
        if is_final and len(game_pbp) >= MIN_WIN_PROBABILITY_SAMPLES:
            nflverse_week = _to_int(row.get("week"))
            game_player_rows: list[dict[str, Any]] = []
            if nflverse_week is not None:
                game_player_rows.extend(
                    player_stats_by_week_team.get((nflverse_week, home_abbr), [])
                )
                game_player_rows.extend(
                    player_stats_by_week_team.get((nflverse_week, away_abbr), [])
                )
            home_pre = pre_records.get((game_id, home_abbr))
            away_pre = pre_records.get((game_id, away_abbr))
            both_winning = bool(
                home_pre is not None
                and away_pre is not None
                and home_pre[0] > home_pre[1]
                and away_pre[0] > away_pre[1]
            )
            insights = extract_game_insights(
                game_id=game_id,
                home_abbr=home_abbr,
                away_abbr=away_abbr,
                home_score=home_score,
                away_score=away_score,
                went_to_overtime=went_to_overtime,
                is_postseason=week["phase"] == "POSTSEASON",
                is_primetime=is_primetime,
                is_conference_game=is_conference_game,
                both_teams_winning=both_winning,
                pbp_rows=game_pbp,
                player_stat_rows=game_player_rows,
            )

        entry: dict[str, Any] = {"game": game_obj}
        if insights is not None:
            entry["insights"] = insights
        entries_by_week[week_key].append(entry)

    week_files: dict[str, dict[str, Any]] = {}
    manifest_weeks: list[dict[str, Any]] = []

    sorted_keys = sorted(
        entries_by_week.keys(),
        key=lambda k: (k[0], PHASE_ORDER[k[1]], k[2]),
    )
    for year, phase, number in sorted_keys:
        entries = sorted(entries_by_week[(year, phase, number)], key=lambda e: e["game"]["kickoff"])
        path = week_path(year, phase, number)
        week_obj = {"year": year, "phase": phase, "number": number}
        week_files[path] = {
            "schemaVersion": SCHEMA_VERSION,
            "generatedAt": generated_at,
            "week": week_obj,
            "games": entries,
        }
        manifest_weeks.append(
            {"year": year, "phase": phase, "number": number, "path": path}
        )

    current_week = _resolve_current_week(season, week_start_dates, now)
    index_payload = {
        "schemaVersion": SCHEMA_VERSION,
        "generatedAt": generated_at,
        "season": season,
        "currentWeek": current_week,
        "weeks": manifest_weeks,
    }
    return index_payload, week_files


def extract_game_insights(
    *,
    game_id: str,
    home_abbr: str,
    away_abbr: str,
    home_score: int,
    away_score: int,
    went_to_overtime: bool,
    is_postseason: bool,
    is_primetime: bool,
    is_conference_game: bool,
    both_teams_winning: bool,
    pbp_rows: list[dict[str, Any]],
    player_stat_rows: list[dict[str, Any]] = (),
) -> dict[str, Any]:
    """Computes the exact ``GameInsights`` object from one finished game's PBP and player stats."""
    ordered = sorted(pbp_rows, key=lambda r: _to_float(r.get("play_id")) or 0.0)

    swings = _compute_scoring_swings(ordered)
    home_won = home_score > away_score
    margin = abs(home_score - away_score)
    if home_score == away_score:
        largest_comeback = max(swings["largest_home_deficit"], swings["largest_away_deficit"])
        go_ahead_late = False
    elif home_won:
        largest_comeback = swings["largest_home_deficit"]
        go_ahead_late = swings["last_home_go_ahead_late"]
    else:
        largest_comeback = swings["largest_away_deficit"]
        go_ahead_late = swings["last_away_go_ahead_late"]

    touchdowns = 0
    return_touchdowns = 0
    long_touchdowns = 0
    big_plays = 0
    explosive_plays = 0
    turnovers = 0
    sacks = 0
    passes_defended = 0
    turnovers_on_downs = 0
    long_fourth_downs = 0
    long_field_goals = 0
    safeties = 0
    home_penalties = 0
    away_penalties = 0
    home_punts = 0
    away_punts = 0

    for play in ordered:
        play_type = (_clean_str(play.get("play_type")) or "").lower()
        posteam = normalize_team_abbr(play.get("posteam"))
        td_team = normalize_team_abbr(play.get("td_team"))
        yards = _to_float(play.get("yards_gained")) or 0.0
        return_yards = _to_float(play.get("return_yards")) or 0.0

        is_td = _is_flag(play.get("touchdown"))
        if is_td:
            touchdowns += 1
            is_ret_td = _is_flag(play.get("return_touchdown")) or (
                play_type in ("pass", "run") and bool(td_team) and bool(posteam) and td_team != posteam
            )
            if is_ret_td:
                return_touchdowns += 1
            if yards >= LONG_TOUCHDOWN_YARDS or return_yards >= LONG_TOUCHDOWN_YARDS:
                long_touchdowns += 1

        if play_type in ("pass", "run"):
            if yards >= BIG_PLAY_YARDS:
                big_plays += 1
            if yards >= EXPLOSIVE_PLAY_YARDS:
                explosive_plays += 1

        if _is_flag(play.get("interception")):
            turnovers += 1
        if _is_flag(play.get("fumble_lost")):
            turnovers += 1
        if _is_flag(play.get("sack")):
            sacks += 1

        if _clean_str(play.get("pass_defense_1_player_id")):
            passes_defended += 1
        if _clean_str(play.get("pass_defense_2_player_id")):
            passes_defended += 1

        if _is_flag(play.get("fourth_down_failed")):
            turnovers_on_downs += 1
        if (
            _is_flag(play.get("fourth_down_converted"))
            and play_type in ("pass", "run")
            and (_to_float(play.get("ydstogo")) or 0.0) > LONG_FOURTH_DOWN_MIN_YARDS
        ):
            long_fourth_downs += 1

        fg_result = (_clean_str(play.get("field_goal_result")) or "").lower()
        kick_distance = _to_float(play.get("kick_distance")) or 0.0
        if fg_result == "made" and kick_distance >= LONG_FIELD_GOAL_YARDS:
            long_field_goals += 1

        if _is_flag(play.get("safety")):
            safeties += 1

        if _is_flag(play.get("penalty")):
            pen_team = normalize_team_abbr(play.get("penalty_team"))
            if pen_team == home_abbr:
                home_penalties += 1
            elif pen_team == away_abbr:
                away_penalties += 1

        if _is_flag(play.get("punt_attempt")) and play_type != "no_play":
            if posteam == home_abbr:
                home_punts += 1
            elif posteam == away_abbr:
                away_punts += 1

    excitement_index, biggest_swing, competitive_q4 = _compute_wp_metrics(ordered)

    if player_stat_rows:
        best_passer_rating, standouts = _extract_standouts_from_player_stats(player_stat_rows)
    else:
        best_passer_rating, standouts = _extract_standouts_from_pbp(ordered)

    insights: dict[str, Any] = {
        "gameId": game_id,
        "totalPoints": home_score + away_score,
        "finalMargin": margin,
        "wentToOvertime": went_to_overtime,
        "leadChanges": swings["lead_changes"],
        "timesTied": swings["times_tied"],
        "largestComeback": largest_comeback,
        "decidedLate": went_to_overtime or go_ahead_late,
        "touchdowns": touchdowns,
        "returnTouchdowns": return_touchdowns,
        "longTouchdowns": long_touchdowns,
        "bigPlays": big_plays,
        "explosivePlays": explosive_plays,
        "turnovers": turnovers,
        "sacks": sacks,
        "standoutPerformances": standouts,
        "isPostseason": is_postseason,
        "isPrimetime": is_primetime,
        "isConferenceGame": is_conference_game,
        "bothTeamsWinning": both_teams_winning,
        "teamPenalties": [home_penalties, away_penalties],
        "teamPunts": [home_punts, away_punts],
        "passesDefended": passes_defended,
        "turnoversOnDowns": turnovers_on_downs,
        "longFourthDownConversions": long_fourth_downs,
        "longFieldGoals": long_field_goals,
        "safeties": safeties,
    }
    if excitement_index is not None:
        insights["excitementIndex"] = excitement_index
    if biggest_swing is not None:
        insights["biggestSwing"] = biggest_swing
    if best_passer_rating is not None:
        insights["bestPasserRating"] = best_passer_rating
    if competitive_q4 is not None:
        insights["competitiveQ4Fraction"] = competitive_q4
    return insights


def passer_rating(
    completions: int,
    attempts: int,
    yards: int,
    touchdowns: int,
    interceptions: int,
) -> float | None:
    """Official NFL passer rating formula, rounded to 1 decimal place."""
    if attempts <= 0:
        return None
    a = max(0.0, min(2.375, (completions / attempts - 0.3) * 5.0))
    b = max(0.0, min(2.375, (yards / attempts - 3.0) * 0.25))
    c = max(0.0, min(2.375, (touchdowns / attempts) * 20.0))
    d = max(0.0, min(2.375, 2.375 - (interceptions / attempts) * 25.0))
    return round(((a + b + c + d) / 6.0) * 100.0, 1)


def _compute_scoring_swings(plays: list[dict[str, Any]]) -> dict[str, Any]:
    scoring_events: list[dict[str, Any]] = []
    prev_h = 0
    prev_a = 0

    for play in plays:
        h = _to_int(play.get("total_home_score"))
        a = _to_int(play.get("total_away_score"))
        if h is None or a is None:
            continue
        if h == prev_h and a == prev_a:
            continue

        play_type = (_clean_str(play.get("play_type")) or "").lower()
        is_try = (
            _is_flag(play.get("extra_point_attempt"))
            or _is_flag(play.get("two_point_attempt"))
            or play_type == "extra_point"
        )
        qtr = _to_int(play.get("qtr")) or 0
        qtr_sec = _to_int(play.get("quarter_seconds_remaining"))

        if is_try and scoring_events:
            scoring_events[-1]["home_score"] = h
            scoring_events[-1]["away_score"] = a
        else:
            scoring_events.append(
                {
                    "home_score": h,
                    "away_score": a,
                    "qtr": qtr,
                    "qtr_sec": qtr_sec,
                }
            )
        prev_h = h
        prev_a = a

    prev_diff = 0
    leader = 0
    lead_changes = 0
    times_tied = 0
    largest_home_deficit = 0
    largest_away_deficit = 0
    last_home_go_ahead_late = False
    last_away_go_ahead_late = False

    for event in scoring_events:
        diff = event["home_score"] - event["away_score"]
        new_leader = 1 if diff > 0 else (-1 if diff < 0 else 0)
        if new_leader == 0 and leader != 0:
            times_tied += 1
        if new_leader != 0 and leader != 0 and new_leader != leader:
            lead_changes += 1

        qtr = event["qtr"]
        qtr_sec = event["qtr_sec"]
        is_late = (qtr > 4) or (
            qtr == 4 and qtr_sec is not None and qtr_sec <= FINAL_MINUTES_SECONDS
        )
        if diff > 0 and prev_diff <= 0:
            last_home_go_ahead_late = is_late
        elif diff < 0 and prev_diff >= 0:
            last_away_go_ahead_late = is_late

        if new_leader != 0:
            leader = new_leader
        prev_diff = diff
        if diff < 0:
            largest_home_deficit = max(largest_home_deficit, -diff)
        if diff > 0:
            largest_away_deficit = max(largest_away_deficit, diff)

    return {
        "lead_changes": lead_changes,
        "times_tied": times_tied,
        "largest_home_deficit": largest_home_deficit,
        "largest_away_deficit": largest_away_deficit,
        "last_home_go_ahead_late": last_home_go_ahead_late,
        "last_away_go_ahead_late": last_away_go_ahead_late,
    }


def _compute_wp_metrics(
    plays: list[dict[str, Any]],
) -> tuple[float | None, float | None, float | None]:
    samples: list[tuple[int, float]] = []
    for play in plays:
        wp = _to_float(play.get("home_wp"))
        if wp is None or not (0.0 <= wp <= 1.0):
            continue
        qtr = _to_int(play.get("qtr")) or 0
        samples.append((qtr, wp))

    if len(samples) < MIN_WIN_PROBABILITY_SAMPLES:
        return None, None, None

    swings = [abs(samples[i + 1][1] - samples[i][1]) for i in range(len(samples) - 1)]
    excitement = round(sum(swings), 4)
    biggest = round(max(swings), 4)

    q4_samples = [wp for qtr, wp in samples if qtr >= 4]
    if not q4_samples:
        competitive_q4 = None
    else:
        competitive = sum(
            1 for wp in q4_samples if COMPETITIVE_WIN_PROB_MIN <= wp <= COMPETITIVE_WIN_PROB_MAX
        )
        competitive_q4 = round(competitive / len(q4_samples), 4)

    return excitement, biggest, competitive_q4


def _extract_standouts_from_player_stats(
    rows: list[dict[str, Any]],
) -> tuple[float | None, list[dict[str, Any]]]:
    best_rtg: float | None = None
    candidates: list[dict[str, Any]] = []

    for row in rows:
        name = _clean_str(row.get("player_display_name")) or _clean_str(row.get("player_name"))
        if not name:
            continue
        team = normalize_team_abbr(row.get("team") or row.get("recent_team"))

        attempts = _to_int(row.get("attempts")) or 0
        completions = _to_int(row.get("completions")) or 0
        pass_yards = _to_int(row.get("passing_yards")) or 0
        pass_tds = _to_int(row.get("passing_tds")) or 0
        pass_ints = (
            _to_int(row.get("passing_interceptions"))
            if row.get("passing_interceptions") is not None
            else (_to_int(row.get("interceptions")) or 0)
        )
        if attempts > 0:
            rtg = passer_rating(completions, attempts, pass_yards, pass_tds, pass_ints)
            if attempts >= MIN_PASSING_ATTEMPTS and rtg is not None:
                best_rtg = rtg if best_rtg is None else max(best_rtg, rtg)
            perf = _passing_performance(name, team, pass_yards, pass_tds, pass_ints, attempts, rtg)
            if perf is not None:
                candidates.append(perf)

        rush_yards = _to_int(row.get("rushing_yards")) or 0
        rush_tds = _to_int(row.get("rushing_tds")) or 0
        if rush_yards != 0 or rush_tds > 0:
            perf = _rushing_performance(name, team, rush_yards, rush_tds)
            if perf is not None:
                candidates.append(perf)

        rec_yards = _to_int(row.get("receiving_yards")) or 0
        rec_tds = _to_int(row.get("receiving_tds")) or 0
        receptions = _to_int(row.get("receptions")) or 0
        if rec_yards != 0 or rec_tds > 0:
            perf = _receiving_performance(name, team, receptions, rec_yards, rec_tds)
            if perf is not None:
                candidates.append(perf)

        def_sacks = _to_float(row.get("def_sacks")) or 0.0
        def_tds = _to_int(row.get("def_tds")) or 0
        def_tackles = (_to_int(row.get("def_tackles_solo")) or 0) + (
            _to_int(row.get("def_tackle_assists")) or 0
        )
        if def_sacks >= 2.0 or def_tds >= 1:
            candidates.append(_defensive_performance(name, team, def_sacks, def_tackles, def_tds))

        def_ints = _to_int(row.get("def_interceptions")) or 0
        if def_ints >= 2:
            candidates.append(_interception_performance(name, team, def_ints, 0))

    return best_rtg, _dedupe_performances(candidates)


def _extract_standouts_from_pbp(
    plays: list[dict[str, Any]],
) -> tuple[float | None, list[dict[str, Any]]]:
    """Fallback when player_stats has not caught up with PBP yet."""
    passing: dict[tuple[str, str], dict[str, int]] = defaultdict(
        lambda: {"comp": 0, "att": 0, "yds": 0, "tds": 0, "ints": 0}
    )
    rushing: dict[tuple[str, str], dict[str, int]] = defaultdict(lambda: {"yds": 0, "tds": 0})
    receiving: dict[tuple[str, str], dict[str, int]] = defaultdict(
        lambda: {"rec": 0, "yds": 0, "tds": 0}
    )
    def_sacks: dict[tuple[str, str], float] = defaultdict(float)
    def_ints: dict[tuple[str, str], int] = defaultdict(int)
    def_tds: dict[tuple[str, str], int] = defaultdict(int)

    for play in plays:
        play_type = (_clean_str(play.get("play_type")) or "").lower()
        if play_type not in ("pass", "run"):
            continue
        posteam = normalize_team_abbr(play.get("posteam"))
        defteam = normalize_team_abbr(play.get("defteam"))

        if _is_flag(play.get("pass_attempt")) and not _is_flag(play.get("sack")):
            passer = _clean_str(play.get("passer_player_name"))
            if passer:
                st = passing[(passer, posteam)]
                st["att"] += 1
                if _is_flag(play.get("complete_pass")):
                    st["comp"] += 1
                    st["yds"] += _to_int(play.get("passing_yards")) or 0
                if _is_flag(play.get("pass_touchdown")):
                    st["tds"] += 1
                if _is_flag(play.get("interception")):
                    st["ints"] += 1

        if _is_flag(play.get("complete_pass")):
            receiver = _clean_str(play.get("receiver_player_name"))
            if receiver:
                st = receiving[(receiver, posteam)]
                st["rec"] += 1
                st["yds"] += _to_int(play.get("receiving_yards")) or 0
                if _is_flag(play.get("pass_touchdown")):
                    st["tds"] += 1

        if _is_flag(play.get("rush_attempt")):
            rusher = _clean_str(play.get("rusher_player_name"))
            if rusher:
                st = rushing[(rusher, posteam)]
                st["yds"] += _to_int(play.get("rushing_yards")) or 0
                if _is_flag(play.get("rush_touchdown")):
                    st["tds"] += 1

        if _is_flag(play.get("sack")):
            sacker = _clean_str(play.get("sack_player_name"))
            if sacker:
                def_sacks[(sacker, defteam)] += 1.0
            else:
                for col in ("half_sack_1_player_name", "half_sack_2_player_name"):
                    half = _clean_str(play.get(col))
                    if half:
                        def_sacks[(half, defteam)] += 0.5

        if _is_flag(play.get("interception")):
            interceptor = _clean_str(play.get("interception_player_name"))
            if interceptor:
                def_ints[(interceptor, defteam)] += 1

        if _is_flag(play.get("touchdown")):
            td_team = normalize_team_abbr(play.get("td_team"))
            td_player = _clean_str(play.get("td_player_name"))
            if td_player and td_team and td_team == defteam:
                def_tds[(td_player, defteam)] += 1

    best_rtg: float | None = None
    candidates: list[dict[str, Any]] = []

    for (name, team), st in passing.items():
        rtg = passer_rating(st["comp"], st["att"], st["yds"], st["tds"], st["ints"])
        if st["att"] >= MIN_PASSING_ATTEMPTS and rtg is not None:
            best_rtg = rtg if best_rtg is None else max(best_rtg, rtg)
        perf = _passing_performance(name, team, st["yds"], st["tds"], st["ints"], st["att"], rtg)
        if perf is not None:
            candidates.append(perf)

    for (name, team), st in rushing.items():
        perf = _rushing_performance(name, team, st["yds"], st["tds"])
        if perf is not None:
            candidates.append(perf)

    for (name, team), st in receiving.items():
        perf = _receiving_performance(name, team, st["rec"], st["yds"], st["tds"])
        if perf is not None:
            candidates.append(perf)

    for key in set(def_sacks.keys()) | set(def_tds.keys()):
        name, team = key
        s_val = def_sacks.get(key, 0.0)
        td_val = def_tds.get(key, 0)
        if s_val >= 2.0 or td_val >= 1:
            candidates.append(_defensive_performance(name, team, s_val, 0, td_val))

    for (name, team), picks in def_ints.items():
        td_val = def_tds.get((name, team), 0)
        if picks >= 2 or td_val >= 1:
            candidates.append(_interception_performance(name, team, picks, td_val))

    return best_rtg, _dedupe_performances(candidates)


def _passing_performance(
    name: str,
    team: str,
    yards: int,
    tds: int,
    ints: int,
    attempts: int,
    rtg: float | None,
) -> dict[str, Any] | None:
    standout = (
        yards >= 300
        or tds >= 3
        or (rtg is not None and rtg >= 115.0 and attempts >= MIN_PASSING_ATTEMPTS)
    )
    if not standout or ints >= 3:
        return None
    quality = (
        0.4 * _ramp(yards, 250.0, 400.0)
        + 0.4 * _ramp(tds, 2.0, 5.0)
        + 0.2 * (_ramp(rtg, 90.0, 150.0) if rtg is not None else 0.0)
    )
    parts = [f"{yards} YDS"]
    if tds > 0:
        parts.append(f"{tds} TD")
    if ints > 0:
        parts.append(f"{ints} INT")
    if rtg is not None:
        parts.append(f"{rtg:.1f} RTG")
    return {
        "playerName": name,
        "teamAbbreviation": team,
        "category": "PASSING",
        "statLine": " · ".join(parts),
        "rating": round(quality, 4),
    }


def _rushing_performance(name: str, team: str, yards: int, tds: int) -> dict[str, Any] | None:
    if yards < 100 and tds < 2:
        return None
    quality = 0.6 * _ramp(yards, 80.0, 190.0) + 0.4 * _ramp(tds, 1.0, 3.0)
    parts = [f"{yards} YDS"]
    if tds > 0:
        parts.append(f"{tds} TD")
    return {
        "playerName": name,
        "teamAbbreviation": team,
        "category": "RUSHING",
        "statLine": " · ".join(parts),
        "rating": round(quality, 4),
    }


def _receiving_performance(
    name: str, team: str, receptions: int, yards: int, tds: int
) -> dict[str, Any] | None:
    if yards < 100 and tds < 2:
        return None
    quality = 0.6 * _ramp(yards, 80.0, 190.0) + 0.4 * _ramp(tds, 1.0, 3.0)
    parts: list[str] = []
    if receptions > 0:
        parts.append(f"{receptions} REC")
    parts.append(f"{yards} YDS")
    if tds > 0:
        parts.append(f"{tds} TD")
    return {
        "playerName": name,
        "teamAbbreviation": team,
        "category": "RECEIVING",
        "statLine": " · ".join(parts),
        "rating": round(quality, 4),
    }


def _defensive_performance(
    name: str, team: str, sacks: float, tackles: int, tds: int
) -> dict[str, Any]:
    quality = 0.7 * _ramp(sacks, 1.0, 3.5) + 0.3 * _ramp(tds, 0.0, 1.0)
    parts: list[str] = []
    if sacks > 0:
        sack_label = str(int(sacks)) if sacks.is_integer() else f"{sacks:.1f}"
        parts.append(f"{sack_label} SACKS")
    if tackles > 0:
        parts.append(f"{tackles} TCK")
    if tds > 0:
        parts.append(f"{tds} TD")
    return {
        "playerName": name,
        "teamAbbreviation": team,
        "category": "DEFENSE",
        "statLine": " · ".join(parts),
        "rating": round(quality, 4),
    }


def _interception_performance(name: str, team: str, picks: int, tds: int) -> dict[str, Any]:
    quality = 0.6 * _ramp(picks, 1.0, 3.0) + 0.4 * _ramp(tds, 0.0, 1.0)
    parts: list[str] = []
    if picks > 0:
        parts.append(f"{picks} INT")
    if tds > 0:
        parts.append(f"{tds} TD")
    return {
        "playerName": name,
        "teamAbbreviation": team,
        "category": "DEFENSE",
        "statLine": " · ".join(parts),
        "rating": round(quality, 4),
    }


def _dedupe_performances(candidates: list[dict[str, Any]]) -> list[dict[str, Any]]:
    ordered = sorted(
        candidates,
        key=lambda p: (-p["rating"], p["playerName"], p["teamAbbreviation"]),
    )
    seen: set[tuple[str, str]] = set()
    result: list[dict[str, Any]] = []
    for perf in ordered:
        key = (perf["playerName"], perf["teamAbbreviation"])
        if key not in seen:
            seen.add(key)
            result.append(perf)
    return result


def _compute_team_records(
    season_games: list[dict[str, Any]],
) -> tuple[dict[tuple[str, str], tuple[int, int, int]], dict[tuple[str, str], str]]:
    """Computes pre-game and display W-L(-T) records for every team in every game."""
    standings: dict[str, list[int]] = defaultdict(lambda: [0, 0, 0])
    pre_records: dict[tuple[str, str], tuple[int, int, int]] = {}
    post_records: dict[tuple[str, str], tuple[int, int, int]] = {}
    pending_games: list[tuple[str, str, str]] = []

    for row in season_games:
        game_id = _clean_str(row.get("game_id"))
        if not game_id:
            continue
        home = normalize_team_abbr(row.get("home_team"))
        away = normalize_team_abbr(row.get("away_team"))
        if not home or not away:
            continue
        home_pre = tuple(standings[home])
        away_pre = tuple(standings[away])
        pre_records[(game_id, home)] = (home_pre[0], home_pre[1], home_pre[2])
        pre_records[(game_id, away)] = (away_pre[0], away_pre[1], away_pre[2])

        home_score = _to_int(row.get("home_score"))
        away_score = _to_int(row.get("away_score"))
        is_regular = (_clean_str(row.get("game_type")) or "").upper() == "REG"

        if home_score is not None and away_score is not None:
            if is_regular:
                if home_score > away_score:
                    standings[home][0] += 1
                    standings[away][1] += 1
                elif away_score > home_score:
                    standings[away][0] += 1
                    standings[home][1] += 1
                else:
                    standings[home][2] += 1
                    standings[away][2] += 1
            post_records[(game_id, home)] = tuple(standings[home])  # type: ignore[assignment]
            post_records[(game_id, away)] = tuple(standings[away])  # type: ignore[assignment]
        else:
            pending_games.append((game_id, home, away))

    display_records: dict[tuple[str, str], str] = {}
    for key, rec in post_records.items():
        display_records[key] = _format_record(rec)
    for game_id, home, away in pending_games:
        display_records[(game_id, home)] = _format_record(tuple(standings[home]))  # type: ignore[arg-type]
        display_records[(game_id, away)] = _format_record(tuple(standings[away]))  # type: ignore[arg-type]

    return pre_records, display_records


def _format_record(record: tuple[int, int, int]) -> str:
    wins, losses, ties = record
    return f"{wins}-{losses}-{ties}" if ties > 0 else f"{wins}-{losses}"


def _resolve_current_week(
    season: int,
    week_start_dates: dict[tuple[int, str, int], date],
    now_utc: datetime,
) -> dict[str, Any]:
    if not week_start_dates:
        return estimate_week(now_utc)
    today_et = now_utc.astimezone(NFL_TIMEZONE).date()
    ordered = sorted(
        week_start_dates.items(),
        key=lambda item: (item[0][0], PHASE_ORDER[item[0][1]], item[0][2]),
    )
    chosen = ordered[0][0]
    for week_key, start_date in ordered:
        if start_date <= today_et:
            chosen = week_key
        else:
            break
    return {"year": chosen[0], "phase": chosen[1], "number": chosen[2]}


def _index_teams(team_rows: Iterable[dict[str, Any]]) -> dict[str, dict[str, Any]]:
    """Indexes team metadata by current abbreviation.

    nflverse also lists relocated franchises (OAK, SD, STL...) as separate rows. Those must never
    shadow the current franchise row, whatever the file order: they only fill a gap when the
    current abbreviation is missing altogether.
    """
    indexed: dict[str, dict[str, Any]] = {}
    historical: dict[str, dict[str, Any]] = {}
    for row in team_rows:
        raw = (_clean_str(row.get("team_abbr")) or "").upper()
        if not raw:
            continue
        current = TEAM_ABBR_ALIASES.get(raw, raw)
        if raw == current:
            indexed[current] = row
        else:
            historical.setdefault(current, row)
    for abbr, row in historical.items():
        indexed.setdefault(abbr, row)
    return indexed


def _build_team(abbr: str, meta: dict[str, Any], record: str | None) -> dict[str, Any]:
    team: dict[str, Any] = {
        "id": abbr,
        "abbreviation": abbr,
        "displayName": _clean_str(meta.get("team_name")) or abbr,
        "shortName": _clean_str(meta.get("team_nick")) or abbr,
    }
    logo = (
        _clean_str(meta.get("team_logo_espn"))
        or _clean_str(meta.get("team_logo_squared"))
        or _clean_str(meta.get("team_logo_wikipedia"))
    )
    if logo:
        team["logoUrl"] = logo
    primary = _clean_hex_color(meta.get("team_color"))
    if primary:
        team["primaryColor"] = primary
    secondary = _clean_hex_color(meta.get("team_color2"))
    if secondary:
        team["secondaryColor"] = secondary
    if record:
        team["record"] = record
    return team


def _group_pbp_by_game(pbp_rows: Iterable[dict[str, Any]]) -> dict[str, list[dict[str, Any]]]:
    grouped: dict[str, list[dict[str, Any]]] = defaultdict(list)
    for row in pbp_rows:
        game_id = _clean_str(row.get("game_id"))
        if game_id:
            grouped[game_id].append(row)
    return grouped


def _group_player_stats(
    player_stat_rows: Iterable[dict[str, Any]],
    season: int,
) -> dict[tuple[int, str], list[dict[str, Any]]]:
    grouped: dict[tuple[int, str], list[dict[str, Any]]] = defaultdict(list)
    for row in player_stat_rows:
        row_season = _to_int(row.get("season"))
        if row_season is not None and row_season != season:
            continue
        week = _to_int(row.get("week"))
        team = normalize_team_abbr(row.get("team") or row.get("recent_team"))
        if week is not None and team:
            grouped[(week, team)].append(row)
    return grouped


def _schedule_week(row: dict[str, Any]) -> dict[str, Any] | None:
    season = _to_int(row.get("season"))
    if season is None or season <= 0:
        return None
    game_type = (_clean_str(row.get("game_type")) or "").upper()
    if game_type == "REG":
        number = _to_int(row.get("week"))
        if number is None or number <= 0:
            return None
        return {"year": season, "phase": "REGULAR", "number": number}
    mapped = GAME_TYPE_TO_WEEK.get(game_type)
    if mapped is None:
        return None
    return {"year": season, "phase": mapped[0], "number": mapped[1]}


def _schedule_sort_key(row: dict[str, Any]) -> tuple[int, int, str, str, str]:
    week = _schedule_week(row)
    phase_ord = PHASE_ORDER[week["phase"]] if week else 99
    week_num = week["number"] if week else 99
    return (
        phase_ord,
        week_num,
        _clean_str(row.get("gameday")) or "",
        _clean_str(row.get("gametime")) or "13:00",
        _clean_str(row.get("game_id")) or "",
    )


def _parse_kickoff(
    gameday: Any, gametime: Any
) -> tuple[datetime | None, datetime | None]:
    day_str = _clean_str(gameday)
    if not day_str:
        return None, None
    time_str = _clean_str(gametime) or "13:00"
    if len(time_str) == 4 and ":" in time_str:
        time_str = "0" + time_str
    try:
        local = datetime.fromisoformat(f"{day_str}T{time_str}").replace(tzinfo=NFL_TIMEZONE)
    except ValueError:
        try:
            local = datetime.fromisoformat(f"{day_str}T13:00").replace(tzinfo=NFL_TIMEZONE)
        except ValueError:
            return None, None
    return local.astimezone(timezone.utc), local


def _format_iso_utc(dt: datetime) -> str:
    return dt.astimezone(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def _ramp(value: float, low: float, high: float) -> float:
    if not math.isfinite(value) or value <= low:
        return 0.0
    if value >= high:
        return 1.0
    return (value - low) / (high - low)


def _clean_str(value: Any) -> str | None:
    if value is None:
        return None
    if isinstance(value, float) and math.isnan(value):
        return None
    text = str(value).strip()
    if not text or text.lower() in ("na", "nan", "none"):
        return None
    return text


def _clean_hex_color(value: Any) -> str | None:
    text = _clean_str(value)
    if not text:
        return None
    cleaned = text.lstrip("#")
    return cleaned if len(cleaned) == 6 else None


def _to_int(value: Any) -> int | None:
    if value is None or isinstance(value, bool):
        return int(value) if isinstance(value, bool) else None
    if isinstance(value, int):
        return value
    if isinstance(value, float):
        return None if not math.isfinite(value) else int(round(value))
    text = _clean_str(value)
    if not text:
        return None
    try:
        return int(float(text))
    except ValueError:
        return None


def _to_float(value: Any) -> float | None:
    if value is None or isinstance(value, bool):
        return float(value) if isinstance(value, bool) else None
    if isinstance(value, (int, float)):
        f = float(value)
        return f if math.isfinite(f) else None
    text = _clean_str(value)
    if not text:
        return None
    try:
        f = float(text)
        return f if math.isfinite(f) else None
    except ValueError:
        return None


def _is_flag(value: Any) -> bool:
    if isinstance(value, bool):
        return value
    num = _to_float(value)
    return num is not None and num >= 1.0
