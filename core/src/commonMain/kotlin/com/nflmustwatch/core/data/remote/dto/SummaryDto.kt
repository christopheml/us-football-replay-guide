package com.nflmustwatch.core.data.remote.dto

import kotlinx.serialization.Serializable

@Serializable
internal data class SummaryDto(
    val header: HeaderDto? = null,
    val boxscore: BoxScoreDto? = null,
    val scoringPlays: List<ScoringPlayDto> = emptyList(),
    val winprobability: List<WinProbabilityDto> = emptyList(),
    val drives: DrivesDto? = null,
)

@Serializable
internal data class HeaderDto(
    @Serializable(with = FlexibleStringSerializer::class) val id: String = "",
    val season: SeasonDto? = null,
    val week: Int = 0,
    val competitions: List<CompetitionDto> = emptyList(),
)

@Serializable
internal data class BoxScoreDto(
    val teams: List<BoxScoreTeamDto> = emptyList(),
    val players: List<BoxScorePlayersDto> = emptyList(),
)

@Serializable
internal data class BoxScoreTeamDto(
    val team: TeamDto? = null,
    val statistics: List<TeamStatDto> = emptyList(),
)

@Serializable
internal data class TeamStatDto(
    val name: String? = null,
    val label: String? = null,
    val displayValue: String? = null,
)

@Serializable
internal data class BoxScorePlayersDto(
    val team: TeamDto? = null,
    val statistics: List<PlayerStatGroupDto> = emptyList(),
)

@Serializable
internal data class PlayerStatGroupDto(
    /** `passing`, `rushing`, `receiving`, `defensive`, `interceptions`, ... */
    val name: String? = null,
    val labels: List<String> = emptyList(),
    val athletes: List<AthleteStatsDto> = emptyList(),
)

@Serializable
internal data class AthleteStatsDto(
    val athlete: AthleteDto? = null,
    val stats: List<String> = emptyList(),
)

@Serializable
internal data class AthleteDto(
    @Serializable(with = FlexibleStringSerializer::class) val id: String = "",
    val displayName: String? = null,
    val shortName: String? = null,
)

@Serializable
internal data class ScoringPlayDto(
    val type: PlayTypeDto? = null,
    val text: String? = null,
    val awayScore: Int = 0,
    val homeScore: Int = 0,
    val period: PeriodDto? = null,
    val clock: ClockDto? = null,
    val team: TeamDto? = null,
    val scoringType: ScoringTypeDto? = null,
)

@Serializable
internal data class ScoringTypeDto(
    val name: String? = null,
    val displayName: String? = null,
    val abbreviation: String? = null,
)

@Serializable
internal data class PlayTypeDto(val text: String? = null, val abbreviation: String? = null)

@Serializable
internal data class PeriodDto(val number: Int = 0)

@Serializable
internal data class ClockDto(val displayValue: String? = null, val value: Double? = null)

@Serializable
internal data class WinProbabilityDto(
    val homeWinPercentage: Double = 0.0,
    val tiePercentage: Double = 0.0,
    val secondsLeft: Int = 0,
    @Serializable(with = FlexibleStringSerializer::class) val playId: String? = null,
)

@Serializable
internal data class DrivesDto(
    val previous: List<DriveDto> = emptyList(),
    val current: DriveDto? = null,
)

@Serializable
internal data class DriveDto(val plays: List<PlayDto> = emptyList())

@Serializable
internal data class PlayDto(
    @Serializable(with = FlexibleStringSerializer::class) val id: String? = null,
    val type: PlayTypeDto? = null,
    val text: String? = null,
    val statYardage: Int = 0,
    val scoringPlay: Boolean = false,
    val isPenalty: Boolean = false,
    val isTurnover: Boolean = false,
    val period: PeriodDto? = null,
    val clock: ClockDto? = null,
    val start: PlaySpotDto? = null,
    val end: PlaySpotDto? = null,
)

@Serializable
internal data class PlaySpotDto(
    val down: Int? = null,
    val distance: Int? = null,
    val team: PlayTeamRefDto? = null,
)

@Serializable
internal data class PlayTeamRefDto(
    @Serializable(with = FlexibleStringSerializer::class) val id: String = "",
)
