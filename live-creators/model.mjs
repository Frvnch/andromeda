export const platforms = ['twitch', 'kick', 'youtube'];
export const names = { twitch: 'Twitch', kick: 'Kick', youtube: 'YouTube' };

const reserved = new Set(['directory', 'downloads', 'login', 'p', 'settings', 'subscriptions', 'turbo', 'videos']);
const videoId = /^[\w-]{11}$/;

export function parseSource(input, expected) {
  const entered = input.trim();
  if (!entered) return null;

  if (expected === 'twitch' || expected === 'kick') {
    const handle = entered.replace(/^@/, '').toLowerCase();
    if (/^[a-z0-9_][a-z0-9_-]{0,49}$/.test(handle) && !reserved.has(handle)) {
      return {platform: expected, channel: handle};
    }
  }
  if (expected === 'youtube' && /^@[\p{L}\p{N}_.-]{1,100}$/u.test(entered)) {
    return {platform: 'youtube', channel: entered};
  }

  let url;
  try {
    url = new URL(entered.includes('://') ? entered : 'https://' + entered);
  } catch {
    return null;
  }
  if (!['https:', 'http:'].includes(url.protocol) || url.port || url.username || url.password) return null;
  const host = url.hostname.replace(/^(www\.|m\.)/, '');
  let segments;
  try {
    segments = url.pathname.split('/').filter(Boolean).map(decodeURIComponent);
  } catch {
    return null;
  }
  const [first, second, third] = segments;
  if (host === 'twitch.tv' || host === 'kick.com') {
    if (!/^[a-z0-9_][a-z0-9_-]{0,49}$/i.test(first ?? '') || reserved.has(first.toLowerCase())) return null;
    return { platform: host === 'twitch.tv' ? 'twitch' : 'kick', channel: first.toLowerCase() };
  }
  if (host !== 'youtube.com' && host !== 'youtu.be') return null;

  const id = host === 'youtu.be' ? first
    : first === 'watch' ? url.searchParams.get('v')
    : ['live', 'embed', 'shorts'].includes(first) ? second : null;
  if (videoId.test(id ?? '')) return { platform: 'youtube', video: id };
  if (host !== 'youtube.com') return null;
  if (/^UC[\w-]{22}$/.test(second ?? '') && first === 'channel') {
    return { platform: 'youtube', channel: 'channel/' + second };
  }
  if (/^@[\p{L}\p{N}_.-]{1,100}$/u.test(first ?? '')) return { platform: 'youtube', channel: first };
  if (['c', 'user'].includes(first) && /^[\w.-]{1,100}$/.test(second ?? '') && (!third || third === 'live')) {
    return { platform: 'youtube', channel: first + '/' + second };
  }
  return null;
}

export function sourceUrl(source) {
  if (!source) return null;
  if (source.platform === 'twitch') return 'https://www.twitch.tv/' + source.channel;
  if (source.platform === 'kick') return 'https://kick.com/' + source.channel;
  if (source.video) return 'https://www.youtube.com/watch?v=' + source.video;
  return 'https://www.youtube.com/' + source.channel.split('/').map(segment => encodeURIComponent(segment).replace(/^%40/, '@')).join('/') + '/live';
}

export function availablePlatforms(creator) {
  return platforms.filter(platform => creator.sources[platform]);
}

export function defaultChat(creator, watching) {
  return creator.sources.twitch ? 'twitch' : watching;
}

export function embedUrl(source, host, chat = false) {
  if (!source) return null;
  const params = new URLSearchParams({ parent: host });
  if (source.platform === 'twitch') {
    if (chat) {
      params.set('darkpopout', '');
      return 'https://www.twitch.tv/embed/' + source.channel + '/chat?' + params;
    }
    params.set('channel', source.channel);
    params.set('autoplay', 'true');
    params.set('muted', 'true');
    return 'https://player.twitch.tv/?' + params;
  }
  if (source.platform === 'kick') {
    return chat ? 'https://kick.com/popout/' + source.channel + '/chat'
      : 'https://player.kick.com/' + source.channel + '?autoplay=true&muted=true&allowfullscreen=false';
  }
  if (!source.video) return null;
  if (chat) return 'https://www.youtube.com/live_chat?' + new URLSearchParams({v: source.video, embed_domain: host, dark_theme: '1'});
  return 'https://www.youtube.com/embed/' + source.video + '?playsinline=1&controls=1&fs=0&enablejsapi=1&origin=' + encodeURIComponent(globalThis.location?.origin ?? 'http://' + host);
}
