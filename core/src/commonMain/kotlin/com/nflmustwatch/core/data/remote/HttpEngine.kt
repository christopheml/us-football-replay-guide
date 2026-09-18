package com.nflmustwatch.core.data.remote

import io.ktor.client.engine.HttpClientEngine

/** Platform HTTP engine: OkHttp on JVM/Android, Darwin on iOS. */
internal expect fun platformHttpEngine(): HttpClientEngine
