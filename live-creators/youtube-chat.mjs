// Server-side public YouTube Live Chat & Kick chatroom helpers for desktop LIVE.
// Read-only, unauthenticated public endpoints only (zero cookies or credentials sent).

const DESKTOP_UA = 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/145.0.0.0 Safari/537.36';
const AUTHOR_PALETTE = [
  '#f3b1bf', '#93c5fd', '#86efac', '#fde047',
  '#c4b5fd', '#fdba74', '#67e8f9', '#f9a8d4',
];

function authorColorFor(name) {
  let hash = 0;
  for (let i = 0; i < name.length; i++) hash = ((hash * 31) + name.charCodeAt(i)) | 0;
  return AUTHOR_PALETTE[Math.abs(hash) % AUTHOR_PALETTE.length];
}

function extractYtInitialData(html) {
  let marker = html.indexOf('window["ytInitialData"]');
  if (marker < 0) marker = html.indexOf('var ytInitialData');
  if (marker < 0) return null;
  const start = html.indexOf('{', marker);
  if (start < 0) return null;
  const scriptEnd = html.indexOf('</script>', start);
  if (scriptEnd < 0) return null;
  let end = scriptEnd;
  while (end > start && /\s/.test(html[end - 1])) end--;
  if (end > start && html[end - 1] === ';') end--;
  while (end > start && /\s/.test(html[end - 1])) end--;
  return end > start && html[end - 1] === '}' ? html.slice(start, end) : null;
}

function extractContinuation(arr) {
  if (!Array.isArray(arr)) return null;
  let fallback = null;
  for (const item of arr) {
    const inv = item?.invalidationContinuationData;
    if (inv?.continuation) {
      return {continuation: inv.continuation, timeoutMs: Number(inv.timeoutMs) || 2500};
    }
    const timed = item?.timedContinuationData;
    if (timed?.continuation) {
      return {continuation: timed.continuation, timeoutMs: Number(timed.timeoutMs) || 2500};
    }
    const reload = item?.reloadContinuationData;
    if (reload?.continuation && !fallback) {
      fallback = {continuation: reload.continuation, timeoutMs: 2500};
    }
  }
  return fallback;
}

function parseYouTubeBadges(authorBadges) {
  const roles = [];
  let specialColor = null;
  if (!Array.isArray(authorBadges)) return {roles, specialColor};
  for (const badge of authorBadges) {
    const renderer = badge?.liveChatAuthorBadgeRenderer;
    if (!renderer) continue;
    const iconType = renderer.icon?.iconType || '';
    if (iconType === 'OWNER') {
      if (!roles.includes('HOST')) roles.push('HOST');
      specialColor = '#facc15';
    } else if (iconType === 'MODERATOR') {
      if (!roles.includes('MOD')) roles.push('MOD');
      if (!specialColor) specialColor = '#60a5fa';
    } else if (/member/i.test(renderer.tooltip || '')) {
      if (!roles.includes('MEM')) roles.push('MEM');
      if (!specialColor) specialColor = '#4ade80';
    }
  }
  return {roles, specialColor};
}

export function parseYouTubeActions(actions) {
  if (!Array.isArray(actions)) return [];
  const out = [];
  for (const action of actions) {
    const item = action?.addChatItemAction?.item;
    const renderer = item?.liveChatTextMessageRenderer ?? item?.liveChatPaidMessageRenderer;
    if (!renderer) continue;
    const id = String(renderer.id || '');
    const rawAuthor = String(renderer.authorName?.simpleText || '').trim();
    if (!rawAuthor) continue;
    const author = rawAuthor.replace(/^@/, '');
    const runs = renderer.message?.runs;
    if (!Array.isArray(runs) || !runs.length) continue;

    const segments = [];
    for (const run of runs) {
      if (typeof run?.text === 'string' && run.text.length) {
        segments.push({type: 'text', value: run.text});
        continue;
      }
      const emoji = run?.emoji;
      if (!emoji) continue;
      const thumbs = emoji.image?.thumbnails;
      const imgUrl = Array.isArray(thumbs) ? thumbs.at(-1)?.url : null;
      const shortcut = emoji.shortcuts?.[0] || emoji.emojiId || '';
      if (typeof imgUrl === 'string' && imgUrl.startsWith('https://')) {
        segments.push({type: 'emote', name: shortcut || 'emoji', url: imgUrl});
      } else if (shortcut) {
        segments.push({type: 'text', value: shortcut});
      }
    }
    if (!segments.length) continue;

    const {roles, specialColor} = parseYouTubeBadges(renderer.authorBadges);
    out.push({
      id,
      author,
      color: specialColor || authorColorFor(author),
      roles,
      segments,
    });
  }
  return out;
}

export async function startYouTubeChat(videoId) {
  const safeId = typeof videoId === 'string' && /^[\w-]{11}$/.test(videoId) ? videoId : null;
  if (!safeId) return {ok: false, reason: 'invalid_video'};
  try {
    const response = await fetch('https://www.youtube.com/live_chat?is_popout=1&v=' + safeId, {
      signal: AbortSignal.timeout(10_000),
      headers: {'User-Agent': DESKTOP_UA, 'Accept-Language': 'en-US,en;q=0.9'},
    });
    if (!response.ok) return {ok: false, reason: 'http_' + response.status};
    const html = await response.text();
    const apiKey = /"INNERTUBE_API_KEY":"([^"]+)"/.exec(html)?.[1] ?? null;
    const clientVersion = /"INNERTUBE_CLIENT_VERSION":"([^"]+)"/.exec(html)?.[1] ?? '2.20261201.00.00';
    const initStr = extractYtInitialData(html);
    let messages = [];
    let next = null;
    if (initStr) {
      try {
        const root = JSON.parse(initStr);
        const cont = root?.continuationContents?.liveChatContinuation;
        if (cont) {
          messages = parseYouTubeActions(cont.actions);
          next = extractContinuation(cont.continuations);
        }
      } catch {}
    }
    if (!next) {
      const token = /"(?:invalidationContinuationData|timedContinuationData)":\{[^}]*"continuation":"([^"]+)"/.exec(html)?.[1]
        ?? /"continuation":"([^"]{20,})"/.exec(html)?.[1];
      if (token) next = {continuation: token, timeoutMs: 2500};
    }
    if (!apiKey || !next?.continuation) return {ok: false, reason: 'unavailable'};
    return {
      ok: true,
      apiKey,
      clientVersion,
      continuation: next.continuation,
      timeoutMs: Math.max(1500, Math.min(6000, next.timeoutMs || 2500)),
      messages,
    };
  } catch {
    return {ok: false, reason: 'network'};
  }
}

export async function pollYouTubeChat({apiKey, clientVersion, continuation} = {}) {
  if (typeof apiKey !== 'string' || !/^[a-zA-Z0-9_-]{10,80}$/.test(apiKey)) return {ok: false};
  if (typeof continuation !== 'string' || continuation.length < 10 || continuation.length > 2048) return {ok: false};
  const ver = typeof clientVersion === 'string' && /^[\d.]{3,40}$/.test(clientVersion)
    ? clientVersion : '2.20261201.00.00';
  try {
    const response = await fetch('https://www.youtube.com/youtubei/v1/live_chat/get_live_chat?key=' + encodeURIComponent(apiKey), {
      method: 'POST',
      signal: AbortSignal.timeout(10_000),
      headers: {
        'Content-Type': 'application/json; charset=utf-8',
        'User-Agent': DESKTOP_UA,
        'Accept-Language': 'en-US,en;q=0.9',
      },
      body: JSON.stringify({
        context: {client: {clientName: 'WEB', clientVersion: ver}},
        continuation,
      }),
    });
    if (!response.ok) return {ok: false};
    const root = await response.json();
    const cont = root?.continuationContents?.liveChatContinuation;
    if (!cont) return {ok: false};
    const messages = parseYouTubeActions(cont.actions);
    const next = extractContinuation(cont.continuations);
    return {
      ok: true,
      messages,
      continuation: next?.continuation ?? continuation,
      timeoutMs: Math.max(1500, Math.min(6000, next?.timeoutMs || 2500)),
    };
  } catch {
    return {ok: false};
  }
}

export async function kickChatInfo(channel) {
  const clean = typeof channel === 'string' ? channel.trim().toLowerCase() : '';
  if (!/^[a-z0-9_-]{1,40}$/.test(clean)) return {ok: false};
  try {
    const response = await fetch('https://kick.com/api/v2/channels/' + encodeURIComponent(clean), {
      signal: AbortSignal.timeout(5000),
      headers: {'Accept': 'application/json', 'User-Agent': DESKTOP_UA},
    });
    if (!response.ok) return {ok: false};
    const data = await response.json();
    const chatroomId = data?.chatroom?.id;
    if (!Number.isSafeInteger(chatroomId) || chatroomId <= 0) return {ok: false};
    return {ok: true, chatroomId};
  } catch {
    return {ok: false};
  }
}
