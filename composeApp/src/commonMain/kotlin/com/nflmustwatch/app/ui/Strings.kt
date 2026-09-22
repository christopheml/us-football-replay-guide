package com.nflmustwatch.app.ui

import com.nflmustwatch.core.model.Highlight
import com.nflmustwatch.core.model.HighlightKind
import com.nflmustwatch.core.model.InterestCriterion
import com.nflmustwatch.core.model.InterestTier
import com.nflmustwatch.core.model.SeasonPhase
import com.nflmustwatch.core.model.SeasonWeek

/**
 * All user facing wording, in one place. Nothing here may reveal a result: the highlight labels
 * in particular are written so that a rating can be read without learning who won.
 */
object Strings {

    const val appName = "NFL Must Watch"
    const val tabSchedule = "Calendrier"
    const val tabMustWatch = "À voir"
    const val settings = "Réglages"
    const val back = "Retour"
    const val refresh = "Actualiser"

    const val spoilerFreeOn = "Mode sans spoiler"
    const val revealScore = "Voir le score"
    const val hideScore = "Masquer le score"
    const val scoreHidden = "Score masqué"
    const val rating = "Intérêt"
    const val ratingPending = "Calcul en cours…"
    const val notRatedYet = "Pas encore noté"
    const val upcoming = "À venir"
    const val live = "En direct"
    const val finished = "Terminé"
    const val postponed = "Reporté"

    const val emptyWeek = "Aucun match pour cette semaine."
    const val emptyMustWatch = "Rien de marquant sur la période. Revenez après la prochaine journée."
    const val loadError = "Impossible de charger le calendrier. Vérifiez votre connexion."
    const val retry = "Réessayer"

    const val settingsSpoilerTitle = "Sans spoiler"
    const val settingsSpoilerSubtitle =
        "Masque les scores et les résultats tant que vous ne les demandez pas."
    const val settingsDigestTitle = "Notification du matin"
    const val settingsDigestSubtitle =
        "Un résumé des matchs de la veille qui valent le coup, sans révéler les scores."
    const val settingsDigestHour = "Heure d'envoi"
    const val settingsThreshold = "Seuil d'intérêt"
    const val settingsThresholdSubtitle =
        "Score minimum pour qu'un match apparaisse dans la notification."
    const val settingsAbout = "Données : ESPN. Les notes sont calculées sur l'appareil."

    const val breakdownTitle = "Détail de la note"
    const val highlightsTitle = "Pourquoi le regarder"
    const val revealedHighlightsTitle = "Faits marquants"
    const val gameInfoTitle = "Informations"
    const val venueLabel = "Stade"
    const val broadcastLabel = "Diffusion"
    const val kickoffLabel = "Coup d'envoi"

    fun tier(tier: InterestTier): String = when (tier) {
        InterestTier.MUST_WATCH -> "À ne pas manquer"
        InterestTier.RECOMMENDED -> "Vaut le coup"
        InterestTier.DECENT -> "Correct"
        InterestTier.SKIPPABLE -> "Zappable"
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

    fun weekShort(week: SeasonWeek): String = when (week.phase) {
        SeasonPhase.PRESEASON -> "PS ${week.number}"
        SeasonPhase.REGULAR -> "S${week.number}"
        SeasonPhase.POSTSEASON -> when (week.number) {
            1 -> "WC"
            2 -> "Div"
            3 -> "Conf"
            4 -> "PB"
            else -> "SB"
        }
    }

    /**
     * Wording for one reason behind a rating. Quantities that would give away the outcome (the
     * final margin, for instance) are deliberately described rather than numbered.
     */
    /** Explains the asterisk: which families of stats ESPN never published for this game. */
    fun partialStats(missing: List<InterestCriterion>): String {
        val names = missing.joinToString(", ") { criterion(it).lowercase() }
        return "* Note calculée sans les statistiques $names, absentes chez ESPN."
    }

    fun highlight(highlight: Highlight): String {
        val amount = highlight.amount ?: 0
        return when (highlight.kind) {
            HighlightKind.SUSPENSE -> "Suspense jusqu'au bout"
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
            HighlightKind.NAIL_BITER_WIN_PROBABILITY -> "Retournement à $amount % de win probability"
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

    fun gamesPlayed(count: Int): String =
        if (count <= 1) "$count match joué" else "$count matchs joués"

    fun digestTitle(count: Int): String = when {
        count <= 0 -> "Rien à signaler hier"
        count == 1 -> "1 match à voir hier"
        else -> "$count matchs à voir hier"
    }

    fun digestSummary(games: List<String>): String = games.joinToString(" · ")
}
