package com.nflmustwatch.core.model

import kotlinx.serialization.Serializable

/** A franchise as returned by the schedule endpoint. Never carries game outcome data. */
@Serializable
data class Team(
    val id: String,
    val abbreviation: String,
    val displayName: String,
    val shortName: String,
    val logoUrl: String? = null,
    /** Dark-surface variant when the feed supplies one (e.g. ESPN's `rel: ["dark"]` logo). */
    val darkLogoUrl: String? = null,
    /** Hex colour without the leading `#`, e.g. `002244`. */
    val primaryColor: String? = null,
    val secondaryColor: String? = null,
    /** Season record such as `3-1`, when the source provides it. */
    val record: String? = null,
) {
    /** Wins parsed from [record], or null when unknown. */
    val wins: Int? get() = record?.substringBefore('-')?.toIntOrNull()

    /** Losses parsed from [record], or null when unknown. */
    val losses: Int? get() = record?.split('-')?.getOrNull(1)?.toIntOrNull()
}
