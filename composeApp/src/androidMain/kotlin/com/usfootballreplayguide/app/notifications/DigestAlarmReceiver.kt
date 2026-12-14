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

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.usfootballreplayguide.app.AppServices
import com.usfootballreplayguide.core.suspendRunCatching
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Receives the digest alarm, and re-arms it whenever the system may have dropped or shifted it:
 * reboot, app update, clock or time zone change, exact alarm permission change.
 */
class DigestAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        if (intent.action == DigestScheduler.ACTION_DIGEST_ALARM) {
            DigestScheduler.enqueueRun(appContext)
        }
        if (!AppServices.isInstalled) return
        val pendingResult = goAsync()
        scope.launch {
            try {
                suspendRunCatching {
                    DigestScheduler.sync(appContext, AppServices.graph.preferences.current())
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
