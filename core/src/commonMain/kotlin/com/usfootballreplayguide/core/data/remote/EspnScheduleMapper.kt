package com.usfootballreplayguide.core.data.remote

import com.usfootballreplayguide.core.data.remote.dto.CompetitionDto
import com.usfootballreplayguide.core.data.remote.dto.CompetitorDto
import com.usfootballreplayguide.core.data.remote.dto.EventDto
import com.usfootballreplayguide.core.data.remote.dto.ScoreboardDto
import com.usfootballreplayguide.core.data.remote.dto.TeamDto
import com.usfootballreplayguide.core.domain.SeasonCalendar
import com.usfootballreplayguide.core.model.Game
import com.usfootballreplayguide.core.model.GameResult
import com.usfootballreplayguide.core.model.GameState
import com.usfootballreplayguide.core.model.GameStatus
import com.usfootballreplayguide.core.model.SeasonPhase
import com.usfootballreplayguide.core.model.SeasonWeek
import com.usfootballreplayguide.core.model.Team
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

internal object EspnScheduleMapper {

    fun toGames(scoreboard: ScoreboardDto, fallbackWeek: SeasonWeek? = null): List<Game> =
        scoreboard.events.mapNotNull { event ->
            toGame(event, scoreboard, fallbackWeek)
        }.sortedBy { it.kickoff }

    private fun toGame(
        event: EventDto,
        scoreboard: ScoreboardDto,
        fallbackWeek: SeasonWeek?,
    ): Game? {
        if (event.id.isBlank()) return null
        val competition = event.competitions.firstOrNull() ?: return null
        val kickoff = parseInstant(competition.date ?: event.date) ?: return null
        val home = competition.competitors.firstOrNull { it.homeAway == "home" } ?: return null
        val away = competition.competitors.firstOrNull { it.homeAway == "away" } ?: return null

        val week = SeasonWeek(
            year = event.season?.year?.takeIf { it > 0 }
                ?: scoreboard.season?.year?.takeIf { it > 0 }
                ?: fallbackWeek?.year
                ?: 0,
            phase = event.season?.type?.let(SeasonPhase::fromEspnSeasonTypeOrNull)
                ?: scoreboard.season?.type?.let(SeasonPhase::fromEspnSeasonTypeOrNull)
                ?: fallbackWeek?.phase
                ?: SeasonPhase.REGULAR,
            number = event.week?.number?.takeIf { it > 0 }
                ?: scoreboard.week?.number?.takeIf { it > 0 }
                ?: fallbackWeek?.number
                ?: 0,
        )

        val status = toStatus(competition)
        return Game(
            id = event.id,
            week = week,
            kickoff = kickoff,
            home = home.toTeam(),
            away = away.toTeam(),
            status = status,
            venue = competition.venue?.fullName,
            broadcast = competition.broadcasts
                .firstOrNull { it.market == "national" }
                ?.names?.firstOrNull()
                ?: competition.broadcasts.firstOrNull()?.names?.firstOrNull(),
            isPrimetime = isPrimetime(kickoff),
            isConferenceGame = competition.conferenceCompetition,
            result = toResult(status, home, away),
        )
    }

    private fun toStatus(competition: CompetitionDto): GameStatus {
        val type = competition.status?.type
        val name = type?.name.orEmpty()
        val state = when {
            name.contains("POSTPONED") || name.contains("CANCELED") || name.contains("SUSPENDED") ->
                GameState.POSTPONED

            type?.completed == true -> GameState.FINAL

            type?.state == "in" -> GameState.IN_PROGRESS

            type?.state == "post" -> GameState.FINAL

            else -> GameState.SCHEDULED
        }
        val period = competition.status?.period ?: 0
        return GameStatus(
            state = state,
            period = period,
            displayClock = competition.status?.displayClock,
            wentToOvertime = state == GameState.FINAL && period > 4,
        )
    }

    private fun toResult(
        status: GameStatus,
        home: CompetitorDto,
        away: CompetitorDto,
    ): GameResult? {
        if (status.state != GameState.FINAL) return null
        val homeScore = home.score.toIntOrNull() ?: return null
        val awayScore = away.score.toIntOrNull() ?: return null
        val winnerId = when {
            home.winner == true -> home.team?.id ?: home.id
            away.winner == true -> away.team?.id ?: away.id
            homeScore > awayScore -> home.team?.id ?: home.id
            awayScore > homeScore -> away.team?.id ?: away.id
            else -> null
        }
        return GameResult(homeScore = homeScore, awayScore = awayScore, winnerTeamId = winnerId)
    }

    private fun CompetitorDto.toTeam(): Team {
        val dto = team ?: TeamDto(id = id)
        return dto.toTeam(
            record = records.firstOrNull { it.type == "total" || it.name == "overall" }?.summary
                ?: records.firstOrNull()?.summary,
        )
    }

    fun TeamDto.toTeam(record: String? = null): Team {
        val validLogos = logos.filter { !it.href.isNullOrBlank() }
        val defaultLogo = logo?.takeIf { it.isNotBlank() }
            ?: validLogos.firstOrNull { "default" in it.rel && "dark" !in it.rel }?.href
            ?: validLogos.firstOrNull { "dark" !in it.rel }?.href
            ?: validLogos.firstOrNull()?.href
        val darkLogo = validLogos.firstOrNull { "dark" in it.rel }?.href
        return Team(
            id = id,
            abbreviation = abbreviation ?: shortDisplayName?.take(3)?.uppercase() ?: id,
            displayName = displayName
                ?: listOfNotNull(location, name).joinToString(" ").ifBlank { id },
            shortName = shortDisplayName ?: name ?: abbreviation ?: id,
            logoUrl = defaultLogo,
            darkLogoUrl = darkLogo,
            primaryColor = color,
            secondaryColor = alternateColor,
            record = record,
        )
    }

    /** Night games start at or after 7pm Eastern (Thursday, Sunday and Monday night windows). */
    fun isPrimetime(kickoff: Instant): Boolean =
        kickoff.toLocalDateTime(SeasonCalendar.NflTimeZone).hour >= 19

    /**
     * ESPN sometimes omits the seconds (`2025-09-21T17:00Z`), which strict ISO-8601 parsing
     * rejects, so the missing field is filled in before parsing.
     */
    fun parseInstant(raw: String?): Instant? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        val normalised = if (SHORT_UTC.matches(value)) value.dropLast(1) + ":00Z" else value
        return runCatching { Instant.parse(normalised) }.getOrNull()
    }

    private val SHORT_UTC = Regex("""\d{4}-\d{2}-\d{2}T\d{2}:\d{2}Z""")
}
