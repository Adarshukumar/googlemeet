import { EventEmitter } from 'node:events';
import { randomUUID } from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import type { BotDriver, DriverFactory } from './driver.js';
import type { BotEvent, BotSessionSnapshot, BotState, JoinMode, JoinRequest } from '../types.js';

export type EmittedBotEvent = BotEvent & { botId: string };

interface SessionRecord {
  botId: string;
  meetUrl: string;
  mode: JoinMode;
  userId: string | null;
  state: BotState;
  message: string;
  createdAt: number;
  updatedAt: number;
  driver: BotDriver;
  recentEvents: EmittedBotEvent[];
  finished: boolean;
}

export interface SessionManagerOptions {
  driverFactory: DriverFactory;
  profilesDir: string;
  maxSessions?: number;
  /** Headed (under Xvfb) by default; only used by real drivers. */
  headless?: boolean;
}

const MAX_RECENT_EVENTS = 60;
const MAX_FINISHED_RECORDS = 20;

/**
 * Owns all bot sessions. Emits 'event' with EmittedBotEvent for every
 * state/caption/log the drivers produce — the WebSocket layer subscribes here.
 */
export class SessionManager extends EventEmitter {
  private readonly sessions = new Map<string, SessionRecord>();
  private readonly driverFactory: DriverFactory;
  private readonly profilesDir: string;
  private readonly maxSessions: number;
  private readonly headless: boolean;

  constructor(options: SessionManagerOptions) {
    super();
    this.driverFactory = options.driverFactory;
    this.profilesDir = options.profilesDir;
    this.maxSessions = options.maxSessions ?? 3;
    this.headless = options.headless ?? false;
    fs.mkdirSync(this.profilesDir, { recursive: true });
  }

  activeCount(): number {
    let n = 0;
    for (const s of this.sessions.values()) if (!s.finished) n += 1;
    return n;
  }

  async join(request: NormalizedJoinRequest): Promise<BotSessionSnapshot> {
    if (this.activeCount() >= this.maxSessions) {
      throw new SessionCapacityError(`Bot capacity reached (${this.maxSessions} concurrent sessions)`);
    }

    const botId = `bot_${randomUUID().slice(0, 8)}`;
    const userId = request.userId?.trim() || null;
    // One warm Chrome profile per user (or a throwaway per-bot one without a userId).
    const profileDir = path.join(this.profilesDir, userId ? `user_${safeKey(userId)}` : `guest_${botId}`);
    fs.mkdirSync(profileDir, { recursive: true });

    const driver = this.driverFactory();
    const now = Date.now();
    const record: SessionRecord = {
      botId,
      meetUrl: request.meetUrl,
      mode: request.mode,
      userId,
      state: 'launching',
      message: 'Launching bot session…',
      createdAt: now,
      updatedAt: now,
      driver,
      recentEvents: [],
      finished: false,
    };
    this.sessions.set(botId, record);
    this.push(record, { event: 'status', state: 'launching', message: record.message, ts: now });

    void driver
      .launch(
        {
          meetUrl: request.meetUrl,
          mode: request.mode,
          userId,
          systemPrompt: request.systemPrompt ?? null,
          profileDir,
          headless: this.headless,
        },
        (ev) => {
          if (ev.event === 'status') {
            record.state = ev.state;
            record.message = ev.message;
          }
          record.updatedAt = Date.now();
          this.push(record, ev);
        },
      )
      .then(() => this.finish(record, 'ended', 'Bot session ended'))
      .catch((err: unknown) => {
        const message = err instanceof Error ? err.message : String(err);
        this.push(record, { event: 'log', level: 'error', message: `Driver crashed: ${message}`, ts: Date.now() });
        this.finish(record, 'error', message);
      });

    return this.snapshot(record);
  }

  async leave(botId: string): Promise<BotSessionSnapshot | null> {
    const record = this.sessions.get(botId);
    if (!record) return null;
    if (!record.finished) {
      record.state = 'leaving';
      record.updatedAt = Date.now();
      this.push(record, { event: 'status', state: 'leaving', message: 'Leaving the call…', ts: Date.now() });
      try {
        await record.driver.leave();
      } catch (err: unknown) {
        this.push(record, {
          event: 'log',
          level: 'warn',
          message: `leave() raised: ${err instanceof Error ? err.message : String(err)}`,
          ts: Date.now(),
        });
      }
      this.finish(record, 'ended', 'Bot left the call');
    }
    return this.snapshot(record);
  }

  get(botId: string): BotSessionSnapshot | null {
    const record = this.sessions.get(botId);
    return record ? this.snapshot(record) : null;
  }

  list(): BotSessionSnapshot[] {
    return [...this.sessions.values()]
      .sort((a, b) => b.createdAt - a.createdAt)
      .map((r) => this.snapshot(r));
  }

  recentEvents(botId: string): EmittedBotEvent[] {
    return [...(this.sessions.get(botId)?.recentEvents ?? [])];
  }

  /** Graceful shutdown: leave every live session. */
  async stopAll(): Promise<void> {
    const live = [...this.sessions.values()].filter((s) => !s.finished);
    await Promise.allSettled(live.map((s) => this.leave(s.botId)));
  }

  private finish(record: SessionRecord, state: Extract<BotState, 'ended' | 'error'>, message: string): void {
    if (record.finished) return;
    record.finished = true;
    record.state = state;
    record.message = message;
    record.updatedAt = Date.now();
    this.push(record, { event: 'status', state, message, ts: Date.now() });
    this.pruneFinished();
  }

  private pruneFinished(): void {
    const finished = [...this.sessions.values()]
      .filter((s) => s.finished)
      .sort((a, b) => b.updatedAt - a.updatedAt);
    for (const stale of finished.slice(MAX_FINISHED_RECORDS)) {
      this.sessions.delete(stale.botId);
    }
  }

  private push(record: SessionRecord, event: BotEvent): void {
    const stamped: EmittedBotEvent = { ...event, botId: record.botId } as EmittedBotEvent;
    record.recentEvents.push(stamped);
    if (record.recentEvents.length > MAX_RECENT_EVENTS) {
      record.recentEvents.splice(0, record.recentEvents.length - MAX_RECENT_EVENTS);
    }
    this.emit('event', stamped);
  }

  private snapshot(record: SessionRecord): BotSessionSnapshot {
    return {
      botId: record.botId,
      meetUrl: record.meetUrl,
      mode: record.mode,
      userId: record.userId,
      state: record.state,
      message: record.message,
      createdAt: record.createdAt,
      updatedAt: record.updatedAt,
    };
  }
}

export interface NormalizedJoinRequest {
  meetUrl: string;
  mode: JoinMode;
  userId: string | null;
  systemPrompt: string | null;
}

export class SessionCapacityError extends Error {}

function safeKey(input: string): string {
  return input.replace(/[^a-z0-9_.-]/gi, '_').slice(0, 64);
}
