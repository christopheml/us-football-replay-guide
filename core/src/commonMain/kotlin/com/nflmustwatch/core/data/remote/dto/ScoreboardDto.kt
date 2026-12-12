package com.nflmustwatch.core.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class ScoreboardDto(
    val season: SeasonDto? = null,
    val week: WeekDto? = null,
    val events: List<EventDto> = emptyList(),
)

@Serializable
internal data class SeasonDto(val year: Int = 0, val type: Int = 2)

@Serializable
internal data class WeekDto(val number: Int = 0)

@Serializable
internal data class EventDto(
    @Serializable(with = FlexibleStringSerializer::class) val id: String = "",
    val date: String? = null,
    val name: String? = null,
    val shortName: String? = null,
    val season: SeasonDto? = null,
    val week: WeekDto? = null,
    val competitions: List<CompetitionDto> = emptyList(),
)

@Serializable
internal data class CompetitionDto(
    val date: String? = null,
    val neutralSite: Boolean = false,
    val conferenceCompetition: Boolean = false,
    val venue: VenueDto? = null,
    val status: StatusDto? = null,
    val competitors: List<CompetitorDto> = emptyList(),
    val broadcasts: List<BroadcastDto> = emptyList(),
)

@Serializable
internal data class VenueDto(val fullName: String? = null)

@Serializable
internal data class BroadcastDto(
    // `/scoreboard` sends a plain string, `/summary` an object: the flexible reader takes both.
    @Serializable(with = FlexibleStringSerializer::class) val market: String? = null,
    val names: List<String> = emptyList(),
)

@Serializable
internal data class StatusDto(
    val displayClock: String? = null,
    val period: Int = 0,
    val type: StatusTypeDto? = null,
)

@Serializable
internal data class StatusTypeDto(
    val name: String? = null,
    val state: String? = null,
    val completed: Boolean = false,
    val detail: String? = null,
    val shortDetail: String? = null,
)

@Serializable
internal data class CompetitorDto(
    @Serializable(with = FlexibleStringSerializer::class) val id: String = "",
    val homeAway: String? = null,
    val winner: Boolean? = null,
    @Serializable(with = FlexibleStringSerializer::class) val score: String = "",
    val team: TeamDto? = null,
    val records: List<RecordDto> = emptyList(),
)

@Serializable
internal data class RecordDto(
    val name: String? = null,
    val type: String? = null,
    val summary: String? = null,
)

@Serializable
internal data class TeamDto(
    @Serializable(with = FlexibleStringSerializer::class) val id: String = "",
    val abbreviation: String? = null,
    val displayName: String? = null,
    val shortDisplayName: String? = null,
    val name: String? = null,
    val location: String? = null,
    val color: String? = null,
    val alternateColor: String? = null,
    val logo: String? = null,
    val logos: List<LogoDto> = emptyList(),
)

@Serializable
internal data class LogoDto(val href: String? = null, val rel: List<String> = emptyList())

@Serializable
internal data class SeasonWeeksDto(
    @SerialName("leagues") val leagues: List<LeagueDto> = emptyList(),
)

@Serializable
internal data class LeagueDto(val calendar: List<CalendarEntryDto> = emptyList())

@Serializable
internal data class CalendarEntryDto(
    val label: String? = null,
    @Serializable(with = FlexibleStringSerializer::class) val value: String = "",
    val startDate: String? = null,
    val endDate: String? = null,
    val entries: List<CalendarSubEntryDto> = emptyList(),
)

@Serializable
internal data class CalendarSubEntryDto(
    val label: String? = null,
    @Serializable(with = FlexibleStringSerializer::class) val value: String = "",
    val startDate: String? = null,
    val endDate: String? = null,
)
