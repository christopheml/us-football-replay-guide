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

package com.usfootballreplayguide.app.platform

import androidx.compose.runtime.Composable
import com.usfootballreplayguide.core.data.settings.UserSettings

/**
 * Asks for the notification permission when [enabled] is true, invoking [onDenied] if the user
 * declines so the toggle does not stay misleadingly on.
 */
@Composable
expect fun RequestDigestPermission(enabled: Boolean, onDenied: () -> Unit = {})

/** Schedules, reschedules or cancels the morning digest to match [settings]. */
expect fun syncDigestSchedule(settings: UserSettings)
