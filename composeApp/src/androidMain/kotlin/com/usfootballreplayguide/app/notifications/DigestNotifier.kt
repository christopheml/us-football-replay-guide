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

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.usfootballreplayguide.app.MainActivity
import com.usfootballreplayguide.app.R
import com.usfootballreplayguide.app.ui.Strings
import com.usfootballreplayguide.core.domain.MustWatchDigest
import com.usfootballreplayguide.core.text.Labels

/**
 * The morning notification.
 *
 * It lists the matchups with their rating and tier and nothing else: the digest it is built from
 * has already had every score stripped out, and the wording here never implies a winner.
 */
object DigestNotifier {

    private const val CHANNEL_ID = "must_watch_digest"
    private const val PREPARING_CHANNEL_ID = "must_watch_digest_preparing"
    private const val NOTIFICATION_ID = 2001
    const val PREPARING_NOTIFICATION_ID = 2003
    private const val MAX_INBOX_LINES = 5

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.digest_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.digest_channel_description)
            setShowBadge(true)
        }
        val preparingChannel = NotificationChannel(
            PREPARING_CHANNEL_ID,
            context.getString(R.string.digest_preparing_channel_name),
            NotificationManager.IMPORTANCE_MIN,
        ).apply {
            setShowBadge(false)
        }
        context.getSystemService(NotificationManager::class.java)
            ?.createNotificationChannels(listOf(channel, preparingChannel))
    }

    /** Silent notification shown while the digest is built on Android 11 and older. */
    fun preparingNotification(context: Context): Notification =
        NotificationCompat.Builder(context, PREPARING_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.digest_preparing_title))
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setSilent(true)
            .build()

    /** Posts the notification if enabled and non-empty; returns true when actually posted. */
    fun show(context: Context, digest: MustWatchDigest.Digest): Boolean {
        if (digest.isEmpty) return false
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return false

        val lines = digest.games.map { entry ->
            "${entry.matchup} · ${Labels.verdict(entry.verdict)}"
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_MUST_WATCH, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(Strings.digestTitle(digest.games.size))
            .setContentText(Strings.digestSummary(lines.take(2)))
            .setStyle(
                NotificationCompat.InboxStyle().also { style ->
                    if (lines.size <= MAX_INBOX_LINES) {
                        lines.forEach(style::addLine)
                    } else {
                        val visible = MAX_INBOX_LINES - 1
                        lines.take(visible).forEach(style::addLine)
                        style.addLine(Strings.digestMoreGames(lines.size - visible))
                    }
                    style.setSummaryText(Strings.gamesPlayed(digest.allGamesPlayed))
                },
            )
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        return runCatching { manager.notify(NOTIFICATION_ID, notification) }.isSuccess
    }
}
