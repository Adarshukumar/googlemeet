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
        versionCode = 2
        versionName = "0.01.1"

        // Strips ~80 unused language packs from resources
        resourceConfigurations += listOf("en")
    }

    // Release signing comes from CI secrets (RELEASE_KEYSTORE_PATH / _STORE_PASSWORD /
    // _KEY_ALIAS / _KEY_PASSWORD). Locally — or if secrets are absent — we fall back to
    // the auto-generated debug keystore so `gradle :app:assembleRelease` still works.
    // See docs/SETUP-SIGNING.md for creating the keystore + wiring the secrets.
    signingConfigs {
        getByName("debug")
        create("release") {
            val ksPath = System.getenv("RELEASE_KEYSTORE_PATH")
            if (!ksPath.isNullOrEmpty()) {
                storeFile = file(ksPath)
                storePassword = System.getenv("RELEASE_STORE_PASSWORD")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
                storeType = "PKCS12"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (!System.getenv("RELEASE_KEYSTORE_PATH").isNullOrEmpty()) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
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
