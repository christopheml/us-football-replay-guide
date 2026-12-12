package com.nflmustwatch.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat

class MainActivity : ComponentActivity() {

    private var mustWatchTrigger by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        // Opened from the morning digest: land straight on the shortlist.
        if (consumeMustWatchExtra(intent)) {
            mustWatchTrigger++
        }

        setContent {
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
        const val EXTRA_MUST_WATCH = "com.nflmustwatch.app.extra.MUST_WATCH"
    }
}
