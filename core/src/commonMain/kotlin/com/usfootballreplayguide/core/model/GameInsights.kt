package com.usfootballreplayguide.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class PerformanceCategory { PASSING, RUSHING, RECEIVING, DEFENSE }

/** A standout individual line, e.g. `342 YDS, 4 TD, 138.5 RTG`. */
@Serializable
data class StandoutPerformance(
    val playerName: String,
    val teamAbbreviation: String,
    val category: PerformanceCategory,
    val statLine: String,
    /** 0.0..1.0 — how exceptional the line is, used by the star power criterion. */
    val rating: Double,
)

/**
 * The raw, objective facts extracted from a finished game's box score and play-by-play. The
 * scoring engine turns these into an [ActionScore]; keeping the two apart makes the weights
 * easy to tune and to unit test.
 *
 * Fields are nullable when the upstream feed did not provide the underlying data, so that a
 * partially available box score still produces a sensible score.
 */
@Serializable
data class GameInsights(
    val gameId: String,
    val totalPoints: Int,
    val finalMargin: Int,
    val wentToOvertime: Boolean = false,
    val leadChanges: Int = 0,
    val timesTied: Int = 0,
    /** Largest deficit the eventual winner came back from. */
    val largestComeback: Int = 0,
    /** The winning score came in the last two minutes of regulation, or in overtime. */
    val decidedLate: Boolean = false,
    val touchdowns: Int? = null,
    /** Interception, fumble, punt and kickoff return touchdowns. */
    val returnTouchdowns: Int? = null,
    /** Touchdowns of 40+ yards. */
    val longTouchdowns: Int? = null,
    /** Scrimmage plays of 30+ yards. */
    val bigPlays: Int? = null,
    /** Scrimmage plays of 20+ yards, [bigPlays] included. */
    val explosivePlays: Int? = null,
    val turnovers: Int? = null,
    val sacks: Int? = null,
    /** Sum of absolute win probability swings across the game (ESPN's "excitement index"). */
    val excitementIndex: Double? = null,
    /** Largest win probability swing on a single play, 0.0..1.0. */
    val biggestSwing: Double? = null,
    val bestPasserRating: Double? = null,
    val standoutPerformances: List<StandoutPerformance> = emptyList(),
    val isPostseason: Boolean = false,
    val isPrimetime: Boolean = false,
    val isConferenceGame: Boolean = false,
    /** Both teams had a winning record going into the game. */
    val bothTeamsWinning: Boolean = false,
    /** Accepted penalties per team (e.g. `[7, 10]`). */
    val teamPenalties: List<Int>? = null,
    /** Punts per team (e.g. `[4, 5]`). */
    val teamPunts: List<Int>? = null,
    /** Passes defended (including batted balls) across both defenses. */
    val passesDefended: Int? = null,
    /** Failed 4th-down conversion attempts across both teams (turnovers on downs). */
    val turnoversOnDowns: Int? = null,
    /** Successful 4th-down conversions with more than 2 yards to go. */
    val longFourthDownConversions: Int? = null,
    /** Made field goals of 50+ yards. */
    val longFieldGoals: Int? = null,
    /** Safeties scored in the game. */
    val safeties: Int? = null,
    /** Share (0.0..1.0) of Q4/OT win-probability samples staying inside 10%..90%. */
    val competitiveQ4Fraction: Double? = null,
)
