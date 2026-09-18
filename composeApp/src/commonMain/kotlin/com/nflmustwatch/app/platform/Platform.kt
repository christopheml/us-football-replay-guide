package com.nflmustwatch.app.platform

import androidx.compose.runtime.Composable
import com.nflmustwatch.core.data.settings.UserSettings

/**
 * Asks for the notification permission when the digest is on, once the user has seen why. No-op
 * where the platform does not need it.
 */
@Composable
expect fun RequestDigestPermission(enabled: Boolean)

/** Schedules, reschedules or cancels the morning digest to match [settings]. */
expect fun syncDigestSchedule(settings: UserSettings)
