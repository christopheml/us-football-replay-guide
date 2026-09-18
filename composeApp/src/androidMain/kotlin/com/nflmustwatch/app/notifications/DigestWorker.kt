package com.nflmustwatch.app.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.nflmustwatch.app.AppServices

/**
 * Runs once a day, early: rates yesterday's games and, if any of them are worth it, posts the
 * digest. Ratings land in the shared cache, so opening the app afterwards is instant.
 */
class DigestWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val graph = runCatching { AppServices.graph }.getOrNull() ?: return Result.retry()
        val settings = graph.preferences.current()
        if (!settings.digestEnabled) return Result.success()

        return runCatching { graph.digest.forYesterday() }
            .fold(
                onSuccess = { digest ->
                    DigestNotifier.show(applicationContext, digest)
                    Result.success()
                },
                onFailure = {
                    // Usually a flaky network at 8am; WorkManager will back off and try again.
                    if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
                },
            )
    }

    private companion object {
        const val MAX_ATTEMPTS = 3
    }
}
