import { execFile } from 'node:child_process';
import { homedir } from 'node:os';
import { join } from 'node:path';
import { promisify } from 'node:util';
import { createServer } from 'node:http';
import { readFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import { parseSource } from './model.mjs';
import { findCreatorChannels, metadataFor, prefetchTwitchBatch } from './metadata.mjs';
import { startTwitchImport, finishTwitchImport } from './twitch-import.mjs';
import { startYouTubeChat, pollYouTubeChat, kickChatInfo } from './youtube-chat.mjs';

const openWindow = promisify(execFile);
const accountSites = new Map([
  ['twitch', 'https://www.twitch.tv/login'],
  ['kick', 'https://kick.com/'],
  ['youtube', 'https://www.youtube.com/signin'],
]);

const port = Number(process.env.LIVE_CREATORS_PORT || 40821);
const access = new Set(['localhost:' + port, '127.0.0.1:' + port, '[::1]:' + port]);
const files = new Map([
  ['/', ['index.html', 'text/html; charset=utf-8']],
  ['/player.html', ['player.html', 'text/html; charset=utf-8']],
  ...['player.mjs', 'app.mjs', 'library-sync.mjs', 'model.mjs', 'emotes.mjs', 'twitch-chat.mjs', 'chat-pacer.mjs', 'playback.mjs'].map(file => ['/' + file, [file, 'text/javascript; charset=utf-8']]),
  ['/style.css', ['style.css', 'text/css; charset=utf-8']],
  ...['icon', 'wordmark'].map(name => ['/assets/andromeda-' + name + '.svg', ['assets/andromeda-' + name + '.svg', 'image/svg+xml']]),
  ...['regular', 'semibold'].map(name => ['/assets/inter_' + name + '.ttf', ['assets/inter_' + name + '.ttf', 'font/ttf']]),
]);

const policy = [
  "default-src 'none'", "script-src 'self' https://player.twitch.tv https://www.youtube.com https://s.ytimg.com", "style-src 'self' 'unsafe-inline'", "font-src 'self'",
  "img-src 'self' data: https://cdn.betterttv.net https://cdn.7tv.app https://cdn.7tv.io https://static-cdn.jtvnw.net https://files.kick.com https://static.kick.com https://images.kick.com https://web.kick.com https://kick.com https://yt3.googleusercontent.com https://yt3.ggpht.com https://yt4.ggpht.com https://lh3.googleusercontent.com https://i.ytimg.com https://i1.ytimg.com https://i2.ytimg.com https://i3.ytimg.com https://i4.ytimg.com https://i5.ytimg.com https://i6.ytimg.com https://i7.ytimg.com https://i8.ytimg.com https://i9.ytimg.com https://www.youtube.com https://fonts.gstatic.com",
  "connect-src 'self' https://api.betterttv.net https://api.7tv.app https://7tv.io wss://irc-ws.chat.twitch.tv wss://ws-us2.pusher.com",
  'frame-src https://player.twitch.tv https://www.twitch.tv https://player.kick.com https://kick.com https://www.youtube.com',
  "base-uri 'none'", "frame-ancestors 'none'", "form-action 'none'",
].join('; ');

export function handler(req, res) {
  res.setHeader('Content-Security-Policy', policy);
  res.setHeader('X-Content-Type-Options', 'nosniff');
  // Fullscreen belongs to the viewing window, which also contains chat and the cinema bar.
  res.setHeader('Permissions-Policy', 'fullscreen=(self)');
  res.setHeader('Referrer-Policy', 'strict-origin-when-cross-origin');
  res.setHeader('Cache-Control', 'no-cache');
  if (!access.has(req.headers.host)) return res.writeHead(403).end();
  if (req.method === 'POST' && req.url.startsWith('/api/')) {
    return handleApi(req, res).catch(() => {
      if (!res.writableEnded) res.writeHead(502).end();
    });
  }
  if (!['GET', 'HEAD'].includes(req.method)) return res.writeHead(405).end();
  if (req.url === '/health') return res.writeHead(200).end('andromeda-live-creators');
  const file = files.get(new URL(req.url, 'http://localhost').pathname);
  if (!file) return res.writeHead(404).end();
  readFile(new URL(file[0], import.meta.url)).then(data => {
    res.writeHead(200, { 'Content-Type': file[1] });
    res.end(req.method === 'HEAD' ? undefined : data);
  }).catch(() => res.writeHead(500).end());
}

async function handleApi(req, res) {
  if (req.headers.origin !== 'http://' + req.headers.host || !req.headers['content-type']?.startsWith('application/json')) {
    return res.writeHead(403).end();
  }
  let body = '';
  for await (const chunk of req) {
    body += chunk;
    if (body.length > 64_000) return res.writeHead(413).end();
  }
  let input;
  try { input = JSON.parse(body); } catch { return res.writeHead(400).end(); }
  let result;
  if (req.url === '/api/profiles' && Array.isArray(input)) {
    const capped = input.slice(0, 90);
    const parsedItems = capped.map(item => {
      const source = parseSource(typeof item?.url === 'string' ? item.url : '');
      if (source && source.platform === 'youtube' && source.video && typeof item.channelUrl === 'string') {
        source.channel = parseSource(item.channelUrl)?.channel;
      }
      return {source, force: Boolean(item?.force)};
    });
    // Resolve all Twitch channels in one ~50ms batch GQL request before individual fetches.
    const anyForce = parsedItems.some(item => item.force);
    await prefetchTwitchBatch(parsedItems.map(item => item.source).filter(Boolean), {force: anyForce});
    result = [];
    for (let index=0; index<parsedItems.length; index+=12) {
      const batch = parsedItems.slice(index,index+12);
      result.push(...await Promise.all(batch.map(async ({source, force}) => {
        if (!source) return {};
        return metadataFor(source, {force});
      })));
    }
  } else if (req.url === '/api/youtube-chat/start') {
    result = await startYouTubeChat(input?.videoId);
  } else if (req.url === '/api/youtube-chat/poll') {
    result = await pollYouTubeChat(input);
  } else if (req.url === '/api/kick-chat/info') {
    result = await kickChatInfo(input?.channel);
  } else if (req.url === '/api/account-window') {
    const site = accountSites.get(input?.platform);
    if (!site) return res.writeHead(400).end();
    const profile = join(homedir(), 'Library/Application Support/Andromeda Live Creators/Chrome');
    await openWindow('/usr/bin/open', ['-na', '/Applications/Google Chrome.app', '--args',
      '--user-data-dir=' + profile, '--disable-sync', '--no-first-run', '--no-default-browser-check', '--new-window', site]);
    result = {opened:true};
  } else if (req.url === '/api/find-creator') {
    result = await findCreatorChannels(input?.name);
  } else if (req.url === '/api/twitch/start') {
    result = await startTwitchImport(input?.clientId);
  } else if (req.url === '/api/twitch/finish') {
    result = await finishTwitchImport(input?.key);
  } else {
    return res.writeHead(404).end();
  }
  res.writeHead(200, {'Content-Type':'application/json; charset=utf-8', 'Cache-Control':'no-store'}).end(JSON.stringify(result));
}

if (process.argv[1] && fileURLToPath(import.meta.url) === process.argv[1]) {
  createServer(handler).listen(port, '127.0.0.1', () => {
    console.log('Andromeda Live Creators · http://localhost:' + port);
  });
}
