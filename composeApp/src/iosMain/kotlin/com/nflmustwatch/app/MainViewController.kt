package com.nflmustwatch.app

import androidx.compose.ui.window.ComposeUIViewController
import com.nflmustwatch.app.data.NsLogoDiskCache
import com.nflmustwatch.app.data.TeamLogoLoader
import com.nflmustwatch.core.CoreFactory
import com.nflmustwatch.core.data.settings.InMemoryAppPreferences
import platform.UIKit.UIViewController

/**
 * iOS entry point. The shared UI already runs here; what iOS still lacks is persistent settings
 * and a background refresh, which is why the digest is Android-only for now.
 */
@Suppress("ktlint:standard:function-naming") // Name expected by the Xcode project.
fun MainViewController(): UIViewController {
    if (!AppServices.isInstalled) {
        AppServices.install(
            AppGraph(
                repository = CoreFactory.createGameRepository(),
                preferences = InMemoryAppPreferences(),
                logoLoader = TeamLogoLoader(
                    fetcher = CoreFactory.createBytesFetcher(),
                    diskCache = NsLogoDiskCache(),
                ),
            ),
        )
    }
    return ComposeUIViewController { App() }
}
