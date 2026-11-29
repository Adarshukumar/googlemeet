/** Shared types for the Meet Agent cloud bot engine. */

export type JoinMode = 'silent_notes' | 'voice_ai';
export type BotState =
  | 'launching'
  | 'signing_in'
  | 'joining'
  | 'waiting_in_lobby'
  | 'in_call'
  | 'leaving'
  | 'ended'
  | 'error';

export type BotEvent =
  | { event: 'status'; state: BotState; message: string; ts: number }
  | { event: 'caption'; speaker: string | null; text: string; isFinal: boolean; ts: number }
  | { event: 'log'; level: 'info' | 'warn' | 'error'; message: string; ts: number };

export interface JoinRequest {
  meetUrl: string;
  mode?: JoinMode;
  userId?: string;
  systemPrompt?: string;
}

export interface BotSessionSnapshot {
  botId: string;
  meetUrl: string;
  mode: JoinMode;
  userId: string | null;
  state: BotState;
  message: string;
  createdAt: number;
  updatedAt: number;
}
