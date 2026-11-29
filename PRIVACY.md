# Privacy Policy — Meet Agent

_Last updated: 29 November 2026_

**Meet Agent (package `com.meetagent.bot`, "the app") is a meeting-assistant tool built around an embedded browser.** This policy explains exactly what happens to your data.

## What the app collects

**Nothing is sent to the developer.** There is no Meet Agent server, no analytics, no crash reporting and no advertising SDK. The only dependency is AndroidX WebKit (embedded-browser passkey/client-hint support) — the app talks to exactly one party: **Google**, through the embedded browser you sign into.

## What the embedded browser can see

The app ships a hardened, in-app browser (a scoped WebView) that loads **Google-operated domains only** (`google.com`, `googleapis.com`, `gstatic.com`, `googleusercontent.com` — over HTTPS). It is used for two things:

1. **Sign-in** — you pick an account from the standard Android "Sign in with Google" sheet (via Google Play services, which lists the accounts on this phone; Meet Agent receives only the email address you picked — never your password). Sign-in then completes on Google's own official page inside the app (passkey or password). Meet Agent never receives or stores your password.
2. **Google Meet** — the meeting itself runs inside the app, and Meet Agent reads the on-screen buttons (*Join now*, *Ask to join*, *Mute*, *Leave call*) to mute mic & camera and join/leave on your behalf during a session you started.

Google session cookies are stored in the app's **private storage on this device** (the same way Chrome stores them on your phone) so you stay signed in between launches. They are never transmitted anywhere except to Google. You can erase them anytime: **Meet Agent → Sign out** (account card), or uninstall the app.

## What it cannot see

- Your password. It is entered on Google's page, inside the browser — the app's code never touches it.
- Any other app on your phone. Meet Agent cannot read your chats, files, bank or anything outside its own browser.
- Audio or video content. The browser is granted mic/camera access only for `meet.google.com`, and only the OS-level Google Meet session receives it. The app does not record, transcribe, screenshot or store any of it.

Meeting links you paste (max 5) are kept in the app's private storage as recent-links history until you tap **Clear** in the app or uninstall it.

If Google’s sign-in refuses the built-in browser on your device, the app offers a “Continue in Chrome” escape hatch; choosing it opens `meet.google.com` in your phone’s default browser — from then on the session lives in Chrome, not in Meet Agent. Nothing changes about what Meet Agent itself collects (nothing).

## What you share with Google

When you use Meet Agent, your meeting and sign-in happen with Google under Google's terms — Meet Agent takes no position on your use of Google. It does not strengthen, weaken, or replace your relationship with Google.

## Children

The app is a general-purpose meeting utility, not directed at children under 13.

## Changes

If a future version ever changes any of the above (for example, optional AI summaries in v0.02+ that send transcript text to a server **you** configure), this file will be updated **before** that version ships, the app will disclose it on-device, and the changelog will call it out.

## Contact

<https://github.com/Adarshukumar/googlemeet/issues>
