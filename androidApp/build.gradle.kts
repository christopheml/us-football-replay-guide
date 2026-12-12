plugins {
    alias(libs.plugins.androidApplication)
}

// The application shell: AGP 9 refuses to sit alongside the Kotlin Multiplatform plugin, so all of
// the Kotlin (including `MainActivity` and the `Application`) lives in `:composeApp` and this module
// only packages it with the launcher manifest, icon and splash theme.
android {
    namespace = "com.nflmustwatch.app.android"
    compileSdk = libs.versions.androidCompileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.nflmustwatch.app"
        minSdk = libs.versions.androidMinSdk.get().toInt()
        targetSdk = libs.versions.androidTargetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
}

dependencies {
    implementation(project(":composeApp"))
}
