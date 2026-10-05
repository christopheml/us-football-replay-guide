package com.nflmustwatch.app.ui

import com.nflmustwatch.core.model.Game
import com.nflmustwatch.core.model.GameState
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * Small hand-rolled French date formatting: `kotlinx-datetime` has no locale aware formatter, and
 * pulling one in per platform is not worth it for two formats.
 */
object Formatting {

    private val weekDays = listOf("lun.", "mar.", "mer.", "jeu.", "ven.", "sam.", "dim.")
    private val months = listOf(
        "janv.", "févr.", "mars", "avr.", "mai", "juin",
        "juil.", "août", "sept.", "oct.", "nov.", "déc.",
    )

    fun dayAndTime(instant: Instant, timeZone: TimeZone = TimeZone.currentSystemDefault()): String {
        val local = instant.toLocalDateTime(timeZone)
        val day = weekDays[local.date.dayOfWeek.ordinal]
        return "$day ${local.date.day} ${months[local.date.month.number - 1]} · ${time(
            instant,
            timeZone,
        )}"
    }

    fun time(instant: Instant, timeZone: TimeZone = TimeZone.currentSystemDefault()): String {
        val local = instant.toLocalDateTime(timeZone)
        return "${local.hour.toString().padStart(
            2,
            '0',
        )}:${local.minute.toString().padStart(2, '0')}"
    }

    fun dayHeader(date: LocalDate): String =
        "${weekDays[date.dayOfWeek.ordinal]} ${date.day} ${months[date.month.number - 1]}"

    fun date(instant: Instant, timeZone: TimeZone = TimeZone.currentSystemDefault()): LocalDate =
        instant.toLocalDateTime(timeZone).date

    /** What to show in place of the score while the game is hidden. */
    fun statusLabel(
        game: Game,
        revealed: Boolean = false,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): String = when (game.status.state) {
        GameState.SCHEDULED -> time(game.kickoff, timeZone)

        GameState.IN_PROGRESS -> buildString {
            append(Strings.live)
            game.status.displayClock?.let { append(" · Q${game.status.period} $it") }
        }

        // "(OT)" says the game was tied after four quarters, so it waits for the reveal.
        GameState.FINAL ->
            if (revealed &&
                game.status.wentToOvertime
            ) {
                "${Strings.finished} (OT)"
            } else {
                Strings.finished
            }

        GameState.POSTPONED -> Strings.postponed
    }

    fun hourLabel(hour: Int): String = "${hour.toString().padStart(2, '0')}:00"
}
