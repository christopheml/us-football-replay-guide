package com.nflmustwatch.app.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.nflmustwatch.app.MainActivity
import com.nflmustwatch.app.R
import com.nflmustwatch.app.ui.Strings
import com.nflmustwatch.core.data.settings.ScoringMode
import com.nflmustwatch.core.domain.MustWatchDigest
import com.nflmustwatch.core.text.Labels

/**
 * The morning notification.
 *
 * It lists the matchups with their rating and tier and nothing else: the digest it is built from
 * has already had every score stripped out, and the wording here never implies a winner.
 */
object DigestNotifier {

    private const val CHANNEL_ID = "must_watch_digest"
    private const val NOTIFICATION_ID = 2001

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.digest_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.digest_channel_description)
            setShowBadge(true)
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun show(context: Context, digest: MustWatchDigest.Digest) {
        if (digest.isEmpty) return
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return

        val lines = digest.games.map { game ->
            val rating = when (digest.scoringMode) {
                ScoringMode.CLASSIC -> game.interest?.let {
                    val value = if (it.hasPartialStats) "${it.value}*" else "${it.value}"
                    "$value · ${Labels.tier(it.tier)}"
                }

                ScoringMode.ACTION -> game.actionScore?.let { Labels.verdict(it.verdict) }
            }
            if (rating != null) "${game.matchup} · $rating" else game.matchup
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
                    lines.take(5).forEach(style::addLine)
                    style.setSummaryText(Strings.gamesPlayed(digest.allGamesPlayed))
                },
            )
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        runCatching { manager.notify(NOTIFICATION_ID, notification) }
    }
}
