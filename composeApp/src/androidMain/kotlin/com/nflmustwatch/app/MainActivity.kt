package com.nflmustwatch.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        // Opened from the morning digest: land straight on the shortlist.
        val startOnMustWatch = intent?.getBooleanExtra(EXTRA_MUST_WATCH, false) == true

        setContent {
            App(startOnMustWatch = startOnMustWatch)
        }
    }

    companion object {
        const val EXTRA_MUST_WATCH = "com.nflmustwatch.app.extra.MUST_WATCH"
    }
}
