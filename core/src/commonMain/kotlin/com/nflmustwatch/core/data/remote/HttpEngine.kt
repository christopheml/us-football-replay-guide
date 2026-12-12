package com.nflmustwatch.core.data.remote

import io.ktor.client.engine.HttpClientEngine

/** Platform HTTP engine (OkHttp on JVM/Android). */
internal expect fun platformHttpEngine(): HttpClientEngine
