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

package com.usfootballreplayguide.app.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.usfootballreplayguide.app.AppServices
import com.usfootballreplayguide.core.suspendRunCatching

/**
 * Started by the digest alarm: rates yesterday's games and, if any of them are worth it, posts the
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

    /** Only used before Android 12, where expedited work runs as a short foreground service. */
    override suspend fun getForegroundInfo(): ForegroundInfo = ForegroundInfo(
        DigestNotifier.PREPARING_NOTIFICATION_ID,
        DigestNotifier.preparingNotification(applicationContext),
    )

    private companion object {
        const val MAX_ATTEMPTS = 3
    }
}
