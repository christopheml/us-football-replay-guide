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

package com.usfootballreplayguide.app.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.usfootballreplayguide.app.data.LocalTeamLogoLoader
import com.usfootballreplayguide.app.theme.LocalIsDarkTheme
import com.usfootballreplayguide.app.theme.teamColor
import com.usfootballreplayguide.core.model.Team
import kotlin.math.sqrt

/**
 * Team crest displaying the franchise's real logo from [Team.logoUrl] (preferring ESPN's dark-mode
 * asset on dark surfaces), falling back seamlessly to a club-coloured abbreviation badge while
 * loading, offline, or when no logo URL is available.
 *
 * Uses a mild landscape slot ([size] wide by `size * 0.84` tall) and optical area equalisation so
 * compact logos (Steelers, Cowboys, Packers) do not dwarf wide ones (Seahawks, Ravens, Chargers).
 */
@Composable
fun TeamCrest(team: Team, modifier: Modifier = Modifier, size: Dp = 50.dp) {
    val slotHeight = size * SLOT_HEIGHT_RATIO
    val isDarkSurface = LocalIsDarkTheme.current
    val darkCandidate = team.darkLogoUrl?.takeIf { it.isNotBlank() }
        ?: deriveEspnDarkLogoUrl(team.logoUrl)
    val preferredDark = isDarkSurface && darkCandidate != null
    val primaryUrl = (if (preferredDark) darkCandidate else team.logoUrl)
        ?.takeIf { it.isNotBlank() }
    val fallbackUrl = if (preferredDark) team.logoUrl?.takeIf { it.isNotBlank() } else null

    val loader = LocalTeamLogoLoader.current
    val primaryCached = remember(loader, primaryUrl) {
        primaryUrl?.let { loader?.peek(it) }
    }
    var loaded by remember(loader, primaryUrl, fallbackUrl) {
        mutableStateOf(primaryCached ?: fallbackUrl?.let { loader?.peek(it) })
    }

    LaunchedEffect(loader, primaryUrl, fallbackUrl) {
        if (loader == null || primaryCached != null) return@LaunchedEffect
        val fetched = primaryUrl?.let { loader.load(it) }
            ?: fallbackUrl?.let { loader.load(it) }
        if (fetched != null) {
            loaded = fetched
        }
    }

    Crossfade(
        targetState = loaded,
        animationSpec = tween(durationMillis = 180),
        modifier = modifier.size(width = size, height = slotHeight),
        label = "team-crest",
    ) { bitmap ->
        if (bitmap != null) {
            TeamLogoImage(bitmap = bitmap, slotWidth = size, slotHeight = slotHeight)
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                TeamAbbreviationBadge(team = team, size = slotHeight)
            }
        }
    }
}

@Composable
private fun TeamLogoImage(bitmap: ImageBitmap, slotWidth: Dp, slotHeight: Dp) {
    val bw = bitmap.width.coerceAtLeast(1).toFloat()
    val bh = bitmap.height.coerceAtLeast(1).toFloat()
    val boxW = slotWidth.value
    val boxH = slotHeight.value
    val fitScale = minOf(boxW / bw, boxH / bh)
    val fittedW = bw * fitScale
    val fittedH = bh * fitScale
    val fittedArea = fittedW * fittedH
    val targetArea = boxW * boxH * TARGET_AREA_FILL
    val opticalScale = if (fittedArea > targetArea) {
        sqrt(targetArea / fittedArea).coerceIn(MIN_OPTICAL_SCALE, 1f)
    } else {
        1f
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            filterQuality = FilterQuality.High,
            modifier = Modifier.size(
                width = (fittedW * opticalScale).dp,
                height = (fittedH * opticalScale).dp,
            ),
        )
    }
}

@Composable
private fun TeamAbbreviationBadge(team: Team, size: Dp) {
    val background = teamColor(team.primaryColor, MaterialTheme.colorScheme.secondaryContainer)
    // WCAG geometric luminance midpoint (~0.179) separates light-text and dark-text backgrounds.
    val foreground = if (background.luminance() > 0.179f) {
        Color.Black.copy(alpha = 0.85f)
    } else {
        Color.White
    }

    Box(
        modifier = Modifier.size(size).background(background, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = team.abbreviation.take(3),
            color = foreground,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.32f).sp,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

/**
 * ESPN's `/scoreboard` endpoint omits the dark-theme logo array, but the CDN hosts dark-surface
 * variants under `/500-dark/` alongside `/500/`.
 */
private fun deriveEspnDarkLogoUrl(logoUrl: String?): String? {
    val url = logoUrl?.takeIf { it.isNotBlank() } ?: return null
    if (ESPN_LIGHT_SEGMENT !in url) return null
    return url.replace(ESPN_LIGHT_SEGMENT, ESPN_DARK_SEGMENT)
}

private const val SLOT_HEIGHT_RATIO = 0.84f
private const val TARGET_AREA_FILL = 0.62f
private const val MIN_OPTICAL_SCALE = 0.76f
private const val ESPN_LIGHT_SEGMENT = "/teamlogos/nfl/500/"
private const val ESPN_DARK_SEGMENT = "/teamlogos/nfl/500-dark/"
