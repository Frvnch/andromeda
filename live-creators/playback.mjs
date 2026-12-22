const scripts = new Map();

function script(url, ready) {
  if (ready()) return Promise.resolve();
  if (scripts.has(url)) return scripts.get(url);
  const promise = new Promise((resolve, reject) => {
    const tag = document.createElement('script');
    tag.src = url;
    tag.async = true;
    document.head.append(tag);
    let attempts = 0;
    const timer = setInterval(() => {
      if (ready() || ++attempts >= 60) {
        clearInterval(timer);
        if (ready()) resolve();
        else {
          scripts.delete(url);
          tag.remove();
          reject(new Error('Player controls unavailable'));
        }
      }
    }, 100);
  });
  scripts.set(url, promise);
  return promise;
}

function playerReady(start) {
  return new Promise(resolve => {
    const timeout = setTimeout(() => resolve(null), 12000);
    start(controls => {
      clearTimeout(timeout);
      resolve(controls);
    });
  });
}

export async function controlPlayer(surface, source, update) {
  if (source.platform === 'kick' || !surface.firstElementChild) return null;
  const frame = surface.firstElementChild;
  if (source.platform === 'youtube') {
    await script('https://www.youtube.com/iframe_api', () => window.YT?.Player);
    if (!frame.isConnected) return null;
    return playerReady(ready => {
      let ytAutoBestApplied = false;
      const applyYtBest = p => {
        if (ytAutoBestApplied) return;
        const levels = p.getAvailableQualityLevels?.();
        const best = levels?.find(l => l !== 'auto');
        if (best) {
          ytAutoBestApplied = true;
          p.setPlaybackQualityRange?.(best, best);
          p.setPlaybackQuality?.(best);
        }
      };
      const player = new YT.Player(frame, {events: {
        onReady() {
          applyYtBest(player);
          ready({
            toggle() { player.getPlayerState() === YT.PlayerState.PLAYING ? player.pauseVideo() : player.playVideo(); },
            volume(step) { player.setVolume(Math.min(100, Math.max(0, player.getVolume() + step * 100))); },
            mute() { player.isMuted() ? player.unMute() : player.mute(); },
            paused() { return player.getPlayerState() !== YT.PlayerState.PLAYING; },
            muted() { return player.isMuted(); },
            timing() { return {position:player.getCurrentTime(), duration:player.getDuration()}; },
          });
        },
        onStateChange(ev) {
          if (ev?.data === YT.PlayerState.PLAYING) applyYtBest(player);
          update(ev);
        },
      }});
    });
  }
  await script('https://player.twitch.tv/js/embed/v1.js', () => window.Twitch?.Player);
  if (!frame.isConnected) return null;
  const target = document.createElement('div');
  target.className = 'sdk-player';
  target.id = 'twitch-sdk-player';
  surface.replaceChildren(target);
  return playerReady(ready => {
    const player = new Twitch.Player(target.id, {channel:source.channel, width:'100%', height:'100%', parent:[location.hostname], autoplay:true, muted:true});
    let playing = false;
    let rendered = false;
    let initialized = false;
    let online = false;
    let manualQuality = false;
    const applyTwitchBest = () => {
      if (manualQuality) return;
      const levels = player.getQualities?.();
      if (!Array.isArray(levels) || !levels.length) return;
      const chunked = levels.find(l => (l?.group ?? l?.id ?? l) === 'chunked')
        ?? levels.find(l => {
          const id = l?.group ?? l?.id ?? l;
          return typeof id === 'string' && id !== 'auto';
        });
      const val = typeof chunked === 'string' ? chunked : (chunked?.group ?? chunked?.id);
      if (val) player.setQuality(val);
    };
    const controls = {
      toggle() { playing ? player.pause() : player.play(); },
      volume(step) { player.setVolume(Math.min(1, Math.max(0, player.getVolume() + step))); },
      mute() { player.setMuted(!player.getMuted()); },
      paused() { return !playing; },
      showingVideo() { return playing && rendered; },
      muted() { return player.getMuted(); },
      qualities() {
        const levels = player.getQualities();
        if (!Array.isArray(levels)) return [];
        return levels.flatMap(level => {
          if (typeof level === 'string') return [{value:level, label:level}];
          const value = level?.group ?? level?.id ?? level?.name;
          return typeof value === 'string' ? [{value, label:level.name ?? value}] : [];
        });
      },
      quality() { return player.getQuality(); },
      setQuality(value) { manualQuality = true; player.setQuality(value); },
    };
    function connectControls() {
      if (initialized && online) ready(controls);
    }
    function setPlaying(value) {
      playing = value;
      if (value) {
        online = true;
        connectControls();
      }
      update();
    }
    player.addEventListener(Twitch.Player.READY, () => {
      initialized = true;
      connectControls();
    });
    player.addEventListener(Twitch.Player.ONLINE, () => {
      online = true;
      connectControls();
    });
    player.addEventListener(Twitch.Player.PLAY, () => setPlaying(true));
    player.addEventListener(Twitch.Player.PAUSE, () => setPlaying(false));
    player.addEventListener(Twitch.Player.PLAYING, () => {
      rendered = true;
      applyTwitchBest();
      setPlaying(true);
    });
    player.addEventListener(Twitch.Player.OFFLINE, () => {
      rendered = false;
      setPlaying(false);
    });
    if (Twitch.Player.PLAYBACK_BLOCKED) player.addEventListener(Twitch.Player.PLAYBACK_BLOCKED, () => setPlaying(false));
  });
}
