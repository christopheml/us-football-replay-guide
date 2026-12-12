package com.nflmustwatch.app

import com.nflmustwatch.app.data.TeamLogoLoader
import com.nflmustwatch.core.CoreFactory
import com.nflmustwatch.core.data.GameRepository
import com.nflmustwatch.core.data.settings.AppPreferences
import com.nflmustwatch.core.domain.MustWatchDigest

/**
 * Hand-rolled dependency graph. The app has a small, fixed set of services; a DI framework would
 * cost more than it saves.
 */
class AppGraph(
    val repository: GameRepository,
    val preferences: AppPreferences,
    val logoLoader: TeamLogoLoader = TeamLogoLoader(CoreFactory.createBytesFetcher()),
) : AutoCloseable {
    val digest: MustWatchDigest = MustWatchDigest(repository, preferences)

    override fun close() {
        repository.close()
        logoLoader.close()
    }
}

object AppServices {

    private var installed: AppGraph? = null

    fun install(graph: AppGraph) {
        installed = graph
    }

    val isInstalled: Boolean get() = installed != null

    val graph: AppGraph
        get() = installed ?: error("AppServices.install() must be called before the UI starts")
}
