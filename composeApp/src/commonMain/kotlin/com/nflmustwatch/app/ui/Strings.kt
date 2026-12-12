package com.nflmustwatch.app.ui

import com.nflmustwatch.core.data.settings.ActionDigestMinimum
import com.nflmustwatch.core.data.settings.ScoringMode
import com.nflmustwatch.core.model.InterestCriterion
import com.nflmustwatch.core.model.SeasonPhase
import com.nflmustwatch.core.model.SeasonWeek
import com.nflmustwatch.core.text.Labels

/**
 * The app's own wording; labels shared with other front ends live in `core`'s `Labels`. Nothing
 * here may reveal a result.
 */
@Suppress("ktlint:standard:property-naming") // Read like string resources, not constants.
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
    const val emptyMustWatch =
        "Rien de marquant sur la période. Revenez après la prochaine journée."
    const val loadError = "Impossible de charger le calendrier. Vérifiez votre connexion."
    const val retry = "Réessayer"

    const val settingsSpoilerTitle = "Sans spoiler"
    const val settingsSpoilerSubtitle =
        "Masque les scores et les résultats tant que vous ne les demandez pas."
    const val settingsScoringTitle = "Système de notation"
    const val settingsScoringSubtitle =
        "Choisissez entre le scoring par actions (À voir ★ / Highlights) et la note classique /100."
    const val settingsDigestTitle = "Notification du matin"
    const val settingsDigestSubtitle =
        "Un résumé des matchs de la veille qui valent le coup, sans révéler les scores."
    const val settingsDigestHour = "Heure d'envoi"
    const val settingsThreshold = "Seuil d'intérêt"
    const val settingsThresholdSubtitle =
        "Score minimum pour qu'un match apparaisse dans la notification."
    const val settingsActionThreshold = "Palier minimum"
    const val settingsActionThresholdSubtitle =
        "Verdict minimum pour qu'un match apparaisse dans la notification."
    const val settingsAbout = "Données : ESPN. Les notes sont calculées sur l'appareil."

    const val breakdownTitle = "Détail de la note"
    const val actionBreakdownTitle = "Détail du scoring"
    const val actionPositivesTitle = "Actions positives"
    const val actionNegativesTitle = "Pénalités"
    const val actionBlowoutCapped = "Plafonné en highlights (match non disputé jusqu'au bout)"
    const val revealedHighlightsTitle = "Faits marquants"

    fun scoringModeLabel(mode: ScoringMode): String = when (mode) {
        ScoringMode.ACTION -> "Actions (★ / Highlights)"
        ScoringMode.CLASSIC -> "Classique (/100)"
    }

    fun actionDigestMinimumLabel(minimum: ActionDigestMinimum): String = when (minimum) {
        ActionDigestMinimum.THREE_STARS -> "À voir ★★★"
        ActionDigestMinimum.TWO_STARS -> "À voir ★★+"
        ActionDigestMinimum.ONE_STAR -> "À voir ★+"
        ActionDigestMinimum.HIGHLIGHTS -> "Highlights inclus"
    }

    fun missingActionSignals(signals: List<String>): String =
        "Données ESPN absentes pour : ${signals.joinToString(", ")}."
    const val gameInfoTitle = "Informations"
    const val venueLabel = "Stade"
    const val broadcastLabel = "Diffusion"
    const val kickoffLabel = "Coup d'envoi"

    fun weekShort(week: SeasonWeek): String = when (week.phase) {
        SeasonPhase.PRESEASON -> {
            "PS ${week.number}"
        }

        SeasonPhase.REGULAR -> {
            "S${week.number}"
        }

        SeasonPhase.POSTSEASON -> {
            when (week.number) {
                1 -> "WC"
                2 -> "Div"
                3 -> "Conf"
                4 -> "PB"
                else -> "SB"
            }
        }
    }

    /** Explains the asterisk: which families of stats ESPN never published for this game. */
    fun partialStats(missing: List<InterestCriterion>): String {
        val names = missing.joinToString(", ") { Labels.criterion(it).lowercase() }
        return "* Note calculée sans les statistiques $names, absentes chez ESPN."
    }

    fun gamesPlayed(count: Int): String = if (count <=
        1
    ) {
        "$count match joué"
    } else {
        "$count matchs joués"
    }

    fun digestTitle(count: Int): String = when {
        count <= 0 -> "Rien à signaler hier"
        count == 1 -> "1 match à voir hier"
        else -> "$count matchs à voir hier"
    }

    fun digestSummary(games: List<String>): String = games.joinToString(" · ")
}
