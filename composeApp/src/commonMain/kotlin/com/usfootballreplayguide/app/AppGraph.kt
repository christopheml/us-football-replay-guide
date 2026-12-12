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

import com.usfootballreplayguide.app.data.TeamLogoLoader
import com.usfootballreplayguide.core.CoreFactory
import com.usfootballreplayguide.core.data.GameRepository
import com.usfootballreplayguide.core.data.settings.AppPreferences
import com.usfootballreplayguide.core.domain.MustWatchDigest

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
