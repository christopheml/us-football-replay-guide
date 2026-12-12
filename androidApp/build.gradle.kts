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

fun signingProperty(name: String): String? = providers.environmentVariable(name)
    .orElse(providers.gradleProperty(name))
    .orNull
    ?.takeIf { it.isNotBlank() }

val releaseKeystorePath = signingProperty("ANDROID_KEYSTORE_PATH")
val releaseKeystorePassword = signingProperty("ANDROID_KEYSTORE_PASSWORD")
val releaseKeyAlias = signingProperty("ANDROID_KEY_ALIAS")
val releaseKeyPassword = signingProperty("ANDROID_KEY_PASSWORD")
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

android {
    namespace = "com.usfootballreplayguide.app.android"
    compileSdk = libs.versions.androidCompileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.usfootballreplayguide.app"
        minSdk = libs.versions.androidMinSdk.get().toInt()
        targetSdk = libs.versions.androidTargetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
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
