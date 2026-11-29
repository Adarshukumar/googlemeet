# 03 — Android `.apk` Size & Cost-Cutting Calculations (Target: ≤ 5–6 MB)

## 1. Why Most AI / Browser Apps Bloat to 200–500 MB

If a developer builds an Android app using cross-platform frameworks, bundled browsers, or local speech models, the APK explodes immediately:
- **Bundled Chromium / GeckoView engine (`.so` native libs):** `70 MB – 140 MB`
- **Flutter empty release APK (engine + ICU data):** `~16 MB – 22 MB`
- **React Native / Expo release APK (Hermes + RN `.so`):** `~20 MB – 30 MB`
- **FFmpeg-Kit Android `.so` binaries:** `~35 MB – 90 MB`
- **On-device Whisper / Sherpa-ONNX speech model:** `~40 MB – 150 MB`

**Total Bloated Size:** **`220 MB – 500+ MB`** ❌

---

## 2. Exact Cost-Cut Budget: Getting Our `.apk` to `1.8 MB – 4.2 MB` ✅

By using **100% Native Kotlin + Android Platform APIs** and keeping heavy browser/AI compute either in our Cloud Bot Worker (Option A) or in the phone's already-installed Google Meet app + Cloud AI APIs (Option B), we cut **every single native `.so` binary out of the APK**:

| Module / Layer | ❌ Bloated Choice | ✅ Ultra-Lean Choice | Final Compressed Size in APK |
| :--- | :--- | :--- | :--- |
| **Language & Runtime** | Flutter / React Native (`20+ MB`) | **Native Kotlin** *(R8 tree-shaken stdlib)* | **`~0.35 – 0.55 MB`** |
| **UI Layer** | Compose + heavy Material3 fonts (`4–7 MB`) | **Android Native XML Views** *(or lightweight Material components shrunk by R8)* + System Roboto Font | **`~0.45 – 0.90 MB`** |
| **Browser / Meet Execution** | Bundled Chromium/GeckoView (`90+ MB`) | **0 MB in APK** *(Cloud Stealth Chrome worker OR phone's installed Meet app via `AccessibilityService`)* | **`0.00 MB`** |
| **HTTP + Live WebSockets** | Retrofit + Gson + Firebase (`5–10 MB`) | **`OkHttp` (HTTP + WebSocket)** *(or `java.net.HttpURLConnection` + tiny WS client)* + Android built-in **`org.json`** | **`~0.30 – 0.45 MB`** |
| **Remote Login Screen View** *(Option A only)* | Embedded WebRTC SDK (`12–18 MB` `libjingle`) | **Lightweight WebSocket Canvas/JPEG Frame Stream + Touch Forwarder** *(renders inside standard `ImageView`!)* | **`~0.05 MB`** *(50 KB!)* |
| **Voice Playback / TTS Audio** | Bundled TTS engine (`30+ MB`) | Android built-in **`MediaPlayer` / `AudioTrack` / `TextToSpeech`** | **`~0.02 MB`** *(20 KB!)* |
| **Icons, Graphics & Themes** | Multi-DPI PNGs (`5–12 MB`) | **VectorDrawable XML SVGs** + WebP launcher icon | **`~0.08 – 0.15 MB`** |
| **DEX Metadata & Manifest** | Unoptimized multi-DEX (`4+ MB`) | Single `classes.dex` with **R8 Full Mode** | **`~0.25 – 0.40 MB`** |
| **ESTIMATED TOTAL `.APK`** | **`220 MB – 500 MB`** | **Option B (On-Phone):** **`~1.8 MB – 3.2 MB`**<br>**Option A (Cloud Bot):** **`~2.2 MB – 4.2 MB`** | **Well under 5–6 MB!** ✅ |

> **Bonus Secret on Remote Login Size (Why We Avoid `libjingle` WebRTC in the APK):**  
> Including a native WebRTC C++ library (`libwebrtc.so`) inside an Android APK adds **~12–16 MB** just for one `.so` file! Instead, to show the one-time Google Sign-In screen from our Cloud Chrome inside the APK, our server streams compressed **WebP/JPEG frames over WebSocket** (at 10–15 FPS) into a standard Android `ImageView` and forwards tap `(x, y)` + keyboard input back over the same WebSocket. **Cost inside APK: ~50 KB instead of 15 MB!**

---

## 3. Production `app/build.gradle.kts` Config to Lock In `< 5 MB`

Copy this exact configuration when initializing the Android Studio project:

```kotlin
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.meetagent.bot"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.meetagent.bot"
        minSdk = 26 // Android 8.0+ (supports adaptive icons, Java 8 APIs natively without desugaring bloat)
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        // Keep only English strings (strips 80+ unused AppCompat language translations = saves ~600 KB)
        resourceConfigurations += listOf("en")

        // Use vector drawables natively (zero PNG generation bloat)
        vectorDrawables.useSupportLibrary = false
    }

    // Optional ABI split (though with zero .so libraries, our APK is already pure universal DEX < 4 MB!)
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a")
            isUniversalApk = true
        }
    }

    buildTypes {
        release {
            // 1. Aggressive R8 tree-shaking + obfuscation
            isMinifyEnabled = true
            // 2. Strip all unreferenced XML/drawable resources
            isShrinkResources = true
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
    buildFeatures {
        viewBinding = true // Zero runtime reflection overhead (~0 KB vs heavy frameworks)
    }
}

dependencies {
    // Ultra-lean dependency list — NO heavy frameworks, NO native .so libraries!
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0") // R8 strips 90% of unused widgets
    implementation("com.squareup.okhttp3:okhttp:4.12.0")          // HTTP + WebSockets in ~350 KB shrunk
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}
```

And in **`gradle.properties`**, enable R8 Full Mode + Optimized Resource Shrinking:

```properties
android.useAndroidX=true
android.enableR8.fullMode=true
android.r8.optimizedResourceShrinking=true
org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
```
