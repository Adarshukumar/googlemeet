# Installing Meet Agent (and the Play Protect warning)

You're here because installing the release APK showed **Google Play Protect** warning that this app "can request access to sensitive data", or blocked it outright. This is **expected for sideloaded apps that use Android's Accessibility API** — it happens to WhatsApp mods and corporate automation apps alike. This document explains why, and every legitimate way around it.

Meet Agent needs Accessibility for exactly one job: pressing **Join / Mute / Leave** in the Google Meet app during a session you started. It declares nothing else: no internet, no storage, no contacts, no SMS, no camera, no microphone (Android passes the OS mic/cam to Meet itself, never to us).

---

## Route A — Warning-free: distribute via Google (best)

Play Protect does not warn on Play-delivered installs. Two free-ish options:

### A1. Play Store internal testing (recommended)
1. Create/open a Play Console account (one-time $25).
2. **Create app** → package `com.meetagent.bot` → **Testing → Internal testing** → upload an `.aab` (or APK).
3. Add your Gmail to the internal testers list, opt in, and install from the Play Store link.
4. Result: installs like any normal app — zero Play Protect friction, and Android developer verification covers you automatically.

### A2. Android Developer Console (external distribution registration)
Google's 2026 developer-verification program lets apps distributed *outside* Play install on certified devices — the developer registers first:
1. Sign up at the Android Developer Console (personal account is free).
2. Verify identity (or use Limited distribution for personal use — free, up to 20 devices, email-only).
3. Register package `com.meetagent.bot` by signing an APK with your key.
4. Result: after verification propagates, devices install your APK without the block (regions where the rules are live).

## Route B — Warning-free: ADB (technical, immediate)
1. On the phone: enable **Developer options** → **USB debugging**.
2. Computer: `adb install meet-agent-v0.01.1.apk`
3. ADB is a developer-trusted channel; the internet-sideload block does not apply. Signature must match over v0.01/v0.01.1 — or uninstall first if it doesn't.

## Route C — On-device, accepting the warning
1. Download the APK; Play Protect warns.
2. Tap **More details → Install anyway** (wording varies: "Install anyway" / "Continue"). If it hard-blocks with no such option, use Route B or D.
3. Open the app → disclosure screen → **I understand**.
4. Tap **Enable** (Accessibility). If the toggle is **greyed out** with "Restricted setting":
   - **App info** (long-press the app → ⓘ, or Settings → Apps → Meet Agent) → **⋮ (top-right)** → **Allow restricted settings** → authenticate.
   - Now Settings → **Accessibility** → Meet Agent works normally.
5. Paste link → Join.

## Route D — Developer options advanced flow (some regions)
**Developer options → Allow apps from unverified developers** → confirm (may carry a waiting period). Install normally afterwards. This setting exists precisely for situations like this; leave it as-is or turn it off after installing.

---

## Enabling Accessibility after install (Android 13+)
Android 13+ blocks enabling Accessibility for apps from unknown sources until you explicitly allow it:
> **Settings → Apps → Meet Agent → ⋮ (top-right) → Allow restricted settings → auth → back → Settings → Accessibility → Meet Agent → toggle ON**

The in-app accessibility card deep-links to that settings page.

## Verifying what you downloaded
Every release publishes its APK's SHA-256 (release notes → **Integrity**):
```bash
sha256sum meet-agent-v0.01.1.apk
# compare with the value in the release notes
```
Do **not** disable Play Protect globally, and do not enable Accessibility for apps you don't trust. If the APK hash doesn't match, delete it and report it.

## What Meet Agent does with that power
- Watches **only** `com.google.android.apps.tachyon` (Meet). Never any other app.
- Pressing Join / Mute / Leave only — never reading chats, passwords or account screens.
- No internet permission — it cannot phone home even if it wanted to.
- See [PRIVACY.md](PRIVACY.md).

## Still stuck?
Open an issue: <https://github.com/Adarshukumar/googlemeet/issues> — include your Android version, exact warning text, and whether Route A/B/C was attempted.
