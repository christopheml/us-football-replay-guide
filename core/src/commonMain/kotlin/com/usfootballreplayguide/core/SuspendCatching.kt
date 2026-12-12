package com.usfootballreplayguide.core

import kotlinx.coroutines.CancellationException

/**
 * Like [runCatching], but rethrows [CancellationException] (and JVM [Error]s) so structured
 * concurrency stays intact when a coroutine is cancelled mid-flight.
 */
inline fun <T> suspendRunCatching(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}
