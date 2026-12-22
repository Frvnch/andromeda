import { randomUUID } from 'node:crypto';

const attempts = new Map();
const scope = 'user:read:follows';

async function twitch(url, options) {
  const response = await fetch(url, {...options, signal: AbortSignal.timeout(8000), redirect:'error'});
  return {ok:response.ok, status:response.status, data:await response.json()};
}

async function form(path, fields) {
  return twitch('https://id.twitch.tv/oauth2/' + path, {method:'POST', body:new URLSearchParams(fields)});
}

export async function startTwitchImport(clientId) {
  if (!/^[a-z0-9]{20,64}$/i.test(clientId ?? '')) return {error:'client'};
  for (const [key, attempt] of attempts) if (attempt.expires < Date.now()) attempts.delete(key);
  if (attempts.size >= 12) return {error:'limit'};
  const result = await form('device', {client_id:clientId, scopes:scope});
  if (!result.ok || !result.data.device_code) return {error:'provider'};
  const {device_code, user_code, verification_uri, interval, expires_in} = result.data;
  const uri = new URL(verification_uri);
  if (uri.protocol !== 'https:' || !['www.twitch.tv', 'twitch.tv'].includes(uri.hostname)) return {error:'provider'};
  const key = randomUUID();
  attempts.set(key, {clientId, device_code, interval:Math.max(5000, interval * 1000), next:Date.now(), expires:Date.now() + expires_in * 1000});
  return {key, code:user_code, url:uri.href};
}

export async function finishTwitchImport(key) {
  const attempt = attempts.get(key);
  if (!attempt || Date.now() >= attempt.expires) {
    attempts.delete(key);
    return {error:'expired'};
  }
  if (Date.now() < attempt.next) return {pending:true};
  attempt.next = Number.POSITIVE_INFINITY;
  try {
    const token = await form('token', {client_id:attempt.clientId, device_code:attempt.device_code, scopes:scope, grant_type:'urn:ietf:params:oauth:grant-type:device_code'});
    if (token.data.message === 'authorization_pending' || token.data.message === 'slow_down') {
      if (token.data.message === 'slow_down') attempt.interval += 5000;
      attempt.next = Date.now() + attempt.interval;
      return {pending:true};
    }
    attempts.delete(key);
    if (!token.ok || !token.data.access_token) return {error:'provider'};
    const headers = {Authorization:'Bearer ' + token.data.access_token, 'Client-Id':attempt.clientId};
    const user = await twitch('https://api.twitch.tv/helix/users', {headers});
    const userId = user.data.data?.[0]?.id;
    if (!user.ok || !userId) return {error:'provider'};
    const channels = [];
    let cursor;
    for (let page=0; page<30; page++) {
      const params = new URLSearchParams({user_id:userId, first:'100'});
      if (cursor) params.set('after', cursor);
      const follows = await twitch('https://api.twitch.tv/helix/channels/followed?' + params, {headers});
      if (!follows.ok || !Array.isArray(follows.data.data)) return {error:'provider'};
      channels.push(...follows.data.data.map(item => ({name:item.broadcaster_name, channel:item.broadcaster_login, channelId:item.broadcaster_id})));
      const next = follows.data.pagination?.cursor;
      if (!next || next === cursor) return {channels};
      cursor = next;
    }
    return {channels, partial:true};
  } catch {
    attempts.delete(key);
    return {error:'provider'};
  }
}
