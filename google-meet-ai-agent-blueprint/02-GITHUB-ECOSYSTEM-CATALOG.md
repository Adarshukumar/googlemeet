# 02 — GitHub Ecosystem Catalog (25+ Repositories & Anti-Bot Secrets)

> **Keywords Searched Across GitHub:**  
> `google-meet-bot`, `gmeet-bot`, `googlemeetbot`, `meet-bot`, `meeting-bot`, `"meet.google.com" "Ask to join"`, `patchright google meet`, `undetected_chromedriver google meet`, `puppeteer-extra-plugin-stealth meet`, `joinly`, `attendee-labs/attendee`, `Vexa-ai/vexa`, `meeto`, `pulseaudio xvfb google meet`, `CreateMeetingDevice`, `SyncMeetingSpaceCollections`, `meet-captions-android`, `AccessibilityService google meet`, `livekit google meet`, `pipecat google meet`.

---

## 1. Production Open-Source Meeting Bot Engines

| Repository | Stack | License | Key Architecture & Strengths |
| :--- | :--- | :--- | :--- |
| **[attendee-labs/attendee](https://github.com/attendee-labs/attendee)** | Python, Django, Celery, Selenium (`undetected_chromedriver`), CDP, Xvfb, PulseAudio | MIT | **5,400+ commits (active Nov 2026).** Most complete open-source Recall.ai alternative. Injects `google_meet_chromedriver_payload.js` into Chrome 134 to intercept WebRTC audio/video tracks, `captions_v2` protobuf data channels, per-speaker audio, voice-agent fake mic (`window.botOutputManager`), and screensharing. |
| **[Vexa-ai/vexa](https://github.com/Vexa-ai/vexa)** | Python, Node/TS, Playwright, Xvfb, Fluxbox, PulseAudio, Faster-Whisper | Apache-2.0 | **~3,000+ stars.** Self-hosted multi-platform bot API (`POST /bots` for Google Meet, Zoom, Teams, Jitsi). Includes **Vexa Lite**—a single all-in-one container running `Xvfb`, `PulseAudio`, `noVNC (:6080)`, and child bot processes with real-time speaker-attributed transcription. |
| **[joinly-ai/joinly](https://github.com/joinly-ai/joinly)** | Python, Playwright, Xvfb, PulseAudio, Whisper, Kokoro/ElevenLabs TTS, **MCP** | MIT | **~570+ stars.** Built specifically as an **MCP Server for AI Agents**. Joins Google Meet in Chromium, wires virtual speaker + virtual mic, manages conversational turn-taking & interruptions, speaks live TTS, and sends chat messages. |
| **[screenappai/meeting-bot](https://github.com/screenappai/meeting-bot)** | TypeScript, Node.js, Playwright Stealth, Redis, FFmpeg | Open Source | Clean TypeScript bot supporting both guest joins and **persistent signed-in Google profiles** (`GOOGLE_CHROME_USER_DATA_DIR` / `GOOGLE_CHROME_STORAGE_STATE_PATH` / external `GOOGLE_CHROME_CDP_URL`). |
| **[Andres-Ospino/meetbot](https://github.com/Andres-Ospino/meetbot)** | Go (Golang), Native WebSocket CDP, PulseAudio, FFmpeg | Open Source | Lightweight Go binary using raw Chrome DevTools Protocol over WebSockets (zero Playwright/Selenium overhead) + optional **Vision-LLM fallback** if Google Meet changes button layouts. |
| **[dunkbing/meeting-bot](https://github.com/dunkbing/meeting-bot)** | Go (Golang), Rod, Xvfb, PulseAudio, GStreamer | Open Source | High-efficiency Go + Rod browser automation + GStreamer audio/video recording & live streaming. |

---

## 2. Voice & Interactive AI Agent Blueprints (Bots That Speak in Meet)

| Repository | How It Wires AI Voice & Actions Into Google Meet |
| :--- | :--- |
| **[amiller/port-call](https://github.com/amiller/port-call)** | Built on Vexa (Node/TS). Proves **full interactive agent capabilities** in live Google Meet: speaks via TTS -> `PulseAudio` null sink -> virtual mic, reads/posts chat, triggers emoji reactions, and renders a **custom animated AI avatar camera** by patching `getUserMedia` with an HTML5 `<canvas>`! |
| **[syedmohammedmusharraf-INT/hirebot-bot-integration](https://github.com/syedmohammedmusharraf-INT/hirebot-bot-integration)** | Strips `attendee`'s Google Meet joiner down to a standalone FastAPI control plane (`meet_voice_bot/`) and bridges `PulseAudio` `auto_null.monitor` <-> **LiveKit Server** <-> **LiveKit Agents** (STT -> LLM -> TTS -> fake mic). |
| **[NousResearch/hermes-agent (PR #16364)](https://github.com/NousResearch/hermes-agent/pull/16364)** | Clean Python `google_meet` plugin (`meet_bot.py` + `audio_bridge.py`). Loads `pactl module-null-sink` + `module-virtual-source` on Linux (`PULSE_SOURCE` env var passed to Chrome) and streams **OpenAI Realtime API** PCM audio straight into the call via `paplay`. |
| **[SupaMaus/mausbot-meet](https://github.com/SupaMaus/mausbot-meet)** | Wraps `joinly` Docker container with local CPU Whisper STT + local Kokoro TTS so an agent can listen and speak with zero per-minute voice API bills. |
| **[Meeting-BaaS/speaking-meeting-bot](https://github.com/Meeting-BaaS/speaking-meeting-bot)** | Uses Python **Pipecat** real-time voice agent framework over WebSockets paired with a hosted bot API. |
| **[josephfung/curia (Issue #2231)](https://github.com/josephfung/curia/issues/2231)** | Sidecar architecture (`curia-browser`) using **Patchright + Xvfb + PulseAudio sockets** + dedicated signed-in Google account on calendar invites to bypass 2026 lobby risk queues. |

---

## 3. Clean / Minimal Codebases (Best Reference Code for Custom Builds)

| Repository | Language | Why It's Useful to Study |
| :--- | :--- | :--- |
| **[recallai/google-meet-meeting-bot](https://github.com/recallai/google-meet-meeting-bot)** | TypeScript + Playwright | ~150-line `runBot.ts` reference showing exact `storageState: "auth.json"` Google login reuse, pre-join mute, caption activation, and `MutationObserver` `[aria-live]` scraping. |
| **[LaloHao/meeting-recorder](https://github.com/LaloHao/meeting-recorder)** | TypeScript + Playwright | Shows `login` CLI step (opens normal Chrome window once to sign into Google profile) + `join` step mixing Meet's `<audio>` WebRTC elements via `MediaRecorder`. |
| **[ResearchifyLabs/meeto](https://github.com/ResearchifyLabs/meeto)** | Python + Playwright | Modular Python package (`auth/`, `meet/`, `stt/`, `pipeline.py`) with Google login session generator and pluggable Deepgram STT. |
| **[sauryadav/GM-BOT](https://github.com/sauryadav/GM-BOT)** | Node.js + Puppeteer + WS | Autonomous Meet bot + real-time WebSocket dashboard with live Hindi <-> English translation, participant attendance tracking, and AI Minutes of Meeting. |
| **[The-Glassy/bosun-browser (PR #6)](https://github.com/The-Glassy/bosun-browser/pull/6)** | Node.js + **Patchright** | Demonstrates `patchright` (stealth-patched Playwright) passing Meet's checks where stock Playwright gets blocked. |
| **[shaunbharat/GoogleMeetAPI](https://github.com/shaunbharat/GoogleMeetAPI)** | JavaScript + Puppeteer | Clean event-emitter style wrapper (`memberJoin`, `memberLeave`, `message`, `sendMessage`). |

---

## 4. Android-Specific & Classic Selenium Repositories

| Repository | Platform / Stack | Key Takeaway |
| :--- | :--- | :--- |
| **[octrow/meet-captions-android](https://github.com/octrow/meet-captions-android)** | **Native Android (Kotlin + `AccessibilityService`)** | **Crucial proof for On-Device Android APK!** Tiny native Kotlin APK with zero third-party bloat that uses `AccessibilityService` to read live speaker names & captions directly off the official Android Google Meet / Gmail call screen! |
| **[steve1316/granblue-automation-android](https://github.com/steve1316/granblue-automation-android)** & **[chenwxvip/authentic-android-automation](https://github.com/chenwxvip/authentic-android-automation)** | **Native Android (`AccessibilityService` + `dispatchGesture` + `MediaProjection`)** | Shows how an Android service locates UI nodes (`NodeFinder`), injects taps/gestures (`GestureDispatcher`), and runs a foreground keep-alive state machine. |
| **[dhruvldrp9/Google-Meet-Bot](https://github.com/dhruvldrp9/Google-Meet-Bot)** & **[dayan-ai/Google-Meet-Bot](https://github.com/dayan-ai/Google-Meet-Bot)** | Python + Selenium | `dayan-ai` uses a persistent `chrome_profile/` folder so manual Google sign-in persists across all future runs. *(Avoid older 2020–2022 Selenium scripts using brittle `/html/body/div[1]/c-wiz/...` XPaths).* |

---

## 5. Internal Meet Protocol Interceptors (Browser Extensions / Injected JS)

- **[addanki-virinchi/MeetMemo](https://github.com/addanki-virinchi/MeetMemo)**, **[takemo101/live-support-channel](https://github.com/takemo101/live-support-channel)**, **[marcintabaka/protokolant](https://github.com/marcintabaka/protokolant)**
  - **Key Insight:** We can inject their exact 80-line JavaScript interceptor into our bot's Chrome page (`page.addInitScript(...)`)!
  - Instead of relying solely on fragile visual DOM classes, the injected script passively clones responses from `MeetingSpaceService/SyncMeetingSpaceCollections` (giving every participant's real display name & device ID) and decodes `captions_v2` WebRTC data-channel protobuf messages in real time!

---

## 6. Four Critical Stealth Breakthroughs From Oct–Nov 2026 PRs

1. **Never Run Pure `headless: true`:** Google Meet flags headless Chromium. Always run **headed Chrome under `Xvfb`** (`DISPLAY=:99`) on Linux servers.
2. **Use `Patchright` or Real Chrome + `--disable-blink-features=AutomationControlled`:** Stock Playwright leaks `Runtime.enable` CDP signals and `navigator.webdriver = true`, triggering `"You can't join this video call"` (`GUEST_DENIED`). `patchright` patches CDP at the binary protocol level so `Runtime.enable` is never leaked!
3. **Never Use Synthetic JS `element.click()` on Join Buttons:**
   - Proven in `Jaron-Wilson/odysseus#152`, `Genosyn/genosyn#138`, and `ibreakshit/meeting-bot#4` (Oct 2026): Meet inspects event trust (`isTrusted`) and pointer trajectory when pressing `"Ask to join"`.
   - Always use **real X11 `xdotool` clicks**, **Playwright human pointer movement**, or **Keyboard `Tab` + `Space`/`Enter`**.
4. **Use Authenticated Google Sessions (`userDataDir` / `auth.json`):**
   - Solves datacenter IP guest blocks, skips the `"Continue as guest"` prompt, and bypasses Meet's 2026 *"potential risk"* guest lobby queue.
