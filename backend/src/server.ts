import http from 'node:http';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import express, { type NextFunction, type Request, type Response } from 'express';
import { WebSocketServer, WebSocket } from 'ws';
import { config } from './config.js';
import { normalizeMeetUrl } from './bot/meet-url.js';
import { SessionManager, SessionCapacityError, type EmittedBotEvent } from './bot/session-manager.js';
import { FakeDriver } from './bot/fake-driver.js';
import { MeetDriver } from './bot/meet-driver.js';
import type { NormalizedJoinRequest } from './bot/session-manager.js';
import type { JoinMode } from './types.js';

export interface ApiServer {
  server: http.Server;
  manager: SessionManager;
  /** Port the server is listening on (valid after listen()). */
  port(): number;
  close(): Promise<void>;
}

const JOIN_MODES: ReadonlySet<string> = new Set(['silent_notes', 'voice_ai']);

export function createApiServer(): ApiServer {
  const manager = new SessionManager({
    driverFactory:
      config.driver === 'fake'
        ? () => new FakeDriver()
        : () => new MeetDriver({ chromePath: config.chromePath || undefined, chromeChannel: config.chromeChannel }),
    profilesDir: config.profilesDir,
    maxSessions: config.maxSessions,
    headless: config.headless,
  });

  const app = express();
  app.disable('x-powered-by');
  app.use(express.json({ limit: '64kb' }));

  // ── optional bearer auth (recommended in production) ──────────────
  const authorized = (req: Request): boolean => {
    if (!config.apiToken) return true;
    const header = req.headers.authorization ?? '';
    if (header === `Bearer ${config.apiToken}`) return true;
    const q = req.query.token;
    return typeof q === 'string' && q === config.apiToken;
  };
  const guard = (req: Request, res: Response, next: NextFunction): void => {
    if (!authorized(req)) {
      res.status(401).json({ error: 'unauthorized' });
      return;
    }
    next();
  };

  app.get('/api/health', (_req, res) => {
    res.json({ ok: true, service: 'meet-agent-backend', version: '0.01', driver: config.driver });
  });

  app.post('/api/bots/join', guard, async (req, res) => {
    const body = (req.body ?? {}) as Record<string, unknown>;
    const meetUrl = normalizeMeetUrl(body.meetUrl);
    if (!meetUrl) {
      res.status(400).json({ error: 'invalid_meet_url', message: 'Provide https://meet.google.com/xxx-xxxx-xxx (or meet.google.com/new).' });
      return;
    }
    const mode = typeof body.mode === 'string' && JOIN_MODES.has(body.mode) ? (body.mode as JoinMode) : 'silent_notes';
    const normalized: NormalizedJoinRequest = {
      meetUrl,
      mode,
      userId: typeof body.userId === 'string' && body.userId.trim() ? body.userId.trim() : null,
      systemPrompt: typeof body.systemPrompt === 'string' && body.systemPrompt.trim() ? body.systemPrompt.trim() : null,
    };
    try {
      const snapshot = await manager.join(normalized);
      res.status(201).json({ botId: snapshot.botId, status: snapshot.state, meetUrl: snapshot.meetUrl, mode: snapshot.mode });
    } catch (err) {
      if (err instanceof SessionCapacityError) {
        res.status(429).json({ error: 'capacity_reached', message: err.message });
        return;
      }
      throw err;
    }
  });

  app.get('/api/bots', guard, (_req, res) => {
    res.json({ bots: manager.list() });
  });

  app.get('/api/bots/:botId', guard, (req, res) => {
    const snapshot = manager.get(req.params.botId ?? '');
    if (!snapshot) {
      res.status(404).json({ error: 'bot_not_found' });
      return;
    }
    res.json(snapshot);
  });

  app.post('/api/bots/:botId/leave', guard, async (req, res) => {
    const snapshot = await manager.leave(req.params.botId ?? '');
    if (!snapshot) {
      res.status(404).json({ error: 'bot_not_found' });
      return;
    }
    res.json({ botId: snapshot.botId, status: snapshot.state });
  });

  // Central error handler — no stack traces leak to clients.
  app.use((err: unknown, _req: Request, res: Response, _next: NextFunction) => {
    console.error('[meet-agent] unhandled error:', err);
    res.status(500).json({ error: 'internal_error' });
  });

  const server = http.createServer(app);

  // ── WebSocket live feed: /ws/bots/:botId ──────────────────────────
  const wss = new WebSocketServer({ noServer: true });

  server.on('upgrade', (req, socket, head) => {
    const url = new URL(req.url ?? '/', 'http://localhost');
    const match = /^\/ws\/bots\/([A-Za-z0-9_-]+)$/.exec(url.pathname);
    if (!match) {
      socket.destroy();
      return;
    }
    if (config.apiToken) {
      const q = url.searchParams.get('token');
      const header = req.headers.authorization ?? '';
      if (q !== config.apiToken && header !== `Bearer ${config.apiToken}`) {
        socket.write('HTTP/1.1 401 Unauthorized\r\n\r\n');
        socket.destroy();
        return;
      }
    }
    const botId = match[1]!;
    if (!manager.get(botId)) {
      socket.write('HTTP/1.1 404 Not Found\r\n\r\n');
      socket.destroy();
      return;
    }
    wss.handleUpgrade(req, socket, head, (ws) => {
      wss.emit('connection', ws, req, botId);
    });
  });

  wss.on('connection', (ws: WebSocket, _req: http.IncomingMessage, botId: string) => {
    // Replay the event log so late-joining clients catch up, then go live.
    for (const ev of manager.recentEvents(botId)) ws.send(JSON.stringify(ev));

    const onEvent = (ev: EmittedBotEvent) => {
      if (ev.botId !== botId || ws.readyState !== WebSocket.OPEN) return;
      ws.send(JSON.stringify(ev));
      if (ev.event === 'status' && (ev.state === 'ended' || ev.state === 'error')) {
        ws.close();
      }
    };
    manager.on('event', onEvent);

    // APK → bot commands (validated): send_chat / speak / leave.
    ws.on('message', (data) => {
      let msg: Record<string, unknown>;
      try {
        msg = JSON.parse(String(data)) as Record<string, unknown>;
      } catch {
        ws.send(JSON.stringify({ event: 'error', error: 'bad_json' }));
        return;
      }
      const cmd = typeof msg.cmd === 'string' ? msg.cmd : '';
      if (cmd === 'leave') void manager.leave(botId);
      // v0.02+: send_chat / speak routed to the Meet tab + LLM/TTS brain here.
    });

    ws.on('close', () => manager.off('event', onEvent));
  });

  return {
    server,
    manager,
    port: () => (server.address() as { port: number }).port,
    close: () =>
      new Promise<void>((resolve, reject) => {
        void manager.stopAll().then(() => {
          wss.close();
          server.close((err) => (err ? reject(err) : resolve()));
        }, reject);
      }),
  };
}

// ── run directly ─────────────────────────────────────────────────────
const isMain = process.argv[1] ? fileURLToPath(import.meta.url) === path.resolve(process.argv[1]) : false;
if (isMain) {
  const api = createApiServer();
  api.server.listen(config.port, config.host, () => {
    console.log(`[meet-agent] listening on http://${config.host}:${config.port} (driver=${config.driver})`);
  });
  for (const sig of ['SIGINT', 'SIGTERM'] as const) {
    process.on(sig, () => {
      console.log(`\n[meet-agent] ${sig} — leaving all calls…`);
      void api.close().then(() => process.exit(0));
    });
  }
}
