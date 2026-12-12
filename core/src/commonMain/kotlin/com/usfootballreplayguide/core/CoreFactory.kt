package com.usfootballreplayguide.core

import com.usfootballreplayguide.core.data.DefaultGameRepository
import com.usfootballreplayguide.core.data.GameRepository
import com.usfootballreplayguide.core.data.RemoteBytesFetcher
import com.usfootballreplayguide.core.data.cache.GameDataCache
import com.usfootballreplayguide.core.data.cache.InMemoryGameDataCache
import com.usfootballreplayguide.core.data.remote.EspnApi
import com.usfootballreplayguide.core.data.remote.KtorBytesFetcher
import com.usfootballreplayguide.core.data.remote.createAssetHttpClient
import com.usfootballreplayguide.core.data.remote.createEspnHttpClient
import com.usfootballreplayguide.core.data.remote.platformHttpEngine
import com.usfootballreplayguide.core.scoring.ActionScoreCalculator
import com.usfootballreplayguide.core.scoring.ActionScoreConfig
import kotlin.time.Clock

/**
 * The module's only entry point: platform code gets a [GameRepository] and asset fetcher without
 * ever seeing Ktor or ESPN.
 */
object CoreFactory {

    fun createGameRepository(
        cache: GameDataCache = InMemoryGameDataCache(),
        config: ActionScoreConfig = ActionScoreConfig.Default,
        clock: Clock = Clock.System,
    ): GameRepository = DefaultGameRepository(
        api = EspnApi(createEspnHttpClient(platformHttpEngine())),
        cache = cache,
        actionCalculator = ActionScoreCalculator(config),
        clock = clock,
    )

    fun createBytesFetcher(): RemoteBytesFetcher =
        KtorBytesFetcher(createAssetHttpClient(platformHttpEngine()))
}
