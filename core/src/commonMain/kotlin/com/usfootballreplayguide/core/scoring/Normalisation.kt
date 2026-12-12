/*
 * Copyright (C) 2026 Christophe Michel
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * This file is part of US Football Replay Guide.
 *
 * US Football Replay Guide is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * US Football Replay Guide is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with US Football Replay Guide. If not, see <https://www.gnu.org/licenses/>.
 */

package com.usfootballreplayguide.core.scoring

/**
 * Maps [value] onto 0.0..1.0, reaching 0 at or below [floor] and 1 at or above [ceiling].
 * Everything the engine measures goes through this so that a single freakish statistic can never
 * dominate the score.
 */
internal fun ramp(value: Double, floor: Double, ceiling: Double): Double {
    if (!value.isFinite() || !floor.isFinite() || !ceiling.isFinite()) return 0.0
    if (ceiling <= floor) return if (value >= ceiling) 1.0 else 0.0
    val ratio = (value - floor) / (ceiling - floor)
    return if (ratio.isFinite()) ratio.coerceIn(0.0, 1.0) else 0.0
}

internal fun ramp(value: Int, floor: Int, ceiling: Int): Double =
    ramp(value.toDouble(), floor.toDouble(), ceiling.toDouble())

/**
 * Weighted average that ignores missing or non-finite components and renormalises over what is
 * available, so a game whose play-by-play is incomplete is not silently penalised.
 */
internal class WeightedAverage {
    private var weightSum = 0.0
    private var valueSum = 0.0

    fun add(weight: Double, value: Double?) {
        if (!weight.isFinite() || weight <= 0.0) return
        if (value == null || !value.isFinite()) return
        weightSum += weight
        valueSum += weight * value.coerceIn(0.0, 1.0)
    }

    fun add(weight: Double, condition: Boolean) = add(weight, if (condition) 1.0 else 0.0)

    /**
     * Null when not a single component was available: the caller drops the criterion instead of
     * scoring it zero, which would read as "nothing happened" rather than "we do not know".
     */
    fun valueOrNull(): Double? {
        if (weightSum <= 0.0 || !weightSum.isFinite() || !valueSum.isFinite()) return null
        val average = valueSum / weightSum
        return if (average.isFinite()) average.coerceIn(0.0, 1.0) else null
    }
}
