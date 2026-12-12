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

package com.usfootballreplayguide.app.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.usfootballreplayguide.app.ui.AppIcons
import com.usfootballreplayguide.app.ui.Formatting
import com.usfootballreplayguide.app.ui.Strings
import com.usfootballreplayguide.app.ui.components.TeamCrest
import com.usfootballreplayguide.app.ui.components.VerdictIndicator
import com.usfootballreplayguide.app.ui.components.onVerdictContainerColor
import com.usfootballreplayguide.app.ui.components.verdictAccentColor
import com.usfootballreplayguide.app.ui.components.verdictContainerColor
import com.usfootballreplayguide.core.model.ActionScore
import com.usfootballreplayguide.core.model.ActionScoreLine
import com.usfootballreplayguide.core.model.Game
import com.usfootballreplayguide.core.model.GameInsights
import com.usfootballreplayguide.core.model.Team
import com.usfootballreplayguide.core.text.Labels

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameDetailScreen(
    viewModel: GameDetailViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    val game = state.game
    val ratingFailed = state.ratingFailed

    LaunchedEffect(state.notFound) {
        if (state.notFound) onBack()
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(game?.matchup ?: "") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(AppIcons.ArrowBack, contentDescription = Strings.back)
                    }
                },
            )
        },
    ) { padding ->
        if (game == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                if (!state.notFound) {
                    CircularProgressIndicator()
                }
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Header(game = game, revealed = state.revealed)

            if (game.isRateable) {
                ActionRatingCard(
                    game = game,
                    loading = state.loading,
                    revealed = state.revealed,
                    canToggleReveal = state.spoilerProtected,
                    onToggleReveal = viewModel::toggleReveal,
                )
            }

            if (ratingFailed) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = Strings.ratingLoadError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                    FilledTonalButton(onClick = viewModel::retry) {
                        Text(Strings.retry)
                    }
                }
            }

            state.insights?.takeIf { state.revealed }?.let { StatsCard(it) }

            InfoCard(game)

            Box(Modifier.size(16.dp))
        }
    }
}

@Composable
private fun Header(game: Game, revealed: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // As on the list, the season record is part of what a reveal unlocks.
            val showRecord = revealed || !game.status.isFinal
            TeamLine(game.away, game.result?.awayScore, game.status.isFinal, revealed, showRecord)
            TeamLine(game.home, game.result?.homeScore, game.status.isFinal, revealed, showRecord)
            Text(
                text = Formatting.dayAndTime(game.kickoff) + " · " +
                    Formatting.statusLabel(game, revealed = revealed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TeamLine(
    team: Team,
    score: Int?,
    isFinal: Boolean,
    revealed: Boolean,
    showRecord: Boolean,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TeamCrest(team, size = 60.dp)
        Column(modifier = Modifier.weight(1f).padding(start = 14.dp)) {
            Text(team.displayName, style = MaterialTheme.typography.titleMedium)
            team.record?.takeIf { showRecord }?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        val scoreText = when {
            revealed && score != null -> score.toString()
            !revealed && (isFinal || score != null) -> "•••"
            else -> null
        }
        if (scoreText != null) {
            val scoreModifier = if (!revealed) {
                Modifier.semantics { contentDescription = Strings.scoreHidden }
            } else {
                Modifier
            }
            Text(
                text = scoreText,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = if (revealed) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = scoreModifier,
            )
        }
    }
}

@Composable
private fun ActionRatingCard(
    game: Game,
    loading: Boolean,
    revealed: Boolean,
    canToggleReveal: Boolean,
    onToggleReveal: () -> Unit,
) {
    val actionScore = game.actionScore
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = actionScore?.let { verdictContainerColor(it.verdict) }
                ?: MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = actionScore?.let { onVerdictContainerColor(it.verdict) }
                ?: MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(Strings.rating, style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = actionScore?.let { Labels.verdict(it.verdict) }
                            ?: if (loading) Strings.ratingPending else Strings.notRatedYet,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (actionScore != null) {
                    VerdictIndicator(
                        verdict = actionScore.verdict,
                        color = verdictAccentColor(actionScore.verdict),
                        showLabel = false,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                } else if (loading) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                }
            }

            // Everything numeric or explanatory stays hidden until the user reveals the score.
            if (revealed && actionScore != null) {
                ActionBreakdown(actionScore)
            }

            if (canToggleReveal) {
                FilledTonalButton(onClick = onToggleReveal) {
                    Icon(
                        imageVector = if (revealed) AppIcons.EyeOff else AppIcons.Eye,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (revealed) Strings.hideScore else Strings.revealScore,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionBreakdown(score: ActionScore) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(Strings.actionBreakdownTitle, style = MaterialTheme.typography.titleSmall)
        Text(
            text = Strings.actionScoreSummary(score),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
        if (score.cappedByBlowout) {
            Text(
                text = Strings.actionBlowoutCapped,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (score.positiveLines.isNotEmpty()) {
            Text(
                text = Strings.actionPositivesTitle,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = 4.dp),
            )
            score.positiveLines.forEach { line ->
                ActionLineRow(line = line, prefix = "+")
            }
        }
        if (score.negativeLines.isNotEmpty()) {
            Text(
                text = Strings.actionNegativesTitle,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = 4.dp),
            )
            score.negativeLines.forEach { line ->
                ActionLineRow(line = line, prefix = "−")
            }
        }
        if (score.missingSignals.isNotEmpty()) {
            Text(
                text = Strings.missingActionSignals(score.missingSignals),
                style = MaterialTheme.typography.bodySmall,
                color = LocalContentColor.current.copy(alpha = 0.8f),
            )
        }
    }
}

@Composable
private fun ActionLineRow(line: ActionScoreLine, prefix: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "${line.count} ${Labels.actionSignal(line.signal, line.franchise)}",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "$prefix${Formatting.decimal(line.points, 1)}",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatsCard(insights: GameInsights) {
    val stats = remember(insights) {
        buildList {
            add(Strings.statPoints to insights.totalPoints.toString())
            add(Strings.statFinalMargin to insights.finalMargin.toString())
            insights.touchdowns?.let { add(Strings.statTouchdowns to it.toString()) }
            insights.bigPlays?.let { add(Strings.statBigPlays to it.toString()) }
            insights.sacks?.let { add(Strings.statSacks to it.toString()) }
            insights.turnovers?.let { add(Strings.statTurnovers to it.toString()) }
            insights.passesDefended?.let { add(Strings.statPassesDefended to it.toString()) }
            insights.teamPunts?.let { add(Strings.statPunts to it.joinToString(" / ")) }
            insights.teamPenalties?.let { add(Strings.statPenalties to it.joinToString(" / ")) }
            insights.turnoversOnDowns?.takeIf { it > 0 }?.let {
                add(Strings.statFourthDownStops to it.toString())
            }
            insights.longFourthDownConversions?.takeIf { it > 0 }?.let {
                add(Strings.statLongFourthDowns to it.toString())
            }
            insights.longFieldGoals?.takeIf { it > 0 }?.let {
                add(Strings.statLongFieldGoals to it.toString())
            }
            insights.safeties?.takeIf { it > 0 }?.let { add(Strings.statSafeties to it.toString()) }
            add(Strings.statLeadChanges to insights.leadChanges.toString())
            if (insights.largestComeback > 0) {
                add(Strings.statLargestComeback to Strings.pointsUnit(insights.largestComeback))
            }
            insights.bestPasserRating?.let { add(Strings.statBestPasserRating to it.toString()) }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(Strings.revealedHighlightsTitle, style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                stats.forEach { (label, value) ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(value, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            if (insights.standoutPerformances.isNotEmpty()) {
                insights.standoutPerformances.take(4).forEach { performance ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "${performance.playerName} (${performance.teamAbbreviation})",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = performance.statLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoCard(game: Game) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(Strings.gameInfoTitle, style = MaterialTheme.typography.titleSmall)
            InfoRow(Strings.kickoffLabel, Formatting.dayAndTime(game.kickoff))
            game.venue?.let { InfoRow(Strings.venueLabel, it) }
            game.broadcast?.let { InfoRow(Strings.broadcastLabel, it) }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
