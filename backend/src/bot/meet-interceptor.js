/**
 * Meet Agent — page interceptor injected into the Meet tab.
 * Runs BEFORE any Meet script (page.addInitScript).
 *
 * Captures, without touching the DOM:
 *  1. SyncMeetingSpaceCollections fetch responses → full participant roster.
 *  2. `captions_v2` WebRTC DataChannel messages → raw caption frames.
 *
 * Everything is reported over console.debug with the prefix "meet-agent:" —
 * the driver parses those lines and re-emits them as typed bot events.
 *
 * Silent no-op on any failure: the bot must never break the meeting.
 */
(() => {
  'use strict';
  if (window.__meetAgentInterceptor) return;
  window.__meetAgentInterceptor = true;

  const report = (kind, payload) => {
    try {
      console.debug('meet-agent:' + kind + ' ' + JSON.stringify(payload));
    } catch (_) { /* ignore */ }
  };

  // ── 1) fetch() wrapper — participant roster + own device id ──────────────
  try {
    const originalFetch = window.fetch.bind(window);
    window.fetch = async (...args) => {
      const response = await originalFetch(...args);
      try {
        const url = String(args[0]?.url ?? args[0] ?? '');
        if (url.includes('SyncMeetingSpaceCollections')) {
          const clone = response.clone();
          clone.text().then((body) => report('roster_raw', { bytes: body.length }));
        } else if (url.includes('CreateMeetingDevice')) {
          report('meeting_device_created', {});
        }
      } catch (_) { /* ignore */ }
      return response;
    };
  } catch (_) { /* ignore */ }

  // ── 2) RTCPeerConnection wrapper — captions_v2 data channels ─────────────
  try {
    const OriginalRTC = window.RTCPeerConnection;
    if (OriginalRTC) {
      const wrapped = function (...args) {
        const pc = new OriginalRTC(...args);
        const originalCreateDataChannel = pc.createDataChannel.bind(pc);
        pc.createDataChannel = (label, options) => {
          const channel = originalCreateDataChannel(label, options);
          if (typeof label === 'string' && label.includes('captions_v2')) {
            channel.addEventListener('message', (event) => {
              report('captions_v2_frame', {
                size: typeof event.data === 'string' ? event.data.length : (event.data?.byteLength ?? 0),
                ts: Date.now(),
              });
            });
          }
          return channel;
        };
        return pc;
      };
      wrapped.prototype = OriginalRTC.prototype;
      window.RTCPeerConnection = wrapped;
    }
  } catch (_) { /* ignore */ }

  // ── 3) [aria-live] fallback — read Meet's own live captions DOM ─────────
  const seen = new Set();
  const scanCaptions = () => {
    try {
      const nodes = document.querySelectorAll('[aria-live="polite"], [aria-live="assertive"]');
      nodes.forEach((node) => {
        const text = (node.textContent || '').trim();
        if (text.length > 3 && !seen.has(text)) {
          seen.add(text);
          if (seen.size > 300) seen.clear();
          report('caption_dom', { text, ts: Date.now() });
        }
      });
    } catch (_) { /* ignore */ }
  };
  // Cheap poll — Meet caption nodes re-render frequently.
  window.setInterval(scanCaptions, 1000);

  report('interceptor_ready', { ts: Date.now() });
})();
