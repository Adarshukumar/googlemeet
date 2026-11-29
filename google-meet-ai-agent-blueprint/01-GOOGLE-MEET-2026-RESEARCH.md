# 01 — Google Meet Technical Research (Late 2026 State of the Art)

## 1. Official Google APIs vs. Reality

Many developers initially assume Google provides a bot SDK similar to Discord, Slack, or Telegram. **Google Meet does not.**

### A. Google Meet REST API (Official — Post-Meeting Only)
- **What it does:** Lets apps fetch meeting metadata, participant attendance logs, Google Drive video recordings, and Google Docs transcripts **after the meeting finishes** (and only if the host has Google Workspace recording/transcription enabled).
- **What it CANNOT do:** Cannot join a live call from a `meet.google.com/xxx-xxxx-xxx` link, cannot listen in real time, cannot chat, and cannot speak.

### B. Google Meet Media API (Official Preview — DEPRECATED Oct 2026)
- **Status as of November 2026:** Google officially **deprecated the Meet Media API on October 28, 2026**, with permanent endpoint shutdown on **January 15, 2027**.
- Even while in Developer Preview, it was strictly **receive-only** (an AI agent could never speak through it) and required **every participant in the meeting** to be enrolled in Google's Developer Preview program.
- **Verdict:** Dead end. Do not build on the Meet Media API.

### C. How Every Real AI Meeting Agent Works (Otter, Fireflies, Recall, Vexa, Attendee)
Because no official live bot API exists, **100% of production Google Meet bots join as a real client session**:
1. Launch a real **Chrome / Chromium** browser instance (or automate the official Google Meet app on Android).
2. Authenticate with a **Google Account session** (or join as a guest).
3. Open `https://meet.google.com/abc-defg-hij?hl=en`.
4. Mute camera/mic on the pre-join lobby screen and click **"Join now"** or **"Ask to join"**.
5. Extract live data via:
   - **Live Captions DOM (`[aria-live]`)** or **WebRTC `captions_v2` DataChannel** (speaker-attributed text in real time, transcribed free by Google!).
   - **Virtual Speaker (`PulseAudio` `module-null-sink` / WebRTC `<audio>` streams)** for raw audio capture.
   - **Virtual Microphone (`PulseAudio` `module-virtual-source` / patched `navigator.mediaDevices.getUserMedia`)** so the AI agent can talk back into the meeting!

---

## 2. Deep Dive: Google Sign-In & Session Mechanics

Our core workflow is:
> **Step 1:** User signs into their Google account once.  
> **Step 2:** Bot uses that signed-in email session to join any Google Meet link and stream all meeting data.

Here is how Google's security layers treat the 3 different ways of signing in:

### Method 1: Standard OAuth 2.0 ("Sign in with Google" Button) -> ❌ FAILS FOR JOINING MEET
- Gives you an `access_token` and `refresh_token` for REST APIs (Calendar, Gmail, Drive).
- **Cannot** authenticate a browser into `meet.google.com` because Google Meet's web client relies on first-party Google session cookies (`SID`, `HSID`, `SSID`, `APISID`, `SAPISID`, `__Secure-1PSID`, `__Secure-3PSID`) set on `.google.com`.

### Method 2: Android Embedded `android.webkit.WebView` -> ❌ BLOCKED BY GOOGLE (`403: disallowed_useragent`)
- Since 2021 (and strictly enforced in 2026), Google's OAuth & Account Sign-In servers block embedded mobile WebViews with:
  - `Error 403: disallowed_useragent` or *"Couldn't sign you in — This browser or app may not be secure."*
- Android `WebView` also attaches the `X-Requested-With: com.your.app` package header and WebView User-Agent tokens (`; wv)`), flagging embedded logins.
- **Chrome Custom Tabs** (`androidx.browser:browser`) *does* allow Google Sign-In on Android, **but** Chrome Custom Tabs runs inside Chrome's sandboxed process—your APK is strictly forbidden from injecting JavaScript, auto-clicking "Join", or scraping live captions inside a Custom Tab.

### Method 3: Persistent Stealth Chrome Profile (Cloud Worker) OR Native Phone Account -> ✅ WORKS 100%
1. **In Architecture A (Cloud Bot Engine + Lightweight APK):**
   - Our backend launches a real headed Chrome instance inside `Xvfb` on Linux using stealth flags (`--disable-blink-features=AutomationControlled`, real Chrome binary, persistent `--user-data-dir=/profiles/user_123`).
   - During Step 1 (One-Time Setup), our APK displays a live interactive stream (noVNC / WebRTC / JPEG+touch bridge) of the Google Sign-In page running in that dedicated Chrome profile.
   - The user enters their email, password, and 2FA once. Chrome saves all cookies natively in `user_data_dir` (or Playwright `storageState` `auth.json`).
   - On every future meeting, the bot opens `meet.google.com/...` **already logged in as that Google user**!
2. **In Architecture B (On-Device `AccessibilityService` APK):**
   - The user's Android phone **already** has their Google account signed in at the OS level and inside the official **Google Meet** app (`com.google.android.apps.tachyon` / `com.google.android.gm`). Zero extra sign-in is required!

---

## 3. Why Signed-In Bots Beat Anonymous Guest Bots

| Scenario | Anonymous Guest Bot | Signed-In Google Account Bot (Our Plan) |
| :--- | :--- | :--- |
| **Google Bot Block (*"You can't join this video call"* / `GUEST_DENIED`)** | High risk on cloud IPs & CDP browsers | **Near-zero risk** — verified Google user session |
| **Meetings Restricting "Trusted / Signed-in Users Only"** | Blocked completely | **Allowed in** |
| **User's Own Meeting / Calendar-Invited Email** | Forced to wait in lobby for host to click *Admit* | **Clicks "Join now" — enters instantly with 0 lobby wait!** |
| **External Someone Else's Meeting** | Sent to *"Potential Risk"* guest lobby | Cleanly knocks with real account name (`Ask to join`) |

---

## 4. The 2026 Google Meet Pre-Join & In-Call UI State Machine

When automating `meet.google.com/xxx-xxxx-xxx?hl=en`, the bot must handle these exact UI states discovered in late-2026 production bots:

1. **Pre-Join Permissions Banner:** Dismiss `"Got it"` / `"Dismiss"` popups; pass `--use-fake-ui-for-media-stream` so Chrome auto-grants mic/cam permissions without OS popups.
2. **Mute Mic & Camera:**
   - Click `button[aria-label*="Turn off microphone"]` (or `Ctrl+D`) and `button[aria-label*="Turn off camera"]` (or `Ctrl+E`) before joining.
   - If running without a virtual mic/cam, handle the `"Continue without microphone and camera"` button.
3. **Join Action:**
   - Signed-in account invited/trusted: Clicks button matching `"Join now"` or `"Switch here"`.
   - Signed-in account external to host org: Clicks `"Ask to join"` -> enters `WAITING_IN_LOBBY` state until host clicks Admit.
   - *(If fallback guest mode is ever used)*: Click new 2026 `"Continue as guest"` button -> human-type bot name -> press `Tab` + `Enter` on `"Ask to join"`.
4. **Post-Admission Popups (Nov 2026 Update):**
   - **Gemini Notes / Recording Consent Dialog:** If the host has Google Gemini note-taking or recording active, Meet displays a second `"Join now"` / `"Got it"` modal upon admission—must auto-confirm!
5. **Confirming `IN_CALL` State:**
   - Verify presence of `button[aria-label*="Leave call"]` **AND** at least one in-call control (`Raise hand`, `Send a reaction`, `Turn on captions`, `Chat with everyone`) while waiting-room text is absent.
6. **Data Extraction:**
   - **Option 1 (Zero-CPU DOM Captions):** Press `c` or click `button[aria-label*="Turn on captions"]`, then attach a `MutationObserver` to `[aria-live]` / caption container, or pre-set language in `localStorage` (`rt_g3jartmcups-<hash>`).
   - **Option 2 (Internal Protocol Interception — Pro):** Monkey-patch `window.fetch` (`SyncMeetingSpaceCollections` for full participant roster + `CreateMeetingDevice` for bot's own device ID) and `RTCPeerConnection.createDataChannel` (`captions_v2` protobuf stream for ultra-clean speaker-attributed transcripts without even cluttering the UI!).
