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
