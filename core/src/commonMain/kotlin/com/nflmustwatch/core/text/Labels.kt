package com.nflmustwatch.core.text

import com.nflmustwatch.core.model.ActionVerdict
import com.nflmustwatch.core.model.Highlight
import com.nflmustwatch.core.model.HighlightKind
import com.nflmustwatch.core.model.InterestCriterion
import com.nflmustwatch.core.model.InterestTier
import com.nflmustwatch.core.model.SeasonPhase
import com.nflmustwatch.core.model.SeasonWeek

/**
 * Wording shared by every front end (the app and the command line), so a rating reads the same
 * everywhere. Only [highlight] describes how a game went; the rest never reveals a result.
 */
object Labels {

    fun tier(tier: InterestTier): String = when (tier) {
        InterestTier.MUST_WATCH -> "À ne pas manquer"
        InterestTier.RECOMMENDED -> "Vaut le coup"
        InterestTier.DECENT -> "Correct"
        InterestTier.SKIPPABLE -> "Zappable"
    }

    /** Spoiler-free verdict wording for the cumulative action scorer. */
    fun verdict(verdict: ActionVerdict): String = when (verdict) {
        ActionVerdict.WATCH_THREE_STARS -> "À voir ★★★"
        ActionVerdict.WATCH_TWO_STARS -> "À voir ★★"
        ActionVerdict.WATCH_ONE_STAR -> "À voir ★"
        ActionVerdict.HIGHLIGHTS_ONLY -> "Highlights uniquement"
        ActionVerdict.SKIP -> "À zapper"
    }

    fun criterion(criterion: InterestCriterion): String = when (criterion) {
        InterestCriterion.DRAMA -> "Suspense"
        InterestCriterion.SCORING -> "Points"
        InterestCriterion.BIG_PLAYS -> "Actions décisives"
        InterestCriterion.DEFENSE -> "Défense"
        InterestCriterion.STAR_POWER -> "Performances"
        InterestCriterion.STAKES -> "Enjeu"
    }

    fun week(week: SeasonWeek): String = when (week.phase) {
        SeasonPhase.PRESEASON -> "Préseason ${week.number}"

        SeasonPhase.REGULAR -> "Semaine ${week.number}"

        SeasonPhase.POSTSEASON -> when (week.number) {
            1 -> "Wild Card"
            2 -> "Tour de division"
            3 -> "Finales de conférence"
            4 -> "Pro Bowl"
            else -> "Super Bowl"
        }
    }

    /** Wording for one reason behind a rating, for revealed games only. */
    fun highlight(highlight: Highlight): String {
        val amount = highlight.amount ?: 0
        return when (highlight.kind) {
            HighlightKind.OVERTIME -> "Prolongation"

            HighlightKind.LEAD_CHANGES -> "$amount changements de leader"

            HighlightKind.CLOSE_FINISH -> "Fin serrée"

            HighlightKind.DECIDED_LATE -> "Décidé dans les deux dernières minutes"

            HighlightKind.COMEBACK -> "Remontée de $amount points"

            HighlightKind.SHOOTOUT -> "Festival offensif · $amount points"

            HighlightKind.BIG_PLAYS -> "$amount actions explosives"

            HighlightKind.RETURN_TOUCHDOWN ->
                if (amount > 1) "$amount touchdowns sur retour" else "Touchdown sur retour"

            HighlightKind.TURNOVER_FEST -> "$amount turnovers"

            HighlightKind.SACK_FEST -> "$amount sacks"

            HighlightKind.NAIL_BITER_WIN_PROBABILITY ->
                "Retournement à $amount % de win probability"

            HighlightKind.PLAYOFF_GAME -> "Match de playoffs"

            HighlightKind.PRIMETIME -> "Prime time"

            HighlightKind.STAR_PERFORMANCE -> buildString {
                append(highlight.playerName ?: "")
                highlight.teamAbbreviation?.takeIf { it.isNotBlank() }?.let { append(" ($it)") }
                highlight.statLine?.let { append(" · $it") }
            }.trim()

            HighlightKind.BLOWOUT -> "Écart final de $amount points"
        }
    }
}
