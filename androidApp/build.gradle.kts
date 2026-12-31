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
    alias(libs.plugins.androidApplication)
}

// The application shell: AGP 9 refuses to sit alongside the Kotlin Multiplatform plugin, so all of
// the Kotlin (including `MainActivity` and the `Application`) lives in `:composeApp` and this module
// only packages it with the launcher manifest, icon and splash theme.
data class ReleaseSigningConfig(
    val keystorePath: String,
    val keystorePassword: String,
    val keyAlias: String,
    val keyPassword: String,
)

fun buildProperty(name: String): String? = providers.environmentVariable(name)
    .orElse(providers.gradleProperty(name))
    .orNull
    ?.takeIf { it.isNotBlank() }

fun deriveVersionCode(versionName: String): Int {
    val match = Regex("""^(\d+)\.(\d+)(?:\.(\d+))?""").find(versionName) ?: return 1
    val major = match.groupValues[1].toIntOrNull() ?: return 1
    val minor = match.groupValues[2].toIntOrNull() ?: return 1
    val patch = match.groupValues[3].toIntOrNull() ?: 0
    if (minor >= 1_000 || patch >= 1_000) return 1
    return (major * 1_000_000 + minor * 1_000 + patch).coerceAtLeast(1)
}

val releaseKeystorePath = buildProperty("ANDROID_KEYSTORE_PATH")
val releaseKeystorePassword = buildProperty("ANDROID_KEYSTORE_PASSWORD")
val releaseKeyAlias = buildProperty("ANDROID_KEY_ALIAS")
val releaseKeyPassword = buildProperty("ANDROID_KEY_PASSWORD")
val releaseSigning =
    if (
        releaseKeystorePath != null &&
        releaseKeystorePassword != null &&
        releaseKeyAlias != null &&
        releaseKeyPassword != null
    ) {
        ReleaseSigningConfig(
            keystorePath = releaseKeystorePath,
            keystorePassword = releaseKeystorePassword,
            keyAlias = releaseKeyAlias,
            keyPassword = releaseKeyPassword,
        )
    } else {
        null
    }

val configuredVersionName = buildProperty("ANDROID_VERSION_NAME")
    ?.removePrefix("v")
    ?.takeIf { it.isNotBlank() }
val appVersionName = configuredVersionName ?: "1.0"
val appVersionCode = buildProperty("ANDROID_VERSION_CODE")
    ?.toIntOrNull()
    ?: configuredVersionName?.let(::deriveVersionCode)
    ?: 1

android {
    namespace = "fr.christopheml.ufrg"
    compileSdk = libs.versions.androidCompileSdk.get().toInt()

    defaultConfig {
        applicationId = "fr.christopheml.ufrg"
        minSdk = libs.versions.androidMinSdk.get().toInt()
        targetSdk = libs.versions.androidTargetSdk.get().toInt()
        versionCode = appVersionCode
        versionName = appVersionName
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    signingConfigs {
        releaseSigning?.let { signing ->
            create("release") {
                storeFile = rootProject.file(signing.keystorePath)
                storePassword = signing.keystorePassword
                keyAlias = signing.keyAlias
                keyPassword = signing.keyPassword
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (releaseSigning != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
}

dependencies {
    implementation(project(":composeApp"))
}
