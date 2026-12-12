package com.nflmustwatch.core

import com.nflmustwatch.core.data.DefaultGameRepository
import com.nflmustwatch.core.data.GameRepository
import com.nflmustwatch.core.data.RemoteBytesFetcher
import com.nflmustwatch.core.data.cache.GameDataCache
import com.nflmustwatch.core.data.cache.InMemoryGameDataCache
import com.nflmustwatch.core.data.remote.EspnApi
import com.nflmustwatch.core.data.remote.KtorBytesFetcher
import com.nflmustwatch.core.data.remote.createAssetHttpClient
import com.nflmustwatch.core.data.remote.createEspnHttpClient
import com.nflmustwatch.core.data.remote.platformHttpEngine
import com.nflmustwatch.core.scoring.ActionScoreCalculator
import com.nflmustwatch.core.scoring.ActionScoreConfig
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
