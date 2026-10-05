package com.nflmustwatch.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nflmustwatch.app.theme.teamColor
import com.nflmustwatch.core.model.Team

/**
 * Team badge drawn from the abbreviation and the club colours coming from the feed, which avoids
 * an image loading dependency and works offline.
 */
@Composable
fun TeamCrest(team: Team, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val background = teamColor(team.primaryColor, MaterialTheme.colorScheme.secondaryContainer)
    val foreground = if (background.luminance() >
        0.5f
    ) {
        Color.Black.copy(alpha = 0.8f)
    } else {
        Color.White
    }

    Box(
        modifier = modifier.size(size).background(background, CircleShape),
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
