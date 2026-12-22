import { parseSource, sourceUrl } from './model.mjs';

const seen = new Map();
const lifetime = 90_000;
const hosts = {
  twitch: ['static-cdn.jtvnw.net', 'static-cdn.jtvnw.net.'],
  kick: ['files.kick.com', 'static.kick.com', 'images.kick.com', 'web.kick.com', 'kick.com'],
  youtube: ['yt3.googleusercontent.com', 'yt3.ggpht.com', 'i.ytimg.com'],
};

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
  const avatar = trustedImage(image, platform)
    ?? (platform !== 'youtube' || profile ? trustedImage(meta(html, 'og:image'), platform) : null);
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
    const thumbnail = trustedImage((image?.image?.sources ?? legacy?.thumbnail?.thumbnails)?.at(-1)?.url,'youtube');
    streams.set(video,{video,title,thumbnail,live:true});
  }
  return [...streams.values()];
}

const channelPages = new Map();
async function youtubeChannel(source) {
  const url = sourceUrl({...source, video:undefined}).replace(/\/live$/, '/streams');
  const old = channelPages.get(url);
  if (old && old.expires > Date.now()) return old.promise;
  const promise = (async()=>{
    const response = await fetch(url,{signal:AbortSignal.timeout(6000),headers:{'Accept-Language':'en-US'}});
    if (!response.ok || new URL(response.url).hostname !== 'www.youtube.com') return {};
    const html = await readMetadataPage(response,'youtube',4_000_000);
    const {name,avatar} = parseMetadata(html,'youtube');
    return {name,avatar,streams:youtubeStreams(html)};
  })().catch(()=>({}));
  channelPages.set(url,{expires:Date.now()+lifetime,promise});
  if (channelPages.size > 300) channelPages.delete(channelPages.keys().next().value);
  return promise;
}

async function readMetadataPage(response, platform, limit = 1_600_000) {
  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let html = '';
  let checkAfter = 0;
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
    }
    return html;
  } finally {
    await reader.cancel().catch(() => {});
  }
}

export async function metadataFor(source) {
  const url = sourceUrl(source);
  const old = seen.get(url);
  if (old && old.expires > Date.now()) return old.promise;
  const channel = source.platform === 'youtube' && source.channel ? youtubeChannel(source) : null;
  const promise = (async () => {
    try {
      const response = await fetch(url, {
        signal: AbortSignal.timeout(8000), redirect:'follow', headers:{'Accept-Language':'en-US,en;q=0.9'},
      });
      if (!response.ok || new URL(response.url).hostname !== new URL(url).hostname) return {};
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
        if (/^[\w-]{11}$/.test(id ?? '')) data.video = id;
      }
      return data;
    } catch {
      return {};
    }
  })().then(async data=>{
    if (!channel) return data;
    const {name,avatar,streams=[]} = await channel;
    if (name) data.name = name;
    if (avatar) data.avatar = avatar;
    if (streams.length) {
      data.streams = streams;
      const current = source.video ? streams.find(s=>s.video===source.video) : streams[0];
      if (current && (!data.video || !data.live)) Object.assign(data,current);
    }
    if (data.live === null && name && !source.video) data.live = false;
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
