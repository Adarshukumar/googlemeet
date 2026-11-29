# 04 — Complete System Architecture & Step-by-Step Execution Plan

We have two proven architectures that keep the Android `.apk` at **`1.8 MB – 4.2 MB`** while respecting Google's security policies.

---

## Architecture A (Recommended): `< 4 MB` Native Kotlin APK + Cloud Stealth Bot Engine

Best when you want **a real autonomous bot** that joins meetings in the background (even if the user locks their phone or closes the app), captures full transcripts + chat + audio, and can **speak back as an AI voice participant**.

### System Flow Diagram

```text
┌─────────────────────────────────────┐         HTTPS + WebSocket          ┌──────────────────────────────────────────────────────┐
│   ANDROID APK (~2.5 – 4.2 MB)       │ ◄────────────────────────────────► │   CLOUD BOT SERVER (Linux Docker Container)          │
│   (Pure Kotlin + XML + OkHttp)      │                                    │                                                      │
│                                     │  1. Start Google Login Session     │  ┌────────────────────────────────────────────────┐  │
│  [Screen 1: Connect Google Account] │ ─────────────────────────────────► │  │ Xvfb (:99) + Real Chrome / Patchright          │  │
│   - Live Interactive Login Canvas   │ ◄─── WebP Frame Stream + Touch ─── │  │ Persistent Profile: /profiles/{userId}/        │  │
│   - Shows Connected Gmail Status    │                                    │  │ Opens accounts.google.com -> Saves Session     │  │
│                                     │  2. Paste Meet URL & Tap "Join"    │  └───────────────────────┬────────────────────────┘  │
│  [Screen 2: Paste Meet Link]        │ ─────────────────────────────────► │                          │                           │
│   - https://meet.google.com/abc-... │                                    │                          ▼                           │
│   - Mode: Silent Notes / Voice AI   │  3. Real-Time Live Stream (WS)     │  ┌────────────────────────────────────────────────┐  │
│                                     │ ◄───────────────────────────────── │  │ Google Meet Active Session (Signed-In Email)   │  │
│  [Screen 3: Live Meeting Cockpit]   │   - Bot Status (Lobby -> In Call)  │  │ - Auto-mutes cam/mic & clicks "Join now"       │  │
│   - Live Speaker Transcript Feed    │   - Speaker + Caption Segments     │  │ - Intercepts captions_v2 / [aria-live] DOM     │  │
│   - Live AI Summary & Action Items  │   - Chat Messages & Roster         │  │ - PulseAudio Virtual Mic + Speaker Bridge      │  │
│   - "Tell Bot What to Say / Chat"   │ ─────────────────────────────────► │  │ - Gemini / OpenAI / Groq LLM + TTS Voice       │  │
└─────────────────────────────────────┘                                    └──────────────────────────────────────────────────────┘
```

### Backend & APK File Structure (Architecture A)

```text
meet-ai-agent/
├── backend/                               # Runs on Linux VPS / Cloud Container (0 MB on user's phone!)
│   ├── Dockerfile                         # Ubuntu 24.04 + Xvfb + PulseAudio + Google Chrome + Node/Python
│   ├── entrypoint.sh                      # Starts Xvfb :99 + PulseAudio null-sink & virtual-mic
│   ├── src/
│   │   ├── server.ts                      # Fastify/Express REST + WebSocket Server
│   │   ├── authSession.ts                 # Streams interactive Chrome login frames (JPEG/WebP + mouse/key events)
│   │   ├── meetBot.ts                     # Patchright driver: loads /profiles/{userId}, joins Meet, handles popups
│   │   ├── meetInterceptor.js             # Injected page script: SyncMeetingSpaceCollections + captions_v2 + WebAudio mic
│   │   └── aiAgent.ts                     # Connects live transcript -> LLM -> Summary / Chat / TTS Voice reply
│   └── profiles/                          # Persistent signed-in Chrome profiles per user
│
└── android-apk/                           # Compiles to ~2.5 - 4.2 MB Release APK!
    ├── app/build.gradle.kts               # R8 minifyEnabled + shrinkResources (from Doc 03)
    └── app/src/main/
        ├── AndroidManifest.xml            # Only needs INTERNET permission!
        ├── java/com/meetagent/bot/
        │   ├── MainActivity.kt            # Home screen: Account status + Paste Meet URL + Bot history
        │   ├── GoogleLoginActivity.kt     # Interactive remote Chrome sign-in viewer (ImageView + Touch/Key WS)
        │   ├── LiveMeetingActivity.kt     # Real-time transcript feed, AI insights, chat/voice prompt box
        │   └── net/BotApiClient.kt        # Tiny OkHttp REST + WebSocket client (~150 lines)
        └── res/layout/                    # Clean dark-mode XML layouts + SVG vector icons
```

### Exact API Contract Between APK and Cloud Bot Server

1. **`POST /api/auth/start`** -> Spawns Chrome on `https://accounts.google.com` using `/profiles/{userId}` and opens `WS /ws/auth/{userId}`:
   - Server -> APK: Binary WebP screenshots (12 FPS) + current URL (`myaccount.google.com` = login complete!).
   - APK -> Server: `{ "type": "tap", "x": 420, "y": 310 }` / `{ "type": "text", "value": "user@gmail.com" }` / `{ "type": "key", "key": "Enter" }`.
   - Once logged in, Chrome profile is persisted on disk—user never has to log in again!
2. **`POST /api/bots/join`**
   - Body: `{ "userId": "u1", "meetUrl": "https://meet.google.com/abc-defg-hij", "mode": "transcribe_and_voice", "systemPrompt": "Act as my meeting assistant..." }`
   - Returns: `{ "botId": "bot_987", "status": "launching" }`
3. **`WS /ws/bots/{botId}`** (Real-Time Live Feed to APK)
   - Events pushed to APK:
     - `{ "event": "status", "state": "joining" | "waiting_in_lobby" | "in_call" | "ended" }`
     - `{ "event": "caption", "speaker": "Rahul Sharma", "text": "Let's finalize the release date.", "isFinal": true, "ts": 1764412000 }`
     - `{ "event": "ai_insight", "summary": "...", "actionItems": [...] }`
   - Commands sent from APK to Bot:
     - `{ "cmd": "send_chat", "text": "Here are the notes so far..." }`
     - `{ "cmd": "speak", "text": "Hi everyone, quick update from the AI assistant..." }`
     - `{ "cmd": "leave" }`

---

## Architecture B (Alternative): `~2 MB` 100% On-Phone `AccessibilityService` APK (Zero Server)

Best if you want **zero cloud server hosting costs** and don't mind the phone screen staying open in the Google Meet app during the meeting.

### How Architecture B Works
1. User is **already signed into Google** on their Android phone with the official **Google Meet** app installed.
2. User opens our `< 3 MB` APK, pastes `https://meet.google.com/abc-defg-hij`, and taps **Auto-Join & Listen**.
3. Our APK fires an Android `Intent(Intent.ACTION_VIEW, Uri.parse(meetUrl))` targeting `com.google.android.apps.tachyon` (Google Meet).
4. Our **`MeetBotAccessibilityService`** (enabled once in Android Settings -> Accessibility) watches the window hierarchy (`AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED`):
   - **Step 1 (Pre-Join Screen):** Finds nodes with contentDescription `"Turn off microphone"` & `"Turn off camera"` -> performs `ACTION_CLICK`.
   - **Step 2 (Join):** Finds button node `"Join"` or `"Ask to join"` -> performs `ACTION_CLICK`.
   - **Step 3 (Enable Captions):** Once in-call controls appear, taps `"More options"` -> `"Turn on captions"` (Meet remembers this setting on future calls, as proven by `octrow/meet-captions-android`).
   - **Step 4 (Live Caption Scraping):** Continuously reads speaker name + caption text nodes off the screen every 500ms, deduplicates utterances, and sends batches to **Gemini / Groq / OpenAI API** directly from the phone!
   - **Step 5 (Floating Overlay):** Displays a tiny draggable floating AI bubble over Google Meet showing live summary, answers, or suggested replies!

---

## Step-by-Step Execution Roadmap (5 Phases)

### Phase 1: Core Bot Join & Stealth Google Login Prototype (Days 1–2)
- [ ] Set up the Linux bot container (`Xvfb` + `PulseAudio` + real Chrome / `Patchright`).
- [ ] Build persistent profile manager (`/profiles/{userId}`) + interactive remote login WebSocket bridge (`authSession.ts`).
- [ ] Verify signing into a real Google account once and confirming cookies persist across restarts without *"This browser or app may not be secure"*.

### Phase 2: Bulletproof Google Meet Join & Data Extraction Engine (Days 3–4)
- [ ] Implement `meetBot.ts` state machine handling all 2026 Meet screens:
  - Auto-mute mic & cam -> `"Join now"` / `"Ask to join"` -> Waiting room monitor -> Nov 2026 Gemini Notes confirmation modal -> `IN_CALL` verification.
- [ ] Inject `meetInterceptor.js` to capture live speaker-attributed transcripts (`captions_v2` + `[aria-live]` fallback), participant join/leave events, and Meet chat messages.
- [ ] Wire `PulseAudio` virtual microphone / WebAudio `getUserMedia` override so the bot can speak TTS audio clearly into the call.

### Phase 3: AI Brain Integration (Day 5)
- [ ] Connect real-time speaker transcript stream to LLM API (Gemini / OpenAI / Groq).
- [ ] Add live rolling meeting summary, action-item extraction, Q&A co-pilot, and optional voice/chat auto-responder when participants address the bot by name.

### Phase 4: Build the Ultra-Lean `< 5 MB` Native Kotlin Android APK (Days 6–7)
- [ ] Initialize pure Native Kotlin Android project (`minSdk 26`, XML ViewBinding, `OkHttp`, zero heavy SDKs).
- [ ] Build **Screen 1:** One-time Google Account Connect screen (WebSocket frame viewer + touch/keyboard input).
- [ ] Build **Screen 2:** Home screen — paste `meet.google.com/...` URL, choose bot persona/mode, tap **Send Bot to Meet**, plus past meeting history list.
- [ ] Build **Screen 3:** Live Meeting Cockpit — real-time scrolling transcript with speaker badges, live AI summary tab, and instant *"Send Chat / Make Bot Speak"* bar + Android Foreground Notification so user can monitor status from lock screen.

### Phase 5: APK Shrinking, Verification & Release Build (Day 8)
- [ ] Enable R8 Full Mode (`isMinifyEnabled = true`, `isShrinkResources = true`, `resConfigs("en")`).
- [ ] Build signed release `.apk` (`./gradlew assembleRelease`) and inspect with **Android APK Analyzer** to verify final `.apk` size is **`~2.5 MB – 4.2 MB`** (strictly under the 5–6 MB ceiling).
- [ ] Run end-to-end live test on a real Android phone joining a live Google Meet link!
