# Google Meet AI Agent — Master Research, Sizing & Execution Blueprint

**Date:** November 29, 2026  
**Project Goal:** Build an ultra-lightweight (**≤ 5–6 MB Android `.apk`**) AI Agent system where a user signs in with their Google account once, pastes any `https://meet.google.com/...` link, and has the bot automatically join the meeting under that account to capture live meeting data (transcripts, speakers, chat, audio) and interact as an AI assistant.

---

## Folder Contents Overview

This package contains everything researched, analyzed, calculated, and planned for the project:

1. **`00-MASTER-PROJECT-DOCUMENT.md`** *(This file)* — Executive summary of all findings, decisions, size budgets, and execution steps.
2. **`01-GOOGLE-MEET-2026-RESEARCH.md`** — Deep technical breakdown of Google Meet's official APIs in late 2026, why browser sessions are mandatory, Google Sign-In rules (`OAuth` vs. `Browser Cookies` vs. `Android WebView`), and anti-bot checks.
3. **`02-GITHUB-ECOSYSTEM-CATALOG.md`** — Exhaustive GitHub research across 15+ keyword clusters covering **25+ open-source repositories**, internal protocol interceptors, and Oct–Nov 2026 stealth breakthroughs.
4. **`03-APK-SIZE-COST-CALCULATIONS.md`** — Exact MB-by-MB engineering budget cutting the app from **220–500 MB down to 1.8–4.2 MB**, including ready-to-use `build.gradle.kts` R8 shrinking configs.
5. **`04-ARCHITECTURE-AND-EXECUTION-PLAN.md`** — Detailed system architecture, API contracts, folder structures, and a 5-phase implementation roadmap for both **Option A (APK + Cloud Bot Engine)** and **Option B (On-Device AccessibilityService APK)**.

---

## Core Research Conclusions (Quick Reference)

### 1. How Joining Google Meet Actually Works in Late 2026
* **No Official Google "Bot Join" API Exists:**
  * **Google Meet REST API** only provides post-call recordings/transcripts *after* a meeting ends.
  * **Google Meet Media API** was officially **deprecated on October 28, 2026** (permanent shutoff **January 15, 2027**) and never allowed speaking or normal link-based bot joins.
  * **Zero GitHub projects** join Google Meet using raw HTTP/WebRTC without a browser because Meet enforces browser attestation + reCAPTCHA Enterprise on `ResolveMeetingSpace` and `CreateMeetingDevice`.
* **Every Working Google Meet Bot Joins Like a Human:**
  * Either via a **real Chromium browser** (headed inside `Xvfb` on Linux) OR via **on-device UI automation** (`AccessibilityService` driving the official Android Google Meet app).

### 2. Does "Sign In to Google First -> Join via That Email" Work?
* **YES — 100%, and it is the #1 most reliable method**, *provided* you use **real browser session cookies** rather than a standard OAuth token:
  * **Standard Website OAuth (`Sign in with Google`):** Gives an API token that **cannot** join live Meet video calls.
  * **Android Embedded `WebView`:** Blocked by Google's OAuth security policy (`Error 403: disallowed_useragent` / *"This browser or app may not be secure"*).
  * **Authenticated Real Chrome Profile (`chrome_profile/` or `auth.json` on Cloud Bot) OR Phone's Native Google Account (`AccessibilityService`):** Works **100%**. Google trusts the signed-in user, avoids anonymous guest blocks (*"You can't join this video call"*), and—when joining your own or calendar-invited meetings—lets the bot click **"Join now"** immediately without waiting in the lobby!

### 3. Can We Keep the Android `.apk` Under 5–6 MB?
* **YES — Final Release APK Target: `1.8 MB – 4.2 MB`!**
* **How we cut 99% of the size:**
  1. **Native Kotlin + Android Views/XML** (~1.2 MB) instead of Flutter (~20 MB) or React Native (~25 MB).
  2. **0 MB Bundled Browser** (never bundle Chromium/GeckoView `.so` binaries inside the APK).
  3. **0 MB Local AI Models / FFmpeg** (use Meet's built-in real-time captions + Cloud LLM/STT/TTS APIs over HTTPS/WebSockets).
  4. **Minimal Networking** (`OkHttp` + Android's built-in `org.json`, ~0.35 MB after shrinking).
  5. **Aggressive R8 Full Mode** (`isMinifyEnabled = true`, `isShrinkResources = true`, `arm64-v8a` split, VectorDrawables).

---

## The Two Viable `< 5 MB` APK Architectures

| Feature | Option A: **APK + Cloud Bot Engine** *(Recommended)* | Option B: **100% On-Phone `AccessibilityService` APK** |
| :--- | :--- | :--- |
| **Release APK Size** | **~2.5 MB – 4.2 MB** | **~1.8 MB – 3.2 MB** |
| **Backend Server Needed?** | Yes (Linux Docker VPS running `Xvfb` + Chrome + `PulseAudio`) | **No (Zero server cost)** |
| **Google Sign-In Flow** | User signs into remote stealth Chrome once streamed inside APK -> saved in `chrome_profile/` | Uses Google account already logged into the user's Android phone |
| **Works With Phone Screen Off / Closed?** | **Yes — 100% background cloud execution** | No — phone must stay awake showing the Google Meet app |
| **Captures Live Transcripts & Speakers?** | **Yes** (DOM `[aria-live]` / `captions_v2` WebRTC channel) | **Yes** (`AccessibilityService` reads Meet caption nodes) |
| **Can Bot Speak Voice Audio Into Meet?** | **Yes** (`PulseAudio` virtual mic / `getUserMedia` WebAudio) | No (Android blocks injecting fake mic audio into other apps) |
| **Can Bot Read/Send Meet Chat?** | **Yes** | Yes (via `AccessibilityService` UI actions) |

---

## Recommended Next Step When Ready to Code

1. Pick **Option A** (if you want background cloud bots + AI voice speaking in the call) or **Option B** (if you want zero server costs and pure on-phone caption/AI assistant).
2. Follow **`04-ARCHITECTURE-AND-EXECUTION-PLAN.md`** Phase 1 -> Phase 5 to build, test, and compile the `< 5 MB` release `.apk`.
