package com.nflmustwatch.app.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nflmustwatch.app.data.LocalTeamLogoLoader
import com.nflmustwatch.app.theme.teamColor
import com.nflmustwatch.core.model.Team

private data class LoadedLogo(val bitmap: ImageBitmap, val isDarkAsset: Boolean)

/**
 * Team crest displaying the franchise's real logo from [Team.logoUrl] (or [Team.darkLogoUrl] on
 * dark surfaces when supplied), falling back seamlessly to a club-coloured abbreviation badge
 * while loading, offline, or when no logo URL is available.
 */
@Composable
fun TeamCrest(team: Team, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val isDarkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val preferredDark = isDarkSurface && !team.darkLogoUrl.isNullOrBlank()
    val primaryUrl = (if (preferredDark) team.darkLogoUrl else team.logoUrl)
        ?.takeIf { it.isNotBlank() }
    val fallbackUrl = if (preferredDark) team.logoUrl?.takeIf { it.isNotBlank() } else null

    val loader = LocalTeamLogoLoader.current
    var loaded by remember(loader, primaryUrl, fallbackUrl) {
        val cachedPrimary = primaryUrl?.let { loader?.peek(it) }
        val initial = when {
            cachedPrimary != null -> LoadedLogo(cachedPrimary, isDarkAsset = preferredDark)

            fallbackUrl != null -> loader?.peek(fallbackUrl)?.let {
                LoadedLogo(it, isDarkAsset = false)
            }

            else -> null
        }
        mutableStateOf(initial)
    }

    LaunchedEffect(loader, primaryUrl, fallbackUrl) {
        if (loader == null || loaded != null) return@LaunchedEffect
        val primary = primaryUrl?.let { loader.load(it) }
        if (primary != null) {
            loaded = LoadedLogo(primary, isDarkAsset = preferredDark)
        } else if (fallbackUrl != null) {
            loader.load(fallbackUrl)?.let {
                loaded = LoadedLogo(it, isDarkAsset = false)
            }
        }
    }

    Crossfade(
        targetState = loaded,
        animationSpec = tween(durationMillis = 180),
        modifier = modifier.size(size),
        label = "team-crest",
    ) { logo ->
        if (logo != null) {
            TeamLogoBadge(logo = logo, size = size, isDarkSurface = isDarkSurface)
        } else {
            TeamAbbreviationBadge(team = team, size = size)
        }
    }
}

@Composable
private fun TeamLogoBadge(logo: LoadedLogo, size: Dp, isDarkSurface: Boolean) {
    // Most ESPN scoreboard logos are authored for light surfaces (including black/navy marks like
    // the Raiders, Steelers, Ravens and Bears). Placing them on a harmonized soft-light disc in
    // dark mode preserves crisp contrast without blinding white glare.
    val plateColor = when {
        logo.isDarkAsset -> MaterialTheme.colorScheme.surfaceContainerHigh
        isDarkSurface -> MaterialTheme.colorScheme.inverseSurface
        else -> MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(
        alpha = if (isDarkSurface) 0.45f else 0.6f,
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(CircleShape)
            .background(plateColor, CircleShape)
            .border(width = 0.75.dp, color = borderColor, shape = CircleShape)
            .padding(size * 0.12f),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            bitmap = logo.bitmap,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            filterQuality = FilterQuality.High,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun TeamAbbreviationBadge(team: Team, size: Dp) {
    val background = teamColor(team.primaryColor, MaterialTheme.colorScheme.secondaryContainer)
    val foreground = if (background.luminance() > 0.5f) {
        Color.Black.copy(alpha = 0.8f)
    } else {
        Color.White
    }

    Box(
        modifier = Modifier.fillMaxSize().background(background, CircleShape),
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
