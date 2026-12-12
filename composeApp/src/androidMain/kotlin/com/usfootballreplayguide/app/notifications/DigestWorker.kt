package com.usfootballreplayguide.app.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.usfootballreplayguide.app.AppServices
import com.usfootballreplayguide.core.suspendRunCatching

/**
 * Runs once a day, early: rates yesterday's games and, if any of them are worth it, posts the
 * digest. Ratings land in the shared cache, so opening the app afterwards is instant.
 */
class DigestWorker(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        if (!AppServices.isInstalled) {
            return if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
        }
        val graph = AppServices.graph

        return suspendRunCatching {
            val settings = graph.preferences.current()
            if (!settings.digestEnabled) return@suspendRunCatching
            val digest = graph.digest.forYesterday().getOrThrow()
            val digestDay = digest.generatedOn.toString()
            if (settings.lastDigestDate == digestDay) return@suspendRunCatching
            if (DigestNotifier.show(applicationContext, digest)) {
                graph.preferences.setLastDigestDate(digestDay)
            }
        }.fold(
            onSuccess = { Result.success() },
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
