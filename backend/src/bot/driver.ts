import type { BotEvent, JoinMode } from '../types.js';

export interface DriverLaunchInput {
  meetUrl: string;
  mode: JoinMode;
  userId: string | null;
  systemPrompt: string | null;
  /** Absolute path of the persistent Chrome profile for this user. */
  profileDir: string;
  headless: boolean;
}

export type DriverEmit = (event: BotEvent) => void;

/**
 * A driver owns one bot session: it joins the call, emits events, and
 * resolves when the session is over (leave() called or the browser exits).
 */
export interface BotDriver {
  readonly name: string;
  launch(input: DriverLaunchInput, emit: DriverEmit): Promise<void>;
  leave(): Promise<void>;
}

export type DriverFactory = () => BotDriver;
