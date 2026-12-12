package com.nflmustwatch.app.ui.detail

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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nflmustwatch.app.ui.AppIcons
import com.nflmustwatch.app.ui.Formatting
import com.nflmustwatch.app.ui.Strings
import com.nflmustwatch.app.ui.components.HighlightChips
import com.nflmustwatch.app.ui.components.InterestGauge
import com.nflmustwatch.app.ui.components.TeamCrest
import com.nflmustwatch.app.ui.components.VerdictIndicator
import com.nflmustwatch.app.ui.components.onTierContainerColor
import com.nflmustwatch.app.ui.components.onVerdictContainerColor
import com.nflmustwatch.app.ui.components.tierContainerColor
import com.nflmustwatch.app.ui.components.verdictAccentColor
import com.nflmustwatch.app.ui.components.verdictContainerColor
import com.nflmustwatch.core.data.settings.ScoringMode
import com.nflmustwatch.core.model.ActionScore
import com.nflmustwatch.core.model.ActionScoreLine
import com.nflmustwatch.core.model.CriterionScore
import com.nflmustwatch.core.model.Game
import com.nflmustwatch.core.model.GameInsights
import com.nflmustwatch.core.model.Team
import com.nflmustwatch.core.text.Labels
import kotlin.math.abs
import kotlin.math.roundToInt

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

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(game.matchup) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(AppIcons.ArrowBack, contentDescription = Strings.back)
                    }
                },
            )
        },
    ) { padding ->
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
                when (state.settings.scoringMode) {
                    ScoringMode.CLASSIC -> RatingCard(
                        game = game,
                        loading = state.loading,
                        revealed = state.revealed,
                        onToggleReveal = viewModel::toggleReveal,
                    )

                    ScoringMode.ACTION -> ActionRatingCard(
                        game = game,
                        loading = state.loading,
                        revealed = state.revealed,
                        onToggleReveal = viewModel::toggleReveal,
                    )
                }
            }

            if (ratingFailed) {
                Text(
                    text = Strings.loadError,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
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
            TeamLine(game.away, game.result?.awayScore, revealed, showRecord)
            TeamLine(game.home, game.result?.homeScore, revealed, showRecord)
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
private fun TeamLine(team: Team, score: Int?, revealed: Boolean, showRecord: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TeamCrest(team, size = 48.dp)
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
        Text(
            text = if (revealed && score != null) score.toString() else "•••",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = if (revealed) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

@Composable
private fun RatingCard(
    game: Game,
    loading: Boolean,
    revealed: Boolean,
    onToggleReveal: () -> Unit,
) {
    val interest = game.interest
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = interest?.let { tierContainerColor(it.tier) }
                ?: MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = interest?.let { onTierContainerColor(it.tier) }
                ?: MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(Strings.rating, style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = interest?.let { Labels.tier(it.tier) }
                            ?: if (loading) Strings.ratingPending else Strings.notRatedYet,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (interest != null) {
                    InterestGauge(
                        value = interest.value,
                        tier = interest.tier,
                        size = 72.dp,
                        partialStats = interest.hasPartialStats,
                    )
                } else if (loading) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                }
            }

            // Like the score, the reasons and the breakdown describe how the game unfolded.
            interest?.highlights?.takeIf { revealed && it.isNotEmpty() }?.let { highlights ->
                Text(Strings.revealedHighlightsTitle, style = MaterialTheme.typography.titleSmall)
                HighlightChips(
                    highlights = highlights,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                )
            }

            interest?.breakdown?.takeIf { revealed && it.isNotEmpty() }?.let { breakdown ->
                Text(Strings.breakdownTitle, style = MaterialTheme.typography.titleSmall)
                breakdown.forEach { CriterionBar(it) }
            }

            if (interest?.hasPartialStats == true) {
                Text(
                    text = Strings.partialStats(interest.missingCriteria),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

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

@Composable
private fun ActionRatingCard(
    game: Game,
    loading: Boolean,
    revealed: Boolean,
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

@Composable
private fun ActionBreakdown(score: ActionScore) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(Strings.actionBreakdownTitle, style = MaterialTheme.typography.titleSmall)
        Text(
            text = "Score : ${formatOneDecimal(score.value)}  " +
                "(+${formatOneDecimal(score.positivePoints)} · " +
                "−${formatOneDecimal(score.negativePoints)} · " +
                "×${formatTwoDecimals(score.suspenseMultiplier)})",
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ActionLineRow(line: ActionScoreLine, prefix: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "${line.count} ${line.label}",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "$prefix${formatOneDecimal(line.points)}",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
        )
    }
}

private fun formatOneDecimal(value: Double): String {
    val tenths = (value * 10.0).roundToInt()
    val sign = if (tenths < 0) "-" else ""
    val absTenths = abs(tenths)
    return "$sign${absTenths / 10}.${absTenths % 10}"
}

private fun formatTwoDecimals(value: Double): String {
    val hundredths = (value * 100.0).roundToInt()
    val sign = if (hundredths < 0) "-" else ""
    val absHundredths = abs(hundredths)
    val frac = (absHundredths % 100).toString().padStart(2, '0')
    return "$sign${absHundredths / 100}.$frac"
}

@Composable
private fun CriterionBar(criterion: CriterionScore) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = Labels.criterion(criterion.criterion),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${criterion.earned.toInt()} / ${criterion.max.toInt()}",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        LinearProgressIndicator(
            progress = { criterion.ratio },
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatsCard(insights: GameInsights) {
    val stats = buildList {
        add("Points" to insights.totalPoints.toString())
        add("Écart final" to insights.finalMargin.toString())
        insights.touchdowns?.let { add("Touchdowns" to it.toString()) }
        insights.bigPlays?.let { add("Actions 30+ yds" to it.toString()) }
        insights.sacks?.let { add("Sacks" to it.toString()) }
        insights.turnovers?.let { add("Turnovers" to it.toString()) }
        insights.passesDefended?.let { add("Passes défendues" to it.toString()) }
        insights.teamPunts?.let { add("Punts" to it.joinToString(" / ")) }
        insights.teamPenalties?.let { add("Fautes" to it.joinToString(" / ")) }
        insights.turnoversOnDowns?.takeIf { it > 0 }?.let { add("Arrêts 4e" to it.toString()) }
        insights.longFourthDownConversions?.takeIf { it > 0 }?.let {
            add("4e >2y conv." to it.toString())
        }
        insights.longFieldGoals?.takeIf { it > 0 }?.let { add("FG 50+ yds" to it.toString()) }
        insights.safeties?.takeIf { it > 0 }?.let { add("Safeties" to it.toString()) }
        add("Changements de leader" to insights.leadChanges.toString())
        if (insights.largestComeback >
            0
        ) {
            add("Plus gros retard comblé" to "${insights.largestComeback} pts")
        }
        insights.bestPasserRating?.let { add("Meilleur passer rating" to it.toString()) }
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
