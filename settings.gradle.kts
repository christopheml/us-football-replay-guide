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

rootProject.name = "us-football-replay-guide"

pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
        google()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        google()
    }
}

include(":core")
include(":cli")

// The Android application module needs the Android SDK and Google's Maven repository.
// Headless environments (CI running only the shared unit tests) can opt out with
// `-PskipAndroidApp=true`, which keeps `:core` fully buildable on its own.
val skipAndroidApp = (providers.gradleProperty("skipAndroidApp").orNull ?: "false").toBoolean()
if (!skipAndroidApp) {
    include(":composeApp")
    include(":androidApp")
}
