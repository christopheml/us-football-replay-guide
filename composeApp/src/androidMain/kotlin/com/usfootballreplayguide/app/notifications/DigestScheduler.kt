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

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import com.usfootballreplayguide.app.ui.settings.MAX_DIGEST_HOUR
import com.usfootballreplayguide.app.ui.settings.MIN_DIGEST_HOUR
import com.usfootballreplayguide.core.data.settings.UserSettings
import com.usfootballreplayguide.core.domain.DigestTiming
import kotlinx.datetime.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.time.Clock

/**
 * Fires the morning digest at the chosen hour.
 *
 * A periodic WorkManager job cannot do that: with a network constraint, Doze only lets it run in
 * maintenance windows that end up hours apart, and every late run pushes the next ones back. An
 * allow-while-idle alarm wakes the app on time instead; it then hands the network work over to an
 * expedited job, which keeps network access while the device dozes.
 */
object DigestScheduler {

    internal const val ACTION_DIGEST_ALARM = "com.usfootballreplayguide.app.action.DIGEST_ALARM"

    /** Periodic job used by earlier versions, cancelled so the digest never fires twice. */
    private const val LEGACY_PERIODIC_WORK = "must-watch-digest"
    private const val RUN_WORK = "must-watch-digest-run"
    private const val ALARM_REQUEST_CODE = 2002

    /** Arms (or cancels) the next alarm to match [settings]. Idempotent: safe to call anytime. */
    fun sync(context: Context, settings: UserSettings) {
        val appContext = context.applicationContext
        WorkManager.getInstance(appContext).cancelUniqueWork(LEGACY_PERIODIC_WORK)
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        val operation = alarmOperation(appContext)
        if (!settings.digestEnabled) {
            alarmManager.cancel(operation)
            return
        }
        val triggerAt = DigestTiming.nextTrigger(
            hour = settings.digestHour.coerceIn(MIN_DIGEST_HOUR, MAX_DIGEST_HOUR),
            now = Clock.System.now(),
            timeZone = TimeZone.currentSystemDefault(),
        ).toEpochMilliseconds()
        if (canScheduleExactAlarms(alarmManager)) {
            try {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    operation,
                )
                return
            } catch (_: SecurityException) {
                // Permission revoked in the meantime: fall back to an inexact alarm below.
            }
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, operation)
    }

    /** Builds and posts the digest now, as soon as the network is available. */
    fun enqueueRun(context: Context) {
        val request = OneTimeWorkRequestBuilder<DigestWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            // Retries wait for the next feed publish when a night game's play-by-play is late.
            .setBackoffCriteria(BackoffPolicy.LINEAR, 1, TimeUnit.HOURS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .build()
        // A run still waiting from a previous day is superseded by today's.
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(RUN_WORK, ExistingWorkPolicy.REPLACE, request)
    }

    private fun canScheduleExactAlarms(alarmManager: AlarmManager): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    private fun alarmOperation(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        ALARM_REQUEST_CODE,
        Intent(context, DigestAlarmReceiver::class.java).setAction(ACTION_DIGEST_ALARM),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
