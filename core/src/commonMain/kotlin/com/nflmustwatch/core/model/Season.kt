package com.nflmustwatch.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class SeasonPhase(val espnSeasonType: Int) {
    PRESEASON(1),
    REGULAR(2),
    POSTSEASON(3),
    ;

    companion object {
        fun fromEspnSeasonTypeOrNull(type: Int): SeasonPhase? =
            entries.firstOrNull { it.espnSeasonType == type }

        fun fromEspnSeasonType(type: Int): SeasonPhase = fromEspnSeasonTypeOrNull(type) ?: REGULAR
    }
}

/** Identifies one week of one NFL season, which is how the schedule is paginated. */
@Serializable
data class SeasonWeek(val year: Int, val phase: SeasonPhase, val number: Int) :
    Comparable<SeasonWeek> {

    override fun compareTo(other: SeasonWeek): Int = when {
        year != other.year -> year.compareTo(other.year)
        phase != other.phase -> phase.espnSeasonType.compareTo(other.phase.espnSeasonType)
        else -> number.compareTo(other.number)
    }

    /**
     * Stable, locale independent key. Postseason rounds have names rather than numbers; the UI
     * layer turns these keys into user facing labels.
     */
    val labelKey: String
        get() = when (phase) {
            SeasonPhase.PRESEASON -> "preseason.$number"

            SeasonPhase.REGULAR -> "week.$number"

            SeasonPhase.POSTSEASON -> when (number) {
                1 -> "postseason.wildcard"
                2 -> "postseason.divisional"
                3 -> "postseason.conference"
                4 -> "postseason.probowl"
                else -> "postseason.superbowl"
            }
        }
}
