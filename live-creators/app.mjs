import { platforms, names, parseSource, sourceUrl, availablePlatforms, defaultChat, embedUrl } from './model.mjs';
import { librarySnapshot, restoreLibrary, removeSavedChannel, discardUntouchedExamples } from './library-sync.mjs';
import { loadEmotes } from './emotes.mjs';
import { listenTwitch, renderChatMessage } from './twitch-chat.mjs';
import { createChatPacer } from './chat-pacer.mjs';
import { controlPlayer } from './playback.mjs';

const strings = {
  syncFailed: ['Saved on this device. LIVE sync failed.', 'Enregistré sur cet appareil. Échec de la synchronisation LIVE.'],
  switchStream: ['Switch stream', 'Changer de diffusion'],
  chooseStream: ['Which stream do you want to watch?', 'Quelle diffusion voulez-vous regarder ?'],
  hidden: ['Hidden','Masquées'], hideChannel: ['Hide from LIVE','Masquer dans LIVE'],
  restore: ['Show in LIVE','Afficher dans LIVE'], nothingHidden: ['No hidden channels','Aucune chaîne masquée'],
  allHidden: ['All channels are hidden','Toutes les chaînes sont masquées'],
  restoreHelp: ['Show channels again in Settings → LIVE → Hidden.','Réaffichez les chaînes dans Paramètres → LIVE → Masquées.'],
  channels: ['Channels','Chaînes'], manage: ['Manage channels','Gérer les chaînes'],
  linksFound: ['Live now','En direct'],
  combine: ['Combine channels','Regrouper les chaînes'],
  combineWith: ['Combine with','Regrouper avec'],
  keepGroup: ['Save combined channels','Enregistrer les chaînes regroupées'],
  separate: ['Separate channels','Séparer les chaînes'],
  autoGroup: ['Group matching handles automatically','Regrouper les identifiants identiques'],
  noMatches: ['Only channels from different platforms can be combined.', 'Seules les chaînes de plateformes différentes peuvent être regroupées.'],
  syncFeeds: ['Refresh follows','Actualiser les abonnements'],
  loadingFeeds: ['Checking follows…','Vérification des abonnements…'],
  signin: ['Sign in required','Connexion requise'],
  emptyFeed: ['No live links found','Aucun lien en direct trouvé'],
  feedError: ['Feed unavailable','Abonnements indisponibles'],
  liveNow: ['Live now', 'En direct'], offline: ['Offline', 'Hors ligne'], unknown: ['Status unavailable', 'État indisponible'],
  statusLive: ['LIVE', 'DIRECT'], allCreators: ['All channels', 'Toutes les chaînes'], moreCreators: ['More channels', 'Autres chaînes'],
  watch: ['Watch', 'Regarder'],
  quality: ['Quality', 'Qualité'],
  mute: ['Mute', 'Couper le son'],
  unmute: ['Unmute', 'Rétablir le son'],
  useKickControls: ['Use Kick playback controls', 'Utiliser les commandes de lecture Kick'],
  blockMouse: ['Block mouse over video','Bloquer la souris sur la vidéo'],
  hidePointer: ['Hide video pointer', 'Masquer le pointeur vidéo'],
  showPointer: ['Show video pointer', 'Afficher le pointeur vidéo'],
  qualityPending: ['Quality options will appear when the stream starts.', 'Les options de qualité s’afficheront au démarrage de la diffusion.'],
  viewers: ['viewers', 'spectateurs'],
  acrossSources: ['across sources', 'sur les plateformes'],
  elapsed: ['Time live', 'Temps en direct'],
  videoTime: ['Playback time', 'Temps de lecture'],
  play: ['Play', 'Lire'], pause: ['Pause', 'Pause'],
  findCreator: ['Search channels', 'Rechercher une chaîne'],
  noCreator: ['No matching channels', 'Aucune chaîne trouvée'],
  defaultVideo: ['Default video', 'Vidéo par défaut'],
  defaultChat: ['Default chat', 'Clavardage par défaut'],
  showChatDefault: ['Show chat when playback starts', 'Afficher le clavardage au démarrage'],
  videoSource: ['Video source', 'Source vidéo'], sourcesBtn: ['Sources', 'Sources'], playback: ['Playback', 'Lecture'],
  kickView: ['Kick view', 'Vue Kick'],
  kickEmbed: ['Video embed', 'Lecteur intégré'],
  kickWatchPage: ['Watch page in Andromeda', 'Page de diffusion dans Andromeda'],
  kickKeyboard: ['Focus Kick for keyboard controls', 'Activer les commandes clavier de Kick'],
  automatic: ['Automatic', 'Automatique'], sources: ['Channel links', 'Liens de chaîne'],
  chatDisconnected: ['Chat disconnected', 'Clavardage déconnecté'],
  import: ['Import follows', 'Importer les abonnements'],
  importHint: ['Import your Twitch follows or paste channels from Twitch or Kick.', 'Importez vos abonnements Twitch ou collez des chaînes Twitch ou Kick.'],
  pasteFollows: ['Paste handles or channel links', 'Collez des pseudonymes ou des liens de chaîne'],
  importProvider: ['Platform for bare handles', 'Plateforme des pseudonymes seuls'],
  twitchAppId: ['Twitch app client ID', 'Identifiant client de l’application Twitch'],
  twitchAppHelp: ['Twitch import requires a registered public Twitch app. Your first-party player sign-in is separate.', 'L’importation Twitch nécessite une application publique enregistrée. La connexion au lecteur est indépendante.'],
  importTwitch: ['Connect Twitch and import', 'Connecter Twitch et importer'],
  importFailed: ['Import unavailable. Check the app client ID or paste channel links.', 'Importation indisponible. Vérifiez l’identifiant client ou collez les liens de chaîne.'],
  imported: ['Channels added', 'Chaînes ajoutées'], invalidImport: ['No valid Twitch or Kick channels found.', 'Aucune chaîne Twitch ou Kick valide.'],
  authorize: ['Authorize on Twitch', 'Autoriser sur Twitch'], checking: ['Waiting for authorization…', 'En attente de l’autorisation…'],
  kickFollowing: ['Open Kick Following', 'Ouvrir les abonnements Kick'],
  tab: ['LIVE', 'LIVE'], settings: ['Settings', 'Paramètres'], accounts: ['Accounts', 'Comptes'],
  add: ['Add channel', 'Ajouter une chaîne'], edit: ['Edit channel', 'Modifier la chaîne'],
  empty: ['Add your first channel', 'Ajoutez votre première chaîne'],
  intro: ['Paste a Twitch, Kick, or YouTube link to get started.', 'Collez un lien Twitch, Kick ou YouTube pour commencer.'],
  findChannels: ['Find channels', 'Trouver les chaînes'],
  findingChannels: ['Checking Twitch and Kick…', 'Recherche sur Twitch et Kick…'],
  foundChannels: ['Review the links before saving.', 'Vérifiez les liens avant d’enregistrer.'],
  noChannels: ['No matching Twitch or Kick profiles. You can paste a link below.', 'Aucun profil Twitch ou Kick trouvé. Vous pouvez coller un lien ci-dessous.'],
  lookupUnavailable: ['Channel lookup is unavailable. You can paste a link below.', 'La recherche est indisponible. Vous pouvez coller un lien ci-dessous.'],
  name: ['Channel name', 'Nom de la chaîne'], save: ['Save', 'Enregistrer'], cancel: ['Cancel', 'Annuler'],
  close: ['Close', 'Fermer'], remove: ['Remove channel', 'Supprimer la chaîne'],
  confirm: ['Remove this channel?', 'Supprimer cette chaîne?'], bad: ['Check your channel links.', 'Vérifiez les liens de chaîne.'],
  badId: ['Check the channel ID.', 'Vérifiez l’identifiant de la chaîne.'],
  video: ['Video', 'Vidéo'], chat: ['Live chat', 'Clavardage en direct'],
  chatSource: ['Chat source', 'Source du clavardage'], fullscreen: ['Fullscreen', 'Plein écran'],
  exit: ['Exit fullscreen', 'Quitter le plein écran'], show: ['Show chat', 'Afficher le clavardage'],
  hide: ['Hide chat', 'Masquer le clavardage'], back: ['LIVE','LIVE'], backToVideo: ['Back','Retour'], reload: ['Reload', 'Recharger'],
  returnFromSignIn: ['Return to Andromeda', 'Revenir à Andromeda'],
  signInError: ['Could not open the account window.', 'Impossible d’ouvrir la fenêtre de connexion.'],
  viewingMode: ['Viewing mode', 'Mode de visionnage'],
  embeddedMode: ['Andromeda player and chat', 'Lecteur et chat Andromeda'],
  accountMode: ['Provider page with my account', 'Page de la plateforme avec mon compte'],
  accountModeHelp: ['Opens the watch page in this window with the provider’s chat and controls. Use Back to return.', 'Ouvre la diffusion dans cette fenêtre avec le chat et les commandes de la plateforme. Utilisez Retour pour revenir.'],
  nativeQuality: ['Quality is unavailable. Try again when the stream is playing.', 'Qualité indisponible. Réessayez une fois la lecture lancée.'],
  desktopAccounts: ['Sign in once in the account window. Playback uses the same on-device session. Close the window and return here when finished.', 'Connectez-vous dans la fenêtre de compte. Le lecteur utilise la même session locale. Fermez la fenêtre une fois la connexion terminée.'],
  signIn: ['Manage account on', 'Gérer le compte sur'],
  missingVideo: ['Add a YouTube livestream link to play it here.', 'Ajoutez un lien de diffusion YouTube pour le lire ici.'],
  missingChat: ['A YouTube livestream link is needed to open its chat.', 'Un lien de diffusion YouTube est requis pour ouvrir son clavardage.'],
  youTubeLive: ['YouTube livestream link', 'Lien de diffusion YouTube'],
  browserAccounts: ['Sign in in the Andromeda account window. Close it when finished and return here to reload the player and chat. Andromeda cannot display your signed-in account from this window. Your browser session stays in Andromeda’s local Chrome profile.', 'Connectez-vous dans la fenêtre de compte Andromeda. Fermez-la, puis revenez ici pour recharger le lecteur et le chat. Andromeda ne peut pas afficher le compte connecté depuis cette fenêtre. La session reste dans le profil Chrome local d’Andromeda.'],
  membership: ['Premium and Turbo benefits depend on whether the embedded player recognizes your session.', 'Les avantages Premium et Turbo dépendent de la reconnaissance de votre session par le lecteur intégré.'],
  connectingChat: ['Connecting to chat…', 'Connexion au clavardage…'],
  chatUnavailable: ['Chat is unavailable for this stream.', 'Le clavardage est indisponible pour cette diffusion.'],
  waitingChat: ['Waiting for messages…', 'En attente de messages…'],
  emoteIds: ['Channel IDs for custom emotes', 'Identifiants de chaîne pour les émoticônes personnalisées'],
  id: ['Channel ID', 'Identifiant de chaîne'],
  fullscreenError: ['Fullscreen is unavailable in this window.', 'Le plein écran est indisponible dans cette fenêtre.'],
};

const accents = {
  amber: ['#f59e0b', '#140d00', 'Solar Amber', 'Ambre solaire'],
  crimson: ['#ff2e55', '#fff', 'Crimson', 'Cramoisi'],
  violet: ['#8b5cf6', '#fff', 'Electric Violet', 'Violet électrique'],
  emerald: ['#10b981', '#04130d', 'Emerald', 'Émeraude'],
  cyan: ['#06b6d4', '#021318', 'Cyan Pulse', 'Cyan vif'],
  white: ['#fff', '#09090b', 'Pure White', 'Blanc pur'],
};

const desktop = window.creatorDesktop;
const storageKey = 'andromeda-live-creators-v1';
let state = readStorage();
let selected = null;
let page = 'library';
function inactive() {
  return page === 'hidden' || (!hostPreferences && document.hidden);
}
let watching = null;
let chatOverride = null;
let showChat = true;
let nativeFullscreen = false;
let hudTimer;
let noticeTimer;
let stopChat = null;
let profiles = new Map();
let refreshInProgress = false;
let refreshQueued = false;
let videoControl = null;
let hideVideoPointer = false;
let kickPointerUntilExit = false;
let videoRevision = 0;
let importRevision = 0;
const followed = new Map();
const feedStatus = new Map();
let syncing = false;
const app = document.querySelector('#app');
const dialog = document.querySelector('#dialog');

const t = key => strings[key][state.language === 'fr' ? 1 : 0];
const text = value => String(value ?? '').replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;').replaceAll('"', '&quot;').replaceAll("'", '&#39;');
const link = (url, label, classes = 'small quiet') => url ? `<a class="button ${classes}" href="${text(url)}" target="_blank" rel="noopener">${text(label)}</a>` : '';

function readStorage() {
  const fallback = {language: 'en', accent: 'amber', creators: []};
  try {
    const stored = JSON.parse(localStorage.getItem(storageKey));
    if (stored && Array.isArray(stored.creators)) {
      if (discardUntouchedExamples(stored)) localStorage.setItem(storageKey, JSON.stringify(stored));
      return {...fallback, ...stored};
    }
  } catch {
    // An unusable preference file starts with the default profile.
  }
  return fallback;
}

function publishLibrary() {
  const snapshot = librarySnapshot(state,state.libraryRevision);
  desktop.saveLibrary(snapshot).catch(()=>notify(t('syncFailed')));
}

function save() {
  if (hostPreferences) state.libraryRevision=Math.max(Date.now(),(state.libraryRevision ?? 0)+1);
  localStorage.setItem(storageKey, JSON.stringify(state));
  if (hostPreferences) publishLibrary();
}

function notify(message) {
  const node = document.querySelector('#notice');
  node.textContent = message;
  node.hidden = false;
  clearTimeout(noticeTimer);
  noticeTimer = setTimeout(() => { node.hidden = true; }, 2300);
}

function wcagOnAccent(hex) {
  const clean = String(hex ?? '').replace(/^#/, '');
  if (!/^[0-9a-fA-F]{6}$/.test(clean)) return '#000000';
  const lin = idx => {
    const c = parseInt(clean.slice(idx, idx + 2), 16) / 255;
    return c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
  };
  const lum = 0.2126 * lin(0) + 0.7152 * lin(2) + 0.0722 * lin(4);
  return (lum + 0.05) / 0.05 >= 1.05 / (lum + 0.05) ? '#000000' : '#ffffff';
}

function applyPreferences() {
  const raw = String(state.accent ?? '').trim();
  const preset = accents[raw];
  let accent, onAccent;
  if (preset) {
    [accent, onAccent] = preset;
  } else if (/^#[0-9a-fA-F]{6}$/.test(raw)) {
    accent = raw;
    onAccent = wcagOnAccent(raw);
  } else {
    [accent, onAccent] = accents.amber;
  }
  document.documentElement.style.setProperty('--accent', accent);
  document.documentElement.style.setProperty('--on-accent', onAccent);
  document.documentElement.lang = state.language;
  document.title = t('tab') + ' · Andromeda';
}

function stopNativeChat() {
  stopChat?.();
  stopChat = null;
}

const frameThumbs = (() => {
  try { return new Map(Object.entries(JSON.parse(localStorage.getItem('andromeda.frameThumbs') || '{}'))); } catch { return new Map(); }
})();
function frameThumbFor(creator) {
  for (const source of Object.values(creator.sources ?? {})) {
    const hit = frameThumbs.get(sourceUrl(source));
    if (hit && Date.now() - hit.at < 6 * 3600_000) return hit.data;
  }
  return null;
}
function saveFrameThumb(url, data) {
  frameThumbs.set(url, {data, at:Date.now()});
  for (const [key, value] of [...frameThumbs]) if (Date.now() - value.at > 6 * 3600_000) frameThumbs.delete(key);
  while (frameThumbs.size > 24) frameThumbs.delete(frameThumbs.keys().next().value);
  try { localStorage.setItem('andromeda.frameThumbs', JSON.stringify(Object.fromEntries(frameThumbs))); } catch {}
}
function profileFor(source) {
  return profiles.get(sourceUrl(source)) ?? {};
}

function watchingSource(creator, platform) {
  const source = creator.sources[platform];
  const data = profileFor(source);
  return source?.platform === 'youtube' && !source.video && data.video ? {...source, video:data.video} : source;
}

function highlightSource(creator) {
  const available = availablePlatforms(creator);
  const preference = creator.preferred;
  if (profileFor(creator.sources[preference]).live === true) return preference;
  return available.find(platform => profileFor(creator.sources[platform]).live === true) ?? preference;
}

function creatorDisplay(creator, platform) {
  const source = creator.sources[platform];
  const metadata = profileFor(source);
  const automatic = creator.autoName ?? (creator.name.toLowerCase() === source?.channel?.toLowerCase());
  return automatic && metadata.name ? metadata.name : creator.name;
}

function avatarMarkup(creator, platform, className = 'avatar') {
  const title = creatorDisplay(creator, platform);
  // Collect unique avatar URLs in priority order so broken images can fall back cleanly.
  const avatars = [...new Set(
    [creator.sources?.[platform], ...Object.values(creator.sources ?? {})]
      .filter(Boolean)
      .map(source => profileFor(source).avatar)
      .filter(Boolean)
  )];
  const primary = avatars[0];
  const fallbackAttr = avatars[1] ? ` data-fallback-src="${text(avatars[1])}"` : '';
  return `<span class="${className}" data-creator-id="${text(creator.id)}" aria-hidden="true"><span>${text(title.slice(0, 2).toUpperCase())}</span>${primary ? `<img src="${text(primary)}"${fallbackAttr} alt="" decoding="async">` : ''}</span>`;
}

function platformNames(creator) {
  return availablePlatforms(creator).map(key=>names[key]).join('  ·  ');
}

function combinedViewerTotal(creator) {
  let total = 0;
  let hasAny = false;
  for (const platform of availablePlatforms(creator)) {
    const data = profileFor(creator.sources[platform]);
    if (data.live === true && Number.isFinite(data.viewers)) {
      total += data.viewers;
      hasAny = true;
    }
  }
  return hasAny ? total : null;
}

function creatorCard(creator) {
  const platform = highlightSource(creator);
  const metadata = profileFor(creator.sources[platform]);
  const name = text(creatorDisplay(creator, platform));
  const available = availablePlatforms(creator);
  const live = available.some(key => profileFor(creator.sources[key]).live === true);
  const viewersTotal = combinedViewerTotal(creator);
  const count = viewersTotal !== null ? new Intl.NumberFormat(state.language, {notation:'compact'}).format(viewersTotal) : '';
  const frameThumb = frameThumbFor(creator);
  const picture = live && (metadata.thumbnail || frameThumb);
  const thumbFallbackAttr = live && metadata.thumbnail && frameThumb ? ` data-fallback-src="${text(frameThumb)}"` : '';
  const ytStreams = creator.sources.youtube ? (profileFor(creator.sources.youtube).streams?.length ?? 0) : 0;
  const subtitle = (live && metadata.title) ? metadata.title : platformNames(creator);
  const tagMarks = {
    live: '<svg viewBox="0 0 32 32" fill="currentColor" aria-hidden="true"><circle cx="16" cy="16" r="3.4"/><path d="M10.1 10.1a8.3 8.3 0 0 0 0 11.8l2-2a5.5 5.5 0 0 1 0-7.8l-2-2Zm11.8 0-2 2a5.5 5.5 0 0 1 0 7.8l2 2a8.3 8.3 0 0 0 0-11.8ZM6.1 6.1a14 14 0 0 0 0 19.8l2-2a11.1 11.1 0 0 1 0-15.8l-2-2Zm19.8 0-2 2a11.1 11.1 0 0 1 0 15.8l2 2a14 14 0 0 0 0-19.8Z"/></svg>',
    offline: '<svg viewBox="0 0 32 32" fill="currentColor" aria-hidden="true"><path d="M21.5 21.8A10.5 10.5 0 0 1 10.8 6.3 11.5 11.5 0 1 0 25.7 21a10.4 10.4 0 0 1-4.2.8Z"/></svg>',
    streams: '<svg viewBox="0 0 32 32" fill="currentColor" aria-hidden="true"><path d="M5 6h17a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2Zm5.6 4.2v6.6l6-3.3-6-3.3ZM9 24.5h15.2a2.8 2.8 0 0 0 2.8-2.8V10.5h-2.8v11.2H9v2.8Z" fill-rule="evenodd"/></svg>',
    kick: '<svg viewBox="0 0 32 32" fill="currentColor" aria-hidden="true"><path d="M7 5h6.5v7.2L20.2 5H26l-7.8 8.3L26.4 27h-6l-6.9-9.1V27H7V5Z"/></svg>',
    twitch: '<svg viewBox="0 0 32 32" fill="currentColor" aria-hidden="true"><path d="M6.5 4H26v13.2l-5.2 5.2h-4.6l-3.7 3.7V22.4H6.5V4Zm4 3.5v11.4h4.5v2.6l2.6-2.6h4.9V7.5h-12Zm8 2.7h2.7v5.2h-2.7v-5.2Zm-4.8 0h2.7v5.2h-2.7v-5.2Z" fill-rule="evenodd"/></svg>',
    youtube: '<svg viewBox="0 0 32 32" fill="currentColor" aria-hidden="true"><path d="M11 7.5 26 16 11 24.5v-17Z"/></svg>',
  };
  const tagMark = kind => tagMarks[kind] ?? '';
  const platformBadges = available.map(key => {
    const isPlatLive = profileFor(creator.sources[key]).live === true;
    return `<span class="plat-badge plat-${key}${isPlatLive ? ' is-live' : ''}"><span>${text(names[key])}</span>${tagMark(key)}</span>`;
  }).join('');
  const streamsBadge = live && ytStreams > 1
    ? `<span class="streams-pill"><span>${ytStreams} ${state.language === 'fr' ? 'FLUX' : 'STREAMS'}</span>${tagMark('streams')}</span>`
    : '';
  const statusPill = live
    ? `<span class="status-pill is-live"><span>LIVE${count ? ` · ${text(count)}` : ''}</span>${tagMark('live')}</span>${streamsBadge}`
    : `<span class="status-pill is-offline"><span>${state.language === 'fr' ? 'HORS LIGNE' : 'OFFLINE'}</span>${tagMark('offline')}</span>`;
  return `<article class="creator-card${live ? ' is-live' : ' is-offline'}">
    <button class="creator-open" data-action="watch" data-id="${text(creator.id)}">
      <div class="creator-art">
        ${picture ? `<img alt="" loading="lazy" decoding="async" src="${text(picture)}"${thumbFallbackAttr}>` : avatarMarkup(creator, platform)}
        <div class="art-scrim" aria-hidden="true"></div>
        <div class="art-top-left">${statusPill}</div>
        <div class="art-bottom-right">${platformBadges}</div>
        <span class="watch-play">${icon('play')}</span>
      </div>
      <div class="creator-footer">
        ${avatarMarkup(creator, platform)}
        <div class="creator-meta">
          <strong>${name}</strong>
          <small>${text(subtitle)}</small>
        </div>
      </div>
    </button>
    <button class="quiet edit" data-action="channels" aria-haspopup="menu" aria-expanded="false" data-id="${text(creator.id)}" aria-label="${t('edit')} ${name}">${icon('more')}</button>
  </article>`;
}

// Use channel URLs so visibility survives new live IDs and group changes.
function visibilityKey(source) {
  return sourceUrl(source.channel ? {...source,video:undefined} : source);
}
function visibilityKeys(row) {
  return Object.values(row.sources).map(visibilityKey);
}
function hiddenChannel(row) {
  return visibilityKeys(row).some(key=>state.hiddenChannels?.[key]);
}
function toggleVisibility(row) {
  const hidden=hiddenChannel(row);
  state.hiddenChannels ??= {};
  for (const key of visibilityKeys(row)) {
    if (hidden) delete state.hiddenChannels[key];
    else state.hiddenChannels[key]=true;
  }
  // Keep followed channels restorable even when the live feed drops them.
  state.hiddenFollows ??= {};
  for (const member of row.members ?? [row]) {
    if (!member.fromFeed) continue;
    if (hidden) delete state.hiddenFollows[member.id];
    else state.hiddenFollows[member.id]=member;
  }
  save();
  renderLibraryContent();
}

function normCreatorName(value) {
  return String(value ?? '').toLowerCase().replace(/^@/, '').replace(/[^a-z0-9]/g, '');
}

function sameChannel(a,b) {
  if (!a || !b || a.platform !== b.platform) return false;
  if (a.channelId && b.channelId && a.channelId === b.channelId) return true;
  if (!a.channel || !b.channel) return false;
  if (a.channel.startsWith('channel/') || b.channel.startsWith('channel/')) {
    const idA = a.channel.startsWith('channel/') ? a.channel.slice(8) : a.channelId;
    const idB = b.channel.startsWith('channel/') ? b.channel.slice(8) : b.channelId;
    if (idA && idB && idA === idB) return true;
    return a.channel === b.channel;
  }
  return a.channel.toLowerCase() === b.channel.toLowerCase();
}

function separateCreators() {
  const all = [...state.creators];
  const feeds = new Map(followed);
  if (page==='settings') {
    for (const row of Object.values(state.hiddenFollows ?? {})) {
      if (hiddenChannel(row) && !feeds.has(row.id)) feeds.set(row.id,row);
    }
  }
  for (const creator of feeds.values()) {
    const platform = creator.preferred;
    const source = creator.sources[platform];
    const feedMeta = profileFor(source);
    const feedNameKey = normCreatorName(feedMeta.name || creator.name);
    const duplicate = all.some(item=>{
      const other = item.sources[platform];
      if (!other) return false;
      const otherMeta = profileFor(other);
      if (source.video && (other.video === source.video || otherMeta.video === source.video)) return true;
      if (sameChannel(source, other)) return true;
      if (other.platform === 'youtube' && otherMeta.streams?.some(s=>s.video===source.video)) return true;
      if (feedNameKey && feedNameKey === normCreatorName(otherMeta.name || item.name)) return true;
      return false;
    });
    if (!duplicate && (feedMeta.live === true || (page==='settings' && hiddenChannel(creator)))) all.push(creator);
  }
  return all;
}

let cards = new Map();

function compatible(a,b) {
  return availablePlatforms(b).every(platform=>!a.sources[platform]);
}

function handles(creator) {
  return Object.values(creator.sources).flatMap(source=>{
    if (!source.channel || (source.platform==='youtube' && !source.channel.startsWith('@'))) return [];
    return [source.channel.replace(/^@/,'').toLowerCase()];
  });
}

function joined(a,b) {
  const sources = {...a.sources,...b.sources};
  const members = [...(a.members ?? [a]), ...(b.members ?? [b])];
  const key = Object.values(sources).map(s=>s.platform+':'+(s.channel || s.video)).sort().join('|');
  const choice = state.groupVideo?.[key] ?? a.videoChoice ?? b.videoChoice;
  return {...a, sources, members, key, preferred:choice ?? a.preferred, videoChoice:choice};
}

function libraryCreators() {
  const rows=[];
  for (const creator of separateCreators()) {
    const keys=handles(creator);
    const existing=state.autoGroup===false || creator.separate ? -1 : rows.findIndex(row=>
      !row.separate && compatible(row,creator) && handles(row).some(handle=>keys.includes(handle)));
    if (existing<0) rows.push(creator);
    else rows[existing]=joined(rows[existing],creator);
  }
  cards=new Map(rows.map(row=>[row.id,row]));
  return rows;
}

function channelMenu(creator,trigger) {
  if (!creator) return;
  const choices=[...cards.values()].filter(other=>compatible(creator,other));
  const name=row=>creatorDisplay(row,highlightSource(row));
  const id=text(creator.id);
  const menu=document.createElement('div');
  menu.id='channel-menu';
  menu.popover='auto';
  menu.setAttribute('role','menu');
  menu.setAttribute('aria-label',name(creator));
  const item=(action,key)=>`<button role="menuitem" data-action="${action}" data-id="${id}">${t(key)}</button>`;
  menu.innerHTML=`
    ${!creator.members && !creator.fromFeed ? item('edit','edit') : ''}
    ${creator.members ? item('keep-group','keepGroup') : ''}
    ${creator.members || creator.originals ? item('separate','separate') : ''}
    ${item('visibility',hiddenChannel(creator)?'restore':'hideChannel')}
    ${choices.length ? `<div class="combine-label">${t('combineWith')}</div>
      ${choices.map(other=>`<button role="menuitem" class="channel-choice" data-action="combine" data-id="${id}" data-other="${text(other.id)}">
        ${avatarMarkup(other,highlightSource(other))}<span><strong>${text(name(other))}</strong><small>${text(platformNames(other))}</small></span>
      </button>`).join('')}` : ''}`;
  trigger.parentElement.append(menu);
  trigger.setAttribute('aria-expanded','true');
  menu.addEventListener('beforetoggle',event=>{
    if (event.newState==='closed') {
      trigger.setAttribute('aria-expanded','false');
      queueMicrotask(()=>menu.remove());
    }
  });
  bindMenu(menu,trigger);
  menu.showPopover({source:trigger});
}

function savedChannel(row) {
  if (!row.fromFeed) return row;
  const source={...row.sources[row.preferred]};
  if (source.channel) delete source.video;
  return {id:crypto.randomUUID(),name:creatorDisplay(row,row.preferred),preferred:row.preferred,
    autoName:true,sources:{[row.preferred]:source}};
}

function combineCards(a,b) {
  if (!a || !b || !compatible(a,b)) return;
  saveGroup(joined(a,b));
}

function saveGroup(group) {
  const originals=group.members.flatMap(row=>row.originals ?? [savedChannel(row)]);
  const ids=new Set(group.members.map(row=>row.id));
  const sources=Object.assign({},...originals.map(row=>row.sources));
  state.creators=state.creators.filter(row=>!ids.has(row.id));
  const savedId = crypto.randomUUID();
  const defaults = state.sourceDefaults?.[group.key];
  if (defaults) state.sourceDefaults[savedId] = defaults;
  state.creators.push({id:savedId,name:group.name,autoName:group.autoName,sources,originals,
    preferred:group.preferred,videoChoice:group.videoChoice,separate:true});
  save();
  dialog.close();
  renderLibrary();
  refreshProfiles();
}

function separateCards(group) {
  const originals=group.originals ?? group.members?.map(savedChannel);
  if (!originals) return;
  const ids=new Set([group.id,...originals.map(row=>row.id)]);
  state.creators=state.creators.filter(row=>!ids.has(row.id));
  state.creators.push(...originals.map(row=>({...row,separate:true})));
  save();
  dialog.close();
  renderLibrary();
  refreshProfiles();
}

function renderSyncState() {
  const button = document.querySelector('[data-action="sync-feeds"]');
  if (button) {
    button.disabled = syncing;
    button.textContent = t(syncing?'loadingFeeds':'syncFeeds');
  }
  for (const [platform,status] of feedStatus) {
    const node=document.querySelector('[data-feed="'+platform+'"]');
    if (node) {
      const count = [...followed.values()].filter(c=>c.preferred===platform && !hiddenChannel(c) && profileFor(c.sources[platform]).live===true).length;
      node.textContent = status === 'ok' ? t('linksFound')+' · '+count : status;
    }
  }
}

async function syncFeeds() {
  if (!desktop || syncing || selected || inactive()) return;
  syncing = true;
  renderSyncState();
  try {
    await Promise.all(platforms.map(async platform => {
      if (selected || inactive()) return;
      const result = await desktop.following(platform).catch(()=>({status:'error'}));
      if (selected || inactive()) return;
      const channels = result.channels ?? [];
      if (result.status !== 'error') {
        for (const [id,item] of followed) if (item.preferred===platform) followed.delete(id);
      }
      if (result.metadata && typeof result.metadata === 'object') {
        for (const [url, meta] of Object.entries(result.metadata)) {
          if (meta && typeof meta === 'object') {
            const prev = profiles.get(url);
            profiles.set(url, {
              ...prev,
              ...meta,
              avatar: meta.avatar || prev?.avatar || null,
              thumbnail: meta.live ? (meta.thumbnail || prev?.thumbnail || null) : meta.thumbnail,
            });
          }
        }
      }
      for (const source of channels) {
        const id = 'feed-'+sourceUrl(source);
        followed.set(id,{id,preferred:platform,sources:{[platform]:source},name:source.channel || names[platform],autoName:true,fromFeed:true});
      }
      feedStatus.set(platform,result.status==='ok' ? 'ok' : t(({signin:'signin',empty:'emptyFeed',error:'feedError'})[result.status]));
      renderSyncState();
      if (!selected && !document.querySelector('#creator-list :focus, #channel-menu:popover-open')) renderLibraryContent();
      // If fast API already hydrated metadata for every channel on this platform, skip redundant network round-trip.
      const needsMeta = channels.some(source => {
        const p = profiles.get(sourceUrl(source));
        return !p || !p.avatar || (p.live && !p.thumbnail);
      });
      if (!selected && needsMeta) await refreshProfiles(false);
    }));
  } finally {
    syncing=false;
    renderSyncState();
  }
}

function renderLibraryContent() {
  const library = document.querySelector('#creator-list');
  if (!library) return;
  const all = libraryCreators();
  const rows = page==='settings' ? all : all.filter(row=>!hiddenChannel(row));
  if (page === 'settings') {
    const query = document.querySelector('#creator-search').value.trim().toLowerCase();
    const onlyHidden=document.querySelector('[data-action=hidden-only]').getAttribute('aria-pressed')==='true';
    document.querySelector('#hidden-count').textContent=rows.filter(hiddenChannel).length;
    const filtered = rows.filter(row=>!onlyHidden || hiddenChannel(row)).filter(row => [row.name, creatorDisplay(row,highlightSource(row)), ...handles(row)]
      .some(name=>name.toLowerCase().includes(query)));
    library.innerHTML = filtered.map(defaultRow).join('') || `<p class="muted">${t(query?'noCreator':onlyHidden?'nothingHidden':'empty')}</p>`;
    return;
  }
  const onAir = rows
    .filter(creator => availablePlatforms(creator).some(key => profileFor(creator.sources[key]).live === true))
    .sort((a, b) => (combinedViewerTotal(b) ?? -1) - (combinedViewerTotal(a) ?? -1));
  const others = rows.filter(creator => !onAir.includes(creator));
  const headSlot = document.querySelector('#live-head-title');
  if (headSlot) {
    if (onAir.length || !rows.length) {
      headSlot.innerHTML = state.language === 'fr'
        ? `<span class="live-head-dot"></span><span class="live-head-red">En direct</span>`
        : `<span class="live-head-dot"></span><span class="live-head-red">Live</span><span class="live-head-white">Now</span>`;
    } else {
      headSlot.innerHTML = `<span class="live-head-muted">${t('offline')}</span>`;
    }
  }
  if (all.length && !rows.length) {
    library.innerHTML = `<div class="library-empty">${icon('eyeOff')}<h2>${t('allHidden')}</h2><p class="muted">${t('restoreHelp')}</p></div>`;
    return;
  }
  if (!rows.length) {
    library.innerHTML = `<div class="library-empty"><img src="/assets/andromeda-icon.svg" alt=""><h2>${t('empty')}</h2><p class="muted">${t('intro')}</p><button class="primary" data-action="add">＋ ${t('add')}</button></div>`;
    return;
  }
  const liveGrid = onAir.length
    ? `<section class="creators-section"><div class="grid">${onAir.map(creatorCard).join('')}</div></section>`
    : '';
  const offlineSection = others.length
    ? `<section class="creators-section">
        ${onAir.length ? `<div class="collection-heading"><h2>${t('offline')}</h2></div>` : ''}
        <div class="grid">${others.map(creatorCard).join('')}</div>
      </section>`
    : '';
  library.innerHTML = liveGrid + offlineSection;
}

function defaultKey(creator) {
  return creator.key ?? creator.id;
}

function sourceDefaults(creator) {
  const saved = state.sourceDefaults?.[defaultKey(creator)] ?? {};
  const available = availablePlatforms(creator);
  return {
    video: available.includes(saved.video) ? saved.video : '',
    chat: available.includes(saved.chat) ? saved.chat : ''
  };
}

function sourceText(row,kind) {
  const defaults=sourceDefaults(row);
  if (defaults[kind]) return names[defaults[kind]];
  const automatic=kind==='video' ? highlightSource(row) : defaultChat(row,defaults.video || highlightSource(row));
  return t('automatic')+' · '+names[automatic];
}

function defaultRow(row) {
  const platform=highlightSource(row);
  const hidden=hiddenChannel(row);
  const name=text(creatorDisplay(row,platform));
  const id=text(row.id);
  const picker=kind=>`<button class="source-picker" data-action="pick-source" data-id="${id}" data-kind="${kind}" aria-haspopup="dialog">
    <span><small>${t(kind==='video'?'defaultVideo':'defaultChat')}</small>${sourceText(row,kind)}</span>${icon('down')}</button>`;
  return `<section class="creator-default${hidden?' is-hidden':''}">
    <div class="channel-summary">${avatarMarkup(row,platform)}<div><h2>${name}</h2><small>${platformNames(row)}</small></div></div>
    <div class="channel-tools">
      <button class="quiet" data-action="visibility" data-id="${id}" title="${t(hidden?'restore':'hideChannel')}" aria-label="${t(hidden?'restore':'hideChannel')} · ${name}">${icon(hidden?'eyeOff':'viewers')}</button>
      <button class="quiet" data-action="channels" aria-haspopup="menu" aria-expanded="false" data-id="${id}" aria-label="${t('edit')} · ${name}">${icon('more')}</button>
    </div>
    <div class="source-pickers">${picker('video')}${picker('chat')}</div>
  </section>`;
}

function sourcePicker(row,kind) {
  const current=sourceDefaults(row)[kind];
  const label=t(kind==='video'?'defaultVideo':'defaultChat');
  showDialog(label,`<p class="muted">${text(creatorDisplay(row,highlightSource(row)))}</p>
    <div class="quality-options">${['',...availablePlatforms(row)].map(value=>`
      <button class="quality-option" data-action="default-source" data-id="${text(row.id)}" data-kind="${kind}" data-value="${value}" aria-pressed="${value===current}">
        ${value ? names[value] : t('automatic')}<span class="quality-indicator"></span>
      </button>`).join('')}</div>`);
  dialog.querySelector('[aria-pressed=true]').focus();
}

function renderDefaults() {
  app.innerHTML = `<div class="creator-settings">
    <div class="section-head"><h1>LIVE</h1><button data-action="accounts">${icon('user')}${t('accounts')}</button></div>
    <label class="switch-row">${t('autoGroup')}<input role="switch" type="checkbox" id="auto-group" ${state.autoGroup!==false?'checked':''}></label>
    <label class="switch-row">${t('showChatDefault')}<input role="switch" type="checkbox" id="default-sidebar" ${state.sidebarVisible?'checked':''}></label>
    <label class="switch-row">${t('blockMouse')}<input role="switch" type="checkbox" id="block-mouse" ${state.blockMouse!==false?'checked':''}></label>
    <div class="section-head channels-title"><h2>${t('channels')}</h2><button class="quiet" data-action="add">${icon('plus')}${t('add')}</button></div>
    <div class="channel-search">
      <label>${icon('search')}<input type="search" id="creator-search" aria-label="${t('findCreator')}" placeholder="${t('findCreator')}"></label>
      <button data-action="hidden-only" aria-pressed="false">${icon('eyeOff')}${t('hidden')} <span id="hidden-count"></span></button>
    </div>
    <div id="creator-list"></div>
  </div>`;
  document.querySelector('#creator-search').addEventListener('input',renderLibraryContent);
  renderLibraryContent();
}

function renderLibrary() {
  stopNativeChat();
  if (desktop) { videoRevision++; videoControl = null; surfaceObserver.disconnect(); void desktop.stop(); }
  selected = null;
  if (page === 'hidden') { app.replaceChildren(); return; }
  if (page === 'settings') return renderDefaults();
  app.innerHTML = `<div class="shell">
    ${hostPreferences ? '' : `<header class="topbar"><div class="brand">
      <img alt="" src="/assets/andromeda-icon.svg">
      <img alt="Andromeda" src="/assets/andromeda-wordmark.svg">
    </div><div class="actions">
      <button class="quiet" data-action="settings">${t('settings')}</button>
      <button class="quiet" data-action="accounts">${t('accounts')}</button>
    </div></header>`}
    <section class="library">
      <div class="section-head"><h1 id="live-head-title" class="live-head-title"><span class="live-head-dot"></span>${state.language === 'fr' ? '<span class="live-head-red">En direct</span>' : '<span class="live-head-red">Live</span><span class="live-head-white">Now</span>'}</h1><div class="actions">
        <button data-action="manage" popovertarget="manage-menu" aria-haspopup="menu">${t('manage')}${icon('down')}</button>
        <button data-action="add">${icon('plus')}${t('add')}</button>
      </div></div>
      <div id="manage-menu" popover="auto" role="menu" aria-label="${t('manage')}">
        ${desktop ? `<button role="menuitem" data-action="sync-feeds">${t('syncFeeds')}</button>` : ''}
        <button role="menuitem" data-action="import">${t('import')}</button>
        <button role="menuitem" data-action="accounts">${t('accounts')}</button>
      </div>
      <div id="creator-list"></div>
    </section></div>`;
  bindMenu(document.querySelector('#manage-menu'),document.querySelector('[data-action="manage"]'));
  renderLibraryContent();
  renderSyncState();
}

function bindMenu(menu,manage) {
  menu.addEventListener('toggle',()=>{
    if (menu.matches(':popover-open')) menu.querySelector('button:enabled')?.focus({preventScroll:true});
  });
  menu.addEventListener('click',event=>{
    if (!event.target.closest('button:enabled')) return;
    menu.hidePopover();
    manage.focus({preventScroll:true});
  });
  menu.addEventListener('keydown',event=>{
    if (event.key==='Tab' || event.key==='Escape') {
      if (event.key==='Escape') event.preventDefault();
      menu.hidePopover();
      manage.focus({preventScroll:true});
      return;
    }
    if (!event.key.startsWith('Arrow')) return;
    event.preventDefault();
    event.stopPropagation();
    const items = [...menu.querySelectorAll('button:enabled')];
    const step = event.key==='ArrowDown' ? 1 : event.key==='ArrowUp' ? -1 : 0;
    items[(items.indexOf(document.activeElement)+step+items.length)%items.length]?.focus();
  });
}

async function localApi(path, body) {
  const response = await fetch('/api/' + path, {method:'POST', headers:{'Content-Type':'application/json'}, body:JSON.stringify(body)});
  if (!response.ok) throw new Error('Local request failed');
  return response.json();
}

async function refreshProfiles(force = false) {
  if ((!state.creators.length && !followed.size) || inactive()) return;
  if (refreshInProgress) {
    refreshQueued = true;
    return;
  }
  refreshInProgress = true;
  try {
    const sources = [...new Map([...state.creators,...followed.values(),...(selected ? [selected] : [])].flatMap(creator => Object.values(creator.sources)).map(source => [sourceUrl(source), source])).values()];
    for (let offset=0; offset<sources.length; offset+=24) {
      const current = sources.slice(offset,offset+24);
      const result = await localApi('profiles', current.map(source => ({
        url:sourceUrl(source),
        channelUrl:source.channel && source.platform === 'youtube' ? sourceUrl({...source, video:undefined}) : undefined,
        force,
      })));
      for (const [index, source] of current.entries()) {
        const url = sourceUrl(source);
        const before = profiles.get(url);
        const after = result[index];
        if (before?.live === false && after?.live === true && !state.hiddenChannels?.[visibilityKey(source)]) notify((after.name ?? source.channel) + ' · ' + t('liveNow') + ' · ' + names[source.platform]);
        if (after?.name || after?.avatar || typeof after?.live === 'boolean') {
          profiles.set(url, {
            ...before,
            ...after,
            avatar: after.avatar || before?.avatar || null,
            thumbnail: after.live ? (after.thumbnail || before?.thumbnail || null) : after.thumbnail,
          });
        }
      }
      if (!selected && !document.querySelector('#creator-list :focus, #channel-menu:popover-open')) {
        renderLibraryContent();
      } else if (!selected) {
        for (const el of document.querySelectorAll('#creator-list .avatar[data-creator-id]')) {
          if (el.querySelector('img')) continue;
          const creator = libraryCreators().find(c => c.id === el.dataset.creatorId);
          if (!creator) continue;
          const avatars = [...new Set(
            [creator.sources?.[highlightSource(creator)], ...Object.values(creator.sources ?? {})]
              .filter(Boolean)
              .map(source => profileFor(source).avatar)
              .filter(Boolean)
          )];
          if (!avatars.length) continue;
          const img = document.createElement('img');
          img.src = avatars[0];
          img.alt = '';
          img.decoding = 'async';
          if (avatars[1]) img.dataset.fallbackSrc = avatars[1];
          el.append(img);
        }
      }
    }
    if (selected) {
      syncStageIdentity();
      if (!desktop && !document.querySelector('#video-surface iframe, #video-surface .sdk-player') && watchingSource(selected, watching)?.video) syncVideo();
      if (document.querySelector('#chat-surface')?.dataset.key === 'none' && watchingSource(selected, chatOverride ?? defaultChat(selected, watching))?.video) syncChat();
    }
  } catch {
    // The saved library remains available when a metadata provider cannot be reached.
  } finally {
    refreshInProgress = false;
    renderSyncState();
    if (refreshQueued) {
      refreshQueued = false;
      queueMicrotask(refreshProfiles);
    }
  }
}

function options(values, current) {
  return values.map(value => `<option value="${value}" ${value === current ? 'selected' : ''}>${names[value]}</option>`).join('');
}

const icons = {
  down:'<path d="m6 9 6 6 6-6"/>',
  plus:'<path d="M12 5v14M5 12h14"/>',
  search:'<circle cx="10" cy="10" r="7"/><path d="m15 15 6 6"/>',
  user:'<circle cx="12" cy="8" r="4"/><path d="M4 21v-2q0-5 8-5t8 5v2"/>',
  more:'<path d="M5 12h.01M12 12h.01M19 12h.01" stroke-width="3.2"/>',
  eyeOff:'<path d="m3 3 18 18M9 5.5Q16 4 22 12l-3 4M6 7Q4 8 2 12q5 8 14 6M10 10a3 3 0 0 0 4 4"/>',
  back: '<path d="M20 12H4M11 5l-7 7 7 7" stroke-width="2.2"/>',
  play: '<path d="M8 5v14l12-7z" fill="currentColor" stroke="none"/>',
  pause: '<path d="M8 5v14m8-14v14" stroke-width="3.5"/>',
  streams: '<rect x="3" y="3" width="7" height="7" rx="1.5"/><rect x="14" y="3" width="7" height="7" rx="1.5"/><rect x="3" y="14" width="7" height="7" rx="1.5"/><rect x="14" y="14" width="7" height="7" rx="1.5"/>',
  source: '<rect x="3" y="4" width="18" height="6.5" rx="1.8"/><rect x="3" y="13.5" width="18" height="6.5" rx="1.8"/><circle cx="7" cy="7.25" r="0.9" fill="currentColor" stroke="none"/><circle cx="7" cy="16.75" r="0.9" fill="currentColor" stroke="none"/>',
  quality: '<rect x="3" y="5" width="18" height="14" rx="3"/><path d="M7 10v4m3-4v4m-3-2h3m4-2h1.5a2 2 0 0 1 0 4H14z"/>',
  viewers: '<path d="M2 12s3.6-5 10-5 10 5 10 5-3.6 5-10 5-10-5-10-5Z"/><circle cx="12" cy="12" r="2"/>',
  chat: '<path d="M21 12a8 8 0 0 1-8 8H5l1.5-3A8 8 0 1 1 21 12zM9 12h.01m4 0h.01m4 0h.01"/>',
  speaker: '<path d="M3 9v6h4l5 4V5L7 9zm12 1a3 3 0 0 1 0 4m2-7a7 7 0 0 1 0 10"/>',
  muted: '<path d="M3 9v6h4l5 4V5L7 9zm13 1 5 5m0-5-5 5"/>',
  pointer: '<path d="m5 3 13 10-6 .8-2.3 5.7zM4 21 20 5"/>',
  keyboard: '<rect x="3" y="6" width="18" height="12" rx="2"/><path d="M7 10h.01m3 0h.01m4 0h.01m3 0h.01M8 14h8"/>',
  reload: '<path d="M4 10a8 8 0 1 1 1.5 7M4 4v6h6"/>',
  fullscreen: '<path d="M8 4H4v4m12-4h4v4M4 16v4h4m12-4v4h-4"/>',
  exit: '<path d="M4 8h4V4m12 4h-4V4M4 16h4v4m12-4h-4v4"/>',
  settings: '<path d="M9 3h6l.8 2.8 2.7 1.5 2.9-.6 2 4-2 2.1v2.9l2 2.1-2 4-2.9-.6-2.7 1.5-.8 2.8H9l-.8-2.8-2.7-1.5-2.9.6-2-4 2-2.1v-2.9l-2-2.1 2-4 2.9.6 2.7-1.5z" transform="translate(3 1) scale(.75)"/><circle cx="12" cy="12" r="2.7"/>',
};

function icon(name) {
  return `<svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">${icons[name]}</svg>`;
}

function hudButton(action, label, glyph, className = '') {
  return `<button class="hud-button ${className}" data-action="${action}" aria-label="${text(label)}" title="${text(label)}">${icon(glyph)}</button>`;
}

function playCreator(creator, platform, chat) {
  watching = platform;
  if (!desktop && state.accountViewing && openAccountStream(creator)) return;
  chatOverride = chat || null;
  showChat = state.sidebarVisible ?? !desktop;
  hideVideoPointer = false;
  renderStage(creator);
  if (desktop || watching === 'twitch' || watching === 'kick') void setViewingFullscreen(true, true);
  refreshProfiles();
}

function channelStreams(source) {
  const result = new Map();
  const profile = profileFor(source);
  for (const stream of profile.streams ?? []) result.set(stream.video,stream);
  // The subscriptions feed can include broadcasts missing from the public grid.
  for (const candidate of [source, ...[...followed.values()].map(row=>row.sources.youtube)]) {
    if (!sameChannel(candidate,source)) continue;
    const data = profileFor(candidate);
    const video = candidate.video || data.video;
    if (data.live && video && data.title) result.set(video,{...data,video});
  }
  return [...result.values()];
}

async function watchCreator(creator) {
  const defaults = sourceDefaults(creator);
  const highlighted = highlightSource(creator);
  const platform = defaults.video || (profileFor(creator.sources[highlighted]).live === true ? highlighted : creator.videoChoice ?? highlighted);
  const source = creator.sources[platform];
  if (platform !== 'youtube' || !source.channel) return playCreator(creator,platform,defaults.chat);

  // A card can be clicked while the first background refresh is still running.
  const url = sourceUrl(source);
  if (!profiles.has(url)) {
    const [data] = await localApi('profiles',[{url,channelUrl:visibilityKey(source)}]).catch(()=>[]);
    if (selected || inactive() || page !== 'library' || dialog.open || !cards.has(creator.id)) return;
    if (data) profiles.set(url,data);
  }
  const streams = channelStreams(source);
  if (streams.length < 2) return playCreator(creator,platform,defaults.chat);

  showStreamPicker(creator,streams,stream=>{
    playCreator(withBroadcast(creator,stream),platform,defaults.chat);
  });
}

function withBroadcast(creator,stream) {
  // Keep the channel for refreshed choices, and pin video and chat only for this session.
  const channel = creator.streamChannel ?? creator.sources.youtube;
  const youtube = {...channel,video:stream.video};
  const {name,avatar} = profileFor(channel);
  profiles.set(sourceUrl(youtube),{name,avatar,...stream});
  return {...creator,streamChannel:channel,sources:{...creator.sources,youtube}};
}

function playerStreams() {
  const channel = selected?.streamChannel ?? selected?.sources.youtube;
  return watching === 'youtube' && channel?.channel ? channelStreams(channel) : [];
}

function showStreamPicker(creator,streams,onChoose,current) {
  showDialog(t('chooseStream'),`<p class="stream-channel">${text(creatorDisplay(creator,'youtube'))}</p>
    <div class="stream-options">${streams.map(stream=>`<button type="button" class="stream-option"
      ${stream.video===current ? 'aria-current="true"' : ''}>
      ${stream.thumbnail ? `<img alt="" src="${text(stream.thumbnail)}">` : ''}
      <span>${text(stream.title)}</span>
      ${stream.video===current ? icon('play') : ''}
    </button>`).join('')}</div>`);
  const options = dialog.querySelectorAll('.stream-option');
  options.forEach((button,index)=>button.addEventListener('click',()=>{
    dialog.close();
    if (streams[index].video !== current) onChoose(streams[index]);
  }));
  (dialog.querySelector('.stream-option[aria-current]') ?? options[0]).focus();
}

function openAccountStream(creator) {
  const source = watchingSource(creator, watching);
  if (!source) return false;
  const url = new URL(sourceUrl(source));
  if (source.platform === 'kick') url.hash = 'andromeda-watch';
  location.assign(url.href);
  return true;
}

function showingKickWatchPage() {
  return watching === 'kick' && selected?.kickWatchPage === true;
}

function renderStage(creator) {
  stopNativeChat();
  if (!availablePlatforms(creator).includes(watching)) watching = creator.preferred;
  selected = creator;
  app.innerHTML = `<section class="stage${hostPreferences ? ' managed-stage' : ''}">
    <header class="stage-head">
      <div class="row stage-identity">${hudButton('back', t('back'), 'back', 'stage-back')}<div class="row" id="stage-label"></div></div>
    </header>
    <div class="stage-grid">
      <section class="video">
        <div id="video-surface" class="surface"></div>
        <div class="cinema-hud" role="toolbar" tabindex="-1" aria-label="${t('playback')}">
          <div class="cinema-hud-left"><div id="player-control-set"></div><button type="button" id="hud-live" class="hud-live" data-action="reload" title="${t('reload')}" aria-label="${t('statusLive')}" hidden><span class="live-dot"></span>${t('statusLive')}</button><div id="player-audio" hidden>${hudButton('toggle-audio', t('unmute'), 'muted')}</div><span id="player-time" class="player-time" hidden></span></div>
          <div class="cinema-hud-right">
            <div id="player-streams" hidden>${hudButton('switch-stream', t('switchStream'), 'streams')}</div>
            ${hudButton('live-sources', t('sourcesBtn'), 'source')}
            <div id="player-quality" hidden>${hudButton('quality', t('quality'), 'quality')}</div>
            ${hostPreferences ? '' : hudButton('hide-pointer', t('hidePointer'), 'pointer')}
            <div id="kick-keyboard" hidden>${hudButton('kick-keyboard', t('kickKeyboard'), 'keyboard')}</div>
            ${hudButton('toggle-chat', t('hide'), 'chat')}
            ${hudButton('reload', t('reload'), 'reload')}
            ${hostPreferences ? '' : hudButton('fullscreen', t('fullscreen'), 'fullscreen')}
          </div>
        </div>
      </section>
      <aside class="chat" aria-label="${t('chat')}">
        <div class="chat-head"><h2>${t('chat')}</h2><div id="viewer-count" class="viewer-count" hidden></div></div>
        <div id="chat-surface" class="surface"></div>
      </aside>
    </div>
  </section>`;
  document.querySelector('#video-surface').addEventListener('pointerleave', () => {
    if (!kickPointerUntilExit || watching !== 'kick' || !document.fullscreenElement) return;
    kickPointerUntilExit = false;
    hideVideoPointer = true;
    syncPointerControl();
  });
  syncFullscreenButton();
  setChatVisible();
  syncVideo();
  syncChat();
}

function frameInto(container, url, title, isVideo, kickWatchPage = false) {
  if (container.firstElementChild?.getAttribute('src') === url) return;
  const frame = document.createElement('iframe');
  frame.src = url;
  frame.title = title;
  if (isVideo) frame.allow = 'autoplay; encrypted-media; picture-in-picture; web-share';
  if (kickWatchPage) frame.setAttribute('sandbox', 'allow-scripts allow-same-origin allow-forms allow-storage-access-by-user-activation');
  frame.referrerPolicy = 'strict-origin-when-cross-origin';
  container.replaceChildren(frame);
}

function playerControls() {
  const container = document.querySelector('#player-control-set');
  if (!container) return;
  const quality = document.querySelector('#player-quality');
  quality.hidden = !desktop && watching !== 'twitch';
  const audio = document.querySelector('#player-audio');
  audio.hidden = !desktop && watching !== 'twitch';
  const audioButton = audio.firstElementChild;
  const muted = videoControl?.muted?.() ?? true;
  audioButton.disabled = !videoControl;
  audioButton.innerHTML = icon(muted ? 'muted' : 'speaker');
  audioButton.title = t(muted ? 'unmute' : 'mute');
  audioButton.setAttribute('aria-label', audioButton.title);
  document.querySelector('#kick-keyboard').hidden = Boolean(desktop) || !showingKickWatchPage();
  quality.firstElementChild.disabled = desktop ? !videoControl : !videoControl?.qualities;
  syncPointerControl();
  if (!desktop && watching === 'kick') {
    container.replaceChildren();
    return;
  }
  if (!container.firstElementChild) {
    container.innerHTML = hudButton('toggle-play', t('play'), 'play', 'hud-primary');
  }
  const play = videoControl?.paused() === false ? 'pause' : 'play';
  const toggle = container.firstElementChild;
  toggle.innerHTML = icon(play);
  toggle.setAttribute('aria-label', t(play));
  toggle.title = t(play);
  toggle.disabled = !videoControl;
  if (videoControl && document.activeElement === container.closest('.cinema-hud')) {
    toggle.focus({preventScroll:true});
  }
  syncPlayerTime();
}

function timecode(seconds) {
  const whole = Math.floor(Math.max(0, seconds));
  const hours = Math.floor(whole / 3600);
  const mins = Math.floor(whole / 60) % 60;
  const tail = String(whole % 60).padStart(2, '0');
  return hours ? `${hours}:${String(mins).padStart(2, '0')}:${tail}` : `${mins}:${tail}`;
}

function syncPlayerTime() {
  const node = document.querySelector('#player-time');
  if (!node || !selected) return;
  const data = profileFor(selected.sources[watching]);
  let value = '';
  if (data.live === false) {
    const timing = videoControl?.timing?.();
    if (timing && Number.isFinite(timing.position) && Number.isFinite(timing.duration) && timing.duration > 0) {
      value = `${timecode(timing.position)} / ${timecode(timing.duration)}`;
    }
  }
  node.hidden = !value;
  if (node.textContent !== value) node.textContent = value;
  node.setAttribute('aria-label', t('videoTime') + ' ' + value);
}

function syncViewerCount() {
  const node = document.querySelector('#viewer-count');
  if (!node || !selected) return;
  const sources = availablePlatforms(selected).map(platform => ({platform, ...profileFor(selected.sources[platform])}));
  const live = sources.filter(source => source.live === true);
  const counted = live.filter(source => Number.isSafeInteger(source.viewers) && source.viewers >= 0);
  const combine = counted.length > 1 && live.length === counted.length && sources.every(source => typeof source.live === 'boolean');
  const displayed = counted.find(source => source.platform === 'twitch') ?? counted.find(source => source.platform === watching);
  node.hidden = !displayed && !combine;
  if (node.hidden) {
    node.replaceChildren();
    return;
  }
  const format = new Intl.NumberFormat(state.language);
  const value = combine ? counted.reduce((sum, source) => sum + source.viewers, 0) : displayed.viewers;
  const description = combine ? t('viewers') + ' ' + t('acrossSources') : t('viewers') + ' · ' + names[displayed.platform];
  const breakdown = (combine ? counted : [displayed]).map(source => names[source.platform] + ' ' + format.format(source.viewers)).join(' · ');
  node.title = breakdown;
  node.setAttribute('aria-label', format.format(value) + ' ' + description);
  node.innerHTML = `${icon('viewers')}<span>${format.format(value)}</span><span class="viewer-source">${description}</span>`;
}

function syncStageIdentity() {
  const node = document.querySelector('#stage-label');
  if (!node || !selected) return;
  const identity = profileFor(selected.sources[watching]);
  const name = creatorDisplay(selected, watching);
  const title = identity.title || name;
  const markup = `${avatarMarkup(selected, watching, 'stage-avatar')}<div class="stage-title">
    <h1 title="${text(title)}">${text(title)}</h1>${title !== name ? `<span class="stage-creator">${text(name)}</span>` : ''}</div>`;
  document.querySelector('#player-streams').hidden = playerStreams().length < 2;
  document.querySelector('#hud-live').hidden = identity.live !== true;
  if (node.dataset.label !== markup || node.dataset.platform !== watching) {
    node.dataset.platform = watching;
    node.innerHTML = markup;
    node.dataset.label = markup;
    if (hostPreferences) desktop.header({title, detail: title === name ? names[watching] : name + ' · ' + names[watching]});
  }
  syncPlayerTime();
  syncViewerCount();
}

// In-player choices last for this viewing session. Saved channel defaults
// remain under Settings. Video and chat can come from different providers.
function liveSources(kind = 'video') {
  const chat = kind === 'chat';
  const available = availablePlatforms(selected);
  const listening = chatOverride ?? defaultChat(selected, watching);
  const current = chat ? listening : watching;
  const options = available.map(platform => {
    const live = profileFor(selected.sources[platform]).live === true;
    return `<button type="button" class="quality-option" data-action="live-choice"
      data-kind="${kind}" data-value="${platform}" aria-pressed="${current === platform}">
      <span>${names[platform]}${live ? ' · ' + t('statusLive') : ''}</span>
      <span class="quality-indicator" aria-hidden="true"></span></button>`;
  });
  const extraBroadcasts = !chat && watching === 'youtube' && playerStreams().length >= 2
    ? `<button type="button" class="quiet" data-action="switch-stream">${t('switchStream')} (${playerStreams().length})</button>`
    : '';
  const chatToggle = showChat && available.length > 1
    ? `<button type="button" class="quiet" data-action="live-sources" data-kind="${chat ? 'video' : 'chat'}">
      ${t(chat ? 'videoSource' : 'chatSource')} · ${names[chat ? watching : listening]}</button>`
    : '';
  const reloadFallback = available.length <= 1
    ? `<button type="button" class="quiet" data-action="reload">${t('reload')}</button>`
    : '';
  showDialog(t(chat ? 'chatSource' : 'sourcesBtn'), `<div class="quality-options">${options.join('')}
    ${extraBroadcasts}
    ${chatToggle}
    ${reloadFallback}
  </div>`);
  dialog.querySelector('[aria-pressed=true]')?.focus();
}

function qualityMenu(choices = videoControl?.qualities?.() ?? [], current = videoControl?.quality?.()) {
  showDialog(t('quality'), choices.length ? `<div class="quality-options">
    ${choices.map(({value,label}) => `<button class="quality-option" type="button" data-action="set-quality" data-variant="${text(value)}" aria-pressed="${value === current}">
      <span>${text(value === 'auto' ? t('automatic') : label)}</span><span class="quality-indicator" aria-hidden="true"></span>
    </button>`).join('')}
  </div>` : `<p class="muted">${t('qualityPending')}</p>`);
  if (watching === 'twitch') {
    const close = dialog.querySelector('[data-action="close"]');
    close.classList.add('quality-back');
    close.setAttribute('aria-label', t('backToVideo'));
    close.innerHTML = icon('back') + t('backToVideo');
    close.parentElement.prepend(close);
  }
  (dialog.querySelector('.quality-option[aria-pressed="true"]') ?? dialog.querySelector('.quality-option'))?.focus();
}

let lastBounds = '';
function positionPlayer() {
  if (!desktop) return;
  const surface = document.querySelector('#video-surface');
  const rect = !dialog.open && surface?.getBoundingClientRect();
  const bounds = rect && rect.width > 0 && rect.height > 0 ? {
    x:Math.round(rect.x), y:Math.round(rect.y), width:Math.round(rect.width), height:Math.round(rect.height)
  } : null;
  if (bounds && hostPreferences) {
    const hud=document.querySelector('.cinema-hud');
    const bar=hud.getBoundingClientRect();
    bounds.blockMouse=state.blockMouse!==false;
    bounds.bar={x:Math.round(bar.x),y:Math.round(bar.y),width:Math.round(bar.width),height:Math.round(bar.height),
      shown:!hud.closest('.hud-asleep')};
  }
  const key = JSON.stringify(bounds);
  if (key !== lastBounds) {
    lastBounds = key;
    void desktop.bounds(bounds);
  }
}
const surfaceObserver = new ResizeObserver(positionPlayer);
if (desktop) {
  new MutationObserver(positionPlayer).observe(dialog, {attributes:true, attributeFilter:['open']});
  window.addEventListener('resize', positionPlayer);
  window.addEventListener('scroll', positionPlayer, true);
}
function syncVideo() {
  kickPointerUntilExit = false;
  revealPlayerControls();
  syncStageIdentity();
  const source = watchingSource(selected, watching);
  const surface = document.querySelector('#video-surface');
  const kickWatchPage = showingKickWatchPage();
  const url = kickWatchPage ? sourceUrl(source) : embedUrl(source, location.hostname);
  const revision = ++videoRevision;
  videoControl = null;
  if (desktop && source) {
    surfaceObserver.disconnect();
    surfaceObserver.observe(surface);
    if (hostPreferences) surfaceObserver.observe(document.querySelector('.cinema-hud'));
    positionPlayer();
    const status = {paused:true, muted:false};
    async function command(name) {
      const result = await desktop.media(name);
      if (revision !== videoRevision || !result) return;
      if (videoControl && name === 'state' && result.paused === status.paused && result.muted === status.muted) return;
      Object.assign(status,result);
      videoControl = controls;
      playerControls();
    }
    const controls = {
      toggle:()=>command('toggle'), mute:()=>command(status.muted?'unmute':'mute'), volume:step=>command(step>0?'up':'down'),
      paused:()=>status.paused, muted:()=>status.muted, refresh:()=>command('state')
    };
    videoControl = controls;
    desktop.watch(sourceUrl(source)).then(()=>{
      if (revision !== videoRevision) return;
      videoControl = controls;
      void command('state');
      playerControls();
    }).catch(()=>{if(revision === videoRevision) notify(t('missingVideo'))});
    playerControls();
    return;
  }
  if (desktop) void desktop.stop();
  if (url) {
    surface.replaceChildren();
    if (source.platform === 'twitch') surface.append(document.createElement('div'));
    else frameInto(surface, url, kickWatchPage ? t('kickWatchPage') : names[watching] + ' · ' + t('video'), true, kickWatchPage);
    const fallback = () => {
      if (revision !== videoRevision) return;
      if (source.platform === 'twitch' && !surface.querySelector('iframe')) {
        frameInto(surface, url, names.twitch + ' · ' + t('video'), true);
      }
      if (source.platform === 'youtube') {
        frameInto(surface, url, names.youtube + ' · ' + t('video'), true);
      }
    };
    controlPlayer(surface, source, () => {if (revision === videoRevision) playerControls();}).then(controls => {
      if (revision !== videoRevision) return;
      videoControl = controls;
      if (!controls) fallback();
      playerControls();
    }).catch(fallback);
  } else {
    surface.innerHTML = `<div class="placeholder"><p class="muted">${t('missingVideo')}</p><button class="primary" data-action="edit">${t('edit')}</button></div>`;
  }
  playerControls();
}

function createNativeChatHost(surface) {
  const wrap = document.createElement('div');
  wrap.className = 'native-chat';
  const log = document.createElement('div');
  log.className = 'chat-log';
  log.setAttribute('role', 'log');
  log.setAttribute('aria-live', 'off');
  const status = document.createElement('p');
  status.className = 'chat-status';
  status.textContent = t('connectingChat');
  wrap.append(status, log);
  surface.replaceChildren(wrap);

  let scrollRaf = 0;
  let userPaused = false;
  log.addEventListener('scroll', () => {
    const gap = log.scrollHeight - log.scrollTop - log.clientHeight;
    userPaused = gap > 56;
  }, {passive: true});

  function smoothScrollToBottom(instant = false) {
    if (userPaused) return;
    if (instant) {
      log.scrollTop = log.scrollHeight;
      return;
    }
    if (scrollRaf) return;
    const step = () => {
      scrollRaf = 0;
      if (userPaused || !log.isConnected) return;
      const target = Math.max(0, log.scrollHeight - log.clientHeight);
      const diff = target - log.scrollTop;
      if (diff <= 1.2) {
        log.scrollTop = target;
        return;
      }
      log.scrollTop += Math.max(1.2, diff * 0.28);
      scrollRaf = requestAnimationFrame(step);
    };
    scrollRaf = requestAnimationFrame(step);
  }

  function appendLine(line, instant = false) {
    status.hidden = true;
    const follow = !userPaused;
    log.append(line);
    if (follow) {
      while (log.children.length > 130) log.firstElementChild.remove();
      smoothScrollToBottom(instant);
    } else {
      while (log.children.length > 220) log.lastElementChild.remove();
    }
  }

  function buildSegmentLine({id = '', sender = '', author, color, roles = [], segments = []}) {
    const line = document.createElement('p');
    line.className = 'chat-line';
    if (id) line.dataset.id = id;
    if (sender) line.dataset.sender = sender;
    for (const label of roles) {
      const role = document.createElement('span');
      role.className = 'role';
      role.textContent = label;
      line.append(role);
    }
    const display = document.createElement('strong');
    display.textContent = author + ': ';
    if (/^#[0-9a-f]{6}$/i.test(color ?? '')) display.style.setProperty('--chat-name', color);
    line.append(display);
    for (const seg of segments) {
      if (seg.type === 'emote' && seg.url) {
        const img = document.createElement('img');
        img.className = 'inline-emote';
        img.alt = seg.name || 'emote';
        img.title = seg.name || 'emote';
        img.decoding = 'async';
        img.loading = 'lazy';
        img.src = seg.url;
        line.append(img);
      } else if (seg.value) {
        line.append(document.createTextNode(seg.value));
      }
    }
    return line;
  }

  return {
    log,
    status,
    appendLine,
    buildSegmentLine,
    destroy() {
      if (scrollRaf) cancelAnimationFrame(scrollRaf);
      scrollRaf = 0;
    },
  };
}

function nativeTwitchChat(surface, source) {
  stopNativeChat();
  const host = createNativeChatHost(surface);
  const {log, status, appendLine} = host;

  let active = true;
  let room = source.channelId;
  let emoteLookup = new Map();
  let fetchedRoom = null;
  let emoteRequest = 0;
  let socketClose;
  let retry;
  let retries = 0;

  const pacer = createChatPacer({
    maxQueue: 45,
    minIntervalMs: 85,
    maxIntervalMs: 280,
    onEmit({tags, sender, message}) {
      if (!active) return;
      const line = document.createElement('p');
      line.className = 'chat-line';
      line.dataset.id = tags.id ?? '';
      line.dataset.sender = sender?.split('!')[0] ?? '';
      const display = document.createElement('strong');
      display.textContent = (tags['display-name'] || line.dataset.sender) + ': ';
      if (/^#[0-9a-f]{6}$/i.test(tags.color ?? '')) display.style.setProperty('--chat-name', tags.color);
      const roleNames = {broadcaster:'HOST', moderator:'MOD', vip:'VIP', subscriber:'SUB'};
      for (const badge of (tags.badges ?? '').split(',')) {
        const label = roleNames[badge.split('/')[0]];
        if (!label) continue;
        const role = document.createElement('span');
        role.className = 'role';
        role.textContent = label;
        line.append(role);
      }
      line.append(display);
      renderChatMessage(line, message, tags, emoteLookup);
      appendLine(line, false);
    },
  });

  function updateEmotes() {
    const request = ++emoteRequest;
    const sources = {...selected.sources, twitch: {...source, channelId: room}};
    loadEmotes(sources).then(emotes => {
      if (!active || request !== emoteRequest) return;
      emoteLookup = new Map(emotes.map(emote => [emote.name, emote]));
    });
  }

  function connect() {
    socketClose = listenTwitch(source.channel, {
      line: ({command, tags, sender, message}) => {
        if (!active) return;
        if (tags['room-id'] && tags['room-id'] !== fetchedRoom) {
          room = tags['room-id'];
          fetchedRoom = room;
          updateEmotes();
        }
        if (command === 'ROOMSTATE' || command === 'JOIN') status.textContent = t('waitingChat');
        if (command === 'CLEARMSG' && tags['target-msg-id']) {
          pacer.remove(item => item.tags.id === tags['target-msg-id']);
          [...log.children].find(line => line.dataset.id === tags['target-msg-id'])?.remove();
        }
        if (command === 'CLEARCHAT') {
          if (message) pacer.remove(item => item.sender?.split('!')[0] === message);
          else pacer.clear();
          for (const line of log.children) {
            if (!message || line.dataset.sender === message) line.hidden = true;
          }
        }
        if (command !== 'PRIVMSG' || !message) return;
        retries = 0;
        pacer.enqueue({tags, sender, message}, 1400);
      },
      closed: () => {
        if (!active) return;
        if (retries >= 3) {
          status.hidden = false;
          status.textContent = t('chatDisconnected');
          return;
        }
        status.hidden = false;
        status.textContent = t('connectingChat');
        retry = setTimeout(connect, 800 * ++retries);
      },
    });
  }
  updateEmotes();
  connect();
  stopChat = () => {
    active = false;
    clearTimeout(retry);
    pacer.stop();
    host.destroy();
    socketClose?.();
  };
}

function nativeYouTubeChat(surface, source) {
  stopNativeChat();
  const host = createNativeChatHost(surface);
  const {status, appendLine, buildSegmentLine} = host;
  let active = true;
  let pollTimer = null;
  let seeded = false;
  const seenIds = new Set();

  const pacer = createChatPacer({
    maxQueue: 45,
    minIntervalMs: 95,
    maxIntervalMs: 360,
    onEmit(msg) {
      if (!active) return;
      appendLine(buildSegmentLine(msg), !seeded);
    },
  });

  function dedupe(messages) {
    const fresh = [];
    for (const msg of messages ?? []) {
      if (msg.id) {
        if (seenIds.has(msg.id)) continue;
        seenIds.add(msg.id);
        if (seenIds.size > 500) seenIds.delete(seenIds.values().next().value);
      }
      fresh.push(msg);
    }
    return fresh;
  }

  (async () => {
    const init = await localApi('youtube-chat/start', {videoId: source.video}).catch(() => null);
    if (!active) return;
    if (!init?.ok) {
      status.hidden = false;
      status.textContent = t('chatUnavailable');
      return;
    }
    status.textContent = t('waitingChat');
    const initial = dedupe(init.messages);
    if (initial.length) {
      pacer.seed(initial);
    }
    seeded = true;

    let continuation = init.continuation;
    const apiKey = init.apiKey;
    const clientVersion = init.clientVersion;
    let waitMs = init.timeoutMs || 2500;
    let failures = 0;

    async function nextPoll() {
      if (!active || !continuation) return;
      const res = await localApi('youtube-chat/poll', {apiKey, clientVersion, continuation}).catch(() => null);
      if (!active) return;
      if (!res?.ok) {
        failures++;
        if (failures >= 6) {
          status.hidden = false;
          status.textContent = t('chatDisconnected');
          return;
        }
        pollTimer = setTimeout(nextPoll, 3000);
        return;
      }
      failures = 0;
      continuation = res.continuation || continuation;
      waitMs = Math.max(1500, Math.min(6000, res.timeoutMs || 2500));
      const fresh = dedupe(res.messages);
      if (fresh.length) {
        pacer.enqueue(fresh, waitMs);
      }
      pollTimer = setTimeout(nextPoll, waitMs);
    }
    pollTimer = setTimeout(nextPoll, waitMs);
  })();

  stopChat = () => {
    active = false;
    clearTimeout(pollTimer);
    pacer.stop();
    host.destroy();
  };
}

function parseKickEmoteSegments(content) {
  const regex = /\[emote:(\d+):([^\]]+)\]/g;
  const segments = [];
  let cursor = 0;
  for (const match of content.matchAll(regex)) {
    if (match.index > cursor) segments.push({type: 'text', value: content.slice(cursor, match.index)});
    segments.push({type: 'emote', name: match[2], url: `https://files.kick.com/emotes/${match[1]}/fullsize`});
    cursor = match.index + match[0].length;
  }
  if (cursor < content.length) segments.push({type: 'text', value: content.slice(cursor)});
  return segments;
}

function nativeKickChat(surface, source, fallbackUrl) {
  stopNativeChat();
  const host = createNativeChatHost(surface);
  const {status, appendLine, buildSegmentLine} = host;
  let active = true;
  let socket = null;

  const pacer = createChatPacer({
    maxQueue: 45,
    minIntervalMs: 85,
    maxIntervalMs: 300,
    onEmit(msg) {
      if (!active) return;
      appendLine(buildSegmentLine(msg), false);
    },
  });

  (async () => {
    const info = await localApi('kick-chat/info', {channel: source.channel}).catch(() => null);
    if (!active) return;
    if (!info?.ok || !info.chatroomId) {
      if (fallbackUrl) {
        pacer.stop();
        host.destroy();
        frameInto(surface, fallbackUrl, names.kick + ' · ' + t('chat'), false);
      } else {
        status.hidden = false;
        status.textContent = t('chatUnavailable');
      }
      return;
    }
    socket = new WebSocket('wss://ws-us2.pusher.com/app/32cbd69e4b950bf97679?protocol=7&client=js&version=8.4.0-rc2&flash=false');
    socket.addEventListener('open', () => {
      if (!active) return;
      socket.send(JSON.stringify({event: 'pusher:subscribe', data: {auth: '', channel: `chatrooms.${info.chatroomId}.v2`}}));
      status.textContent = t('waitingChat');
    });
    socket.addEventListener('message', event => {
      if (!active) return;
      let envelope;
      try { envelope = JSON.parse(String(event.data)); } catch { return; }
      if (!String(envelope?.event || '').endsWith('ChatMessageEvent')) return;
      let data;
      try { data = JSON.parse(String(envelope.data)); } catch { return; }
      const author = String(data?.sender?.username || '').trim();
      const content = String(data?.content || '').trim();
      if (!author || !content) return;
      const color = String(data?.sender?.identity?.color || '');
      const roles = [];
      for (const badge of data?.sender?.identity?.badges ?? []) {
        const bType = String(badge?.type || '').toLowerCase();
        if (bType === 'broadcaster' && !roles.includes('HOST')) roles.push('HOST');
        else if (bType === 'moderator' && !roles.includes('MOD')) roles.push('MOD');
        else if (bType === 'vip' && !roles.includes('VIP')) roles.push('VIP');
        else if (bType === 'subscriber' && !roles.includes('SUB')) roles.push('SUB');
      }
      const segments = parseKickEmoteSegments(content);
      if (!segments.length) return;
      pacer.enqueue({id: String(data?.id || ''), author, color, roles, segments}, 1400);
    });
    socket.addEventListener('close', () => {
      if (!active) return;
      status.hidden = false;
      status.textContent = t('chatDisconnected');
    });
  })();

  stopChat = () => {
    active = false;
    pacer.stop();
    host.destroy();
    socket?.close();
  };
}

function syncChat() {
  if (!showChat) {
    stopNativeChat();
    const chat=document.querySelector('#chat-surface');
    chat?.removeAttribute('data-key');
    chat?.replaceChildren();
    return;
  }
  const listening = chatOverride ?? defaultChat(selected, watching);
  const source = watchingSource(selected, listening);
  const surface = document.querySelector('#chat-surface');
  const url = embedUrl(source, location.hostname, true);
  const key = listening === 'twitch' && source?.channel ? 'twitch:' + source.channel
    : listening === 'youtube' && source?.video ? 'youtube:' + source.video
    : listening === 'kick' && source?.channel ? 'kick:' + source.channel
    : url;
  if (surface.dataset.key !== (key ?? 'none')) {
    surface.dataset.key = key ?? 'none';
    stopNativeChat();
    if (listening === 'twitch' && source?.channel) {
      nativeTwitchChat(surface, source);
    } else if (listening === 'youtube' && source?.video) {
      nativeYouTubeChat(surface, source);
    } else if (listening === 'kick' && source?.channel) {
      nativeKickChat(surface, source, url);
    } else if (url) {
      frameInto(surface, url, names[listening] + ' · ' + t('chat'), false);
    } else {
      surface.innerHTML = `<div class="placeholder"><p class="muted">${t('missingChat')}</p><button class="small" data-action="edit">${t('edit')}</button></div>`;
    }
  }

}

function setChatVisible() {
  document.querySelector('.chat').hidden = !showChat;
  document.querySelector('.stage-grid').classList.toggle('no-chat', !showChat);
  const button = document.querySelector('[data-action="toggle-chat"]');
  button.title = t(showChat ? 'hide' : 'show');
  button.setAttribute('aria-label', button.title);
  button.setAttribute('aria-pressed', String(showChat));
  button.setAttribute('aria-expanded', String(showChat));
}

function syncFullscreenButton() {
  const button = document.querySelector('[data-action="fullscreen"]');
  if (!button) return;
  const state = (desktop ? nativeFullscreen : document.fullscreenElement) ? 'exit' : 'fullscreen';
  button.innerHTML = icon(state);
  button.title = t(state);
  button.setAttribute('aria-label', button.title);
}

function revealPlayerControls(focus = false) {
  const stage = document.querySelector('.stage');
  clearTimeout(hudTimer);
  if (!stage) return;
  const cinema = Boolean(desktop && nativeFullscreen);
  stage.classList.toggle('player-cinema',cinema);
  const wasHidden=stage.classList.contains('hud-asleep');
  stage.classList.remove('hud-asleep');
  if (wasHidden && hostPreferences) positionPlayer();
  if (!cinema) return;
  if (focus) stage.querySelector('[data-action="toggle-play"]:not(:disabled)')?.focus();
  hudTimer = setTimeout(()=>{
    if (dialog.open) return;
    stage.classList.add('hud-asleep');
    if (hostPreferences) positionPlayer();
  },4500);
}
if (desktop) {
  desktop.onFullscreen(active=>{nativeFullscreen=active; syncFullscreenButton(); revealPlayerControls();});
  desktop.onReveal(revealPlayerControls);
  desktop.onBack?.(()=>{
    if (selected && !dialog.open) document.querySelector('.stage-back')?.click();
  });
  desktop.onChat?.(()=>document.querySelector('[data-action="toggle-chat"]')?.click());
  document.addEventListener('keydown',event=>{
    const idle=document.querySelector('.player-cinema.hud-asleep');
    if (!dialog.open && nativeFullscreen) {
      if (event.key === 'Escape') {
        event.preventDefault();
        if (hostPreferences) document.querySelector('.stage-back')?.click();
        else void setViewingFullscreen(false);
        return;
      }
      revealPlayerControls(Boolean(idle));
      if (idle && event.key.startsWith('Arrow')) {event.preventDefault();event.stopImmediatePropagation();}
    }
  },true);
  document.addEventListener('pointermove', event => {
    if (event.target.closest('.cinema-hud') && (event.movementX || event.movementY)) revealPlayerControls();
  });
  dialog.addEventListener('close',()=>revealPlayerControls());
}

function syncPointerControl() {
  const button = document.querySelector('[data-action="hide-pointer"]');
  if (!button) return;
  const eligible = watching === 'twitch' || watching === 'kick';
  const stateKnown = watching === 'kick' || Boolean(videoControl);
  const playing = watching === 'kick' || videoControl?.showingVideo?.() === true;
  const requested = eligible && Boolean(document.fullscreenElement) && hideVideoPointer;
  button.closest('.stage').classList.toggle('video-pointer-hidden', requested && playing);
  button.hidden = Boolean(desktop) || !eligible;
  button.disabled = !stateKnown;
  button.title = t(requested ? (watching === 'kick' ? 'useKickControls' : 'showPointer') : 'hidePointer');
  button.setAttribute('aria-label', button.title);
  button.setAttribute('aria-pressed', String(requested));
}

function toggleVideoPointer() {
  kickPointerUntilExit = false;
  hideVideoPointer = !document.fullscreenElement || !hideVideoPointer;
  if (!document.fullscreenElement) void setViewingFullscreen(true);
  syncPointerControl();
}

function toggleAudio() {
  videoControl?.mute();
  setTimeout(playerControls, 180);
}

async function setViewingFullscreen(enabled, focusControls = false) {
  if (!enabled) hideVideoPointer = false;

  const toolbar = document.querySelector('.cinema-hud');
  if (focusControls) {
    const play = toolbar?.querySelector('[data-action="toggle-play"]:not(:disabled)');
    (play ?? toolbar)?.focus({preventScroll:true});
  }
  try {
    if (desktop) {
      await desktop.fullscreen(enabled);
      nativeFullscreen = enabled;
      syncFullscreenButton();
      revealPlayerControls();
      return;
    }
    if (enabled && !document.fullscreenElement) await document.documentElement.requestFullscreen();
    else if (!enabled && document.fullscreenElement) await document.exitFullscreen();
  } catch {
    notify(t('fullscreenError'));
  }
}

function showDialog(title, content) {
  dialog.innerHTML = `<div class="dialog-head"><h2 id="dialog-title">${title}</h2><button class="quiet small" aria-label="${t('close')}" data-action="close">✕</button></div>${content}`;
  dialog.setAttribute('aria-labelledby', 'dialog-title');
  if (!dialog.open) dialog.showModal();
}

function editCreator(creator) {
  const channelLink = source => sourceUrl(source?.channel ? {...source, video: undefined} : source);
  showDialog(t(creator ? 'edit' : 'add'), `<form id="creator-form" data-id="${text(creator?.id)}">
    <div class="fields">
      <div class="creator-lookup"><label class="field">${t('name')}<input name="name" maxlength="80" value="${text(creator?.name)}" placeholder="xQc" autocomplete="off"></label>
        <button type="button" data-action="find-channels">${t('findChannels')}</button></div>
      <p class="muted lookup-status" id="lookup-status" role="status" hidden></p>
      ${platforms.map(platform => `<label class="field">${names[platform]}
        <input name="${platform}" placeholder="${{twitch:'https://www.twitch.tv/xqc',kick:'https://kick.com/xqc',youtube:'https://www.youtube.com/@channel'}[platform]}" value="${text(channelLink(creator?.sources[platform]))}" autocomplete="off"></label>`).join('')}
      <label class="field">${t('youTubeLive')}<input name="live" placeholder="https://www.youtube.com/watch?v=…" value="${creator?.sources.youtube?.channel && creator.sources.youtube.video ? text(sourceUrl(creator.sources.youtube)) : ''}" autocomplete="off"></label>
      <details><summary>${t('emoteIds')}</summary><div class="fields">
        ${platforms.map(platform => `<label class="field">${names[platform]} · ${t('id')}<input name="${platform}-id" value="${text(creator?.sources[platform]?.channelId)}" autocomplete="off"></label>`).join('')}
      </div></details>
    </div>
    <p class="error" role="alert" id="form-error"></p>
    <div class="dialog-actions">${creator ? `<button type="button" class="quiet danger" data-action="remove" data-id="${text(creator.id)}">${t('remove')}</button>` : ''}
      <button type="button" class="quiet" data-action="close">${t('cancel')}</button><button type="submit" class="primary">${t('save')}</button></div>
  </form>`);
}

async function lookupCreatorChannels() {
  const form = document.querySelector('#creator-form');
  if (!form) return;
  const name = form.elements.name.value.trim();
  const button = form.querySelector('[data-action="find-channels"]');
  if (!name || button.disabled) return;
  const status = form.querySelector('#lookup-status');
  button.disabled = true;
  status.hidden = false;
  status.textContent = t('findingChannels');
  try {
    const matches = await localApi('find-creator', {name});
    if (!form.isConnected || !dialog.open) return;
    if (form.elements.name.value.trim() !== name) {
      status.hidden = true;
      return;
    }
    for (const match of matches) {
      const field = form.elements.namedItem(match.platform);
      if (field && !field.value.trim()) field.value = match.url;
    }
    status.textContent = t(matches.length ? 'foundChannels' : 'noChannels');
  } catch {
    if (form.isConnected) status.textContent = t('lookupUnavailable');
  } finally {
    button.disabled = false;
  }
}

function saveCreator(form) {
  const fields = new FormData(form);
  const sources = {};
  const error = document.querySelector('#form-error');
  for (const platform of platforms) {
    const value = fields.get(platform).trim();
    if (!value) continue;
    const parsed = parseSource(value, platform);
    if (parsed?.platform !== platform) {
      error.textContent = t('bad') + ' · ' + names[platform];
      return;
    }
    sources[platform] = parsed;
  }
  const live = fields.get('live').trim();
  if (live) {
    const parsed = parseSource(live);
    if (parsed?.platform !== 'youtube' || !parsed.video) {
      error.textContent = t('bad') + ' · YouTube';
      return;
    }
    sources.youtube = {...sources.youtube, ...parsed};
  }
  const available = availablePlatforms({sources});
  if (!available.length) {
    error.textContent = t('bad');
    return;
  }
  for (const platform of available) {
    const id = fields.get(platform + '-id').trim();
    const pattern = platform === 'youtube' ? /^UC[\w-]{22}$/ : /^\d{1,25}$/;
    if (id && !pattern.test(id)) {
      error.textContent = t('badId') + ' · ' + names[platform];
      return;
    }
    if (id) sources[platform].channelId = id;
  }
  const previous = state.creators.find(item => item.id === form.dataset.id);
  const preferred = available.includes(previous?.preferred) ? previous.preferred : available[0];
  const videoChoice = available.includes(previous?.videoChoice) ? previous.videoChoice : undefined;
  const source = sources[preferred];
  const name = fields.get('name').trim() || source.channel?.split('/').at(-1).replace(/^@/, '') || names[preferred];
  const creator = {separate:previous?.separate, id: form.dataset.id || crypto.randomUUID(), name, sources, preferred, videoChoice, kickWatchPage:previous?.kickWatchPage, autoName:!fields.get('name').trim()};
  const index = state.creators.findIndex(item => item.id === creator.id);
  if (index === -1) state.creators.push(creator);
  else state.creators[index] = creator;
  save();
  dialog.close();
  if (selected?.id === creator.id) {
    if (chatOverride && !sources[chatOverride]) chatOverride = null;
    renderStage(creator);
  } else {
    renderLibrary();
  }
  refreshProfiles();
}

function settings() {
  const available = selected ? availablePlatforms(selected) : [];
  const automatic = selected ? `${t('automatic')} · ${names[defaultChat(selected, watching)]}` : '';
  showDialog(t('settings'), `<div class="details">
    ${!desktop ? `<label class="field">${t('viewingMode')}<select id="viewing-mode">
      <option value="embed">${t('embeddedMode')}</option>
      <option value="account" ${state.accountViewing ? 'selected' : ''}>${t('accountMode')}</option>
    </select></label><p class="muted">${t('accountModeHelp')}</p>` : ''}
    ${selected ? `<section class="playback-settings fields" aria-label="${t('playback')}">
      <h2>${t('playback')}</h2>
      <label class="field">${t('videoSource')}<select id="video-source">${options(available, watching)}</select></label>
      ${!desktop && available.includes('kick') ? `<label class="field">${t('kickView')}<select id="kick-view">
        <option value="embed" ${!selected.kickWatchPage ? 'selected' : ''}>${t('kickEmbed')}</option>
        <option value="watch-page" ${selected.kickWatchPage ? 'selected' : ''}>${t('kickWatchPage')}</option>
      </select></label>` : ''}
      <label class="field">${t('chatSource')}<select id="chat-source">
        <option value="" ${!chatOverride ? 'selected' : ''}>${automatic}</option>${options(available, chatOverride)}</select></label>
      <div class="settings-utilities">
        <button class="small" data-action="reload">${t('reload')}</button>
        ${selected.fromFeed || selected.members ? '' : `<button class="small" data-action="edit">${t('sources')}</button>`}
        <button class="small" data-action="accounts">${t('accounts')}</button>
      </div>
    </section>` : ''}
    ${!selected ? `<label class="row"><input type="checkbox" id="auto-group" ${state.autoGroup!==false?'checked':''}>${t('autoGroup')}</label>` : ''}
  </div>`);
  for (const select of dialog.querySelectorAll('.field select')) {
    const field=select.closest('.field');
    const group=document.createElement('div');
    group.className='remote-options';
    group.setAttribute('role','group');
    group.setAttribute('aria-label',field.firstChild.textContent);
    for (const option of select.options) {
      const button=document.createElement('button');
      button.dataset.action='choose-setting';
      button.dataset.setting=select.id;
      button.dataset.value=option.value;
      button.textContent=option.textContent;
      button.setAttribute('aria-pressed',String(option.selected));
      group.append(button);
    }
    select.hidden=true;
    const wrapper=document.createElement('div');
    wrapper.className='field';
    wrapper.append(field.firstChild,select,group);
    field.replaceWith(wrapper);
  }
  dialog.querySelector('.details button[aria-pressed=true],.details input[type=checkbox]')?.focus();
}

function accounts() {
  showDialog(t('accounts'), `<div class="details">
    <p class="muted">${t(desktop ? 'desktopAccounts' : 'browserAccounts')}</p>
    ${platforms.map(platform => `<div class="provider-row"><div><strong>${names[platform]}</strong><div class="muted" data-feed="${platform}"></div></div><button class="small" data-action="account-window" data-id="${platform}">${t('signIn')} ${names[platform]}</button></div>`).join('')}
    ${desktop ? '' : `<p class="muted">${t('membership')}</p>`}<button data-action="finish-sign-in">${t('returnFromSignIn')}</button>
  </div>`);
  renderSyncState();
}

function showImport() {
  showDialog(t('import'), `<form id="import-form" class="details">
    <p class="muted">${t('importHint')}</p>
    <label class="field">${t('pasteFollows')}<textarea name="channels" rows="4" placeholder="xqc&#10;https://kick.com/stableronaldo"></textarea></label>
    <label class="field">${t('importProvider')}<select name="provider">${options(['twitch','kick'],'twitch')}</select></label>
    <div class="provider-row">${link('https://kick.com/following',t('kickFollowing'))}<button class="primary" type="submit">${t('import')}</button></div>
    <details><summary>${t('importTwitch')}</summary><div class="fields">
      <p class="muted">${t('twitchAppHelp')} <a href="https://dev.twitch.tv/console/apps" target="_blank" rel="noopener">Twitch Developer Console ↗</a></p>
      <label class="field">${t('twitchAppId')}<input name="clientId" autocomplete="off"></label>
      <button type="button" data-action="twitch-import-start">${t('importTwitch')}</button>
      <div id="twitch-auth"></div>
    </div></details>
    <p class="error" role="alert" id="import-error"></p>
  </form>`);
}

function addFollows(channels) {
  let count = 0;
  for (const {name, source} of channels) {
    if (state.creators.some(creator => creator.sources[source.platform]?.channel === source.channel)) continue;
    const matches = state.creators.filter(creator => !creator.sources[source.platform] && (
      creator.name.toLowerCase() === source.channel || Object.values(creator.sources).some(item => item.channel === source.channel)
    ));
    if (matches.length === 1) matches[0].sources[source.platform] = source;
    else state.creators.push({id:crypto.randomUUID(), name:name ?? source.channel, sources:{[source.platform]:source}, preferred:source.platform, autoName:true});
    count++;
  }
  save();
  dialog.close();
  renderLibrary();
  refreshProfiles();
  notify(t('imported') + ' · ' + count);
}

function importPasted(form) {
  const fields = new FormData(form);
  const channels = fields.get('channels').match(/https?:\/\/[^\s,;<>]+|[@\w-]+(?:\.(?:tv|com)\/[@\w-]+)?/gi) ?? [];
  const parsed = channels.map(input => parseSource(input, fields.get('provider')))
    .filter(source => source?.platform === 'twitch' || source?.platform === 'kick')
    .map(source => ({source}));
  if (parsed.length) addFollows(parsed);
  else document.querySelector('#import-error').textContent = t('invalidImport');
}

async function twitchImportStart() {
  const form = document.querySelector('#import-form');
  const status = form.querySelector('#twitch-auth');
  const revision = ++importRevision;
  try {
    const attempt = await localApi('twitch/start', {clientId:form.elements.clientId.value.trim()});
    if (attempt.error) throw new Error();
    if (!status.isConnected || !dialog.open || revision !== importRevision) return;
    status.innerHTML = `<div class="row"><strong>${text(attempt.code)}</strong>${link(attempt.url,t('authorize'),'small')}</div><p class="muted">${t('checking')}</p>`;
    async function poll() {
      if (!status.isConnected || !dialog.open || revision !== importRevision) return;
      try {
        const result = await localApi('twitch/finish', {key:attempt.key});
        if (!status.isConnected || !dialog.open || revision !== importRevision) return;
        if (result.pending) {
          setTimeout(poll, 5000);
          return;
        }
        if (result.error) throw new Error();
        addFollows(result.channels.flatMap(item => {
          const source = parseSource(item.channel, 'twitch');
          return source ? [{name:item.name, source:{...source, channelId:item.channelId}}] : [];
        }));
      } catch {
        status.textContent = t('importFailed');
      }
    }
    setTimeout(poll, 5000);
  } catch {
    status.textContent = t('importFailed');
  }
}

function moveFocus(event) {
  const root = dialog.open ? dialog : app;
  const controls = [...root.querySelectorAll('button:not(:disabled), a[href], select, input[type=checkbox], summary')].filter(element => element.getClientRects().length);
  if (!controls.length) return;
  const current = document.activeElement;
  if (!controls.includes(current)) {
    const inside = current?.matches('.cinema-hud') ? controls.find(control => current.contains(control)) : null;
    (inside ?? controls[0]).focus();
    event.preventDefault();
    return;
  }
  if (dialog.open && ['ArrowUp','ArrowDown'].includes(event.key)) {
    const next = event.key==='ArrowDown' ? 1 : -1;
    const row = current.closest('.remote-options');
    const outside=controls.filter(button=>!row || !row.contains(button));
    const adjacent = row ? outside.findLastIndex(button=>Boolean(button.compareDocumentPosition(row) & Node.DOCUMENT_POSITION_FOLLOWING)) : -1;
    const target = row ? outside[adjacent + (next===1 ? 1 : 0)] : controls[controls.indexOf(current)+next];
    const group=target?.closest('.remote-options');
    const focus=group?.querySelector('[aria-pressed=true]') ?? group?.querySelector('button') ?? target;
    event.preventDefault();
    focus?.focus();
    return;
  }
  const center = element => {
    const {x,y,width,height} = element.getBoundingClientRect();
    return {x:x + width/2, y:y + height/2};
  };
  const start = center(current);
  const across = ['ArrowRight','ArrowLeft'].includes(event.key);
  const sign = ['ArrowRight','ArrowDown'].includes(event.key) ? 1 : -1;
  let target = null;
  let distance = Infinity;
  for (const candidate of controls) {
    if (candidate === current) continue;
    const end = center(candidate);
    const main = (across ? end.x-start.x : end.y-start.y) * sign;
    const cross = Math.abs(across ? end.y-start.y : end.x-start.x);
    if (main < 7) continue;
    const score = main + cross * 3;
    if (score < distance) {
      target = candidate;
      distance = score;
    }
  }
  if (target) {
    event.preventDefault();
    target.focus();
  }
}

document.addEventListener('keydown', event => {
  if (event.altKey || event.metaKey || event.ctrlKey) return;
  if (event.repeat && event.key === 'Enter' && selected) {
    event.preventDefault();
    return;
  }
  if (event.key === 'Enter' && event.target.matches('#creator-form [name="name"]')) {
    const fields = event.target.form.elements;
    if (event.target.value.trim() && [...platforms, 'live'].every(platform => !fields.namedItem(platform).value.trim())) {
      event.preventDefault();
      void lookupCreatorChannels();
      return;
    }
  }
  if (event.target.matches('input[type=checkbox]')) {
    if (event.key==='Enter') { event.preventDefault(); event.target.click(); }
  } else if (['INPUT','SELECT','TEXTAREA'].includes(event.target.tagName)) return;
  if (['ArrowUp','ArrowDown','ArrowLeft','ArrowRight'].includes(event.key)) moveFocus(event);
  if (!selected || dialog.open) return;
  const key = event.key.toLowerCase();
  if (event.repeat && [' ', 'k', 'm', 'f', 'h', 'mediaplaypause'].includes(key)) {
    event.preventDefault();
    return;
  }
  const activateFocused = key === ' ' && ['BUTTON','A'].includes(event.target.tagName);
  if (!activateFocused && [' ', 'k', 'mediaplaypause'].includes(key) && videoControl) {
    event.preventDefault();
    videoControl.toggle();
  }
  if (['+', '=', '-'].includes(key)) videoControl?.volume(key === '-' ? -0.1 : 0.1);
  if (key === 'm') toggleAudio();
  if (key === 'h') document.querySelector('[data-action="hide-pointer"]:not(:disabled)')?.click();
  if (key === 'f') document.querySelector('[data-action="fullscreen"]')?.click();
  if (key === 'c') document.querySelector('[data-action="toggle-chat"]')?.click();
});

document.addEventListener('click', async event => {
  if (event.target.closest('.video-pointer-hidden #video-surface')) {
    if (watching === 'twitch' && videoControl) videoControl.toggle();
    else {
      kickPointerUntilExit = true;
      hideVideoPointer = false;
      syncPointerControl();
    }
    return;
  }
  const button = event.target.closest('[data-action]');
  if (!button) return;
  const {action, id} = button.dataset;
  const creator = id ? cards.get(id) ?? state.creators.find(item => item.id === id) : selected;

  switch (action) {
    case 'channels': channelMenu(creator,button); break;
    case 'pick-source': if (creator) sourcePicker(creator,button.dataset.kind); break;
    case 'hidden-only':
      button.setAttribute('aria-pressed',String(button.getAttribute('aria-pressed')!=='true'));
      renderLibraryContent();
      break;
    case 'visibility': {
      if (!creator) break;
      const index=[...document.querySelectorAll('[data-action=visibility]')].indexOf(button);
      toggleVisibility(creator);
      if (page!=='settings') break;
      const toggles=document.querySelectorAll('[data-action=visibility]');
      (toggles[Math.min(index,toggles.length-1)] ?? document.querySelector('[data-action=hidden-only]')).focus({preventScroll:true});
      break;
    }
    case 'combine': combineCards(creator,cards.get(button.dataset.other)); break;
    case 'keep-group': saveGroup(creator); break;
    case 'separate': separateCards(creator); break;
    case 'default-source': {
      if (!creator) break;
      const {kind,value}=button.dataset;
      if (value && !creator.sources[value]) break;
      state.sourceDefaults ??= {};
      state.sourceDefaults[defaultKey(creator)]={...sourceDefaults(creator),[kind]:value};
      save();
      dialog.close();
      renderLibraryContent();
      [...document.querySelectorAll('[data-action=pick-source]')].find(b=>b.dataset.id===id && b.dataset.kind===kind)?.focus({preventScroll:true});
      break;
    }
    case 'watch':
      await watchCreator(creator);
      break;
    case 'back':
      await setViewingFullscreen(false);
      renderLibrary();
      break;
    case 'add': editCreator(null); break;
    case 'find-channels': await lookupCreatorChannels(); break;
    case 'edit': editCreator(creator); break;
    case 'settings': settings(); break;
    case 'choose-setting': {
      const select = document.getElementById(button.dataset.setting);
      select.value=button.dataset.value;
      select.dispatchEvent(new Event('change',{bubbles:true}));
      for (const option of dialog.querySelectorAll('[data-action="choose-setting"]')) {
        const field=document.getElementById(option.dataset.setting);
        option.setAttribute('aria-pressed',String(field.value===option.dataset.value));
        option.textContent=[...field.options].find(item=>item.value===option.dataset.value).textContent;
      }
      break;
    }
    case 'import': showImport(); break;
    case 'twitch-import-start': await twitchImportStart(); break;
    case 'sync-feeds': void syncFeeds(); break;
    case 'accounts': accounts(); break;
    case 'account-window':
      button.disabled = true;
      try {
        if (desktop) { await desktop.account(id); break; }
        const response = await fetch('/api/account-window', {method:'POST', headers:{'Content-Type':'application/json'}, body:JSON.stringify({platform:id})});
        if (!response.ok) throw new Error();
      } catch {
        notify(t('signInError'));
      } finally {
        button.disabled = false;
      }
      break;
    case 'reload':
    case 'finish-sign-in':
      dialog.close();
      if (!selected) void syncFeeds();
      if (selected) {
        syncVideo();
        document.querySelector('#chat-surface')?.removeAttribute('data-key');
        document.querySelector('#chat-surface')?.replaceChildren();
        syncChat();
      }
      break;
    case 'close': dialog.close(); break;
    case 'toggle-play': videoControl?.toggle(); break;
    case 'toggle-audio': toggleAudio(); break;
    case 'hide-pointer': toggleVideoPointer(); break;
    case 'kick-keyboard':
      if (showingKickWatchPage()) {
        kickPointerUntilExit = false;
        hideVideoPointer = false;
        syncPointerControl();
        document.querySelector('#video-surface iframe')?.focus({preventScroll:true});
      }
      break;
    case 'live-sources':
      liveSources(button.dataset.kind);
      break;
    case 'live-choice': {
      const platform = button.dataset.value;
      if (!selected || !availablePlatforms(selected).includes(platform)) break;
      dialog.close();
      if (button.dataset.kind==='chat') {
        chatOverride=platform;
        syncChat();
      } else if (platform!==watching) {
        chatOverride ??= defaultChat(selected,watching);
        watching=platform;
        hideVideoPointer=false;
        positionPlayer();
        syncVideo();
        syncChat();
      }
      document.querySelector('.cinema-hud [data-action="live-sources"]')?.focus({preventScroll:true});
      break;
    }
    case 'switch-stream': {
      const streams = playerStreams();
      if (streams.length < 2) break;
      const current = watchingSource(selected,'youtube').video;
      showStreamPicker(selected,streams,stream=>{
        selected = withBroadcast(selected,stream);
        syncVideo();
        syncChat();
        refreshProfiles();
      },current);
      break;
    }
    case 'quality':
      if (desktop) {
        if (button.getAttribute('aria-busy')==='true') break;
        button.setAttribute('aria-busy','true');
        const revision = videoRevision;
        const choices = await desktop.quality().catch(()=>[]);
        button.removeAttribute('aria-busy');
        if (revision !== videoRevision || dialog.open) break;
        if (Array.isArray(choices)) qualityMenu(choices, choices.find(c=>c.selected)?.value);
        else if (!choices) notify(t('nativeQuality'));
      } else qualityMenu();
      break;
    case 'set-quality': {
      const variant = button.dataset.variant;
      if (desktop) {
        dialog.close();
        positionPlayer();
        const revision=videoRevision;
        const control=document.querySelector('[data-action="quality"]');
        control.setAttribute('aria-busy','true');
        control.focus();
        await new Promise(resolve=>requestAnimationFrame(()=>requestAnimationFrame(resolve)));
        if (revision!==videoRevision) { control.removeAttribute('aria-busy'); return; }
        const applied = await desktop.quality(variant).catch(()=>[]);
        control.removeAttribute('aria-busy');
        if (revision!==videoRevision) return;
        if (!applied?.length) notify(t('nativeQuality'));
        if (!dialog.open && document.activeElement===document.body) control.focus();
        break;
      }
      if (videoControl?.qualities?.().some(choice => choice.value === variant)) videoControl.setQuality(variant);
      dialog.close();
      break;
    }
    case 'toggle-chat':
      showChat = !showChat;
      revealPlayerControls();
      state.sidebarVisible = showChat;
      save();
      setChatVisible();
      syncChat();
      break;
    case 'fullscreen':
      await setViewingFullscreen(!(desktop ? nativeFullscreen : document.fullscreenElement));
      break;
    case 'remove': {
      // A system confirm dialog belongs to the hidden Electron window.
      // Keep the form mounted so Cancel preserves any unsaved input.
      const form = button.form;
      if (!form || !id || !creator) break;
      form.hidden = true;
      form.insertAdjacentHTML('afterend', `<section id="confirm-remove">
        <p>${t('confirm')} <strong>${text(creator.name)}</strong></p>
        <div class="dialog-actions">
          <button type="button" data-action="cancel-remove">${t('cancel')}</button>
          <button type="button" class="danger" data-action="confirm-remove" data-id="${text(id)}">${t('remove')}</button>
        </div></section>`);
      dialog.querySelector('[data-action="cancel-remove"]').focus();
      break;
    }
    case 'cancel-remove': {
      dialog.querySelector('#confirm-remove').remove();
      dialog.querySelector('#creator-form').hidden = false;
      dialog.querySelector('[data-action="remove"]').focus();
      break;
    }
    case 'confirm-remove': {
      if (!dialog.open || !id || button.dataset.id !== dialog.querySelector('#creator-form')?.dataset.id) break;
      const buttons = [...document.querySelectorAll('#creator-list [data-action="channels"]')];
      const index = buttons.findIndex(node=>node.dataset.id===id);
      if (removeSavedChannel(state,id)) save();
      dialog.close();
      if (selected) {
        await setViewingFullscreen(false);
        renderLibrary();
      } else {
        renderLibraryContent();
        renderSyncState();
      }
      const remaining = document.querySelectorAll('#creator-list [data-action="channels"]');
      (remaining[Math.min(index,remaining.length-1)] ?? document.querySelector('[data-action="add"]'))?.focus({preventScroll:true});
      break;
    }
  }
});

document.addEventListener('change', event => {
  const {id, value} = event.target;
  if (id === 'block-mouse') { state.blockMouse=event.target.checked; save(); }
  if (id === 'default-sidebar') { state.sidebarVisible=event.target.checked; save(); }
  if (id === 'auto-group') {
    state.autoGroup = event.target.checked;
    save();
    renderLibraryContent();
  }
  if (id === 'viewing-mode') {
    state.accountViewing = value === 'account';
    save();
    if (selected && state.accountViewing) openAccountStream(selected);
  }
  if (id === 'video-source') {
    if (value !== watching) {
      watching = value;
      showChat = state.sidebarVisible ?? !desktop;
      setChatVisible();
      hideVideoPointer = false;
      if (selected.members) {
        state.groupVideo ??= {};
        state.groupVideo[selected.key]=value;
      }
      selected.videoChoice = value;
      selected.preferred = value;
      save();
      syncVideo();
      syncChat();
      if (desktop || watching === 'twitch' || watching === 'kick') void setViewingFullscreen(true);
      const automatic = document.querySelector('#chat-source option[value=""]');
      if (automatic) automatic.textContent = t('automatic') + ' · ' + names[defaultChat(selected, watching)];
    }
  }
  if (id === 'kick-view') {
    selected.kickWatchPage = value === 'watch-page';
    save();
    if (watching === 'kick') {
      hideVideoPointer = false;
      syncVideo();
      if (showingKickWatchPage()) void setViewingFullscreen(true);
    }
  }
  if (id === 'chat-source') {
    chatOverride = value || null;
    showChat = true;
    state.sidebarVisible = true;
    save();
    setChatVisible();
    syncChat();
  }

});

dialog.addEventListener('submit', event => {
  event.preventDefault();
  if (event.target.id === 'creator-form') saveCreator(event.target);
  if (event.target.id === 'import-form') importPasted(event.target);
});
document.addEventListener('fullscreenchange', () => {
  if (!document.fullscreenElement) {
    hideVideoPointer = false;
    kickPointerUntilExit = false;
  }
  syncFullscreenButton();
  syncPointerControl();
});
let hostPreferences;
function useHostPreferences(preferences, initial=false) {
  if (!preferences) return;
  const {accent,language,liveLibrary}=preferences;
  const restored=restoreLibrary(state,liveLibrary);
  if (restored) localStorage.setItem(storageKey,JSON.stringify(state));
  if (!restored && language===hostPreferences?.language && accent===hostPreferences?.accent) return;
  hostPreferences = {accent,language};
  Object.assign(state,hostPreferences);
  if (initial) return;
  if (restored && !inactive()) void refreshProfiles();
  applyPreferences();
  if (selected) {
    syncStageIdentity();
    playerControls();
  } else renderLibrary();

}

async function startLibrary() {
  if (desktop) {
    desktop.onPage?.(next => {
      if (page === next) return;
      if (dialog.open) dialog.close();
      page = next;
      nativeFullscreen = false;
      renderLibrary();
      if (!inactive()) { void refreshProfiles(); if (!feedStatus.size) void syncFeeds(); }
    });
    desktop.onFrameThumb?.(({url, data}) => {
      if (typeof url === 'string' && typeof data === 'string' && data.startsWith('data:image/jpeg;base64,')) {
        saveFrameThumb(url, data);
        if (!selected) renderLibraryContent();
      }
    });
    desktop.onPreferences(useHostPreferences);
    const preferences=await desktop.preferences();
    useHostPreferences(preferences,true);
    // Migrate legacy libraries once. A real remote edit always wins over an
    // unstamped preview, even when the first cloud pull arrives late.
    if (hostPreferences && (state.libraryRevision > 0 || (state.libraryRevision == null && state.creators.length)) && (!preferences.liveLibrary ||
        state.libraryRevision > preferences.liveLibrary.updatedAtMs)) {
      state.libraryRevision ??= 1;
      localStorage.setItem(storageKey,JSON.stringify(state));
      publishLibrary();
    }
  }
  const nonce = !desktop && location.hash.match(/^#library-transfer=([a-f0-9-]{36})$/)?.[1];
  if (nonce) {
    history.replaceState(null,'','/');
    const response = await fetch('/api/library-transfer',{method:'POST',headers:{'Content-Type':'application/json'},
      body:JSON.stringify({nonce,state:{creators:state.creators,accent:state.accent,language:state.language}})});
    if (response.ok) { window.close(); return; }
  }
  applyPreferences();
  renderLibrary();
  refreshProfiles();
  if (desktop && !localStorage.getItem(storageKey)) {
    const previous = await desktop.library();
    if (previous && !localStorage.getItem(storageKey) && !selected && !dialog.open) {
      state = {...state, ...previous, ...hostPreferences};
      save();
      applyPreferences();
      renderLibrary();
      refreshProfiles();
    }
  }
  void syncFeeds();
}
void startLibrary();
setInterval(syncFeeds, 300_000);
setInterval(refreshProfiles, 90_000);
setInterval(() => { if (inactive()) return; syncPlayerTime(); if (!dialog.open) videoControl?.refresh?.(); }, 1000);
document.addEventListener('visibilitychange', refreshProfiles);
document.addEventListener('error', event => {
  if (!event.target.matches?.('.avatar img, .stage-avatar img, .creator-art > img, .platform-pill img')) return;
  const fallback = event.target.dataset?.fallbackSrc;
  if (fallback) {
    delete event.target.dataset.fallbackSrc;
    event.target.src = fallback;
    return;
  }
  event.target.remove();
}, true);
