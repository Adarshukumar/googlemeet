# Meet Agent — Cloud Bot Engine (`backend/`)

> **Status (v0.01):** the on-device Android APK does **not** need this server — it joins Meet on the phone itself. This backend is the **Option A** cloud bot from the blueprint and the foundation for v0.02+ (voice replies, Gemini/LLM brain, "bot stays in the call while you're away"). It is real, type-checked, unit-tested and runnable today with `BOT_DRIVER=fake`; a true Google join additionally needs the one-time Google sign-in described below.

## What it does

| Capability | v0.01 status |
| --- | --- |
| REST API: join / leave / status / list | ✅ done, tested |
| Live WebSocket feed (`/ws/bots/:botId`) with event replay | ✅ done, tested |
| One-time Google sign-in into a persistent Chrome profile | ✅ flow implemented (needs real run on VPS) |
| Pre-join: auto-mute mic/cam, popup dismissal, `Join now` / `Ask to join` | ✅ implemented |
| Live captions via `[aria-live]` + `captions_v2` DataChannel interceptor | ✅ implemented (console bridge) |
| AI brain (summary / Q&A / auto-reply), TTS voice into PulseAudio mic | 🔜 v0.02+ (see `/google-meet-ai-agent-blueprint/04-ARCHITECTURE-AND-EXECUTION-PLAN.md`) |
| Docker image (Xvfb + PulseAudio + Chrome) | ✅ Dockerfile included |

## Quickstart (no Google account needed)

```bash
cd backend
npm install
npm test                # 12/12 unit + API tests (fake driver)
BOT_DRIVER=fake npm run dev
# → listening on http://0.0.0.0:8787
```

Smoke it:

```bash
curl -X POST localhost:8787/api/bots/join \
  -H 'authorization: Bearer dev-token' -H 'content-type: application/json' \
  -d '{"meetUrl":"https://meet.google.com/abc-defg-hij","userId":"me"}'
curl localhost:8787/api/bots           -H 'authorization: Bearer dev-token'
curl -X POST localhost:8787/api/bots/<botId>/leave -H 'authorization: Bearer dev-token'
```

## Production (VPS, ~10 min)

```bash
docker build -t meet-agent-backend ./backend
docker run -d --name meet-agent \
  -p 8787:8787 \
  -v meet-agent-profiles:/data/profiles \
  -e BOT_API_TOKEN='pick-a-long-random-string' \
  --shm-size=1g \
  meet-agent-backend
```

**One-time Google sign-in (required):** Chrome runs headed inside `Xvfb`. Attach to it (noVNC/stream or `x11vnc`/`xdotool` for automation), open `https://accounts.google.com`, and sign in once — the session is persisted in `/data/profiles/user_<id>` and every future bot join rides that session. Without this, joins fail at `GUEST_DENIED` / sign-in gates, exactly as the blueprint documents.

## API

All endpoints except `/api/health` need `Authorization: Bearer $BOT_API_TOKEN` (if configured). WS accepts the same header or `?token=`.

| Method | Path | Body / Response |
| --- | --- | --- |
| `GET` | `/api/health` | `{ ok, service, version, driver }` |
| `POST` | `/api/bots/join` | `{ meetUrl, mode?, userId?, systemPrompt? }` → `201 { botId, status }` · `400 invalid_meet_url` · `429 capacity_reached` |
| `GET` | `/api/bots` | `{ bots: BotSessionSnapshot[] }` |
| `GET` | `/api/bots/:botId` | `BotSessionSnapshot` · `404` |
| `POST` | `/api/bots/:botId/leave` | `{ botId, status: "ended" }` · `404` |
| `WS` | `/ws/bots/:botId` | Server pushes replayed + live `BotEvent`s; client may send `{"cmd":"leave"}` |

`BotEvent` = `{ event: 'status', state, message, ts } | { event: 'caption', speaker, text, isFinal, ts } | { event: 'log', level, message, ts }` (all stamped with `botId`).

`state`: `launching → signing_in → joining → waiting_in_lobby → in_call → leaving → ended | error`

## Layout

```
backend/
├── src/
│   ├── server.ts               # Express REST + WS (/ws/bots/:botId), optional bearer auth
│   ├── config.ts               # env-driven config (PORT, BOT_* vars)
│   ├── types.ts                # BotState / BotEvent / snapshots
│   └── bot/
│       ├── meet-url.ts         # Meet link validation (mirrors the Android validator)
│       ├── session-manager.ts  # session lifecycle, event ring buffer, capacity cap
│       ├── driver.ts           # driver interface (dependency-injected for tests)
│       ├── fake-driver.ts      # scripted dev/test driver — no Chrome needed
│       ├── meet-driver.ts      # real stealth-Chrome Meet join (patchright-grade flags)
│       └── meet-interceptor.js # injected page script: roster + captions_v2 + [aria-live]
├── test/                       # node:test — meet-url table + full API/WS round-trip
├── Dockerfile                  # Xvfb + PulseAudio + Google Chrome + Node 22
├── entrypoint.sh               # starts Xvfb :99, virtual speaker/mic, then the API
└── .env.example
```

## Security notes

- Set `BOT_API_TOKEN` on any public deployment. Without it the API is open.
- Bot profiles contain live Google session cookies — protect `/data/profiles` like a password store.
- The bot is a first-class meeting participant; use it only in meetings where every participant is fine with an assistant being present.
