package com.nflmustwatch.app.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.nflmustwatch.core.data.settings.UserSettings
import java.util.concurrent.TimeUnit
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

object DigestScheduler {

    private const val WORK_NAME = "must-watch-digest"

    fun sync(context: Context, settings: UserSettings) {
        val workManager = WorkManager.getInstance(context)
        if (!settings.digestEnabled) {
            workManager.cancelUniqueWork(WORK_NAME)
            return
        }

        val request = PeriodicWorkRequestBuilder<DigestWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(minutesUntilNext(settings.digestHour), TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .build()

        workManager.enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    /** Minutes from now until the next occurrence of [hour] o'clock, local time. */
    internal fun minutesUntilNext(
        hour: Int,
        now: kotlin.time.Instant = Clock.System.now(),
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): Long {
        val local = now.toLocalDateTime(timeZone)
        val todayAtHour = LocalDateTime(local.date, kotlinx.datetime.LocalTime(hour, 0))
            .toInstant(timeZone)
        val target = if (todayAtHour > now) todayAtHour else todayAtHour + 1.days
        return ((target - now).inWholeMinutes).coerceAtLeast(1)
    }
}
