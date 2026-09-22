package com.nflmustwatch.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nflmustwatch.core.model.InterestTier

/**
 * The rating, as a ring. Showing it is safe in spoiler-free mode: it says how good the game was,
 * never who won.
 */
@Composable
fun InterestGauge(
    value: Int,
    tier: InterestTier,
    modifier: Modifier = Modifier,
    partialStats: Boolean = false,
    size: Dp = 56.dp,
    strokeWidth: Dp = 5.dp,
) {
    val progress by animateFloatAsState(
        targetValue = value.coerceIn(0, 100) / 100f,
        animationSpec = tween(durationMillis = 600),
        label = "interest",
    )
    val accent = tierColor(tier)
    val track = MaterialTheme.colorScheme.surfaceVariant

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = strokeWidth.toPx()
            val inset = stroke / 2f
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(
                color = track,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            drawArc(
                color = accent,
                startAngle = -90f,
                sweepAngle = 360f * progress,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
        Text(
            // The asterisk marks a score judged on incomplete stats; the detail screen explains it.
            text = if (partialStats) "$value*" else value.toString(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun tierColor(tier: InterestTier): Color = when (tier) {
    InterestTier.MUST_WATCH -> MaterialTheme.colorScheme.tertiary
    InterestTier.RECOMMENDED -> MaterialTheme.colorScheme.primary
    InterestTier.DECENT -> MaterialTheme.colorScheme.secondary
    InterestTier.SKIPPABLE -> MaterialTheme.colorScheme.outline
}

@Composable
fun tierContainerColor(tier: InterestTier): Color = when (tier) {
    InterestTier.MUST_WATCH -> MaterialTheme.colorScheme.tertiaryContainer
    InterestTier.RECOMMENDED -> MaterialTheme.colorScheme.primaryContainer
    InterestTier.DECENT -> MaterialTheme.colorScheme.secondaryContainer
    InterestTier.SKIPPABLE -> MaterialTheme.colorScheme.surfaceVariant
}

@Composable
fun onTierContainerColor(tier: InterestTier): Color = when (tier) {
    InterestTier.MUST_WATCH -> MaterialTheme.colorScheme.onTertiaryContainer
    InterestTier.RECOMMENDED -> MaterialTheme.colorScheme.onPrimaryContainer
    InterestTier.DECENT -> MaterialTheme.colorScheme.onSecondaryContainer
    InterestTier.SKIPPABLE -> MaterialTheme.colorScheme.onSurfaceVariant
}
