const {BrowserWindow, session} = require('electron');

const TWITCH_GQL_CLIENT_ID = 'kimne78kx3ncx6brgo4mv6wki5h1ko';
const feeds = {
  twitch:'https://www.twitch.tv/directory/following/live',
  kick:'https://kick.com/following',
  youtube:'https://www.youtube.com/feed/subscriptions',
};

async function fastTwitchFollowing(prefs, model) {
  try {
    const ses = prefs?.partition ? session.fromPartition(prefs.partition) : session.defaultSession;
    const cookies = await ses.cookies.get({url: 'https://www.twitch.tv', name: 'auth-token'});
    const token = cookies?.[0]?.value?.trim();
    if (!token) return null;
    const res = await fetch('https://gql.twitch.tv/gql', {
      method: 'POST',
      signal: AbortSignal.timeout(5000),
      headers: {
        'Client-Id': TWITCH_GQL_CLIENT_ID,
        'Authorization': 'OAuth ' + token,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({
        query: 'query{currentUser{followedLiveUsers(first:60){edges{node{id login displayName profileImageURL(width:150) stream{title viewersCount createdAt previewImageURL(width:640,height:360) game{displayName}}}}}}}',
      }),
    });
    if (!res.ok) return null;
    const json = await res.json();
    const user = json?.data?.currentUser;
    if (!user) return {status: 'signin', channels: []};
    const edges = user.followedLiveUsers?.edges ?? [];
    const channels = [];
    const metadata = {};
    for (const edge of edges) {
      const node = edge?.node;
      const login = typeof node?.login === 'string' ? node.login.trim().toLowerCase() : '';
      if (!login || !node?.stream) continue;
      const source = model.parseSource(login, 'twitch');
      if (!source) continue;
      if (node.id && /^\d+$/.test(String(node.id))) source.channelId = String(node.id);
      channels.push(source);
      metadata[model.sourceUrl(source)] = {
        name: node.displayName || login,
        avatar: node.profileImageURL || null,
        live: true,
        thumbnail: node.stream.previewImageURL || `https://static-cdn.jtvnw.net/previews-ttv/live_user_${login}-640x360.jpg`,
        category: node.stream.game?.displayName || null,
        title: node.stream.title || null,
        startedAt: node.stream.createdAt || null,
        viewers: Number.isSafeInteger(node.stream.viewersCount) ? node.stream.viewersCount : null,
        profileName: node.displayName || login,
        linkedProfiles: [],
      };
    }
    return {status: channels.length ? 'ok' : 'empty', channels, metadata};
  } catch {
    return null;
  }
}

async function fastKickFollowing(prefs, model) {
  try {
    const ses = prefs?.partition ? session.fromPartition(prefs.partition) : session.defaultSession;
    const cookies = await ses.cookies.get({url: 'https://kick.com'});
    if (!cookies?.length) return null;
    const hasAuth = cookies.some(c => c.name === 'session_token' || c.name.startsWith('remember_web_'));
    if (!hasAuth) return {status: 'signin', channels: []};
    const cookieHeader = cookies.map(c => `${c.name}=${c.value}`).join('; ');
    const res = await fetch('https://kick.com/api/v2/channels/followed', {
      signal: AbortSignal.timeout(5000),
      headers: {'Cookie': cookieHeader, 'Accept': 'application/json'},
    });
    if (!res.ok) return null;
    const json = await res.json();
    const list = Array.isArray(json?.channels) ? json.channels : null;
    if (!list) return null;
    const channels = [];
    const metadata = {};
    for (const item of list) {
      if (!item?.is_live) continue;
      const slug = String(item.channel_slug || item.slug || '').trim().toLowerCase();
      if (!slug) continue;
      const source = model.parseSource(slug, 'kick');
      if (!source) continue;
      channels.push(source);
      const name = item.user_username || item.username || slug;
      const kickId = item.channel_id ?? item.id;
      const kickAvatar = [item.profile_picture, item.profile_pic, item.user?.profile_pic]
        .find(v => typeof v === 'string' && v.startsWith('https://')) || null;
      const rawThumb = item.thumbnail;
      const kickThumb = typeof rawThumb === 'string'
        ? rawThumb
        : (rawThumb?.url || rawThumb?.src || /(https:\/\/\S+?)\s+\d+w/.exec(rawThumb?.srcset ?? '')?.[1]
          || (Number.isSafeInteger(kickId) ? `https://web.kick.com/api/v1/channels/${kickId}/thumbnail.jpeg?height=360&t=${Math.floor(Date.now()/60000)}` : null));
      metadata[model.sourceUrl(source)] = {
        name,
        avatar: kickAvatar,
        live: true,
        thumbnail: kickThumb,
        category: item.category_name || null,
        title: item.session_title || null,
        startedAt: null,
        viewers: Number.isSafeInteger(item.viewer_count) ? item.viewer_count : null,
        profileName: name,
        linkedProfiles: [],
      };
    }
    return {status: channels.length ? 'ok' : 'empty', channels, metadata};
  } catch {
    return null;
  }
}

// Runs in the signed-in provider view. Only links from the feed leave this page.
async function readFollowing(platform) {
  const found = new Map();
  const wait = ms => new Promise(resolve=>setTimeout(resolve,ms));
  let stable = 0;
  for (let pass=0;pass<36;pass++) {
    await wait(320);
    if (document.querySelector('[data-a-target="login-button"],button[aria-label="Log in"],ytd-masthead a[href*="ServiceLogin"]') ||
        [...document.querySelectorAll('header button,nav button')].some(b=>/^(Log in|Sign in|Connexion)$/i.test(b.innerText.trim()))) return {status:'signin'};
    const root = document.querySelector('main,[role=main],ytd-browse[page-subtype="subscriptions"]');
    if (!root) { if (pass >= 14) return {status:"error"}; continue; }
    const before = found.size;
    if (platform === 'youtube') {
      for (const card of root.querySelectorAll('ytd-rich-item-renderer,ytd-grid-video-renderer,ytd-video-renderer,yt-lockup-view-model')) {
        const live = /^(LIVE|EN DIRECT)$/im.test(card.innerText) &&
          !/\b(streamed|premiered|diffusé|views|vues)\b/i.test(card.innerText.split('\n').slice(-2).join(' '));
        if (!live) continue;
        const video = card.querySelector('a[href*="/watch?v="],a[href*="/live/"]');
        const channel = card.querySelector('a[href^="/@"],a[href^="/channel/"]');
        if (video) {
          const id = new URL(video.href).searchParams.get('v');
          found.set(id ? video.origin+'/watch?v='+id : video.origin+video.pathname,channel?.href);
        }
      }
    } else {
      const offline = platform==='kick' && [...root.querySelectorAll('h2,h3')].find(n=>/^(Offline|Hors ligne)$/i.test(n.innerText.trim()));
      for (const a of root.querySelectorAll('a[href^="/"]')) {
        if (!/^\/[\w-]+\/?$/.test(a.pathname) || a.closest('nav,aside,header')) continue;
        if (offline && (offline.compareDocumentPosition(a) & Node.DOCUMENT_POSITION_FOLLOWING)) continue;
        if (platform==='twitch' && !a.closest('article,[data-a-target*="card"],[data-test-selector*="card"],[data-target*="card"]')) continue;
        found.set(a.origin+a.pathname,null);
      }
    }
    const scroller = root.querySelector('.simplebar-scroll-content,.simplebar-content-wrapper') || document.scrollingElement;
    if (platform !== 'youtube' || !root.querySelector('ytd-rich-item-renderer')) scroller.scrollTop = scroller.scrollHeight;
    stable = found.size===before ? stable+1 : 0;
    if (stable >= (found.size ? 2 : 8)) break;
  }
  return {status:found.size?'ok':'empty',links:[...found]};
}

async function following(platform, prefs, model) {
  if (!Object.hasOwn(feeds,platform)) throw new Error('Invalid feed');
  // Instant cookie-authenticated API fast paths (<300ms, zero hidden BrowserWindow).
  if (platform === 'twitch') {
    const fast = await fastTwitchFollowing(prefs, model);
    if (fast) return fast;
  } else if (platform === 'kick') {
    const fast = await fastKickFollowing(prefs, model);
    if (fast) return fast;
  }
  const url = new URL(feeds[platform]);
  const view = new BrowserWindow({show:false,width:1350,height:900,webPreferences:{...prefs,backgroundThrottling:false,autoplayPolicy:'document-user-activation-required'}});
  const page = view.webContents;
  view.setBounds({x:0,y:0,width:1350,height:900});
  page.setAudioMuted(true);
  page.setWindowOpenHandler(()=>({action:'deny'}));
  const deadline = setTimeout(()=>{if(!page.isDestroyed())page.close()},30000);
  try {
    await page.loadURL(url.href);
    const loaded = new URL(page.getURL());
    if (loaded.origin !== url.origin || !loaded.pathname.startsWith(url.pathname)) return {status:'signin'};
    const result = await page.executeJavaScript('('+readFollowing.toString()+')('+JSON.stringify(platform)+')');
    const channels = [];
    for (const [href,channelUrl] of result.links ?? []) {
      const source = model.parseSource(href);
      if (source?.platform !== platform) continue;
      if (platform === 'youtube') {
        const owner = channelUrl && model.parseSource(channelUrl);
        if (owner?.channel && owner.platform==='youtube') source.channel=owner.channel;
      }
      channels.push(source);
    }
    return {status:result.status, channels};
  } catch { return {status:'error'}; }
  finally {
    clearTimeout(deadline);
    if (!page.isDestroyed()) page.close();
  }
}
module.exports = {following};
