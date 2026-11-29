// Meet Agent v0.2.1 — Embedded browser + Google account chooser
// Kotlin + Android framework APIs + two thin Google client libraries.
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.meetagent.bot"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.meetagent.bot"
        minSdk = 26 // Android 8.0+ — adaptive icons, Oreo config APIs
        targetSdk = 35
        versionCode = 5
        versionName = "0.2.2"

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
    // Kotlin stdlib comes with the plugin. Two thin Google client libraries only:
    //  - play-services-auth: the standard "Sign in with Google" bottom sheet that
    //    lists the Google accounts signed in on this phone (no permissions needed).
    //  - androidx.webkit: WebView passkey support so an account with a passkey
    //    completes sign-in with a biometric tap inside the embedded browser.
    implementation("com.google.android.gms:play-services-auth:21.3.0")
    implementation("androidx.webkit:webkit:1.12.1")
}
