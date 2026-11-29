# Privacy Policy — Meet Agent

_Last updated: 29 November 2026_

**Meet Agent (package `com.meetagent.bot`, "the app") is a meeting-assistant tool. It is designed so that there is nothing to collect.** This policy is deliberately short, because there is almost nothing to disclose.

## What the app collects

**Nothing.** The app has **no internet permission** and performs **no network requests**. It has no analytics, no crash reporting, no advertising SDK, no third-party code of any kind. Zero data leaves the device.

## What it can see

The app uses Android's **Accessibility API** for one purpose: pressing on-screen buttons in the **Google Meet app** (`com.google.android.apps.tachyon`) during a session you started yourself. Specifically:

- It can detect on-screen button labels such as *Join now*, *Ask to join*, *Turn off microphone/camera*, *Leave call* — and taps them.
- It receives accessibility events **only from the Google Meet app** (narrowed at the OS level via `packageNames`), never from your chats, password manager, banking apps, browser or anywhere else.
- It does **not** read message content, participant identities, or audio. It does not record, transcribe, summarize, screenshot or store anything.

Meeting links you paste are kept on-device in the app's private storage (recent-links history, max 5) until you tap **Clear** in the app or uninstall it. The app never transmits them.

## What you share with Google

Meet Agent takes no position on your use of Google Meet; your meeting is with Google, under Google's terms and this app's zero-data design.

## Children

The app is a general-purpose meeting utility, not directed at children under 13.

## Changes

If a future version ever changes any of the above (for example, optional AI summaries in v0.02 that send transcript text to a server **you** configure), this file will be updated **before** that version ships, the app will disclose it on-device, and the changelog will call it out.

## Contact

<https://github.com/Adarshukumar/googlemeet/issues>
