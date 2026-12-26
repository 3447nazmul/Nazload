plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.nazneurallabs.nazload"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.nazneurallabs.nazload"
        minSdk = 24
        targetSdk = 36
        versionCode = 32
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // youtubedl-android ships native Python/ffmpeg/aria2c per ABI.
        // arm64-v8a covers nearly all current phones; armeabi-v7a keeps
        // older 32-bit devices working. x86/x86_64 are emulator-only and
        // would bloat the APK for real users.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    signingConfigs {
        create("release") {
            // Release keystore lives OUTSIDE the source tree, local-only:
            // <project>/release/nazload-release.keystore (never committed,
            // never uploaded). Passwords come only from environment
            // variables at build time and are never written to any file.
            storeFile = File(rootProject.projectDir.parentFile, "release/nazload-release.keystore")
            storePassword = System.getenv("NAZLOAD_STORE_PASS")
            keyAlias = "nazload"
            keyPassword = System.getenv("NAZLOAD_KEY_PASS")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        jniLibs {
            // youtubedl-android extracts its bundled Python/ffmpeg/aria2c
            // payloads from the native lib dir at first launch, so the
            // .so files must be extracted to disk (legacy packaging).
            useLegacyPackaging = true
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.11.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.biometric:biometric:1.1.0")

    // On-device yt-dlp engine (bundled Python + yt-dlp + QuickJS),
    // ffmpeg for merging/extracting audio, aria2c for fast resumable
    // downloads. GPL-3.0; app source stays open on GitHub.
    val youtubedlAndroid = "0.18.1"
    implementation("io.github.junkfood02.youtubedl-android:library:$youtubedlAndroid")
    implementation("io.github.junkfood02.youtubedl-android:ffmpeg:$youtubedlAndroid")
    implementation("io.github.junkfood02.youtubedl-android:aria2c:$youtubedlAndroid")

    // Unit tests (pure-Kotlin logic only; no Robolectric)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlin:kotlin-test:2.2.20")
}
