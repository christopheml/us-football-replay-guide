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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.usfootballreplayguide.app.ui.Formatting
import com.usfootballreplayguide.app.ui.Strings
import com.usfootballreplayguide.core.model.Game
import com.usfootballreplayguide.core.model.GameState
import com.usfootballreplayguide.core.model.Team
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * One game in the season list.
 *
 * The score lives behind [revealed]: while it is false nothing on this card says how the game
 * ended. Only the spoiler-free verdict icon and label are shown; the numeric breakdown stays on
 * the detail screen after reveal.
 */
@Composable
fun GameCard(
    game: Game,
    revealed: Boolean,
    ratingInProgress: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TeamRow(game.away, game.result?.awayScore, revealed)
                    TeamRow(game.home, game.result?.homeScore, revealed)
                }
                RatingSlot(
                    game = game,
                    ratingInProgress = ratingInProgress,
                    now = now,
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = Formatting.dayAndTime(game.kickoff),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = listOfNotNull(
                        game.broadcast,
                        Formatting.statusLabel(game, revealed = revealed, now = now),
                    )
                        .joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun TeamRow(team: Team, score: Int?, revealed: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TeamCrest(team)
        Text(
            text = team.displayName,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 12.dp),
        )
        if (revealed && score != null) {
            Text(
                text = score.toString(),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.End,
                modifier = Modifier.padding(start = 12.dp).widthIn(min = 32.dp),
            )
        }
    }
}

@Composable
private fun RatingSlot(game: Game, ratingInProgress: Boolean, now: Instant) {
    val actionScore = game.actionScore

    Box(
        modifier = Modifier.padding(start = 12.dp).widthIn(min = 76.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            actionScore != null -> VerdictIndicator(verdict = actionScore.verdict)

            ratingInProgress && game.isRateable -> CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                strokeWidth = 2.dp,
            )

            else -> {
                val badgeLabel = when (game.effectiveState(now)) {
                    GameState.SCHEDULED -> Strings.upcoming
                    GameState.IN_PROGRESS -> Strings.inProgress
                    GameState.FINAL -> Strings.awaitingRating
                    GameState.POSTPONED -> Strings.postponed
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                ) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}
