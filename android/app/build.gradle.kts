plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.21"
    id("org.jetbrains.kotlin.plugin.serialization") version "2.1.21"
    id("com.google.dagger.hilt.android")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.nexusfiles.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.nexusfiles.app"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    // Use a Java 17 toolchain for compilation even when the host JDK is newer.
    // Gradle will auto-provision JDK 17 via Foojay Toolchains if not already present.
    kotlin {
        jvmToolchain(17)
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    sourceSets {
        getByName("main") {
            jniLibs.srcDirs("src/main/jniLibs")
            // UniFFI-generated Kotlin bindings land here via generate.sh
            kotlin.srcDirs("src/main/kotlin")
            // Copy models/manifest.json into assets so ModelRepository can read it at runtime
            // via context.assets.open("manifest.json")
            assets.srcDirs("src/main/assets", "${rootDir}/../models")
        }
    }
}

dependencies {
    // JNA for UniFFI Kotlin bindings on Android
    implementation("net.java.dev.jna:jna:5.14.0@aar")

    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material3:material3-adaptive-navigation-suite")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("com.google.dagger:hilt-android:2.51.1")
    ksp("com.google.dagger:hilt-android-compiler:2.51.1")
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")

    // Navigation
    implementation("androidx.navigation:navigation-compose:2.8.5")

    // DataStore
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // Splash screen API — system-level splash via AndroidX
    implementation("androidx.core:core-splashscreen:1.0.1")

    // WorkManager (needed for Phase 3 bg jobs — Hilt-Work wiring ready now)
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.hilt:hilt-work:1.2.0")
    ksp("androidx.hilt:hilt-compiler:1.2.0")

    // Foundation (for HorizontalPager)
    implementation("androidx.compose.foundation:foundation")

    // Extended Material Icons (Shield, CheckCircle, etc.) — R8 tree-shakes unused in release
    implementation("androidx.compose.material:material-icons-extended")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("io.mockk:mockk:1.13.13")

    androidTestImplementation("androidx.test.ext:junit:1.2.1")

    debugImplementation("androidx.compose.ui:ui-tooling")
}

// ---------------------------------------------------------------------------
// Rust / UniFFI build integration
// ---------------------------------------------------------------------------

/**
 * Builds the nexus_core cdylib for arm64-v8a via cargo-ndk.
 * Outputs .so files to src/main/jniLibs/<ABI>/ so the Android build picks
 * them up automatically.
 *
 * Prerequisite: `cargo install cargo-ndk` and Android NDK installed.
 */
val cargoNdkBuild by tasks.registering(Exec::class) {
    description = "Build nexus_core Rust cdylib for Android ABIs via cargo-ndk"
    val ndkRoot = System.getenv("ANDROID_NDK_ROOT")
        ?: System.getenv("ANDROID_NDK")
        ?: "${System.getProperty("user.home")}/Library/Android/sdk/ndk/26.1.10909125"
    environment("ANDROID_NDK_ROOT", ndkRoot)
    environment("ANDROID_NDK", ndkRoot)
    environment("NDK_ROOT", ndkRoot)
    commandLine(
        "cargo", "ndk",
        "-t", "arm64-v8a",
        "-o", "${projectDir}/src/main/jniLibs",
        "build",
        "-p", "nexus_core",
        "--manifest-path", "${rootDir}/../Cargo.toml"
    )
    workingDir = rootDir.parentFile
}

/**
 * Generates UniFFI Kotlin bindings from nexus.udl.
 * Output goes to src/main/kotlin/com/nexusfiles/uniffi/ (package: uniffi.nexus_core).
 * Depends on cargoNdkBuild because the bindgen runner needs the compiled library.
 */
val generateUniffiBindings by tasks.registering(Exec::class) {
    description = "Generate UniFFI Kotlin bindings from nexus.udl"
    dependsOn(cargoNdkBuild)
    commandLine(
        "bash", "${rootDir}/../tooling/uniffi/generate.sh"
    )
    workingDir = rootDir.parentFile
}

tasks.named("preBuild") {
    dependsOn(generateUniffiBindings)
}
