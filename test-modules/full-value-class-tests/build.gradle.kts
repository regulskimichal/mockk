import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Tests for full value classes (`-Xfull-value-classes`), which need Kotlin 2.5 or later. The main build uses an
// older Kotlin Gradle plugin, so this is a build of its own. `check` of the main build also runs these tests.
//
// Once the main build uses Kotlin 2.5, this can become a regular module.

plugins {
    kotlin("jvm") version "2.5.0"
    id("com.diffplug.spotless") version libs.versions.spotless
}

dependencies {
    // The module of the main build
    testImplementation("io.mockk:mockk")
    testImplementation(kotlin("reflect"))
    testImplementation(kotlin("test-junit5"))

    testImplementation(platform(libs.kotlin.coroutines.bom))
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-core")

    testImplementation(platform(libs.junit.bom))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

kotlin {
    jvmToolchain {
        // The main build has the default in its gradle.properties, which do not apply here
        languageVersion =
            providers
                .gradleProperty("io_mockk_java_toolchain_test_version")
                .orElse("17")
                .map(JavaLanguageVersion::of)
    }
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
        freeCompilerArgs.add("-Xfull-value-classes")
    }
}

// There are no Java sources, but Gradle requires the same target as for Kotlin
java {
    targetCompatibility = JavaVersion.VERSION_17
}

tasks.test {
    useJUnitPlatform()
}

spotless {
    kotlin {
        ktlint()
        target("src/*/kotlin/**/*.kt")
    }
    kotlinGradle {
        ktlint()
    }
}
