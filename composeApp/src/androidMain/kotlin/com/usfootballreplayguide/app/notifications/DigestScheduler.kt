package com.usfootballreplayguide.app.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.usfootballreplayguide.core.data.settings.UserSettings
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import java.util.concurrent.TimeUnit
import kotlin.time.Clock

object DigestScheduler {

    private const val WORK_NAME = "must-watch-digest"

    /**
     * Keeps WorkManager aligned with [settings]. Pass [replaceExisting] = `false` during app
     * startup so a WorkManager wakeup at the scheduled hour does not push today's pending run out
     * by 24 hours.
     */
    fun sync(context: Context, settings: UserSettings, replaceExisting: Boolean = true) {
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

        val policy = if (replaceExisting) {
            ExistingPeriodicWorkPolicy.UPDATE
        } else {
            ExistingPeriodicWorkPolicy.KEEP
        }
        workManager.enqueueUniquePeriodicWork(WORK_NAME, policy, request)
    }

    /** Minutes from now until the next occurrence of [hour] o'clock, local time. */
    internal fun minutesUntilNext(
        hour: Int,
        now: kotlin.time.Instant = Clock.System.now(),
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): Long {
        val clampedHour = hour.coerceIn(0, 23)
        val local = now.toLocalDateTime(timeZone)
        val todayAtHour = LocalDateTime(local.date, LocalTime(clampedHour, 0)).toInstant(timeZone)
        val target = if (todayAtHour > now) {
            todayAtHour
        } else {
            LocalDateTime(local.date.plus(1, DateTimeUnit.DAY), LocalTime(clampedHour, 0))
                .toInstant(timeZone)
        }
        return ((target - now).inWholeMinutes).coerceAtLeast(1)
    }
}
