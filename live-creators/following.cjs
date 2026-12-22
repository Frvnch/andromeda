const {BrowserWindow} = require('electron');

const feeds = {
  twitch:'https://www.twitch.tv/directory/following/live',
  kick:'https://kick.com/following',
  youtube:'https://www.youtube.com/feed/subscriptions',
};

// Runs in the signed-in provider view. Only links from the feed leave this page.
async function readFollowing(platform) {
  const found = new Map();
  const wait = ms => new Promise(resolve=>setTimeout(resolve,ms));
  let stable = 0;
  for (let pass=0;pass<36;pass++) {
    await wait(550);
    if (document.querySelector('[data-a-target="login-button"],button[aria-label="Log in"],ytd-masthead a[href*="ServiceLogin"]') ||
        [...document.querySelectorAll('header button,nav button')].some(b=>/^(Log in|Sign in|Connexion)$/i.test(b.innerText.trim()))) return {status:'signin'};
    const root = document.querySelector('main,[role=main],ytd-browse[page-subtype="subscriptions"]');
    if (!root) { if (pass >= 12) return {status:"error"}; continue; }
    const before = found.size;
    if (platform === 'youtube') {
      for (const card of root.querySelectorAll('ytd-rich-item-renderer,ytd-grid-video-renderer,ytd-video-renderer')) {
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
    if (stable >= (found.size ? 4 : 10)) break;
  }
  return {status:found.size?'ok':'empty',links:[...found]};
}

async function following(platform, prefs, model) {
  if (!Object.hasOwn(feeds,platform)) throw new Error('Invalid feed');
  const url = new URL(feeds[platform]);
  const view = new BrowserWindow({show:false,width:1350,height:900,webPreferences:{...prefs,backgroundThrottling:false,autoplayPolicy:'document-user-activation-required'}});
  const page = view.webContents;
  view.setBounds({x:0,y:0,width:1350,height:900});
  page.setAudioMuted(true);
  page.setWindowOpenHandler(()=>({action:'deny'}));
  const deadline = setTimeout(()=>{if(!page.isDestroyed())page.close()},35000);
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
