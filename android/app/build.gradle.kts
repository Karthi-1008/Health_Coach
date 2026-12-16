plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.healthcoach.app"
    compileSdk = 35
    ndkVersion = "26.1.10909125"

    defaultConfig {
        applicationId = "com.healthcoach.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        // Must match the targets passed to cargo-ndk below.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    // Encrypted storage for the API key. Deprecated upstream but still the simplest Keystore-backed option.
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
}

// Builds the Rust core into src/main/jniLibs before every Android build.
// Needs: rustup targets aarch64-linux-android + armv7-linux-androideabi, `cargo install cargo-ndk`, and the Android NDK.
val rustDir = rootProject.projectDir.parentFile.resolve("rust-core")
val jniOut = layout.projectDirectory.dir("src/main/jniLibs").asFile

val buildRust = tasks.register<Exec>("buildRust") {
    workingDir = rustDir
    val sdkDir = android.sdkDirectory
    environment("ANDROID_HOME", sdkDir.absolutePath)
    environment("ANDROID_NDK_HOME", sdkDir.resolve("ndk/${android.ndkVersion}").absolutePath)
    commandLine(
        "cargo", "ndk",
        "-t", "arm64-v8a", "-t", "armeabi-v7a",
        "-P", "26",
        "-o", jniOut.absolutePath,
        "build", "--release",
    )
}
tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(buildRust) }
