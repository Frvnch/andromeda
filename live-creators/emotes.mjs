const betterTtvImage = id => 'https://cdn.betterttv.net/emote/' + encodeURIComponent(id) + '/2x.webp';

function fromBetterTtv(items) {
  return (items ?? []).filter(item => item.code && item.id).map(item => ({
    name: item.code, url: betterTtvImage(item.id), provider: 'BetterTTV',
  }));
}

function fromSevenTv(items) {
  return (items ?? []).flatMap(item => {
    const host = item.data?.host;
    const file = host?.files?.find(file => file.name === '2x.webp')
      ?? host?.files?.find(file => file.name === '1x.webp');
    let url;
    try {
      url = new URL(host.url.replace(/^\/\//, 'https://') + '/' + file.name);
    } catch {
      return [];
    }
    if (!['cdn.7tv.app', 'cdn.7tv.io'].includes(url.hostname) || url.protocol !== 'https:' || !item.name) return [];
    return [{name: item.name, url: url.href, provider: '7TV'}];
  });
}

async function json(url) {
  const response = await fetch(url, {signal: AbortSignal.timeout(6500), credentials: 'omit'});
  if (response.status === 404) return null;
  if (!response.ok) throw new Error('Emote service unavailable');
  return response.json();
}

const cache = new Map();

export async function loadEmotes(sources) {
  const ids = {
    twitch: sources.twitch?.channelId,
    kick: sources.kick?.channelId,
    youtube: sources.youtube?.channelId ?? sources.youtube?.channel?.split('/').find(part => /^UC[\w-]{22}$/.test(part)),
  };
  const key = JSON.stringify(ids);
  if (cache.has(key)) return cache.get(key);
  const requests = [
    json('https://api.betterttv.net/3/cached/emotes/global').then(fromBetterTtv),
    json('https://api.7tv.app/v3/emote-sets/global').then(data => fromSevenTv(data?.emotes)),
  ];
  for (const provider of ['twitch', 'youtube']) {
    if (!ids[provider]) continue;
    requests.push(json('https://api.betterttv.net/3/cached/users/' + provider + '/' + encodeURIComponent(ids[provider]))
      .then(data => fromBetterTtv([...(data?.channelEmotes ?? []), ...(data?.sharedEmotes ?? [])])));
  }
  for (const provider of ['twitch', 'kick']) {
    if (!ids[provider]) continue;
    requests.push(json('https://api.7tv.app/v3/users/' + provider + '/' + encodeURIComponent(ids[provider]))
      .then(data => fromSevenTv(data?.emote_set?.emotes)));
  }
  const settled = await Promise.allSettled(requests);
  const items = settled.flatMap(result => result.status === 'fulfilled' ? result.value : []);
  const unique = [...new Map(items.map(item => [item.provider + ':' + item.name, item])).values()];
  if (settled.every(result => result.status === 'fulfilled')) cache.set(key, unique);
  return unique;
}
