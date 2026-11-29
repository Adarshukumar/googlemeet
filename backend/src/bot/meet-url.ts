/**
 * Google Meet link validation + normalization (server side).
 * Mirrors android/app/src/main/java/com/meetagent/bot/MeetLinkValidator.kt.
 */

const MEET_REGEX = /^(https:\/\/)?meet\.google\.com\/(new|[a-z]{3}-[a-z]{4}-[a-z]{3})([/?#]\S*)?$/i;

export function normalizeMeetUrl(raw: unknown): string | null {
  if (typeof raw !== 'string') return null;
  const trimmed = raw.trim();
  if (!trimmed) return null;

  const withScheme =
    /^https?:\/\//i.test(trimmed) ? trimmed : `https://${trimmed}`;

  // Never allow plain HTTP downgrade.
  if (!withScheme.toLowerCase().startsWith('https://')) return null;

  return MEET_REGEX.test(withScheme) ? withScheme : null;
}

export function isValidMeetUrl(raw: unknown): boolean {
  return normalizeMeetUrl(raw) !== null;
}
