"use strict";

const api = "https://andromeda-cloud.andromeda-cinema.workers.dev/v1/watch-party";
const el = id => document.getElementById(id);
const video = document.querySelector("video");
const screenBox = el("screen");
const labels = {
  wipPill: ["WATCH PARTY WEB", "SOIRÉE CINÉMA WEB"],
  wipTitle: ["In the Works", "En cours de développement"],
  wipBody: ["Browser Watch Party is currently in development. To join a Watch Party right now, download the Andromeda app and enter your 6-character room code.", "La soirée cinéma dans le navigateur est en cours de développement. Pour rejoindre une séance dès maintenant, téléchargez l’application Andromeda et entrez votre code à 6 caractères."],
  wipCta: ["← Back to Downloads", "← Retour aux téléchargements"],
  title: ["Join a Watch Party", "Rejoindre une séance"],
  back: ["Back", "Retour"],
  intro: ["Ask your host for the room code.", "Demandez le code de la salle à votre hôte."],
  code: ["6-Character Room Code", "Code de salle à 6 caractères"],
  name: ["Guest Display Name", "Nom d’invité"],
  nameError: ["Use at least two characters or leave the name blank.", "Entrez au moins deux caractères ou laissez le nom vide."],
  join: ["Join Watch Party", "Rejoindre la séance"],
  invalid: ["Enter all six letters or numbers.", "Entrez les six lettres ou chiffres."],
  missing: ["Room not found or already closed. Check the code with your host.", "Salle introuvable ou fermée. Vérifiez le code avec l’hôte."],
  limited: ["Too many attempts. Try again in a minute.", "Trop de tentatives. Réessayez dans une minute."],
  offline: ["Can’t connect. Check your connection and try again.", "Connexion impossible. Vérifiez votre connexion et réessayez."],
  ended: ["This party has ended.", "La séance est terminée."],
  leave: ["Leave", "Quitter"], send: ["Send", "Envoyer"], chat: ["Message the room", "Écrire à la salle"],
  people: ["In the room", "Dans la salle"], joined: ["joined", "a rejoint la salle"],
  hosted: ["Hosted by", "Séance de"], you: ["You", "Vous"],
  waiting: ["Waiting for the host to start", "En attente du lancement par l’hôte"],
  loading: ["Loading video…", "Chargement de la vidéo…"],
  switching: ["Trying another stream…", "Essai d’un autre flux…"],
  paused: ["Paused", "En pause"], playing: ["Following the host", "Lecture synchronisée avec l’hôte"],
  buffering: ["Buffering", "Mise en mémoire tampon"], connect: ["Connecting…", "Connexion…"],
  reconnect: ["Reconnecting…", "Reconnexion…"], start: ["Tap to watch", "Appuyez pour regarder"],
  unsupported: ["This browser couldn’t play this movie’s video format. Retry, or join using the Andromeda app.", "Ce navigateur ne peut pas lire ce format vidéo. Réessayez ou rejoignez via l’application Andromeda."],
  retry: ["Retry", "Réessayer"], mute: ["Mute", "Couper le son"], sound: ["Unmute", "Activer le son"],
  full: ["Full screen", "Plein écran"], exit: ["Exit full screen", "Quitter le plein écran"]
};
let language = navigator.language.startsWith("fr") ? "fr" : "en";
try { language = localStorage.getItem("andromeda_dl_lang") || language; } catch {}
const t = key => labels[key][language === "fr" ? 1 : 0];
let session = null;
let notice = "";

function translate() {
  document.documentElement.lang = language;
  document.querySelectorAll("[data-t]").forEach(node => node.textContent = t(node.dataset.t));
  el("language").textContent = language === "fr" ? "EN" : "FR";
  const example = language === "fr" ? "p. ex. " : "e.g. ";
  el("code").placeholder = example + "DUNE42";
  el("name").placeholder = example + "Alex";
  el("text").placeholder = t("chat");
  el("text").setAttribute("aria-label", t("chat"));
  el("notice").textContent = notice && t(notice);
  render();
}
el("language").onclick = () => {
  language = language === "en" ? "fr" : "en";
  try { localStorage.setItem("andromeda_dl_lang", language); } catch {}
  translate();
};

function overlay(key, action) {
  el("overlay").hidden = !key;
  el("message").textContent = key ? t(key) : "";
  el("action").hidden = !action;
  el("action").textContent = action ? t(action) : "";
}

function render() {
  const s = session;
  if (!s) return;
  el("title").textContent = [s.title, s.episodeTitle].filter(Boolean).join(" · ");
  el("count").textContent = t("people") + " (" + s.participants.length + ")";
  el("people").textContent = s.participants.map(p => (p.isHost ? "★ " : "") + p.name).join(" · ");
  el("text").disabled = !s.ready;
  el("chat").querySelector("button").disabled = !s.ready;
  el("sound").textContent = t(video.muted ? "sound" : "mute");
  el("full").textContent = t(document.fullscreenElement || screenBox.classList.contains("expanded") ? "exit" : "full");
  el("controls").hidden = !s.hasVideo || s.failed || s.blocked;
  el("caption").textContent = s.ready && s.hasVideo && !s.failed && !s.blocked ? s.caption : "";
  const state = !s.ready ? (s.retries ? "reconnect" : "connect") :
    s.phase === "lobby" ? "waiting" :
    s.failed ? "unsupported" :
    !s.hasVideo ? (s.sourceIndex > 0 ? "switching" : "loading") :
    s.buffering ? "buffering" : s.isPlaying ? "playing" : "paused";
  if (!s.ready || s.phase === "lobby") overlay(state);
  else if (s.failed) overlay("unsupported", "retry");
  else if (s.blocked) overlay("", "start");
  else if (!s.hasVideo) overlay(state);
  else if (!s.isPlaying) overlay(s.buffering ? "buffering" : "paused");
  else overlay("");
}

function chatLine(message) {
  const log = el("messages");
  const line = document.createElement("p");
  const name = document.createElement("b");
  name.textContent = (message.isHost ? "★ " : "") + message.senderName + " ";
  line.append(name, message.isSystem ? t("joined") : message.text);
  log.append(line);
  if (log.childElementCount > 100) log.firstChild.remove();
  log.scrollTop = log.scrollHeight;
}

function leave(reason = "") {
  const s = session;
  session = null;
  clearTimeout(s?.retry);
  clearTimeout(s?.loadTimer);
  clearInterval(s?.timer);
  s?.socket?.close();
  video.pause();
  video.removeAttribute("src");
  video.load();
  if (document.fullscreenElement) document.exitFullscreen();
  screenBox.classList.remove("expanded");
  el("messages").replaceChildren();
  el("text").value = el("code").value = el("caption").textContent = "";
  el("entry").hidden = false;
  el("room").hidden = true;
  notice = reason;
  translate();
  el("code").focus();
}

function armSourceWatchdog(s, ms) {
  clearTimeout(s.loadTimer);
  s.loadTimer = setTimeout(() => {
    if (session !== s || s.hasVideo || s.failed || s.phase !== "playing") return;
    tryNextSource(s);
  }, ms);
}

function loadCurrentSource(s) {
  const src = s.sources[s.sourceIndex];
  if (!src) {
    s.failed = true;
    clearTimeout(s.loadTimer);
    render();
    return;
  }
  s.loaded = true;
  s.hasVideo = false;
  s.failed = false;
  video.src = src;
  video.load();
  armSourceWatchdog(s, 12000);
  render();
}

function tryNextSource(s) {
  if (session !== s || s.failed) return;
  clearTimeout(s.loadTimer);
  if (s.sourceIndex + 1 < s.sources.length) {
    s.sourceIndex += 1;
    loadCurrentSource(s);
    follow(true);
  } else {
    s.failed = true;
    video.pause();
    render();
  }
}

// Room snapshots already project position to serverNowMs. Advance only by local elapsed time.
function follow(force = false) {
  const s = session;
  if (!s?.ready || s.phase !== "playing" || s.failed) return;
  if (!s.loaded) {
    loadCurrentSource(s);
  }
  const target = s.position + (s.isPlaying ? (performance.now() - s.received) * s.rate / 1000 : 0);
  if (video.readyState && Math.abs(target - video.currentTime) > (force ? 0.15 : 1.25)) {
    video.currentTime = Math.max(0, target);
  }
  video.playbackRate = s.rate;
  if (!s.isPlaying) video.pause();
  else if (video.paused && !s.blocked && !video.ended) {
    video.play().catch(error => {
      if (s !== session || error.name === "AbortError") return;
      if (error.name === "NotSupportedError") return tryNextSource(s);
      s.blocked = true;
      render();
    });
  }
}

function receive(s, msg) {
  if (msg.type === "room_ended" || msg.ended) return leave("ended");
  if (msg.type === "pong") return;
  if (msg.type === "chat") return chatLine(msg.message);
  if (msg.participants) s.participants = msg.participants;
  if (typeof msg.caption === "string") s.caption = msg.caption;
  if (msg.chatMessages) {
    el("messages").replaceChildren();
    msg.chatMessages.forEach(chatLine);
  }
  if (msg.phase) s.phase = msg.phase;
  if (msg.type === "state") {
    s.ready = true;
    s.retries = 0;
    s.deadline = performance.now() + Math.max(0, msg.expiresAt - msg.serverNowMs);
  }
  if (typeof msg.isPlaying === "boolean") {
    s.buffering = !!(msg.bufferingBy || msg.bufferingPauseBy);
    s.isPlaying = msg.isPlaying;
    s.received = performance.now();
    s.position = msg.positionSeconds ?? msg.positionSec;
    s.rate = msg.playbackRate || 1;
    follow(msg.type !== "heartbeat");
  }
  render();
}

function connect(s) {
  const socket = s.socket = new WebSocket(api.replace("https:", "wss:") + "/" + s.roomCode + "/ws?token=" + encodeURIComponent(s.wsToken));
  s.lastSeen = performance.now();
  socket.onmessage = event => {
    if (session !== s || s.socket !== socket) return;
    s.lastSeen = performance.now();
    receive(s, JSON.parse(event.data));
  };
  socket.onclose = () => {
    if (session !== s || s.socket !== socket) return;
    s.ready = false;
    video.pause();
    if (++s.retries > 6) return leave("offline");
    render();
    s.retry = setTimeout(() => connect(s), Math.min(8000, 500 * 2 ** s.retries));
  };
}

// The fragment is never sent to the static hosting server.
const invite = location.hash.slice(1).toUpperCase();
if (/^[A-Z0-9]{6}$/.test(invite)) {
  el("code").value = invite;
  history.replaceState(null, "", location.pathname);
}
el("code").oninput = event => {
  const input = event.target;
  input.value = input.value.toUpperCase().replace(/[^A-Z0-9]/g, "").slice(0, 6);
  notice = el("notice").textContent = "";
};
el("join").onsubmit = async event => {
  event.preventDefault();
  if (el("submit").disabled) return;
  const roomCode = el("code").value;
  const name = el("name").value.trim();
  if (name.length === 1) {
    notice = "nameError";
    el("name").focus();
    return translate();
  }
  if (roomCode.length !== 6) {
    notice = "invalid";
    return translate();
  }
  el("submit").disabled = el("code").disabled = true;
  notice = "connect";
  translate();
  try {
    const response = await fetch(api + "/join", {
      method: "POST", headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        roomCode,
        client: "web",
        guestName: name || (language === "fr" ? "Invité " : "Guest ") + Math.floor(1000 + Math.random() * 9000)
      }),
      signal: AbortSignal.timeout(15000)
    });
    if (!response.ok) {
      notice = response.status === 429 ? "limited" : response.status === 404 ? "missing" : "offline";
      return;
    }
    const data = await response.json();
    if (!data.isGuest || !data.wsToken || !data.streamUrl) throw Error();
    const sources = [data.streamUrl, ...(Array.isArray(data.fallbackStreamUrls) ? data.fallbackStreamUrls : [])]
      .filter((u, i, arr) => typeof u === "string" && u && arr.indexOf(u) === i);
    const s = session = {
      ...data, sources, sourceIndex: 0, ready: false, participants: [], retries: 0,
      caption: "", loaded: false, hasVideo: false, failed: false, blocked: false, loadTimer: null
    };
    el("entry").hidden = true;
    el("room").hidden = false;
    connect(s);
    s.timer = setInterval(() => {
      if (performance.now() >= s.deadline) return leave("ended");
      if (performance.now() - s.lastSeen > 30000) s.socket.close();
      else if (s.socket.readyState === WebSocket.OPEN) s.socket.send(JSON.stringify({type:"ping"}));
    }, 10000);
  } catch { leave("offline"); }
  finally {
    el("submit").disabled = el("code").disabled = false;
    translate();
  }
};
el("chat").onsubmit = event => {
  event.preventDefault();
  const text = el("text").value.trim();
  if (text && session?.socket.readyState === WebSocket.OPEN) {
    session.socket.send(JSON.stringify({type:"chat", text}));
    el("text").value = "";
  }
};
el("leave").onclick = () => leave();
el("action").onclick = () => {
  const s = session;
  if (!s) return;
  if (s.failed) {
    s.sourceIndex = 0;
    s.failed = false;
    s.blocked = false;
    loadCurrentSource(s);
    follow(true);
    return;
  }
  s.blocked = false;
  follow(true);
  render();
};
el("sound").onclick = () => { video.muted = !video.muted; render(); };
el("full").onclick = async () => {
  if (screenBox.classList.contains("expanded")) {
    screenBox.classList.remove("expanded");
    return render();
  }
  if (document.fullscreenElement) return document.exitFullscreen();
  try { await screenBox.requestFullscreen(); }
  catch { screenBox.classList.toggle("expanded"); render(); }
};
document.onfullscreenchange = render;
document.onvisibilitychange = () => {
  if (!document.hidden && session?.ready) session.socket.send(JSON.stringify({type:"request_state"}));
};
function checkVideoFrame() {
  const s = session;
  if (!s) return;
  if (video.videoWidth > 0 && video.videoHeight > 0) {
    s.hasVideo = true;
    clearTimeout(s.loadTimer);
    render();
  }
}
video.onloadedmetadata = () => {
  const s = session;
  if (!s) return;
  checkVideoFrame();
  if (!s.hasVideo) armSourceWatchdog(s, 3000);
  follow(true);
};
video.onloadeddata = () => { checkVideoFrame(); follow(true); };
video.oncanplay = checkVideoFrame;
video.onplaying = checkVideoFrame;
video.onerror = () => { if (session) tryNextSource(session); };
window.addEventListener("pagehide", () => { if (session) leave(); });
translate();
