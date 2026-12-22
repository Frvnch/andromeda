// Shared by the desktop pane and the Android TV player. Only the official player and its menus are adjusted.
(() => {
  async function youtubeMenu(choice) {
    const player = document.querySelector('#movie_player');
    const settings = player?.querySelector('.ytp-settings-button');
    const menu = player?.querySelector('.ytp-settings-menu');
    if (!settings || !menu) return [];
    const options = () => [...menu.querySelectorAll('[role="menuitemradio"]')].filter(item=>
      item.getClientRects().length && item.getAttribute('aria-disabled') !== 'true' &&
      !/premium/i.test(item.textContent));
    const value = item => item.textContent.trim().replace(/\s+/g,' ');
    const waitFor = async read => {
      for (let n=0;n<30;n++) {
        const result=read();
        if (result) return result;
        await new Promise(resolve=>setTimeout(resolve,50));
      }
    };
    const previousOpacity=menu.style.opacity;
    menu.style.opacity='0';
    try {
      if (menu.getClientRects().length) {
        settings.click();
        await waitFor(()=>!menu.getClientRects().length);
      }
      settings.click();
      const qualityItem = await waitFor(()=>[...menu.querySelectorAll('.ytp-menuitem[aria-haspopup]')].find(item=>
        /^(quality|qualité)$/i.test(item.querySelector('.ytp-menuitem-label')?.textContent.trim()) ||
        /\d{3,4}p/i.test(item.querySelector('.ytp-menuitem-content')?.textContent)));
      if (!qualityItem) return [];
      qualityItem.click();
      if (!await waitFor(()=>options().some(item=>/\d{3,4}p/i.test(value(item))))) return [];
      const rows=options();
      const choices=rows.map(item=>({value:value(item),label:value(item),selected:item.getAttribute('aria-checked')==='true'}));
      if (choice != null) {
        const target=rows.find(item=>value(item)===choice);
        if (!target) return [];
        target.click();
      }
      return choices;
    } finally {
      if (choice && menu.getClientRects().length) await new Promise(resolve=>setTimeout(resolve,300));
      if (menu.getClientRects().length && settings.getAttribute('aria-expanded')!=='false') settings.click();
      await waitFor(()=>!menu.getClientRects().length);
      menu.style.opacity=previousOpacity;
    }
  }
  async function youtubeQuality(choice) {
    const player = document.querySelector('#movie_player');
    const levels = player?.getAvailableQualityLevels?.();
    if (levels?.length && typeof player.setPlaybackQualityRange === 'function') {
      const labels = {highres:'4320p',hd2160:'2160p',hd1440:'1440p',hd1080:'1080p',hd720:'720p',
        large:'480p',medium:'360p',small:'240p',tiny:'144p',auto:'Auto'};
      const choices = levels.filter(level=>Object.hasOwn(labels, level));
      if (!choices.includes('auto')) choices.push('auto');
      if (choice != null) {
        if (!choices.includes(choice)) return [];
        player.setPlaybackQualityRange(choice,choice);
        player.setPlaybackQuality?.(choice);
        player.dataset.andromedaQuality = choice;
        player.dataset.andromedaManualQuality = '1';
      }
      const current = player.dataset.andromedaQuality || 'auto';
      return choices.map(value=>({value,label:labels[value],selected:value===current}));
    }
    if (choice == null) return youtubeMenu(null);
    const wait = ms=>new Promise(resolve=>setTimeout(resolve,ms));
    const video = document.querySelector('#movie_player video');
    const requestedHeight = Number(/^(\d{3,4})p/.exec(choice)?.[1]);
    for (let attempt=0;attempt<2;attempt++) {
      const rows = await youtubeMenu(choice);
      if (rows.length) {
        for (let poll=0;poll<6;poll++) {
          await wait(250);
          if (requestedHeight && video?.videoHeight===requestedHeight) return rows;
        }
        const updated = await youtubeMenu(null);
        if (updated.some(row=>row.value===choice && row.selected)) return updated;
      }
      if (video !== document.querySelector('#movie_player video')) break;
      await wait(200);
    }
    return [];
  }
  if (location.hostname === 'www.youtube.com') {
    if (!window.andromedaProviderPlayer) {
      window.andromedaProviderPlayer = {quality:youtubeQuality};
      // Automatically upgrade YouTube from Auto (480p/720p) to highest quality on stream start.
      let ytAutoTries = 0;
      const ytAutoTimer = setInterval(() => {
        if (++ytAutoTries > 22) { clearInterval(ytAutoTimer); return; }
        const player = document.querySelector('#movie_player');
        if (!player || player.dataset.andromedaManualQuality === '1') {
          if (player?.dataset.andromedaManualQuality === '1') clearInterval(ytAutoTimer);
          return;
        }
        const levels = player.getAvailableQualityLevels?.();
        if (!levels?.length || typeof player.setPlaybackQualityRange !== 'function') return;
        const is1080Android = /Android/i.test(navigator.userAgent) && Math.max(screen.width || 0, screen.height || 0) <= 1920;
        const order = is1080Android
          ? ['hd1080','hd720','large','medium','small']
          : ['highres','hd2160','hd1440','hd1080','hd720','large','medium'];
        const best = order.find(lvl => levels.includes(lvl)) || levels.find(lvl => lvl !== 'auto');
        if (!best) return;
        player.setPlaybackQualityRange(best, best);
        player.setPlaybackQuality?.(best);
        player.dataset.andromedaQuality = best;
        const v = player.querySelector('video');
        if (v && v.videoHeight >= 720 && ytAutoTries >= 4) clearInterval(ytAutoTimer);
      }, 650);
    }
    return;
  }
  const kick = location.hostname === 'kick.com';
  if ((!kick && !['www.twitch.tv','player.twitch.tv'].includes(location.hostname)) || window.andromedaProviderPlayer) return;
  if (!kick) {
    try { localStorage.setItem('video-quality', JSON.stringify({default:'chunked'})); } catch {}
  }
  const style = document.createElement('style');
  style.textContent = `
    :fullscreen:has(video), :fullscreen div:has(video:not([hidden])) {
      max-height:none!important; max-width:none!important;
    }
    #injected-channel-player:fullscreen video { position:fixed!important;inset:0!important;width:100%!important;height:100%!important;object-fit:contain!important }
    :fullscreen .video-ref, :fullscreen .video-ref > div, :fullscreen [data-a-target="video-player__container"] {
      width:100%!important;height:100%!important;
    }
    #injected-channel-player:fullscreen, [data-theatre="true"] #injected-channel-player:has(video) {
      position:fixed!important;inset:0!important;width:100vw!important;height:100dvh!important;
      max-width:none!important;max-height:none!important;margin:0!important;aspect-ratio:auto!important;z-index:40;
    }
    #injected-channel-player:fullscreen div:has(video), [data-theatre="true"] #injected-channel-player div:has(video) { width:100%!important;height:100%!important;max-height:none!important;aspect-ratio:auto!important }
    [data-theatre="true"] #injected-channel-player video { width:100%!important;height:100%!important;object-fit:contain!important }
    html[data-andromeda-silent-menu="1"] [role="menu"],
    html[data-andromeda-silent-menu="1"] [data-a-target="player-settings-menu"] { opacity:0!important; pointer-events:auto!important; }
  `;
  document.head.append(style);
  const wait = ms => new Promise(resolve=>setTimeout(resolve,ms));
  const visible = node => node?.getClientRects().length && !node.matches(':disabled,[aria-disabled=true]');
  const items = () => [...document.querySelectorAll('[role^=menuitem]')].filter(visible);
  const label = node => node.textContent.trim();
  const option = node => /^(Auto|\d{3,4}p(?:\d{2})?)$/i.test(label(node));
  async function until(fn) {
    for (let i=0;i<24;i++) { const found=fn(); if(found) return found; await wait(50); }
  }
  function activate(node) {
    for (const type of ['pointerdown','pointerup']) node.dispatchEvent(new PointerEvent(type,{bubbles:true,pointerType:'mouse',button:0}));
    node.click();
  }
  const theaterButton = () => [...document.querySelectorAll(kick ?
    '[data-testid="video-player-theatre-mode"]' : 'button[aria-label*="Mode" i]')].find(n=>visible(n) && (kick || /theat(re|er) mode/i.test(n.getAttribute('aria-label'))));
  const wakeVideo = () => {
    const v=document.querySelector('video'); if (!v) return;
    const box=v.getBoundingClientRect();
    const point={bubbles:true,clientX:box.x+box.width/2,clientY:box.y+box.height/2};
    v.dispatchEvent(new PointerEvent('pointermove',{...point,pointerType:'mouse'}));
    v.dispatchEvent(new MouseEvent('mousemove',point));
  };
  // Set up the page once. Stop as soon as the provider reports theater on and chat closed.
  let ticks=0, lastToggle=0;
  if (location.hostname !== "player.twitch.tv") {
  const arrange=setInterval(()=>{
    if (document.fullscreenElement || ++ticks>150) {clearInterval(arrange); return;}
    if (!document.querySelector('video')) return;
    const layout=document.querySelector('[data-theatre][data-chat]');
    const theater=theaterButton();
    const active=kick ? layout?.dataset.theatre==='true' : /^Exit/i.test(theater?.getAttribute('aria-label')||'');
    if (!active) {
      if (theater && Date.now()-lastToggle>1800) {
        lastToggle=Date.now(); theater.click();
      } else if (!theater && ticks%3===1) wakeVideo();
      return;
    }
    const close=[...document.querySelectorAll('button[aria-label="Collapse chat" i]')].find(visible);
    const closed=kick ? layout?.dataset.chat==='false' : !!document.querySelector('button[aria-label="Expand Chat" i]');
    if (closed) { clearInterval(arrange); return; }
    if (close && Date.now()-lastToggle>500) { lastToggle=Date.now(); close.click(); }
  },400);
  }
  async function twitchQuality(choice) {
    const settings=[...document.querySelectorAll('[data-a-target="player-settings-button"]')].find(visible);
    if (!settings) return [];
    const radio=()=>[...document.querySelectorAll('[role="menuitemradio"]')].filter(visible);
    const qualityItem=()=>[...document.querySelectorAll('[data-a-target="player-settings-menu-item-quality"]')].find(visible);
    try {
      if (!radio().length) {
        if (!qualityItem()) settings.click();
        const quality=await until(qualityItem);
        if (!quality) return [];
        quality.click();
      }
      await until(()=>radio().length);
      const options=radio();
      const rows=options.map(n=>({label:label(n),value:label(n),selected:n.getAttribute('aria-checked')==='true'}));
      if (choice) {
        const row=options.find(n=>label(n)===choice);
        if (!row) return [];
        (row.querySelector('input')||row).click();
      }
      return rows;
    } finally {
      // Twitch can stay in Quality, go up one level, or close on selection.
      // Let the menu settle before toggling so a closed menu stays closed.
      await wait(100);
      const toggle=document.querySelector('[data-a-target="player-settings-button"]');
      if (toggle && (toggle.getAttribute('aria-expanded')==='true' || qualityItem() || radio().length)) {
        toggle.click();
      }
    }
  }
  async function quality(choice, silent = false) {
    if (choice && !silent) window.__andromedaManualQuality = true;
    if (silent) document.documentElement.dataset.andromedaSilentMenu = '1';
    try {
      if (!kick) return await twitchQuality(choice);
      const video=document.querySelector('video');
      if (video) {
        const r=video.getBoundingClientRect();
        const point={bubbles:true,clientX:r.x+r.width/2,clientY:r.y+r.height/2};
        video.dispatchEvent(new PointerEvent('pointermove',{...point,pointerType:'mouse'}));
        video.dispatchEvent(new MouseEvent('mousemove',point));
      }
      const settings = await until(()=>document.querySelector('#injected-channel-player button[aria-label="Settings"]') ||
        document.querySelector('button[aria-label="Settings"]'));
      if (!settings) return [];
      if (!items().some(option)) {
        if (!items().some(n=>/^Quality/i.test(label(n)))) activate(settings);
        const submenu=await until(()=>items().find(n=>/^Quality/i.test(label(n))));
        if (!submenu) return [];
        activate(submenu);
      }
      await until(()=>items().some(option));
      const options=items().filter(option);
      const list=options.map(n=>({value:label(n),label:label(n),selected:n.getAttribute('aria-checked')==='true'}));
      if (choice) {
        const item=options.find(n=>label(n)===choice);
        if (!item) return [];
        activate(item);
      } else if (settings.getAttribute('aria-expanded')==='true') activate(settings);
      return list;
    } finally {
      if (silent) delete document.documentElement.dataset.andromedaSilentMenu;
    }
  }
  function resolutionRank(text) {
    const m = /(\d{3,4})p(\d{2})?/i.exec(text || '');
    if (!m) return -1;
    const h = Number(m[1]) || 0;
    const fps = Number(m[2]) || 30;
    const sourceBonus = /source/i.test(text) ? 500 : 0;
    return h * 1000 + fps + sourceBonus;
  }
  // Automatically pick highest available stream quality once video playback starts.
  let autoQualDone = false;
  let autoQualTries = 0;
  const autoQualTimer = setInterval(async () => {
    if (autoQualDone || window.__andromedaManualQuality || ++autoQualTries > 18) {
      clearInterval(autoQualTimer);
      return;
    }
    const v = document.querySelector('video');
    if (!v || !v.videoWidth || v.readyState < 2) return;
    if (autoQualTries < 2) return;
    autoQualDone = true;
    clearInterval(autoQualTimer);
    try {
      const list = await quality(null, true);
      if (!list?.length || window.__andromedaManualQuality) return;
      const nonAuto = list.filter(o => !/^auto/i.test(o.value) && resolutionRank(o.value) > 0);
      if (!nonAuto.length) return;
      nonAuto.sort((a, b) => resolutionRank(b.value) - resolutionRank(a.value));
      const best = nonAuto[0];
      if (best && !best.selected) {
        await quality(best.value, true);
      }
    } catch {}
  }, 1100);
  window.andromedaProviderPlayer = {quality:(choice)=>quality(choice, false)};
})();
