# Meet Agent — Google Meet AI Agent (Base)

> Paste any `https://meet.google.com/xxx-xxxx-xxx` link → the agent joins the meeting (mic & camera muted) → **you** hold the controls: leave anytime, one tap.

Current release: **v0.01.1 — Play Protect hardening** ([releases](../../releases/latest)).
v0.01.x is deliberately one thing only: the **base form**. Link in → join → user-controlled leave. No AI, no chat, no recording yet — those land in v0.02+ (see the [blueprint](google-meet-ai-agent-blueprint/)).

---

## ✨ What v0.01 does

- **Link in** — paste or type any Google Meet link (`xxx-xxxx-xxx`, `meet.google.com/new`, query params OK). Smart validation + recent-links history.
- **Agent joins** — an on-device `AccessibilityService` opens the official Google Meet app, mutes mic & camera, dismisses consent popups, and presses **Join now** / **Ask to join** / **Switch here** for you.
- **You're in control** — a live session screen with agent status (`Opening → Pre-join → Joining → Lobby → In the call → Left`) and a big red **Leave meeting** button. One tap + one confirm — the agent presses Leave in Meet for you.
- **Tiny** — pure native Kotlin, **zero third-party dependencies**, zero runtime permissions except the Accessibility Service you explicitly grant. Runs entirely on-device; nothing leaves your phone.

## 📦 Install

⚠️ **Play Protect warning expected.** Because the APK is sideloaded and uses the Accessibility API, Android shows "this app can request access to sensitive data" and may block installation — for *every* sideloaded app with these permissions, even legitimate ones. The full playbook with the warning-free routes (Play internal testing, Android Developer Console registration, adb, restricted settings) is in **[INSTALL.md](INSTALL.md)**.

Short version, on a phone with the warning: **Install anyway** → open app → acknowledge the capability disclosure → **App info ⋮ → Allow restricted settings** → **Settings → Accessibility → Meet Agent → ON** → paste your Meet link → **Join meeting**. Verify your download with the SHA-256 published in each release's notes.

Requires: Android 8.0+, Google Meet installed, and your Google account already signed in on the phone (the agent borrows it — exactly like the blueprint's Architecture B).

**Privacy:** the app has no internet permission and sends nothing anywhere — see [PRIVACY.md](PRIVACY.md).

## 🏗 Build from source

The APK is built in CI on every tag (`.github/workflows/build-apk.yml`). Locally you need **JDK 17** + **Gradle 8.9** + the Android SDK (compileSdk 35):

```bash
cd android
gradle :app:assembleRelease
# → app/build/outputs/apk/release/app-release.apk
```

Size budget: target **≤ 5 MB**, currently R8-shrunk, resource-shrunk, single ABI of framework code only (no `.so`, no engines). CI prints the APK size on every build. Release signing via CI secrets — see [docs/SETUP-SIGNING.md](docs/SETUP-SIGNING.md) (until the secrets are set, releases carry an ephemeral signature).

## 🗂 Repo layout

```
.
├── android/                      # the v0.01 APK (Kotlin, XML, framework-only)
│   └── app/src/main/
│       ├── java/com/meetagent/bot/
│       │   ├── MainActivity.kt           # link input, validation, history, accessibility status
│       │   ├── InMeetingActivity.kt      # live status + your Leave control
│       │   ├── accessibility/
│       │   │   └── MeetBotAccessibilityService.kt  # mute → join → hold → leave state machine
│       │   ├── BotState.kt
│       │   └── MeetLinkValidator.kt
│       └── res/                          # hand-rolled vector icons, gradients, themes (no assets)
├── backend/                      # Option A cloud bot engine (TypeScript, tested, Docker-ready)
│   └── …                           #   NOT needed for the v0.01 APK — the v0.02+ brain
├── google-meet-ai-agent-blueprint/  # the research & 5-phase plan this app executes
├── INSTALL.md                    # Play Protect playbook: warning-free routes + sideload steps
├── PRIVACY.md                    # zero-data policy (no internet permission = nothing to collect)
├── docs/SETUP-SIGNING.md         # one-time release-signing keystore + GitHub secrets setup
├── tools/make-release-keystore.sh  # openssl-only PKCS12 keystore generator
└── .github/workflows/build-apk.yml  # tag v* → build, verify (aapt2/apksigner/SHA-256), sign & release
```

**v0.01 uses Architecture B** (on-device, zero server, zero sign-in beyond your phone's Google account). The [`backend/`](backend/) is the stealth-Chrome **Option A** engine for when the agent needs to run in the cloud — see `backend/README.md`.

## 🗺 Roadmap

- **v0.01 (this release)** — link in, auto-join (muted), user-controlled leave. *Base form.*
- v0.02 — opt-in captions capture, rolling AI summary & action items (Gemini/Groq/OpenAI via backend).
- v0.03 — voice replies through the cloud engine (PulseAudio virtual mic) or read-only copilot in-app.

## ⚠️ Responsible use

Meet Agent is a meeting participant automation tool. Only send the agent into meetings where every participant knows an assistant is present, and follow Google's Terms and your organization's policies. The on-device accessibility mode never reads passwords, chats, or anything outside the Meet screen, and it only acts during a session you started.

## License

Apache-2.0 — see [LICENSE](LICENSE).
