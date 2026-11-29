# Meet Agent — Google Meet AI Agent (Base)

> Paste any `https://meet.google.com/xxx-xxxx-xxx` link → the agent joins the meeting **inside its own embedded browser** (mic & camera muted) → **you** hold the controls: leave anytime, one tap.

Current release: **v0.2.5 — Sign-in without pop-ups, period** ([releases](../../releases/latest)).

---

## ✨ What v0.2.5 does

- **One-browser environment** — Google Meet runs *inside* Meet Agent in a hardened, in-app browser scoped to Google-operated domains (`google.com`, `googleapis.com`, `gstatic.com`, `googleusercontent.com` — HTTPS only). No external Meet app/window ever opens.
- **Sign in once** — first launch asks you to sign in with Google; the session persists in the app's private cookie storage, like Chrome keeps you signed in. Sign out anytime from the home screen.
- **Agent drives Meet** — it reads Meet's on-screen buttons to mute mic & camera, dismiss popups, and press **Join now** / **Ask to join** / **Switch here**. Clicks go through real touch events, not fake injected events.
- **You're in control** — a floating status bar shows live state (`Preparing → Joining → Lobby → In the call → Call ended`), and a big red **Leave meeting** button ends the call whenever you want.
- **Tiny** — native Kotlin + framework APIs + two thin Google client libraries (Play services sign-in sheet, AndroidX WebKit for passkeys), one permission (`INTERNET`).

## 📦 Install

⚠️ **Play Protect may still warn — but not for permissions.** v0.2.5 has no Accessibility/dangerous permissions at all, so the classic "sensitive data" block is gone. Sideloaded APKs that aren't Play-verified can still trip a warning; the full playbook (Play internal testing, Android Developer Console, adb, unverified-apps flow) is in **[INSTALL.md](INSTALL.md)**.

Short version, on a phone with the warning: **Install anyway** → open app → **Sign in with Google** → paste your Meet link → **Join meeting**. Verify your download with the SHA-256 published in each release's notes.

Requires: Android 8.0+ and a Google account. That's all — Meet Agent doesn't need the Google Meet app installed; it *is* the browser.

**Privacy:** the app's only network traffic is your session with Google — see [PRIVACY.md](PRIVACY.md).

## 🏗 Build from source

The APK is built in CI on every tag (`.github/workflows/build-apk.yml`). Locally you need **JDK 17** + **Gradle 8.9** + the Android SDK (compileSdk 35):

```bash
cd android
gradle :app:assembleRelease
# → app/build/outputs/apk/release/app-release.apk
```

Size budget: target **≤ 5 MB**, currently R8-shrunk, resource-shrunk, framework-only (no `.so`, no engines). CI prints the APK size on every build. Release signing via CI secrets — see [docs/SETUP-SIGNING.md](docs/SETUP-SIGNING.md) (until the secrets are set, releases carry an ephemeral signature).

## 🗂 Repo layout

```
.
├── android/                      # the v0.2.5 APK (Kotlin, XML)
│   └── app/src/main/
│       ├── java/com/meetagent/bot/
│       │   ├── MainActivity.kt           # home — Google account card, link input, recents
│       │   ├── SignInActivity.kt         # first-run embedded Google sign-in (session persisted)
│       │   ├── MeetingActivity.kt        # Meet screen — status bar + your Leave control
│       │   ├── MeetBrowser.kt            # the embedded browser (scoped WebView) + automation
│       │   ├── MeetAgentPrefs.kt         # disclosure + account flags (private storage)
│       │   └── MeetLinkValidator.kt
│       └── res/                          # hand-rolled vector icons, gradients, themes (no assets)
├── backend/                      # Option A cloud bot engine (TypeScript, tested, Docker-ready)
│   └── …                           #   NOT needed for the v0.2.5 APK — the v0.03+ brain
├── google-meet-ai-agent-blueprint/  # the research & 5-phase plan this app executes
├── INSTALL.md                    # install playbook: warning-free routes + sideload steps
├── PRIVACY.md                    # what happens to your data (answer: Google only, on-device)
├── docs/SETUP-SIGNING.md         # one-time release-signing keystore + GitHub secrets setup
├── tools/make-release-keystore.sh  # openssl-only PKCS12 keystore generator
└── .github/workflows/build-apk.yml  # tag v* → build, verify (aapt2/apksigner/SHA-256), sign & release
```

**v0.2 uses Architecture B** (on-device, zero server). Meet now runs *inside* the app rather than alongside it. The [`backend/`](backend/) is the stealth-Chrome **Option A** engine for when the agent needs to run in the cloud — see `backend/README.md`.

## 🗺 Roadmap

- **v0.01** — link in, auto-join (muted), user-controlled leave. *Base form.*
- **v0.01.1** — ~~Accessibility-based~~ Play Protect hardening (superseded).
- **v0.2.0** — embedded-browser architecture: Meet runs inside Meet Agent; first-run Google sign-in with a saved session; zero dangerous permissions.
- **v0.2.1** — the "Sign in with Google" account chooser (all on-device Google accounts, one tap) + passkey support (dependency only — the wiring actually landed in v0.2.2); also fixed the v0.2.0 APK self-reporting `versionName` 0.01.1.
- **v0.2.2** — sign-in that tells you what happened (loud failures, truth-telling account card).
- **v0.2.3** — sign-in that actually completes (direct embedded sign-in; chooser removed).
- **v0.2.4** — no more scary pop-ups during sign-in (Google-operated domains allow-listed).
- **v0.2.5 (this release)** — **sign-in without pop-ups, period.** Every inert navigation Google’s own page spawns (`about:`, `javascript:`, `blob:`, `data:`) now loads silently; non-`https` schemes (mailto:, market:, content:…) are refused silently; the only message left is for real external web links, and it says your sign-in isn’t affected. The embedded browser now allows all Google-operated domains (incl. `gstatic.com` / `googleapis.com` — the helper navigations Google makes mid-sign-in), loads inert `about:` pages silently, and anything genuinely out-of-scope is refused with a calm, explanatory message instead of the alarming "Blocked off-Google link" toast. The Play-services account chooser — which always failed for an unregistered app (Google-side DEVELOPER_ERROR) and could never create the in-app session anyway — is gone. Sign-in is now direct: Google’s own page in the embedded browser with the device-account list, Google’s `intent://` completion hand-off allow-listed to Google packages (tap-your-account can work there), password/passkey fallback, Chrome escape hatch. v0.2.1 could fail silently (chooser error swallowed, no message, no session). Now every failure shows its reason, the account card only claims signed-in when a live Google cookie exists, Google’s built-in-browser refusal is detected with a Chrome escape hatch, Meet itself offers a sign-in dialog instead of dead-ending, and the WebView reports Chrome client-hints + actually performs passkeys.
- v0.03+ — opt-in captions capture, rolling AI summary & action items (Gemini/Groq/OpenAI via backend); voice replies through the cloud engine.

## ⚠️ Responsible use

Meet Agent is a meeting participant automation tool. Only send the agent into meetings where every participant knows an assistant is present, and follow Google's Terms and your organization's policies. Meet Agent never reads other apps, never sends data to us, and it only acts during a session you started.

## License

Apache-2.0 — see [LICENSE](LICENSE).
