package com.nflmustwatch.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nflmustwatch.app.ui.AppIcons
import com.nflmustwatch.core.model.ActionVerdict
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
    color: Color = verdictAccentColor(verdict),
    showLabel: Boolean = true,
) {
    Column(
        modifier = modifier,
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
                text = verdictShortLabel(verdict),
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
            modifier = Modifier.width(82.dp).height(42.dp),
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

private fun verdictShortLabel(verdict: ActionVerdict): String = when (verdict) {
    ActionVerdict.WATCH_THREE_STARS,
    ActionVerdict.WATCH_TWO_STARS,
    ActionVerdict.WATCH_ONE_STAR,
    -> "À voir"

    ActionVerdict.HIGHLIGHTS_ONLY -> "Highlights"

    ActionVerdict.SKIP -> "À zapper"
}

@Composable
fun verdictAccentColor(verdict: ActionVerdict): Color {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return when (verdict) {
        // Rare blue, epic purple, legendary orange.
        ActionVerdict.WATCH_ONE_STAR -> if (dark) Color(0xFF5CA8FF) else Color(0xFF1D6FE2)

        ActionVerdict.WATCH_TWO_STARS -> if (dark) Color(0xFFC77DFF) else Color(0xFF7B2CBF)

        ActionVerdict.WATCH_THREE_STARS -> if (dark) Color(0xFFFF922B) else Color(0xFFE65100)

        // Soft, slightly desaturated green for highlights.
        ActionVerdict.HIGHLIGHTS_ONLY -> if (dark) Color(0xFF7BB392) else Color(0xFF3D7A5A)

        // Muted grey for skippable games.
        ActionVerdict.SKIP -> MaterialTheme.colorScheme.outline
    }
}

@Composable
fun verdictContainerColor(verdict: ActionVerdict): Color {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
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
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return when (verdict) {
        ActionVerdict.WATCH_ONE_STAR -> if (dark) Color(0xFF9AC9FF) else Color(0xFF0B3B78)
        ActionVerdict.WATCH_TWO_STARS -> if (dark) Color(0xFFE0B3FF) else Color(0xFF4A148C)
        ActionVerdict.WATCH_THREE_STARS -> if (dark) Color(0xFFFFB266) else Color(0xFF7C2D00)
        ActionVerdict.HIGHLIGHTS_ONLY -> if (dark) Color(0xFF9AC9AE) else Color(0xFF234D37)
        ActionVerdict.SKIP -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}
