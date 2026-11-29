import type { BotDriver, DriverEmit, DriverLaunchInput } from './driver.js';

/**
 * Scripted driver for local development and tests — no Chrome, no network.
 * Emits a realistic sequence: signing_in → joining → in_call, then holds the
 * "call" open until leave() is called (or the process exits).
 */
export class FakeDriver implements BotDriver {
  readonly name = 'fake';

  private timers: NodeJS.Timeout[] = [];
  private resolveLaunch: (() => void) | null = null;

  launch(_input: DriverLaunchInput, emit: DriverEmit): Promise<void> {
    const ts = () => Date.now();
    emit({ event: 'log', level: 'info', message: 'Fake driver engaged (BOT_DRIVER=fake) — no real browser will join.', ts: ts() });

    this.timers.push(setTimeout(() => emit({ event: 'status', state: 'signing_in', message: 'Fake: session found (returning user)', ts: ts() }), 150));
    this.timers.push(setTimeout(() => emit({ event: 'status', state: 'joining', message: 'Fake: pre-join screen handled (mic/cam muted)', ts: ts() }), 400));
    this.timers.push(setTimeout(() => emit({ event: 'status', state: 'in_call', message: 'Fake: in the call', ts: ts() }), 700));
    this.timers.push(setTimeout(() => emit({ event: 'caption', speaker: 'Ada Lovelace', text: 'Welcome — the agent is in the room.', isFinal: true, ts: ts() }), 900));

    return new Promise<void>((resolve) => {
      this.resolveLaunch = resolve;
    });
  }

  async leave(): Promise<void> {
    for (const t of this.timers) clearTimeout(t);
    this.resolveLaunch?.();
    this.resolveLaunch = null;
  }
}
