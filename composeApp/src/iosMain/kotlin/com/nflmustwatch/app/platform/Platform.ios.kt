package com.nflmustwatch.app.platform

import androidx.compose.runtime.Composable
import com.nflmustwatch.core.data.settings.UserSettings

@Composable
actual fun RequestDigestPermission(enabled: Boolean) = Unit

/** The morning digest is scheduled by WorkManager, which is Android only. */
actual fun syncDigestSchedule(settings: UserSettings) = Unit
