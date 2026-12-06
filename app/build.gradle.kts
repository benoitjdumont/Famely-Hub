plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "studio.gyrorider.familyhub"
    compileSdk = 35

    defaultConfig {
        applicationId = "studio.gyrorider.familyhub"
        // 23 (Android 6) is the lowest version the encrypted storage for account passwords supports.
        minSdk = 23
        targetSdk = 28
        // CI sets GITHUB_RUN_NUMBER, which grows on every build, so each new APK
        // is a valid upgrade over the previous one. Local builds fall back to 1.
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // One fixed debug key for every build (committed on purpose, debug only).
    // Android refuses to install an update signed with a different key, so the
    // default per-machine debug key on CI would break upgrades.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    // Encrypted storage for calendar account passwords.
    implementation("androidx.security:security-crypto:1.0.0")
    // On-device text recognition for Magic Import: no account, no network needed.
    implementation("com.google.mlkit:text-recognition:16.0.1")

    testImplementation("junit:junit:4.13.2")
}
