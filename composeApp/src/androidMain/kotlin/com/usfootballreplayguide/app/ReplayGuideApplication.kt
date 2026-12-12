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

import android.app.Application
import android.content.Context
import com.usfootballreplayguide.app.data.DataStoreAppPreferences
import com.usfootballreplayguide.app.data.FileGameDataCache
import com.usfootballreplayguide.app.data.FileLogoDiskCache
import com.usfootballreplayguide.app.data.TeamLogoLoader
import com.usfootballreplayguide.app.notifications.DigestNotifier
import com.usfootballreplayguide.app.notifications.DigestScheduler
import com.usfootballreplayguide.core.CoreFactory
import com.usfootballreplayguide.core.suspendRunCatching
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ReplayGuideApplication : Application() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        AndroidAppContext.install(this)

        val preferences = DataStoreAppPreferences(this)
        val cacheFile = noBackupFilesDir.resolve("game-cache.json")
        val legacyCacheFile = filesDir.resolve("game-cache.json")
        if (!cacheFile.exists() && legacyCacheFile.exists()) {
            legacyCacheFile.renameTo(cacheFile)
        }
        val cache = FileGameDataCache(cacheFile)
        val logoCache = FileLogoDiskCache(cacheDir.resolve("team-logos"))
        AppServices.install(
            AppGraph(
                repository = CoreFactory.createGameRepository(cache = cache),
                preferences = preferences,
                logoLoader = TeamLogoLoader(
                    fetcher = CoreFactory.createBytesFetcher(),
                    diskCache = logoCache,
                ),
            ),
        )

        DigestNotifier.createChannel(this)
        scope.launch {
            suspendRunCatching {
                DigestScheduler.sync(
                    context = this@ReplayGuideApplication,
                    settings = preferences.current(),
                    replaceExisting = false,
                )
            }
        }
    }
}

/** Lets the shared code reach the application context without passing it through every layer. */
object AndroidAppContext {

    private var application: Context? = null

    fun install(context: Context) {
        application = context.applicationContext
    }

    val context: Context
        get() = application ?: error("AndroidAppContext.install() was not called")
}
