import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { chromium, type BrowserContext, type Page } from 'playwright-core';
import type { BotDriver, DriverEmit, DriverLaunchInput } from './driver.js';

/**
 * Real Google Meet driver (Option A from the blueprint).
 *
 * Requirements in production:
 *  - Patchright-grade stealth or at least: headed Chrome under Xvfb (DISPLAY=:99),
 *    --disable-blink-features=AutomationControlled, persistent --user-data-dir.
 *  - ONE-TIME interactive Google sign-in in that profile before any bot can join.
 *    (accounts.google.com login inside the streamed/remote browser — see README.)
 *
 * Join flow (late-2026 Meet UI state machine):
 *   pre-join → mute mic/cam → dismiss popups → "Join now" / "Ask to join"
 *   → post-admission Gemini-notes consent modal → IN_CALL ("Leave call" visible).
 */

const NAV_TIMEOUT_MS = 60_000;
const SIGNIN_WAIT_MS = 10 * 60_000; // one-time manual login window
const IN_CALL_WAIT_MS = 3 * 60_000; // lobby wait
const POLL_MS = 2_000;

const STEALTH_ARGS = [
  '--disable-blink-features=AutomationControlled',
  '--no-first-run',
  '--no-default-browser-check',
  '--disable-dev-shm-usage',
  '--use-fake-ui-for-media-stream',
  '--use-fake-device-for-media-stream',
];

export interface MeetDriverOptions {
  chromePath?: string;
  chromeChannel?: 'chrome' | 'chromium';
}

export class MeetDriver implements BotDriver {
  readonly name = 'meet';

  private context: BrowserContext | null = null;
  private leaveRequested = false;

  constructor(private readonly options: MeetDriverOptions = {}) {}

  async launch(input: DriverLaunchInput, emit: DriverEmit): Promise<void> {
    const ts = () => Date.now();
    const log = (level: 'info' | 'warn' | 'error', message: string) =>
      emit({ event: 'log', level, message, ts: ts() });

    const interceptorPath = path.resolve(
      path.dirname(fileURLToPath(import.meta.url)),
      'meet-interceptor.js',
    );
    const interceptor = fs.readFileSync(interceptorPath, 'utf8');

    emit({ event: 'status', state: 'signing_in', message: 'Launching stealth Chrome…', ts: ts() });

    this.context = await chromium.launchPersistentContext(input.profileDir, {
      ...(this.options.chromePath
        ? { executablePath: this.options.chromePath }
        : { channel: this.options.chromeChannel ?? 'chrome' }),
      headless: input.headless,
      args: STEALTH_ARGS,
      ignoreDefaultArgs: ['--enable-automation'],
      viewport: { width: 1280, height: 800 },
      locale: 'en-US',
      timezoneId: 'UTC',
    });

    this.context.on('close', () => {
      log('info', 'Chrome context closed');
    });

    const page = this.context.pages()[0] ?? (await this.context.newPage());
    page.on('console', (msg) => this.forwardConsole(msg.text(), emit));
    page.on('pageerror', (err) => log('warn', `page error: ${err.message}`));

    await page.addInitScript(interceptor);

    // ── Step 1: open the Meet link with the persisted profile ──────────────
    emit({ event: 'status', state: 'signing_in', message: 'Opening meeting link…', ts: ts() });
    await page.goto(input.meetUrl, { waitUntil: 'domcontentloaded', timeout: NAV_TIMEOUT_MS });

    // ── Step 2: first-run Google sign-in gate (one-time) ────────────────────
    if (page.url().includes('accounts.google.com')) {
      emit({
        event: 'status',
        state: 'signing_in',
        message: 'Google sign-in required — complete it once in the remote browser (it persists in the profile afterwards).',
        ts: ts(),
      });
      const ok = await this.waitForNavigatedAway(page, 'accounts.google.com', SIGNIN_WAIT_MS);
      if (!ok) {
        throw new Error('Timed out waiting for one-time Google sign-in (10 min). Sign in via the bot browser once, then retry.');
      }
      await page.goto(input.meetUrl, { waitUntil: 'domcontentloaded', timeout: NAV_TIMEOUT_MS });
    }

    // ── Step 3: pre-join — mute, dismiss popups, join ──────────────────────
    emit({ event: 'status', state: 'joining', message: 'Pre-join screen: muting mic & camera…', ts: ts() });
    await this.mute(page, emit);
    await this.dismissPopups(page);

    const joined =
      (await this.clickButton(page, /join now/i)) ||
      (await this.clickButton(page, /ask to join/i)) ||
      (await this.clickButton(page, /switch here/i)) ||
      (await this.clickButton(page, /continue without microphone/i));

    if (joined) {
      emit({ event: 'status', state: 'joining', message: 'Join pressed — waiting to be let in…', ts: ts() });
    } else {
      log('warn', 'No join button found yet — the page may still be loading');
    }

    // ── Step 4: IN_CALL verification ("Leave call" control visible) ─────────
    const inCall = await this.waitForInCall(page, IN_CALL_WAIT_MS, emit);
    if (inCall) {
      emit({ event: 'status', state: 'in_call', message: 'In the call', ts: ts() });
      // Gemini notes / recording consent modal right after admission.
      await this.clickButton(page, /got it/i, 6_000);
      await this.clickButton(page, /continue without answer/i, 6_000);
      // Enable captions so the interceptor can read them.
      await page.keyboard.press('c').catch(() => undefined);
    } else if (!this.leaveRequested) {
      emit({
        event: 'status',
        state: 'waiting_in_lobby',
        message: 'Still waiting — host has not admitted the bot yet.',
        ts: ts(),
      });
    }

    // ── Step 5: hold the session until leave() or browser close ────────────
    await this.waitForClose();
  }

  async leave(): Promise<void> {
    this.leaveRequested = true;
    const context = this.context;
    if (!context) return;
    try {
      const pages = context.pages();
      const page = pages[0];
      if (page) {
        // The in-call Leave button, then the confirmation sheet.
        await this.clickButton(page, /leave call/i, 2_500);
        await this.sleep(1_200);
        await this.clickButton(page, /leave call/i, 2_500);
      }
    } catch {
      /* best effort — closing the context ends the bot regardless */
    } finally {
      await context.close().catch(() => undefined);
      this.context = null;
    }
  }

  // ──────────────────────────────────────────────────────────────────

  private forwardConsole(text: string, emit: DriverEmit): void {
    const ts = Date.now();
    if (text.startsWith('meet-agent:caption_dom ')) {
      try {
        const payload = JSON.parse(text.slice('meet-agent:caption_dom '.length)) as { text?: string; ts?: number };
        if (payload.text) {
          emit({ event: 'caption', speaker: null, text: payload.text, isFinal: true, ts: payload.ts ?? ts });
        }
      } catch {
        /* ignore malformed frame */
      }
    } else if (text.startsWith('meet-agent:')) {
      emit({ event: 'log', level: 'info', message: text, ts });
    }
  }

  private async mute(page: Page, emit: DriverEmit): Promise<void> {
    const mutedMic = await this.clickButton(page, /turn off microphone/i, 4_000);
    const mutedCam = await this.clickButton(page, /turn off camera/i, 4_000);
    emit({
      event: 'log',
      level: 'info',
      message: `mute: mic=${mutedMic ? 'muted' : 'already/unknown'} cam=${mutedCam ? 'muted' : 'already/unknown'}`,
      ts: Date.now(),
    });
  }

  private async dismissPopups(page: Page): Promise<void> {
    await this.clickButton(page, /got it/i, 1_500);
    await this.clickButton(page, /dismiss/i, 1_500);
    await this.clickButton(page, /not now/i, 1_500);
  }

  private async clickButton(page: Page, name: RegExp, timeoutMs = 3_000): Promise<boolean> {
    try {
      const locator = page.getByRole('button', { name }).first();
      await locator.waitFor({ state: 'visible', timeout: timeoutMs });
      await locator.click({ timeout: 3_000 });
      return true;
    } catch {
      return false;
    }
  }

  private async waitForInCall(page: Page, timeoutMs: number, emit: DriverEmit): Promise<boolean> {
    try {
      const leaveControl = page.getByRole('button', { name: /leave call/i }).first();
      const lobbyText = page.getByText(/waiting for the host|ask to join|you can't join/i).first();
      const start = Date.now();
      while (Date.now() - start < timeoutMs) {
        if (this.leaveRequested) return false;
        if (await leaveControl.isVisible().catch(() => false)) return true;
        if (await lobbyText.isVisible().catch(() => false)) {
          emit({ event: 'status', state: 'waiting_in_lobby', message: 'In the lobby — waiting for the host to admit the bot…', ts: Date.now() });
        }
        await this.sleep(POLL_MS);
      }
      return false;
    } catch {
      return false;
    }
  }

  private async waitForNavigatedAway(page: Page, fragment: string, timeoutMs: number): Promise<boolean> {
    const start = Date.now();
    while (Date.now() - start < timeoutMs) {
      if (this.leaveRequested) return false;
      if (!page.url().includes(fragment)) return true;
      await this.sleep(POLL_MS);
    }
    return false;
  }

  private waitForClose(): Promise<void> {
    return new Promise<void>((resolve) => {
      const context = this.context;
      if (!context) return resolve();
      if (this.leaveRequested) return resolve();
      context.once('close', () => resolve());
    });
  }

  private sleep(ms: number): Promise<void> {
    return new Promise((r) => setTimeout(r, ms));
  }
}
