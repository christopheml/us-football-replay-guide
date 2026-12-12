package com.nflmustwatch.core.text

import com.nflmustwatch.core.model.ActionVerdict
import com.nflmustwatch.core.model.SeasonPhase
import com.nflmustwatch.core.model.SeasonWeek

/**
 * Wording shared by every front end (the app and the command line), so a verdict reads the same
 * everywhere without revealing a result.
 */
object Labels {

    /** Spoiler-free verdict wording for the cumulative action scorer. */
    fun verdict(verdict: ActionVerdict): String = when (verdict) {
        ActionVerdict.WATCH_THREE_STARS -> "À voir ★★★"
        ActionVerdict.WATCH_TWO_STARS -> "À voir ★★"
        ActionVerdict.WATCH_ONE_STAR -> "À voir ★"
        ActionVerdict.HIGHLIGHTS_ONLY -> "Highlights uniquement"
        ActionVerdict.SKIP -> "À zapper"
    }

    fun week(week: SeasonWeek): String = when (week.phase) {
        SeasonPhase.PRESEASON -> "Présaison ${week.number}"

        SeasonPhase.REGULAR -> "Semaine ${week.number}"

        SeasonPhase.POSTSEASON -> when (week.number) {
            1 -> "Wild Card"
            2 -> "Tour de division"
            3 -> "Finales de conférence"
            4 -> "Pro Bowl"
            else -> "Super Bowl"
        }
    }
}
