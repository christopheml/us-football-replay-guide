import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinJvm)
    application
}

// Same bytecode level as `:core`, whatever JDK runs Gradle.
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

application {
    applicationName = "us-football-replay-guide"
    mainClass.set("com.usfootballreplayguide.cli.MainKt")
    // Ktor pulls in the SLF4J API without a logger; silence its "no providers" warning.
    applicationDefaultJvmArgs = listOf("-Dslf4j.internal.verbosity=ERROR")
}

dependencies {
    implementation(project(":core"))
    implementation(libs.kotlinx.coroutines.core)
}
