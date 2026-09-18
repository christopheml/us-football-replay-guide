package com.nflmustwatch.app.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

/** iOS has no wallpaper palette, so the app keeps its own. */
@Composable
internal actual fun dynamicColorScheme(darkTheme: Boolean): ColorScheme? = null
