package com.usfootballreplayguide.core.data.remote

import io.ktor.client.engine.HttpClientEngineFactory

/** Platform HTTP engine factory (OkHttp on JVM/Android) so Ktor owns and closes the engine. */
internal expect fun platformHttpEngine(): HttpClientEngineFactory<*>
