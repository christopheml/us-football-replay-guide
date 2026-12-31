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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.usfootballreplayguide.app.theme.LocalIsDarkTheme
import com.usfootballreplayguide.app.ui.AppIcons
import com.usfootballreplayguide.app.ui.Strings
import com.usfootballreplayguide.core.model.ActionVerdict
import com.usfootballreplayguide.core.text.Labels

/**
 * Compact icon + short label placed next to the teams on a game card (and in the detail header):
 * - Skip: muted grey thumbs down + "À zapper"
 * - Highlights: soft green bolt + "Highlights"
 * - Watch (1/2/3 stars): arched stars + "À voir" in RPG rarity colours (blue / purple / orange)
 */
@Composable
fun VerdictIndicator(
    verdict: ActionVerdict,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
) {
    val color = verdictAccentColor(verdict)
    Column(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = Labels.verdict(verdict)
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        when (verdict) {
            ActionVerdict.SKIP -> Box(
                modifier = Modifier.height(42.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = AppIcons.ThumbDown,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(33.dp),
                )
            }

            ActionVerdict.HIGHLIGHTS_ONLY -> Box(
                modifier = Modifier.height(42.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = AppIcons.Bolt,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(36.dp),
                )
            }

            ActionVerdict.WATCH_ONE_STAR -> StarsArc(count = 1, tint = color)

            ActionVerdict.WATCH_TWO_STARS -> StarsArc(count = 2, tint = color)

            ActionVerdict.WATCH_THREE_STARS -> StarsArc(count = 3, tint = color)
        }

        if (showLabel) {
            val baseStyle = MaterialTheme.typography.labelSmall
            Text(
                text = Strings.verdictShort(verdict),
                style = baseStyle.copy(
                    fontSize = baseStyle.fontSize * 1.2f,
                    lineHeight = baseStyle.lineHeight * 1.2f,
                ),
                fontWeight = if (verdict.isFullWatch) FontWeight.Bold else FontWeight.Medium,
                color = color,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun StarsArc(count: Int, tint: Color) {
    when (count) {
        1 -> Box(
            modifier = Modifier.height(42.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = AppIcons.Star,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(36.dp),
            )
        }

        2 -> Row(
            modifier = Modifier.height(42.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = AppIcons.Star,
                contentDescription = null,
                tint = tint,
                modifier = Modifier
                    .size(28.dp)
                    .offset(y = 3.dp)
                    .graphicsLayer { rotationZ = -12f },
            )
            Icon(
                imageVector = AppIcons.Star,
                contentDescription = null,
                tint = tint,
                modifier = Modifier
                    .size(28.dp)
                    .offset(y = 3.dp)
                    .graphicsLayer { rotationZ = 12f },
            )
        }

        else -> Box(
            modifier = Modifier.width(76.dp).height(42.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Icon(
                imageVector = AppIcons.Star,
                contentDescription = null,
                tint = tint,
                modifier = Modifier
                    .size(24.dp)
                    .offset(x = (-26).dp, y = 12.dp)
                    .graphicsLayer { rotationZ = -20f },
            )
            Icon(
                imageVector = AppIcons.Star,
                contentDescription = null,
                tint = tint,
                modifier = Modifier
                    .size(30.dp)
                    .offset(y = 1.dp),
            )
            Icon(
                imageVector = AppIcons.Star,
                contentDescription = null,
                tint = tint,
                modifier = Modifier
                    .size(24.dp)
                    .offset(x = 26.dp, y = 12.dp)
                    .graphicsLayer { rotationZ = 20f },
            )
        }
    }
}

@Composable
private fun verdictAccentColor(verdict: ActionVerdict): Color {
    val dark = LocalIsDarkTheme.current
    return when (verdict) {
        // Rare blue, epic purple, legendary orange (darkened on light surfaces for WCAG AA).
        ActionVerdict.WATCH_ONE_STAR -> if (dark) Color(0xFF5CA8FF) else Color(0xFF1D6FE2)

        ActionVerdict.WATCH_TWO_STARS -> if (dark) Color(0xFFC77DFF) else Color(0xFF7B2CBF)

        ActionVerdict.WATCH_THREE_STARS -> if (dark) Color(0xFFFF922B) else Color(0xFFC84300)

        // Soft, slightly desaturated green for highlights.
        ActionVerdict.HIGHLIGHTS_ONLY -> if (dark) Color(0xFF7BB392) else Color(0xFF3D7A5A)

        // Muted grey for skippable games.
        ActionVerdict.SKIP -> MaterialTheme.colorScheme.outline
    }
}

@Composable
fun verdictContainerColor(verdict: ActionVerdict): Color {
    val dark = LocalIsDarkTheme.current
    return when (verdict) {
        ActionVerdict.WATCH_ONE_STAR -> if (dark) Color(0xFF102E52) else Color(0xFFDCEBFF)
        ActionVerdict.WATCH_TWO_STARS -> if (dark) Color(0xFF341852) else Color(0xFFEFDFFF)
        ActionVerdict.WATCH_THREE_STARS -> if (dark) Color(0xFF4D2306) else Color(0xFFFFE4CC)
        ActionVerdict.HIGHLIGHTS_ONLY -> if (dark) Color(0xFF1F382B) else Color(0xFFE1EFE6)
        ActionVerdict.SKIP -> MaterialTheme.colorScheme.surfaceVariant
    }
}

@Composable
fun onVerdictContainerColor(verdict: ActionVerdict): Color {
    val dark = LocalIsDarkTheme.current
    return when (verdict) {
        ActionVerdict.WATCH_ONE_STAR -> if (dark) Color(0xFF9AC9FF) else Color(0xFF0B3B78)
        ActionVerdict.WATCH_TWO_STARS -> if (dark) Color(0xFFE0B3FF) else Color(0xFF4A148C)
        ActionVerdict.WATCH_THREE_STARS -> if (dark) Color(0xFFFFB266) else Color(0xFF7C2D00)
        ActionVerdict.HIGHLIGHTS_ONLY -> if (dark) Color(0xFF9AC9AE) else Color(0xFF234D37)
        ActionVerdict.SKIP -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}
