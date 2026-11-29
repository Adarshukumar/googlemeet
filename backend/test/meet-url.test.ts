import { test } from 'node:test';
import assert from 'node:assert/strict';
import { isValidMeetUrl, normalizeMeetUrl } from '../src/bot/meet-url.js';

test('accepts canonical meet links', () => {
  assert.equal(normalizeMeetUrl('https://meet.google.com/abc-defg-hij'), 'https://meet.google.com/abc-defg-hij');
  assert.equal(normalizeMeetUrl('meet.google.com/abc-defg-hij'), 'https://meet.google.com/abc-defg-hij');
  assert.equal(normalizeMeetUrl('  https://meet.google.com/abc-defg-hij  '), 'https://meet.google.com/abc-defg-hij');
  assert.equal(normalizeMeetUrl('https://meet.google.com/new'), 'https://meet.google.com/new');
});

test('accepts query params (authuser, pli, etc.)', () => {
  assert.equal(
    normalizeMeetUrl('https://meet.google.com/abc-defg-hij?authuser=0&pli=1'),
    'https://meet.google.com/abc-defg-hij?authuser=0&pli=1',
  );
});

test('accepts case-insensitive host and code', () => {
  assert.equal(normalizeMeetUrl('HTTPS://MEET.GOOGLE.COM/ABC-DEFG-HIJ'), 'HTTPS://MEET.GOOGLE.COM/ABC-DEFG-HIJ');
});

test('rejects non-https URLs', () => {
  assert.equal(normalizeMeetUrl('http://meet.google.com/abc-defg-hij'), null);
});

test('rejects foreign hosts and malformed codes', () => {
  assert.equal(normalizeMeetUrl('https://meet.google.com.evil.com/abc-defg-hij'), null);
  assert.equal(normalizeMeetUrl('https://evil.com/abc-defg-hij'), null);
  assert.equal(normalizeMeetUrl('https://meet.google.com/ABCDEFGHIJ'), null); // missing dashes
  assert.equal(normalizeMeetUrl('https://meet.google.com/ab-defg-hij'), null);
  assert.equal(normalizeMeetUrl('javascript:alert(1)'), null);
  assert.equal(normalizeMeetUrl(''), null);
  assert.equal(normalizeMeetUrl(undefined), null);
  assert.equal(normalizeMeetUrl(42), null);
});

test('isValidMeetUrl mirrors normalize', () => {
  assert.equal(isValidMeetUrl('https://meet.google.com/abc-defg-hij'), true);
  assert.equal(isValidMeetUrl('https://example.com'), false);
});
