import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import { WebSocket } from 'ws';

// Must be set BEFORE src/config.ts is imported — tests boot the real API
// against the scripted fake driver (no Chrome, no network to Google).
process.env.BOT_DRIVER = 'fake';
process.env.BOT_MAX_SESSIONS = '2';
process.env.BOT_API_TOKEN = 'test-token';
process.env.BOT_PROFILES_DIR = '/tmp/meet-agent-test-profiles';

const { createApiServer } = await import('../src/server.js');

let api: ReturnType<typeof createApiServer>;
let base: string;

const auth = { authorization: 'Bearer test-token' };

before(async () => {
  api = createApiServer();
  await new Promise<void>((resolve) => api.server.listen(0, '127.0.0.1', resolve));
  base = `http://127.0.0.1:${api.port()}`;
});

after(async () => {
  await api.close();
});

test('health endpoint is public and ok', async () => {
  const res = await fetch(`${base}/api/health`);
  assert.equal(res.status, 200);
  const body = await res.json();
  assert.equal(body.ok, true);
  assert.equal(body.driver, 'fake');
});

test('rejects calls without the bearer token', async () => {
  const res = await fetch(`${base}/api/bots`);
  assert.equal(res.status, 401);
});

test('join with an invalid link is a 400', async () => {
  const res = await fetch(`${base}/api/bots/join`, {
    method: 'POST',
    headers: { 'content-type': 'application/json', ...auth },
    body: JSON.stringify({ meetUrl: 'https://example.com/not-meet' }),
  });
  assert.equal(res.status, 400);
  const body = await res.json();
  assert.equal(body.error, 'invalid_meet_url');
});

test('join → live WS feed → leave round-trips end to end', async () => {
  const joinRes = await fetch(`${base}/api/bots/join`, {
    method: 'POST',
    headers: { 'content-type': 'application/json', ...auth },
    body: JSON.stringify({ meetUrl: 'https://meet.google.com/abc-defg-hij', userId: 'user_1', mode: 'silent_notes' }),
  });
  assert.equal(joinRes.status, 201);
  const { botId } = await joinRes.json();
  assert.ok(botId.startsWith('bot_'));

  // WS replay + live events.
  const events: Array<{ event: string; state?: string }> = [];
  await new Promise<void>((resolve, reject) => {
    const ws = new WebSocket(`ws://127.0.0.1:${api.port()}/ws/bots/${botId}?token=test-token`);
    const timer = setTimeout(() => {
      ws.terminate();
      reject(new Error('timed out waiting for in_call event'));
    }, 5000);
    ws.on('message', (data) => {
      const ev = JSON.parse(String(data));
      events.push(ev);
      if (ev.event === 'status' && ev.state === 'in_call') {
        clearTimeout(timer);
        ws.close();
        resolve();
      }
    });
    ws.on('error', reject);
  });
  assert.ok(events.some((e) => e.state === 'joining' || e.state === 'in_call'));

  // Snapshot endpoint reflects in_call.
  const snap = await (await fetch(`${base}/api/bots/${botId}`, { headers: auth })).json();
  assert.equal(snap.state, 'in_call');

  // Leave works and is idempotent.
  const leaveRes = await fetch(`${base}/api/bots/${botId}/leave`, { method: 'POST', headers: auth });
  assert.equal(leaveRes.status, 200);
  const leaveBody = await leaveRes.json();
  assert.equal(leaveBody.status, 'ended');

  const finalSnap = await (await fetch(`${base}/api/bots/${botId}`, { headers: auth })).json();
  assert.equal(finalSnap.state, 'ended');
});

test('capacity cap returns 429', async () => {
  const url = 'https://meet.google.com/abc-defg-hij';
  const join = () =>
    fetch(`${base}/api/bots/join`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', ...auth },
      body: JSON.stringify({ meetUrl: url }),
    });
  const first = await join();
  const second = await join();
  const third = await join();
  assert.equal(first.status, 201);
  assert.equal(second.status, 201);
  assert.equal(third.status, 429);

  const { botId: firstId } = await first.json();
  const { botId: secondId } = await second.json();
  await fetch(`${base}/api/bots/${firstId}/leave`, { method: 'POST', headers: auth });
  await fetch(`${base}/api/bots/${secondId}/leave`, { method: 'POST', headers: auth });
});

test('unknown bot ids are 404s', async () => {
  const res = await fetch(`${base}/api/bots/bot_nope`, { headers: auth });
  assert.equal(res.status, 404);
  const leave = await fetch(`${base}/api/bots/bot_nope/leave`, { method: 'POST', headers: auth });
  assert.equal(leave.status, 404);
});
