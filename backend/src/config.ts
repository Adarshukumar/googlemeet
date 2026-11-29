import path from 'node:path';

function intFromEnv(name: string, fallback: number): number {
  const raw = process.env[name];
  if (!raw) return fallback;
  const parsed = Number.parseInt(raw, 10);
  return Number.isFinite(parsed) ? parsed : fallback;
}

/**
 * Runtime configuration. Everything is env-driven so the same image works
 * locally (BOT_DRIVER=fake) and in production (Xvfb + Chrome on a VPS).
 */
export const config = {
  port: intFromEnv('PORT', 8787),
  host: process.env.HOST ?? '0.0.0.0',
  /** Persistent per-user Chrome profiles (signed-in Google sessions) live here. */
  profilesDir: process.env.BOT_PROFILES_DIR ?? path.resolve(process.cwd(), 'profiles'),
  /** If set, every REST/WS call needs `Authorization: Bearer <token>` (WS also accepts ?token=). */
  apiToken: process.env.BOT_API_TOKEN ?? '',
  /** 'meet' = real stealth Chrome driver (default). 'fake' = scripted driver for dev/tests. */
  driver: (process.env.BOT_DRIVER ?? 'meet') as 'meet' | 'fake',
  maxSessions: intFromEnv('BOT_MAX_SESSIONS', 3),
  /** Under Xvfb we run headed (default). Set BOT_HEADLESS=true only for debugging. */
  headless: process.env.BOT_HEADLESS === 'true',
  /** Path to a Chrome/Chromium binary. Empty = playwright-core's channel resolution. */
  chromePath: process.env.CHROME_PATH ?? '',
  chromeChannel: (process.env.CHROME_CHANNEL ?? 'chrome') as 'chrome' | 'chromium',
} as const;

export type AppConfig = typeof config;
