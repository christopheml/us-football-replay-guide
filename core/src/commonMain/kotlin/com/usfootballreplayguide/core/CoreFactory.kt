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

package com.usfootballreplayguide.core

import com.usfootballreplayguide.core.data.DefaultGameRepository
import com.usfootballreplayguide.core.data.GameRepository
import com.usfootballreplayguide.core.data.RemoteBytesFetcher
import com.usfootballreplayguide.core.data.cache.GameDataCache
import com.usfootballreplayguide.core.data.cache.InMemoryGameDataCache
import com.usfootballreplayguide.core.data.remote.KtorBytesFetcher
import com.usfootballreplayguide.core.data.remote.NflverseFeedApi
import com.usfootballreplayguide.core.data.remote.createAssetHttpClient
import com.usfootballreplayguide.core.data.remote.createFeedHttpClient
import com.usfootballreplayguide.core.data.remote.platformHttpEngine
import com.usfootballreplayguide.core.scoring.ActionScoreCalculator
import com.usfootballreplayguide.core.scoring.ActionScoreConfig
import kotlin.time.Clock

/**
 * The module's only entry point: platform code gets a [GameRepository] and asset fetcher without
 * ever seeing Ktor or the static nflverse feed wire format.
 */
object CoreFactory {

    fun createGameRepository(
        cache: GameDataCache = InMemoryGameDataCache(),
        config: ActionScoreConfig = ActionScoreConfig.Default,
        clock: Clock = Clock.System,
        feedBaseUrl: String = NflverseFeedApi.DEFAULT_BASE_URL,
    ): GameRepository = DefaultGameRepository(
        api = NflverseFeedApi(
            client = createFeedHttpClient(platformHttpEngine()),
            baseUrl = feedBaseUrl,
        ),
        cache = cache,
        actionCalculator = ActionScoreCalculator(config),
        clock = clock,
    )

    fun createBytesFetcher(): RemoteBytesFetcher =
        KtorBytesFetcher(createAssetHttpClient(platformHttpEngine()))
}
