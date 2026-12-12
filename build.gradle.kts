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

plugins {
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinJvm) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidKotlinMultiplatformLibrary) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.spotless)
}

// Formatting & GPL-3.0-or-later license headers: ktlint in IntelliJ IDEA style (.editorconfig)
// plus automated license headers across Kotlin, Gradle Kotlin DSL, and Python source files.
// The Gradle daemon keeps the first .editorconfig it reads: run `./gradlew --stop` after changing it.
spotless {
    kotlin {
        target("**/*.kt")
        targetExclude("**/build/**")
        ktlint(libs.versions.ktlint.get()).setEditorConfigPath(rootProject.file(".editorconfig"))
        licenseHeaderFile(rootProject.file("gradle/license-header.txt"))
    }
    kotlinGradle {
        target("**/*.gradle.kts")
        targetExclude("**/build/**")
        ktlint(libs.versions.ktlint.get()).setEditorConfigPath(rootProject.file(".editorconfig"))
        licenseHeaderFile(
            rootProject.file("gradle/license-header.txt"),
            "^(plugins|pluginManagement|dependencyResolutionManagement|rootProject|import |buildscript)",
        )
    }
    format("python") {
        target("data_pipeline/**/*.py")
        targetExclude("**/__pycache__/**", "**/.venv/**")
        licenseHeaderFile(
            rootProject.file("gradle/license-header-py.txt"),
            "^(\"\"\"|from |import |def |class )",
        )
    }
}
