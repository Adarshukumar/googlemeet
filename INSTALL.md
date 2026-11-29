# Installing Meet Agent (and the Play Protect warning)

You're here because installing the release APK showed a **Google Play Protect** warning — or blocked it outright. Meet Agent v0.2.4 declares exactly one permission (**INTERNET**) — no Accessibility, no storage, no contacts, no camera/mic (Meet uses the hardware through the in-app browser at join time, not the app itself). Play Protect may still flag a sideloaded APK simply because it isn't Play-verified. This document explains every legitimate way in.

Meet Agent's only job: host Google Meet inside its own browser during a session you started, mute mic & camera, press Join/Leave for you, and hand you the red **Leave meeting** button.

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
2. Computer: `adb install meet-agent-v0.2.4.apk`
3. ADB is a developer-trusted channel; the internet-sideload block does not apply. If an older version was signed with a different key, uninstall it first so the signature matches.

## Route C — On-device, accepting the warning
1. Download the APK; if Play Protect warns, tap **More details → Install anyway** (wording varies). If it hard-blocks with no such option, use Route B or D.
2. Open the app → **Sign in with Google** (the session is saved in the app's private storage).
3. Paste link → **Join meeting**. That's it — there is no permission step to perform.

## Route D — Developer options advanced flow (some regions)
**Developer options → Allow apps from unverified developers** → confirm (may carry a waiting period). Install normally afterwards. This setting exists precisely for situations like this; leave it as-is or turn it off after installing.

---

## Verify what you downloaded
Every release publishes a SHA-256 of the APK in its notes. Check yours:

```bash
sha256sum meet-agent-v0.2.4.apk
```

Compare with the SHA-256 in the [release notes](../../releases/latest). If it doesn't match, don't install it.

---

## First-run flow
1. Open Meet Agent → **Sign in with Google** (official Google sign-in page, inside the app).
2. The session is saved — you stay signed in across launches.
3. Paste a `meet.google.com` link → **Join meeting**.
4. The agent mutes mic & camera and joins (or asks the host, if the meeting is locked).
5. Red **Leave meeting** button ends it whenever you want.

## Signing out / wiping the session
Meet Agent home → the **Sign out** button on the Google account card. This clears the saved session cookies and the remembered account email. Uninstalling the app also erases everything it stored.
