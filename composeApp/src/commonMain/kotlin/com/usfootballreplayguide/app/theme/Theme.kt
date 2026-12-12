package com.usfootballreplayguide.app.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.dp

/** Whether the active [ReplayGuideTheme] is rendering in dark mode. */
val LocalIsDarkTheme = compositionLocalOf { false }

/**
 * Material 3 with an expressive bias: generous corner radii and tonal containers, which is what
 * makes a dense list of games readable at a glance.
 */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun ReplayGuideTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    /** Material You: follow the wallpaper on Android 12+, when the user allows it. */
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val scheme: ColorScheme = (if (dynamicColor) dynamicColorScheme(darkTheme) else null)
        ?: if (darkTheme) DarkColors else LightColors

    CompositionLocalProvider(LocalIsDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = scheme,
            shapes = AppShapes,
            typography = MaterialTheme.typography,
            content = content,
        )
    }
}

/** Wallpaper-derived colours where the platform offers them, null everywhere else. */
@Composable
internal expect fun dynamicColorScheme(darkTheme: Boolean): ColorScheme?
