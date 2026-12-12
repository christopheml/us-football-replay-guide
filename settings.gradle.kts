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
