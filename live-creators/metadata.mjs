import { parseSource, sourceUrl } from './model.mjs';

const seen = new Map();
const lifetime = 90_000;
const hosts = {
  twitch: ['static-cdn.jtvnw.net', 'static-cdn.jtvnw.net.'],
  kick: ['files.kick.com', 'static.kick.com', 'images.kick.com', 'web.kick.com', 'kick.com'],
  youtube: [
    'yt3.googleusercontent.com', 'yt3.ggpht.com', 'yt4.ggpht.com', 'lh3.googleusercontent.com',
    'i.ytimg.com', 'i1.ytimg.com', 'i2.ytimg.com', 'i3.ytimg.com', 'i4.ytimg.com',
    'i5.ytimg.com', 'i6.ytimg.com', 'i7.ytimg.com', 'i8.ytimg.com', 'i9.ytimg.com',
  ],
};

function isYouTubeAvatarHost(value) {
  try {
    const url = new URL(value);
    return url.protocol === 'https:' && ['yt3.googleusercontent.com', 'yt3.ggpht.com', 'yt4.ggpht.com', 'lh3.googleusercontent.com'].includes(url.hostname);
  } catch {
    return false;
  }
}

export function trustedImage(value, platform) {
  try {
    const url = new URL(value);
    return url.protocol === 'https:' && hosts[platform].includes(url.hostname) ? url.href : null;
  } catch {
    return null;
  }
}

function decode(value) {
  const entities = {amp:'&', lt:'<', gt:'>', quot:'"', apos:"'", '#39':"'", '#x27':"'"};
  return (value ?? '').replace(/&(amp|lt|gt|quot|apos|#39|#x27);/g, (_, code) => entities[code]);
}

function meta(html, property) {
  for (const match of html.matchAll(/<meta\s[^>]+>/gi)) {
    const attributes = Object.fromEntries([...match[0].matchAll(/([\w:-]+)=(["'])(.*?)\2/gs)].map(item => [item[1], decode(item[3])]));
    if ((attributes.property ?? attributes.name ?? attributes.itemprop) === property) return attributes.content;
  }
  return undefined;
}

function objects(value) {
  if (Array.isArray(value)) return value.flatMap(objects);
  if (value && typeof value === 'object') return [value, ...Object.values(value).flatMap(objects)];
  return [];
}

function youtubeLiveViewers(html) {
  // This renderer is the public "watching now" label. Other counts on the page include VOD views.
  const renderer = /"videoViewCountRenderer":\{[^]{0,1000}?"viewCount":\{"runs":(\[[^\]]+\])\},"isLive":true/.exec(html);
  if (!renderer) return null;
  try {
    const label = JSON.parse(renderer[1]).map(run => run.text).join('');
    const count = /^([\d,]+) watching now$/i.exec(label.trim())?.[1];
    return count ? Number(count.replaceAll(',', '')) : null;
  } catch {
    return null;
  }
}

export function parseMetadata(html, platform) {
  const schema = [...html.matchAll(/<script\b[^>]*type=["']application\/ld\+json["'][^>]*>([\s\S]*?)<\/script>/gi)].flatMap(match => {
    try { return objects(JSON.parse(match[1])); } catch { return []; }
  });
  const profile = schema.find(item => item['@type'] === 'ProfilePage');
  const person = profile?.mainEntity;
  const broadcast = schema.find(item => item['@type'] === 'BroadcastEvent');
  const liveMeta = meta(html, 'isLiveBroadcast');
  const liveEnded = platform === 'youtube' && meta(html, 'endDate');
  const liveNow = platform === 'youtube' && /"liveBroadcastDetails":\s*\{\s*"isLiveNow":(true|false)/.exec(html);
  const live = liveNow ? liveNow[1] === 'true' : liveEnded ? false : broadcast?.isLiveBroadcast === true || liveMeta?.toLowerCase() === 'true'
    ? true : profile || liveMeta?.toLowerCase() === 'false' ? false : null;
  const video = schema.find(item => item['@type'] === 'VideoObject'
    && [].concat(item.publication ?? []).some(item => item.isLiveBroadcast));
  const title = meta(html, 'og:title');
  const name = person?.name ?? title?.replace(/\s+(?:- (?:Live on )?Twitch|Live Stream - Watch Live on KICK|- YouTube)$/i, '');
  const image = typeof person?.image === 'object' ? person.image?.url : person?.image;
  const ogImage = meta(html, 'og:image');
  const avatar = trustedImage(image, platform)
    ?? (platform !== 'youtube' || profile || isYouTubeAvatarHost(ogImage) ? trustedImage(ogImage, platform) : null);
  const thumbnail = trustedImage([].concat(video?.thumbnailUrl ?? []).at(-1) ?? (platform === 'youtube' && live ? meta(html, 'og:image') : null), platform);
  let streamTitle = null;
  if (live && platform === 'twitch') streamTitle = meta(html, 'og:description')?.split(' | Streaming ')[0];
  if (platform === 'youtube') streamTitle = title;
  if (live && platform === 'kick' && video?.name && !/Live Stream - Watch/i.test(video.name)) streamTitle = video.name;
  const category = live && platform === 'twitch' ? meta(html, 'og:description')?.split(' | Streaming ')[1]?.replace(/\.$/, '') : null;
  const startedAt = live ? (broadcast?.startDate ?? meta(html, 'startDate')) : null;
  let viewers = null;
  if (live && platform === 'kick') {
    const watchCount = [].concat(video?.interactionStatistic ?? []).find(item => item.interactionType?.['@type'] === 'WatchAction');
    const count = watchCount?.userInteractionCount;
    if (Number.isSafeInteger(count) && count >= 0) viewers = count;
  }
  if (live && platform === 'youtube') viewers = youtubeLiveViewers(html);
  const profileName = person?.['@type'] === 'Person' && typeof person.name === 'string' ? person.name : null;
  const linkedProfiles = profileName && Array.isArray(person.sameAs) ? person.sameAs.filter(value => typeof value === 'string') : [];
  return {name, avatar, live, thumbnail, category, title: streamTitle, startedAt, viewers, profileName, linkedProfiles};
}

// Restrict discovery to the channel's own Streams grid. A title containing
// "LIVE" is common on replays and scheduled broadcasts.
export function youtubeStreams(html) {
  const match = /var ytInitialData\s*=\s*(\{.*?\});\s*<\/script>/s.exec(html);
  if (!match) return [];
  let data;
  try { data = JSON.parse(match[1]); } catch { return []; }
  const tabs = data.contents?.twoColumnBrowseResultsRenderer?.tabs ?? [];
  const grid = tabs.find(tab=>tab.tabRenderer?.selected)?.tabRenderer.content?.richGridRenderer;
  const streams = new Map();
  for (const item of grid?.contents ?? []) {
    const content = item.richItemRenderer?.content;
    const card = content?.lockupViewModel;
    const legacy = content?.videoRenderer;
    const image = card?.contentImage?.thumbnailViewModel;
    const live = image?.overlays?.some(o=>o.thumbnailBottomOverlayViewModel?.badges?.some(
      b=>b.thumbnailBadgeViewModel?.badgeStyle === 'THUMBNAIL_OVERLAY_BADGE_STYLE_LIVE'))
      || legacy?.thumbnailOverlays?.some(o=>o.thumbnailOverlayTimeStatusRenderer?.style === 'LIVE');
    const video = card?.contentId ?? legacy?.videoId;
    const title = card?.metadata?.lockupMetadataViewModel?.title?.content ?? legacy?.title?.runs?.map(r=>r.text).join('');
    if (!live || !/^[\w-]{11}$/.test(video ?? '') || !title) continue;
    const thumbnail = trustedImage((image?.image?.sources ?? legacy?.thumbnail?.thumbnails)?.at(-1)?.url,'youtube')
      ?? `https://i.ytimg.com/vi/${video}/hqdefault_live.jpg`;
    streams.set(video,{video,title,thumbnail,live:true});
  }
  return [...streams.values()];
}

function hasCompleteYtInitialData(html) {
  const start = html.indexOf('var ytInitialData');
  return start !== -1 && html.indexOf('</script>', start) > start;
}

const channelPages = new Map();
async function youtubeChannel(source, force = false) {
  const url = sourceUrl({...source, video:undefined}).replace(/\/live$/, '/streams');
  const old = channelPages.get(url);
  if (!force && old && old.expires > Date.now()) return old.promise;
  const promise = (async()=>{
    for (let attempt = 0; attempt < 2; attempt++) {
      try {
        const response = await fetch(url,{signal:AbortSignal.timeout(8500),headers:{'Accept-Language':'en-US,en;q=0.9'}});
        if (!response.ok || new URL(response.url).hostname !== 'www.youtube.com') {
          if (attempt === 0) { await new Promise(r => setTimeout(r, 250)); continue; }
          return {};
        }
        const html = await readMetadataPage(response,'youtube',3_500_000,true);
        const {name,avatar} = parseMetadata(html,'youtube');
        const complete = hasCompleteYtInitialData(html);
        const streams = complete ? youtubeStreams(html) : [];
        if (name || avatar || streams.length || complete) {
          return {name,avatar,streams,complete};
        }
      } catch {
        // Retry once on transient network / timeout error.
      }
      if (attempt === 0) await new Promise(r => setTimeout(r, 250));
    }
    return {};
  })().then(res => {
    if (!res?.name && !res?.avatar && !res?.streams?.length && !res?.complete) {
      if (channelPages.get(url)?.promise === promise) channelPages.delete(url);
    }
    return res;
  });
  channelPages.set(url,{expires:Date.now()+lifetime,promise});
  if (channelPages.size > 300) channelPages.delete(channelPages.keys().next().value);
  return promise;
}

async function readMetadataPage(response, platform, limit = 1_600_000, stopAfterYtInitialData = false) {
  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let html = '';
  let checkAfter = 0;
  let ytStart = -1;
  try {
    while (html.length < limit) {
      const {done, value} = await reader.read();
      if (done) return html + decoder.decode();
      html += decoder.decode(value, {stream:true});
      if (html.length < checkAfter) continue;
      checkAfter = html.length + 64_000;
      if (platform === 'twitch' && html.includes('</head>')) break;
      if (platform === 'kick') {
        const marker = html.indexOf('#profile","url"');
        if (marker !== -1 && html.indexOf('</script>', marker) !== -1) break;
      }
      if (stopAfterYtInitialData && platform === 'youtube') {
        if (ytStart === -1) ytStart = html.indexOf('var ytInitialData');
        if (ytStart !== -1 && html.indexOf('</script>', ytStart) > ytStart) break;
      }
    }
    return html;
  } finally {
    await reader.cancel().catch(() => {});
  }
}

async function fetchKickApiMetadata(channel) {
  try {
    const response = await fetch('https://kick.com/api/v2/channels/' + encodeURIComponent(channel), {
      signal: AbortSignal.timeout(4500),
      headers: {
        'Accept': 'application/json',
        'Accept-Language': 'en-US,en;q=0.9',
        'User-Agent': 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36',
      },
    });
    if (!response.ok) return null;
    const raw = await response.json();
    if (!raw || typeof raw !== 'object') return null;
    const name = raw.user?.username ?? raw.slug ?? null;
    const avatar = trustedImage(raw.user?.profile_pic ?? raw.user?.profilepic ?? raw.profile_pic, 'kick');
    const livestream = raw.livestream && typeof raw.livestream === 'object' ? raw.livestream : null;
    const live = Boolean(livestream && livestream.is_live !== false);
    const title = live ? (livestream.session_title ?? null) : null;
    const viewers = live && Number.isSafeInteger(livestream.viewer_count) ? livestream.viewer_count : null;
    const rawThumb = livestream?.thumbnail;
    const thumbRaw = rawThumb && typeof rawThumb === 'object'
      ? (rawThumb.url ?? rawThumb.src ?? /(https:\/\/\S+?)\s+\d+w/.exec(rawThumb.srcset ?? '')?.[1])
      : rawThumb;
    // Kick's channel API often returns no thumbnail; its public thumbnail endpoint is keyed by channel id.
    const channelId = raw.id ?? livestream?.channel_id;
    const thumbnail = live
      ? (trustedImage(thumbRaw, 'kick')
        ?? (Number.isSafeInteger(channelId) ? trustedImage(`https://web.kick.com/api/v1/channels/${channelId}/thumbnail.jpeg?height=360&t=${Math.floor(Date.now()/60000)}`, 'kick') : null))
      : null;
    const category = live ? (livestream?.categories?.[0]?.name ?? null) : null;
    const startedAt = live ? (livestream?.created_at ?? livestream?.start_time ?? null) : null;
    return {name, avatar, live, thumbnail, category, title, startedAt, viewers, profileName: name, linkedProfiles: []};
  } catch {
    return null;
  }
}

const TWITCH_GQL_CLIENT_ID = 'kimne78kx3ncx6brgo4mv6wki5h1ko';

function twitchNodeToMetadata(node) {
  if (!node || typeof node !== 'object') return null;
  const stream = node.stream && typeof node.stream === 'object' ? node.stream : null;
  const live = Boolean(stream);
  const name = typeof node.displayName === 'string' && node.displayName ? node.displayName : node.login;
  return {
    name,
    avatar: trustedImage(node.profileImageURL, 'twitch'),
    live,
    thumbnail: live
      ? (trustedImage(stream.previewImageURL, 'twitch')
        ?? (node.login ? trustedImage(`https://static-cdn.jtvnw.net/previews-ttv/live_user_${node.login.toLowerCase()}-640x360.jpg`, 'twitch') : null))
      : null,
    category: live ? (stream.game?.displayName ?? null) : null,
    title: live ? (stream.title ?? null) : null,
    startedAt: live ? (stream.createdAt ?? null) : null,
    viewers: live && Number.isSafeInteger(stream.viewersCount) ? stream.viewersCount : null,
    profileName: name,
    linkedProfiles: [],
  };
}

/**
 * Fetches up to 35 Twitch channels in a single ~50ms public GQL request,
 * seeding the shared metadata cache so subsequent lookups resolve instantaneously.
 */
export async function prefetchTwitchBatch(sources, {force = false} = {}) {
  const pending = [];
  const seenLogins = new Set();
  for (const source of sources) {
    if (source?.platform !== 'twitch' || !source.channel) continue;
    const login = source.channel.toLowerCase();
    if (!/^[a-z0-9_]{1,40}$/.test(login) || seenLogins.has(login)) continue;
    const url = sourceUrl(source);
    const cached = seen.get(url);
    if (!force && cached && cached.expires > Date.now()) continue;
    seenLogins.add(login);
    pending.push({source, login, url});
  }
  if (!pending.length) return;
  for (let offset = 0; offset < pending.length; offset += 35) {
    const chunk = pending.slice(offset, offset + 35);
    const fields = chunk.map((item, idx) =>
      `u${idx}:user(login:"${item.login}"){id login displayName profileImageURL(width:150) stream{id title viewersCount createdAt previewImageURL(width:640,height:360) game{displayName}}}`
    ).join(' ');
    try {
      const response = await fetch('https://gql.twitch.tv/gql', {
        method: 'POST',
        signal: AbortSignal.timeout(5000),
        headers: {'Client-Id': TWITCH_GQL_CLIENT_ID, 'Content-Type': 'application/json'},
        body: JSON.stringify({query: `query{${fields}}`}),
      });
      if (!response.ok) continue;
      const json = await response.json();
      const data = json?.data;
      if (!data || typeof data !== 'object') continue;
      const expires = Date.now() + lifetime;
      chunk.forEach((item, idx) => {
        const meta = twitchNodeToMetadata(data['u' + idx]);
        if (meta) {
          seen.set(item.url, {expires, promise: Promise.resolve(meta)});
          if (seen.size > 900) seen.delete(seen.keys().next().value);
        }
      });
    } catch {
      // Fallback to individual metadataFor if GQL is unreachable.
    }
  }
}

export async function metadataFor(source, {force = false} = {}) {
  const url = sourceUrl(source);
  const old = seen.get(url);
  if (!force && old && old.expires > Date.now()) return old.promise;
  const channel = source.platform === 'youtube' && source.channel ? youtubeChannel(source, force) : null;
  const promise = (async () => {
    // Fast path for Twitch via public GQL (~50ms vs HTML + decapi).
    if (source.platform === 'twitch' && source.channel && /^[a-z0-9_]{1,40}$/i.test(source.channel)) {
      try {
        const login = source.channel.toLowerCase();
        const res = await fetch('https://gql.twitch.tv/gql', {
          method: 'POST',
          signal: AbortSignal.timeout(4500),
          headers: {'Client-Id': TWITCH_GQL_CLIENT_ID, 'Content-Type': 'application/json'},
          body: JSON.stringify({
            query: `query{user(login:"${login}"){id login displayName profileImageURL(width:150) stream{id title viewersCount createdAt previewImageURL(width:640,height:360) game{displayName}}}}`,
          }),
        });
        if (res.ok) {
          const json = await res.json();
          const fastTwitch = twitchNodeToMetadata(json?.data?.user);
          if (fastTwitch) return fastTwitch;
        }
      } catch {}
    }
    // Fast path for Kick via lightweight JSON API (~15 KB vs full SSR page).
    if (source.platform === 'kick' && source.channel) {
      const fastKick = await fetchKickApiMetadata(source.channel);
      if (fastKick && (fastKick.name || fastKick.avatar || typeof fastKick.live === 'boolean')) {
        return fastKick;
      }
    }
    for (let attempt = 0; attempt < 2; attempt++) {
      try {
        const response = await fetch(url, {
          signal: AbortSignal.timeout(9000), redirect:'follow', headers:{'Accept-Language':'en-US,en;q=0.9'},
        });
        if (!response.ok || new URL(response.url).hostname !== new URL(url).hostname) {
          if (attempt === 0) { await new Promise(r => setTimeout(r, 250)); continue; }
          return {};
        }
        const body = await readMetadataPage(response, source.platform);
        const data = parseMetadata(body, source.platform);
        if (source.platform === 'twitch' && data.live) {
          // Only the public channel name is sent to this viewer-count endpoint.
          try {
            const count = await fetch('https://decapi.me/twitch/viewercount/' + encodeURIComponent(source.channel), {
              signal: AbortSignal.timeout(3500), redirect:'error',
            });
            const value = count.ok ? (await count.text()).trim() : '';
            if (/^\d{1,9}$/.test(value)) data.viewers = Number(value);
          } catch {
            // Playback and title do not depend on a viewer count.
          }
        }
        if (source.platform === 'youtube' && source.video && data.live === null && data.title) data.live = false;
        if (source.platform === 'youtube' && data.live) {
          const id = new URL(response.url).searchParams.get('v')
            ?? /href="https:\/\/www\.youtube\.com\/watch\?v=([\w-]{11})"/.exec(body)?.[1];
          if (/^[\w-]{11}$/.test(id ?? '')) {
            data.video = id;
            if (!data.thumbnail) data.thumbnail = `https://i.ytimg.com/vi/${id}/hqdefault_live.jpg`;
          }
        }
        if (data.name || data.avatar || typeof data.live === 'boolean' || data.title) return data;
      } catch {
        // Retry once on transient network / timeout failure.
      }
      if (attempt === 0) await new Promise(r => setTimeout(r, 250));
    }
    return {};
  })().then(async data=>{
    if (!channel) return data;
    const {name,avatar,streams=[],complete} = await channel;
    if (name) data.name = name;
    if (avatar) data.avatar = avatar;
    if (streams.length) {
      data.streams = streams;
      const current = source.video ? streams.find(s=>s.video===source.video) : streams[0];
      if (current && (!data.video || !data.live)) Object.assign(data,current);
    }
    if (data.live === null && (name || complete) && !source.video) data.live = false;
    return data;
  }).then(data => {
    // Never cache an empty network failure for 90s; allow immediate retry on next refresh.
    if (!data?.name && !data?.avatar && typeof data?.live !== 'boolean' && !data?.streams?.length) {
      if (seen.get(url)?.promise === promise) seen.delete(url);
    }
    return data;
  });
  seen.set(url, {expires:Date.now() + lifetime, promise});
  if (seen.size > 900) seen.delete(seen.keys().next().value);
  return promise;
}

export async function findCreatorChannels(name) {
  if (typeof name !== 'string' || name.length > 80) return [];
  const words = name.normalize('NFKD').replace(/\p{M}/gu, '').trim().replace(/^@/, '').toLowerCase();
  if (!/^[a-z0-9][a-z0-9_ .-]+$/.test(words)) return [];
  const handles = [...new Set([words.replace(/[ .]+/g, ''), words.replace(/[ .]+/g, '_')])];
  const targetPlatforms = ['twitch', 'kick'];

  async function verify(source) {
    if (!source || source.channel.length > 40) return null;
    const profile = await metadataFor(source);
    if (!profile.profileName) return null;
    return {platform:source.platform, url:sourceUrl(source), name:profile.profileName, linkedProfiles:profile.linkedProfiles};
  }

  const direct = await Promise.all(targetPlatforms.map(async platform => {
    for (const handle of handles) {
      const result = await verify(parseSource(handle, platform));
      if (result) return result;
    }
    return null;
  }));
  const linked = direct.flatMap(match => match?.linkedProfiles ?? []).slice(0, 20).map(url => parseSource(url));
  const matches = await Promise.all(direct.map((match, index) => {
    if (match) return match;
    return verify(linked.find(source => source?.platform === targetPlatforms[index]));
  }));
  return matches.filter(Boolean).map(({platform, url, name}) => ({platform, url, name}));
}
