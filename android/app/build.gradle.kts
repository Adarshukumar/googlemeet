// Meet Agent v0.01 — the "Base Form"
// Pure native Kotlin + Android framework APIs. ZERO third-party dependencies,
// so R8 + resource shrinking can get the release APK down to roughly ~1–2 MB.
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.meetagent.bot"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.meetagent.bot"
        minSdk = 26 // Android 8.0+ — adaptive icons, Oreo config APIs
        targetSdk = 35
        versionCode = 1
        versionName = "0.01"

        // Strips ~80 unused language packs from resources
        resourceConfigurations += listOf("en")
    }

    // CI builds the release APK with this config. Debug signing is used so the
    // v0.01 sideload APK is installable out-of-the-box. For a proper Play Store
    // release, point storeFile/keyAlias at secrets instead (see backend/README.md).
    signingConfigs {
        getByName("debug")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("debug")
        }
        debug {
            versionNameSuffix = "-debug"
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
        buildConfig = false // not needed for v0.01 — keep DEX smaller
    }
}

dependencies {
    // Intentionally empty. Kotlin stdlib is included by the Kotlin plugin.
    // v0.01 runs fully on-device (AccessibilityService + official Meet app),
    // so no OkHttp / coroutines / AndroidX are required yet. They arrive with v0.02.
}
