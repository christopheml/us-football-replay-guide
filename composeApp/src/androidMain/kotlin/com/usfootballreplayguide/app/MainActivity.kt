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

package com.usfootballreplayguide.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

class MainActivity : ComponentActivity() {

    private var mustWatchTrigger by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Opened from the morning digest: land straight on the shortlist.
        if (consumeMustWatchExtra(intent)) {
            mustWatchTrigger++
        }

        setContent {
            val darkTheme = isSystemInDarkTheme()
            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        Color.TRANSPARENT,
                        Color.TRANSPARENT,
                    ) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(
                        LIGHT_SCRIM,
                        DARK_SCRIM,
                    ) { darkTheme },
                )
                onDispose {}
            }
            App(mustWatchTrigger = mustWatchTrigger)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (consumeMustWatchExtra(intent)) {
            mustWatchTrigger++
        }
    }

    private fun consumeMustWatchExtra(intent: Intent?): Boolean {
        if (intent?.getBooleanExtra(EXTRA_MUST_WATCH, false) != true) return false
        intent.removeExtra(EXTRA_MUST_WATCH)
        return true
    }

    companion object {
        const val EXTRA_MUST_WATCH = "com.usfootballreplayguide.app.extra.MUST_WATCH"
        private val LIGHT_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        private val DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}
