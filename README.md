# Meet Agent v0.01 — Google Meet AI Agent (Base)

> Paste any `https://meet.google.com/xxx-xxxx-xxx` link → the agent joins the meeting (mic & camera muted) → **you** hold the controls: leave anytime, one tap.

v0.01 is deliberately one thing only: the **base form**. Link in → join → user-controlled leave. No AI, no chat, no recording yet — those land in v0.02+ (see the [blueprint](google-meet-ai-agent-blueprint/)).

---

## ✨ What v0.01 does

- **Link in** — paste or type any Google Meet link (`xxx-xxxx-xxx`, `meet.google.com/new`, query params OK). Smart validation + recent-links history.
- **Agent joins** — an on-device `AccessibilityService` opens the official Google Meet app, mutes mic & camera, dismisses consent popups, and presses **Join now** / **Ask to join** / **Switch here** for you.
- **You're in control** — a live session screen with agent status (`Opening → Pre-join → Joining → Lobby → In the call → Left`) and a big red **Leave meeting** button. One tap + one confirm — the agent presses Leave in Meet for you.
- **Tiny** — pure native Kotlin, **zero third-party dependencies**, zero runtime permissions except the Accessibility Service you explicitly grant. Runs entirely on-device; nothing leaves your phone.

## 📦 Install

Grab the latest APK from [GitHub Releases](../../releases/latest) and sideload it:

1. Open `app-release.apk` on your phone (allow "install unknown apps" for your browser/files app).
2. Launch **Meet Agent** → tap **Enable** on the Accessibility card → toggle **Meet Agent** on in system settings. *(This is what lets the agent press Join/Leave — it only watches the Meet screen, only during your session.)*
3. Paste your Meet link → **Join meeting**.
4. When you're done: **Leave meeting** → the agent presses Leave for you.

Requires: Android 8.0+, Google Meet installed, and your Google account already signed in on the phone (the agent borrows it — exactly like the blueprint's Architecture B).

## 🏗 Build from source

The APK is built in CI on every tag (`.github/workflows/build-apk.yml`). Locally you need **JDK 17** + **Gradle 8.9** + the Android SDK (compileSdk 35):

```bash
cd android
gradle :app:assembleRelease
# → app/build/outputs/apk/release/app-release.apk
```

Size budget: target **≤ 5 MB**, currently R8-shrunk, resource-shrunk, single ABI of framework code only (no `.so`, no engines). CI prints the APK size on every build.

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
└── .github/workflows/build-apk.yml  # tag v* → build release APK → attach to GitHub Release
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
