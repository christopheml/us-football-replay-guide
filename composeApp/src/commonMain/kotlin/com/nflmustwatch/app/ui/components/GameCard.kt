package com.nflmustwatch.app.ui.components

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nflmustwatch.app.ui.Formatting
import com.nflmustwatch.app.ui.Strings
import com.nflmustwatch.core.data.settings.ScoringMode
import com.nflmustwatch.core.model.Game
import com.nflmustwatch.core.model.Team
import com.nflmustwatch.core.text.Labels

/**
 * One game in the season list.
 *
 * The score lives behind [revealed]: while it is false nothing on this card says how the game
 * ended. The rating shows as its value and tier only; the reasons behind it stay on the detail
 * screen.
 */
@Composable
fun GameCard(
    game: Game,
    revealed: Boolean,
    ratingInProgress: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    scoringMode: ScoringMode = ScoringMode.ACTION,
) {
    Card(
        modifier = modifier.fillMaxWidth().clickable(onClick = onClick),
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
                    // A record shown next to a finished game gives the winner away, so it is
                    // held back exactly like the score.
                    val showRecord = revealed || !game.status.isFinal
                    TeamRow(game.away, game.result?.awayScore, revealed, showRecord)
                    TeamRow(game.home, game.result?.homeScore, revealed, showRecord)
                }
                RatingSlot(
                    game = game,
                    scoringMode = scoringMode,
                    ratingInProgress = ratingInProgress,
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = Formatting.dayAndTime(game.kickoff),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = listOfNotNull(
                        game.broadcast,
                        Formatting.statusLabel(game, revealed = revealed),
                    )
                        .joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (scoringMode == ScoringMode.CLASSIC) {
                game.interest?.let { interest ->
                    Text(
                        text = Labels.tier(interest.tier),
                        style = MaterialTheme.typography.labelLarge,
                        color = tierColor(interest.tier),
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TeamRow(team: Team, score: Int?, revealed: Boolean, showRecord: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TeamCrest(team)
        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                text = team.displayName,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            team.record?.takeIf { showRecord }?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (revealed && score != null) {
            Text(
                text = score.toString(),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun RatingSlot(game: Game, scoringMode: ScoringMode, ratingInProgress: Boolean) {
    val interest = game.interest
    val actionScore = game.actionScore

    Box(
        modifier = Modifier.padding(start = 12.dp).widthIn(min = 84.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            scoringMode == ScoringMode.ACTION && actionScore != null -> VerdictIndicator(
                verdict = actionScore.verdict,
            )

            scoringMode == ScoringMode.CLASSIC && interest != null -> InterestGauge(
                value = interest.value,
                tier = interest.tier,
                partialStats = interest.hasPartialStats,
            )

            ratingInProgress && game.isRateable -> CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                strokeWidth = 2.dp,
            )

            game.isRateable -> Text(
                text = "—",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            else -> Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
            ) {
                Text(
                    text = Strings.upcoming,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}
