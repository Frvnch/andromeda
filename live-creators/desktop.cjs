const { app, BrowserWindow, WebContentsView, ipcMain, session, dialog } = require('electron');
const { createServer } = require('node:http');
const path = require('node:path');
const fs = require('node:fs/promises');
const { execFile } = require('node:child_process');
const { randomUUID } = require('node:crypto');

const surface = require('./surface.cjs');
const {managed} = surface;
app.setName('Andromeda Live Creators');
const root = process.platform === 'win32' ? process.env.LOCALAPPDATA : app.getPath('appData');
const liveRoot = path.join(root,'Andromeda Live Creators');
const override = app.commandLine.getSwitchValue('user-data-dir');
const profile = process.env.ANDROMEDA_LIVE_PROFILE;
const localPath = managed && profile
  ? require('./profile.cjs').profileDirectory(override || liveRoot, profile, process.env.ANDROMEDA_LIVE_LEGACY === 'true')
  : override || path.join(liveRoot, 'Desktop');
app.setPath('userData',localPath);
app.setPath('sessionData',localPath);
const port = Number(process.env.LIVE_CREATORS_DESKTOP_PORT || 40821);
process.env.LIVE_CREATORS_PORT = String(port);
const origin = 'http://localhost:' + port;
const partition = 'persist:creator-accounts';
const accountPages = new Map([
  ['kick', 'https://kick.com/'], ['twitch', 'https://www.twitch.tv/login'],
  ['youtube', 'https://www.youtube.com/signin'],
]);
const providerPrefs = {partition, sandbox:true, contextIsolation:true, nodeIntegration:false};
let host, pane, server, model, kickPlayer;
let bounds = null, toolbar = null, blockMouse = true;

const live = require('./native-live.cjs');
let liveId = 0;
function startNative(view, master) {
  if (pane !== view || view.nativeLive || view.webOnly) return;
  const state = view.nativeLive = {
    id:++liveId, paused:false, muted:outputMuted, volume:100, choices:[], selected:'auto', master
  };
  clearInterval(frameTimer);
  view.webContents.setAudioMuted(true);
  view.webContents.stopPainting();
  // Unload the embed and its decoder once the provider has supplied the URL.
  void view.webContents.loadURL('about:blank').catch(()=>{});
  surface.clear();
  applyBounds();
  surface.nativeLive(state.id,state,master);
  fetch(master,{signal:AbortSignal.timeout(6500)}).then(async response=>{
    if (response.ok) state.choices = live.variants(await response.text(),master);
  }).catch(()=>{});
}
function fallback(id) {
  if (!pane?.nativeLive || pane.nativeLive.id!==id) return;
  const view=pane;
  view.webOnly=true;
  view.nativeLive=null;
  surface.nativeLive(0);
  view.webContents.setAudioMuted(outputMuted);
  view.webContents.startPainting();
  applyBounds();
  void view.webContents.loadURL(view.watchUrl).catch(()=>{});
}

function applyBounds() {
  if (!pane) return;
  if (pane.nativeLive) {
    surface.viewport(bounds);
    surface.overlay(toolbar,blockMouse);
    return;
  }
  if (managed) {
    surface.clear();
    if (bounds) {
      pane.setContentSize(Math.round(bounds.width),Math.round(bounds.height));
      surface.overlay(toolbar,blockMouse);
      pane.webContents.invalidate();
    }
    return;
  }
  pane.setVisible(Boolean(bounds));
  if (bounds) pane.setBounds(bounds);
}

function closePlayer() {
  clearInterval(frameTimer);
  if (!pane) return;
  if (pane.nativeLive) surface.nativeLive(0);
  if (managed) surface.clear();
  else host.contentView.removeChildView(pane);
  pane.webContents.close();
  pane = null;
}

function secureProvider(contents) {
  contents.setWindowOpenHandler(({url}) => {
    if (!url.startsWith('https://')) return {action:'deny'};
    return {action:'allow', overrideBrowserWindowOptions:{webPreferences:providerPrefs}};
  });
  contents.on('did-create-window', window => secureProvider(window.webContents));
  contents.on('will-navigate', (event, url) => {
    if (!url.startsWith('https://')) event.preventDefault();
  });
}

function handle(name, action) {
  ipcMain.handle(name, (event, value) => {
    if (event.sender !== host?.webContents || !event.senderFrame ||
        event.senderFrame !== event.sender.mainFrame || new URL(event.senderFrame.url).origin !== origin) {
      throw new Error('Unknown window');
    }
    return action(value);
  });
}

const {following} = require('./following.cjs');
let preferences = null;
handle('header', value => { if (managed) surface.header(value); });
handle('preferences', () => preferences);
handle('saveLibrary', value => {
  if (managed && preferences && value.updatedAtMs > (preferences.liveLibrary?.updatedAtMs ?? 0)) {
    surface.library(value);
    preferences.liveLibrary=value;
  }
});

function waitForParent() {
  return surface.waitForParent(next=>{
    preferences=next;
    if (host && !host.isDestroyed()) host.webContents.send('preferences',preferences);
  });
}

handle('following', platform => following(platform,providerPrefs,model));
handle('account', platform => {
  const url = accountPages.get(platform);
  if (!url) throw new Error('Unknown provider');
  const win = new BrowserWindow({parent:managed ? undefined : host, width:1024, height:800, title:'Account', webPreferences:providerPrefs});
  secureProvider(win.webContents);
  return win.loadURL(url);
});
handle('bounds', rect => {
  const valid = box => box && ['x','y','width','height'].every(k =>
    Number.isInteger(box[k]) && box[k]>=0 && box[k]<32768) && box.width && box.height;
  const previous = bounds;
  bounds = valid(rect) ? {x:rect.x,y:rect.y,width:rect.width,height:rect.height} : null;
  toolbar = bounds && valid(rect.bar) ? rect.bar : null;
  blockMouse = rect?.blockMouse !== false;
  if (managed && pane && bounds && previous && Object.keys(bounds).every(k=>bounds[k]===previous[k])) {
    surface.overlay(toolbar,blockMouse);
  } else applyBounds();
});
handle('stop', closePlayer);
const playerOrigins = new Set(['https://kick.com']);
let fullscreenWanted = false;
// Scope mute to this LIVE helper session. A site can replace its video on
// stream changes, buffering or ads, so mute the whole player surface.
let outputMuted = false;
let frameTimer;

function videoFrame(view) {
  if (!view || view.webContents.isDestroyed()) return null;
  const main = view.webContents.mainFrame;
  if (view.provider === 'kick') return main.url.startsWith('https://kick.com/') ? main : null;
  const prefix = view.provider === 'youtube' ? 'https://www.youtube.com/embed/' : 'https://player.twitch.tv/';
  return main.frames.find(frame => frame.url.startsWith(prefix));
}

function fitPlayer(view) {
  if (view.nativeLive || view.provider !== 'kick') return;
  clearInterval(frameTimer);
  let attempts = 0;
  let pending = false;
  let stable = 0;
  frameTimer = setInterval(async () => {
    if (pending) return;
    if (!fullscreenWanted || pane !== view || view.webContents.isDestroyed() || ++attempts > 100) {
      clearInterval(frameTimer);
      return;
    }
    const contents = view.webContents;
    if (!bounds || !(managed ? fullscreenWanted : host.isFullScreen()) || !playerOrigins.has(new URL(contents.getURL()).origin)) return;
    pending = true;
    const ready = await contents.executeJavaScript(`(async () => {
      if (document.fullscreenElement) return true;
      const video = document.querySelector('video');
      if (!video || !video.getClientRects().length) return false;
      if (!video.videoWidth && !video.closest('#injected-channel-player')) return false;
      if (document.querySelector('[role="dialog"][aria-modal="true"]')?.getClientRects().length) return false;
      const player = video.closest('#injected-channel-player, .video-player');
      if (!player) return false;
      await player.requestFullscreen();
      return !!document.fullscreenElement;
    })()`, true).catch(()=>false);
    pending = false;
    stable = ready ? stable + 1 : 0;
    if (stable >= 6 && pane === view) clearInterval(frameTimer);
  }, 350);
}

handle('fullscreen', enabled => {
  fullscreenWanted = enabled === true;
  if (managed) surface.fullscreen(fullscreenWanted);
  else host.setFullScreen(fullscreenWanted);
  if (!pane) return;
  if (fullscreenWanted) fitPlayer(pane);
  else pane.webContents.executeJavaScript('if(document.fullscreenElement)document.exitFullscreen()').catch(()=>{});
});
handle('watch', async raw => {
  const source = typeof raw === 'string' && model.parseSource(raw);
  if (!source) throw new Error('Invalid channel');
  closePlayer();
  const view = managed ? new BrowserWindow({...surface.options,width:bounds?.width||960,height:bounds?.height||540,webPreferences:{...providerPrefs,...surface.options.webPreferences}})
    : new WebContentsView({webPreferences:providerPrefs});
  view.provider = source.platform;
  view.channel = source.channel;
  pane = view;
  view.webContents.setAudioMuted(outputMuted);
  secureProvider(view.webContents);
  if (managed) surface.paint(view,1);
  else host.contentView.addChildView(view);
  applyBounds();
  {
    const controlsHidden = () => (managed ? fullscreenWanted : host.isFullScreen()) && bounds && bounds.height >= (managed ? surface.logicalHeight() : host.getContentSize()[1])-2;
    view.webContents.on('before-input-event',(event,input)=>{
      if ((managed ? fullscreenWanted : host.isFullScreen()) && input.type==='keyDown' && input.key==='c' && !input.isAutoRepeat &&
          !input.control && !input.meta && !input.alt && bounds) {
        event.preventDefault();
        host.webContents.send('toggle-sidebar');
        return;
      }
      if (controlsHidden() && input.type==='keyDown' && input.key==='ArrowDown') {
        event.preventDefault();
        if (!managed) host.webContents.focus();
        host.webContents.send('reveal-controls',true);
      }
    });
    let previousPoint;
    view.webContents.on('before-mouse-event',(_event,mouse)=>{
      if (mouse.type !== 'mouseMove') return;
      const moved = previousPoint && (previousPoint.x !== mouse.x || previousPoint.y !== mouse.y);
      previousPoint = {x:mouse.x,y:mouse.y};
      if (moved && controlsHidden() && mouse.y>=bounds.height-90) host.webContents.send('reveal-controls',false);
    });
    view.webContents.on('dom-ready', () => {
      if (fullscreenWanted) fitPlayer(view);
      if (playerOrigins.has(new URL(view.webContents.getURL()).origin)) {
        view.webContents.executeJavaScript(kickPlayer).catch(()=>{});
      }
    });
    // Inject quality manager into Twitch & YouTube embed iframes as soon as they finish loading
    // so streams automatically default to their highest available quality.
    view.webContents.on('did-frame-finish-load', (_event, main, pid, rid) => {
      if (main || view !== pane || view.webContents.isDestroyed()) return;
      const frame = view.webContents.mainFrame.frames.find(f => f.processId === pid && f.routingId === rid);
      if (!frame) return;
      if (frame.url.startsWith('https://www.youtube.com/embed/') || frame.url.startsWith('https://player.twitch.tv/')) {
        frame.executeJavaScript(kickPlayer).catch(()=>{});
      }
    });
  }
  if (source.platform === 'youtube' && !source.video) {
    const {metadataFor} = await import('./metadata.mjs');
    const profile = await metadataFor(source);
    if (view !== pane) return;
    if (!profile?.video) throw new Error('No live video');
    source.video = profile.video;
  }
  const url = source.platform === 'kick' ? model.sourceUrl(source) + '#andromeda-watch'
    : origin + '/player.html?source=' + encodeURIComponent(model.sourceUrl(source));
  view.watchUrl = url;
  // Remember a first-frame screenshot so live cards without a provider thumbnail still show the stream.
  const watchedUrl = model.sourceUrl(source);
  (async () => {
    for (const wait of [3500, 5500, 10000]) {
      await new Promise(resolve => setTimeout(resolve, wait));
      if (pane !== view || view.webContents.isDestroyed() || view.nativeLive) return;
      try {
        const image = await view.webContents.capturePage();
        const size = image.getSize();
        if (size.width < 160 || size.height < 90) continue;
        const small = image.resize({width:480});
        const bitmap = small.toBitmap();
        let sum = 0, count = 0;
        for (let i = 0; i < bitmap.length; i += 4 * 97) { sum += bitmap[i] + bitmap[i+1] + bitmap[i+2]; count += 3; }
        if (count && sum / count < 10) continue; // still black / loading
        host.webContents.send('frame-thumb', {url:watchedUrl, data:'data:image/jpeg;base64,' + small.toJPEG(72).toString('base64')});
        return;
      } catch {}
    }
  })();
  return view.webContents.loadURL(url).catch(error => {
    if (pane === view && error.code !== 'ERR_ABORTED') throw error;
  });
});
const commands = new Map([
  ['toggle', 'if(v.paused) await v.play(); else v.pause()'],
  ['mute',''], ['unmute','v.muted=false'], ['up', 'v.volume=Math.min(1,v.volume+0.1)'],
  ['down','v.volume=Math.max(0,v.volume-0.1)'], ['state',''],
]);
handle('media', async name => {
  if (!pane || !commands.has(name)) return null;
  // Only fixed media controls run on the provider page. No provider data crosses the bridge.
  const view = pane;
  const changing = name === 'mute' || name === 'unmute';
  if (changing) {
    outputMuted = name === 'mute';
    view.webContents.setAudioMuted(outputMuted);
  }
  if (view.nativeLive) {
    const state=view.nativeLive;
    if (changing) view.webContents.setAudioMuted(true);
    state.muted=outputMuted;
    if (name==='toggle') state.paused=!state.paused;
    if (name==='up' || name==='down') state.volume=Math.min(100,Math.max(0,state.volume+(name==='up'?10:-10)));
    if (name!=='state') surface.nativeLive(state.id,state);
    return {paused:state.paused,muted:state.muted};
  }
  const frame = videoFrame(view);
  if (!frame) return changing ? {muted:outputMuted} : null;
  const result = await frame.executeJavaScript('(async()=>{const v=document.querySelector("video");if(!v)return null;' +
    commands.get(name) + ';return {paused:v.paused,muted:v.muted}})()', name !== 'state').catch(()=>null);
  if (view !== pane) return null;
  if (!result) return changing ? {muted:outputMuted} : null;
  return {paused:result.paused, muted:outputMuted || result.muted};
});
handle('quality', async choice => {
  if (pane?.nativeLive) {
    const state=pane.nativeLive;
    const index=state.choices.findIndex((_,i)=>String(i)===choice);
    if ((choice==='auto' || index>=0) && choice!==state.selected) {
      state.selected=choice;
      state.id=++liveId;
      surface.nativeLive(state.id,state,choice==='auto'?state.master:state.choices[index].url);
    }
    return [{label:'Auto',value:'auto',selected:state.selected==='auto'},
      ...state.choices.map(({label},i)=>({label,value:String(i),selected:state.selected===String(i)}))];
  }
  const contents = pane?.webContents;
  if (!contents) return false;
  const frame = videoFrame(pane);
  if (!frame) return [];
  if (choice != null && (typeof choice !== 'string' || choice.length > 80)) return [];
  try {
    if (pane.provider !== 'kick') await frame.executeJavaScript(kickPlayer);
    if (pane.provider !== 'youtube') {
      const point = await frame.executeJavaScript(`(()=>{
        const r=document.querySelector('video')?.getBoundingClientRect();
        return r && {x:Math.round(r.left+r.width/2),y:Math.round(r.top+r.height/2)};
      })()`);
      if (!point || contents.isDestroyed()) return [];
      contents.sendInputEvent({type:'mouseMove',...point});
      await new Promise(resolve=>setTimeout(resolve,150));
    }
    if (contents.isDestroyed() || contents !== pane?.webContents) return [];
    return await frame.executeJavaScript('window.andromedaProviderPlayer?.quality('+JSON.stringify(choice ?? null)+')',true) || [];
  } catch {
    return [];
  } finally {
    if (!managed && !host.isDestroyed()) host.webContents.focus();
  }
});

let transfer;
handle('library', async () => {
  if (process.platform !== 'darwin' || port !== 40821 || transfer || localPath !== path.join(liveRoot, 'Desktop')) return null;
  const profile = path.join(root,'Andromeda Live Creators','Chrome');
  try { await fs.access(path.join(profile,'Default','Local Storage')); } catch { return null; }
  return new Promise(resolve => {
    const nonce = randomUUID();
    const timeout = setTimeout(()=>finish(null),15000);
    function finish(state) {
      if (transfer?.nonce !== nonce) return;
      clearTimeout(timeout);
      transfer = null;
      resolve(state);
    }
    transfer = {nonce,finish};
    execFile('/usr/bin/open',['-na','/Applications/Google Chrome.app','--args','--user-data-dir='+profile,
      '--disable-sync','--app='+origin+'/#library-transfer='+nonce], error=>{if(error) finish(null)});
  });
});
async function transferLibrary(req,res) {
  res.setHeader('Cache-Control','no-store');
  if (!transfer || req.method !== 'POST' || req.headers.origin !== origin ||
      req.headers.host !== 'localhost:'+port || req.headers['content-type'] !== 'application/json') return res.writeHead(403).end();
  let raw = '';
  for await (const chunk of req) {
    raw += chunk;
    if (raw.length > 1000000) return res.writeHead(413).end();
  }
  const data = JSON.parse(raw);
  if (!transfer || transfer.nonce !== data.nonce || !Array.isArray(data.state?.creators)) return res.writeHead(403).end();
  transfer.finish(data.state);
  res.writeHead(204).end();
  if (!managed) host.focus();
}

async function start() {
  model = await import('./model.mjs');
  kickPlayer = await fs.readFile(path.join(__dirname,'kick-player.js'),'utf8');
  const {handler} = await import('./server.mjs');
  server = createServer((req,res)=>{
    if (req.url === '/api/library-transfer') transferLibrary(req,res).catch(()=>res.writeHead(400).end());
    else handler(req,res);
  });
  // The previous profile may still be flushing its session on a quick switch.
  for (let attempt=0; ; attempt++) {
    try {
      await new Promise((resolve,reject)=>{
        server.once('error',reject);
        server.listen(port,'127.0.0.1',()=>{server.removeListener('error',reject);resolve();});
      });
      break;
    } catch (error) {
      if (error.code!=='EADDRINUSE' || attempt>=20) throw error;
      await new Promise(resolve=>setTimeout(resolve,150));
    }
  }
  const providers = session.fromPartition(partition);
  if (managed) providers.webRequest.onBeforeRequest({urls:['https://usher.ttvnw.net/*']},(details,done)=>{
    const view=pane;
    const handoff=view?.provider==='twitch' && !view.webOnly && !view.nativeLive &&
      details.webContentsId===view.webContents.id && live.twitchPlaylist(details.url,view.channel);
    done({cancel:!!handoff});
    if (handoff) setImmediate(()=>startNative(view,details.url));
  });
  providers.setPermissionRequestHandler((contents, permission, respond, details) => {
    const allowed = permission === 'fullscreen' && contents && contents === pane?.webContents &&
      details.isMainFrame !== false && playerOrigins.has(new URL(contents.getURL()).origin);
    respond(allowed);
  });
  host = new BrowserWindow({...(managed ? surface.options : {width:1350,height:840,minWidth:720,minHeight:520}),title:'LIVE · Andromeda',
    webPreferences:{...(managed ? surface.options.webPreferences : {}),preload:path.join(__dirname,'desktop-preload.cjs'),sandbox:true,contextIsolation:true,nodeIntegration:false}});
  // YouTube fixes live chat at a minimum of 298px. Let its own layout
  // reflow at the sidebar width instead of scaling the text or the video.
  host.webContents.on('did-frame-finish-load', (_event, main, pid, rid) => {
    if (main) return;
    const frame = host.webContents.mainFrame.frames.find(f=>f.processId===pid && f.routingId===rid);
    if (!frame?.url.startsWith('https://www.youtube.com/live_chat?')) return;
    frame.executeJavaScript(`(() => {
      const style=document.createElement('style');
      style.textContent=\`
        yt-live-chat-app { min-width:0 !important; width:100% !important }
        @media (max-width: 298px) {
          yt-live-chat-text-message-renderer { padding-inline:8px !important }
          yt-live-chat-text-message-renderer #message,
          yt-live-chat-author-chip #author-name { overflow-wrap:anywhere !important; white-space:normal !important }
          yt-live-chat-author-chip { max-width:100% !important; white-space:normal !important }
          yt-live-chat-author-chip #author-badges { display:inline-flex !important; flex-wrap:wrap }
        }
      \`;
      document.head.append(style);
    })()`).catch(()=>{});
  });
  if (managed) surface.attach(host,()=>({pane,bounds,fallback,frame:()=>videoFrame(pane),stop:closePlayer}));
  host.webContents.setWindowOpenHandler(({url})=>{
    const address = new URL(url);
    if (address.protocol !== 'https:' || !['kick.com','dev.twitch.tv','www.twitch.tv','twitch.tv'].includes(address.hostname)) return {action:'deny'};
    return {action:'allow',overrideBrowserWindowOptions:{webPreferences:providerPrefs}};
  });
  host.webContents.on('did-create-window', win=>secureProvider(win.webContents));
  host.webContents.on('will-navigate',(e,url)=>{if(new URL(url).origin!==origin)e.preventDefault()});
  host.on('enter-full-screen',()=>host.webContents.send('fullscreen-state',true));
  host.on('leave-full-screen',()=>{
    fullscreenWanted = false;
    host.webContents.send('fullscreen-state',false);
  });
  host.on('close',closePlayer);
  host.on('closed',()=>app.quit());
  await host.loadURL(origin);
}
if (!app.requestSingleInstanceLock()) app.quit();
else {
  if (!managed) app.on('second-instance',()=>{if (host && !host.isDestroyed()) {host.show();host.focus()}});
  app.whenReady().then(waitForParent).then(start).catch(e=>{
    if (managed) console.error('LIVE start error:', e);
    else dialog.showErrorBox('LIVE',String(e.message));
    app.quit();
  });
  let flushed = false;
  app.on('before-quit',event=>{
    if (flushed || !app.isReady()) return;
    event.preventDefault();
    flushed = true;
    session.fromPartition(partition).cookies.flushStore().catch(()=>{}).finally(()=>app.quit());
  });
  app.on('window-all-closed',()=>app.quit());
  app.on('will-quit',()=>server?.close());
}
