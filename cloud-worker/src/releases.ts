/**
 * Cloud-hosted Release Manifest (`latest.json`) for Andromeda macOS, Windows & Android TV in-app updates.
 * Conforms strictly to BOTH Andromeda's structured categorized EN/FR metadata AND standard native
 * desktop updater schema keys (`version`, `notes`, `pub_date`, `platforms.darwin-aarch64`,
 * `platforms.windows-x86_64`, plus `platforms.mac`, `platforms.windows`, and `platforms.androidTv`).
 */

export type ReleaseChangeCategory = "feature" | "option" | "performance" | "ui" | "fix";

export interface ReleaseChangeEntry {
  category: ReleaseChangeCategory;
  en: string;
  fr?: string;
}

export interface ReleaseDelta {
  fromVersionCode: number;
  baseSha256: string;
  url: string;
  sha256: string;
  sizeBytes: number;
}

export interface PlatformArtifact {
  deltas?: ReleaseDelta[];
  url?: string;
  downloadUrl?: string;
  dmgUrl?: string;
  installerUrl?: string;
  latestUrl?: string;
  version?: string;
  versionCode?: number;
  sha256?: string;
  signature?: string;
  sha256Signature?: string;
  sizeBytes?: number;
  dmgSizeBytes?: number;
}

export interface ReleaseFeatureSlide {
  id: string;
  introducedVersionCode?: number;
  supersedesSlideIds?: string[];
  icon: string;
  accentHex?: string;
  imageUrl?: string;
  badgeEn: string;
  badgeFr: string;
  titleEn: string;
  titleFr: string;
  captionEn: string;
  captionFr: string;
  optInFeatureKey?: string;
  optInPromptEn?: string;
  optInPromptFr?: string;
  optInDefaultEnabled?: boolean;
}

export interface ReleaseCarouselSummary {
  version: string;
  versionCode: number;
  notes: string;
  changes: ReleaseChangeEntry[];
}

export interface ReleaseManifest {
  version: string;
  versionCode: number;
  pub_date: string;
  silent?: boolean;
  notes: string;
  changes: ReleaseChangeEntry[];
  slides?: ReleaseFeatureSlide[];
  carouselHistory?: ReleaseCarouselSummary[];
  platforms: {
    mac?: PlatformArtifact;
    windows?: PlatformArtifact;
    androidTv?: PlatformArtifact;
    "darwin-aarch64"?: PlatformArtifact;
    "darwin-x86_64"?: PlatformArtifact;
    "windows-x86_64"?: PlatformArtifact;
  };
}

const VALID_CATEGORIES = new Set<ReleaseChangeCategory>([
  "feature",
  "option",
  "performance",
  "ui",
  "fix",
]);

export function normalizeCategory(raw: unknown): ReleaseChangeCategory | null {
  const s = String(raw ?? "").trim().toLowerCase();
  if (VALID_CATEGORIES.has(s as ReleaseChangeCategory)) return s as ReleaseChangeCategory;
  if (s === "feat" || s === "new" || s === "new_feature") return "feature";
  if (s === "opt" || s === "setting" || s === "new_option") return "option";
  if (s === "perf" || s === "speed") return "performance";
  if (s === "design" || s === "interface" || s === "ux") return "ui";
  if (s === "bug" || s === "bugfix" || s === "bug_fix" || s === "hotfix") return "fix";
  return null;
}

export function parseChangesFromNotes(notes: string): ReleaseChangeEntry[] {
  const out: ReleaseChangeEntry[] = [];
  for (const rawLine of notes.split(/\r?\n/)) {
    const line = rawLine.trim().replace(/^[-*•]\s*/, "");
    if (!line) continue;
    const match = line.match(/^\[([a-zA-Z_-]+)\]\s*(.+)$/);
    if (!match) continue;
    const cat = normalizeCategory(match[1]);
    const text = match[2].trim();
    if (cat && text) {
      out.push({ category: cat, en: text });
    }
  }
  return out;
}

export function formatNotesFromChanges(changes: ReleaseChangeEntry[]): string {
  return changes.map((c) => `[${c.category}] ${c.en}`).join("\n");
}

// <RELEASE_MANIFEST_START>
export const DEFAULT_RELEASE_MANIFEST: ReleaseManifest = {
  "version": "1.6.2",
  "versionCode": 31,
  "pub_date": "2026-12-28T22:18:45Z",
  "notes": "[feature] CAM badges & smart filtering — camrips only appear when no clean release exists, clearly badged CAM on thumbnails, details, and servers.\n[feature] Space-named servers — every server now carries a unique space name (Titan, Hubble, Europa, Saturn, and more) with no repeated provider labels.\n[feature] Upcoming Movies theater status — Watchlist movies still in theaters stay in Library → Upcoming with an IN THEATERS badge and their Streaming or DVD date.\n[performance] Faster Search — instant cached results, typing debounce, and progressive loading so titles appear right away.\n[fix] Fixed Dolby Vision green/pink video playback across macOS, Windows, and Android TV.\n[fix] Kept subtitles anchored cleanly at the bottom of the screen on every platform.\n[fix] Fixed crooked card badge text on Chromecast / Android TV and unified ratings between Home, cards, and Details.\n[fix] Fixed channel 7TV, BetterTTV, and FFZ animated emotes in Android TV LIVE chat and kept Windows delta update base cached.",
  "changes": [
    {
      "category": "feature",
      "en": "CAM badges & smart filtering — camrips only appear when no clean release exists, clearly badged CAM on thumbnails, details, and servers.",
      "fr": "Badges CAM et filtrage intelligent — les camrips n’apparaissent que si aucune version propre n’existe, avec un badge CAM sur les vignettes, détails et serveurs."
    },
    {
      "category": "feature",
      "en": "Space-named servers — every server now carries a unique space name (Titan, Hubble, Europa, Saturn, and more) with no repeated provider labels.",
      "fr": "Serveurs spatiaux — chaque serveur porte désormais un nom spatial unique (Titan, Hubble, Europa, Saturn, etc.) sans répéter le fournisseur."
    },
    {
      "category": "feature",
      "en": "Upcoming Movies theater status — Watchlist movies still in theaters stay in Library → Upcoming with an IN THEATERS badge and their Streaming or DVD date.",
      "fr": "Statut cinéma dans À venir — les films de votre liste encore en salle restent dans Bibliothèque → À venir avec un badge AU CINÉMA et leur date en streaming ou DVD."
    },
    {
      "category": "performance",
      "en": "Faster Search — instant cached results, typing debounce, and progressive loading so titles appear right away.",
      "fr": "Recherche plus rapide — résultats en cache instantanés, anti-rebond et chargement progressif pour afficher les titres tout de suite."
    },
    {
      "category": "fix",
      "en": "Fixed Dolby Vision green/pink video playback across macOS, Windows, and Android TV.",
      "fr": "Correction des couleurs Dolby Vision vertes/roses sur macOS, Windows et Android TV."
    },
    {
      "category": "fix",
      "en": "Kept subtitles anchored cleanly at the bottom of the screen on every platform.",
      "fr": "Les sous-titres restent maintenant ancrés proprement en bas de l’écran sur toutes les plateformes."
    },
    {
      "category": "fix",
      "en": "Fixed crooked card badge text on Chromecast / Android TV and unified ratings between Home, cards, and Details.",
      "fr": "Correction du texte incliné sur les badges Chromecast / Android TV et unification des notes entre l’accueil, les cartes et les détails."
    },
    {
      "category": "fix",
      "en": "Fixed channel 7TV, BetterTTV, and FFZ animated emotes in Android TV LIVE chat and kept Windows delta update base cached.",
      "fr": "Correction des émotes animées 7TV, BetterTTV et FFZ dans le chat LIVE sur Android TV et conservation du cache delta sur Windows."
    }
  ],
  "slides": [
    {
      "id": "cam_theatrical",
      "introducedVersionCode": 31,
      "icon": "cam_theatrical",
      "badgeEn": "New Update",
      "badgeFr": "Nouveauté",
      "titleEn": "CAM Badges & Theater Releases",
      "titleFr": "Badges CAM et sorties en salle",
      "captionEn": "Camrips only show when nothing clean exists, marked CAM. In-theater movies stay in Upcoming with their Streaming or DVD date.",
      "captionFr": "Les camrips ne s’affichent qu’en absence de version propre, avec un badge CAM. Les films au cinéma restent dans À venir avec leur date en streaming ou DVD."
    },
    {
      "id": "space_servers",
      "introducedVersionCode": 31,
      "icon": "space_servers",
      "badgeEn": "New Update",
      "badgeFr": "Nouveauté",
      "titleEn": "Named Servers & Faster Search",
      "titleFr": "Serveurs nommés et recherche rapide",
      "captionEn": "Each server now has a distinct name. Search is faster with instant caching and results appearing right away.",
      "captionFr": "Chaque serveur a maintenant un nom distinct. La recherche est plus rapide avec cache instantané et résultats immédiats."
    },
    {
      "id": "playback_fixes_162",
      "introducedVersionCode": 31,
      "icon": "playback_fixes_162",
      "badgeEn": "Fixes",
      "badgeFr": "Correctifs",
      "titleEn": "Playback, Badges & LIVE Chat Fixes",
      "titleFr": "Correctifs lecture, badges et chat LIVE",
      "captionEn": "Fixed Dolby Vision colors, bottom subtitles, straight TV badges, unified ratings, and animated TV LIVE chat emotes.",
      "captionFr": "Couleurs Dolby Vision, sous-titres en bas, badges TV droits, notes unifiées et émotes animées du chat LIVE sur TV."
    },
    {
      "id": "watch_tracking",
      "introducedVersionCode": 28,
      "icon": "watch_tracking",
      "badgeEn": "Watch Tracking",
      "badgeFr": "Suivi de visionnement",
      "titleEn": "A Better Way to Track Shows",
      "titleFr": "Un meilleur suivi des séries",
      "captionEn": "Use Mark As and episode checkmarks. See when you’re caught up and what’s next in Continue Watching and Upcoming.",
      "captionFr": "Modifiez le statut ou cochez un épisode. Voyez où vous en êtes et ce qui s’en vient dans vos sections de suivi."
    },
    {
      "id": "rewatch_history",
      "introducedVersionCode": 28,
      "icon": "rewatch_history",
      "badgeEn": "Rewatches",
      "badgeFr": "Revisionnage",
      "titleEn": "Every Rewatch Counts",
      "titleFr": "Chaque revisionnage compte",
      "captionEn": "See total plays, count movie rewatches automatically, or log a dated rewatch for a movie, episode or series.",
      "captionFr": "Consultez vos totaux. Le revisionnage des films est compté automatiquement, et vous pouvez aussi choisir une date."
    },
    {
      "id": "simkl_sync_reliable",
      "introducedVersionCode": 28,
      "icon": "simkl_sync_reliable",
      "badgeEn": "SIMKL",
      "badgeFr": "SIMKL",
      "titleEn": "SIMKL Sync on Launch",
      "titleFr": "SIMKL se synchronise au lancement",
      "captionEn": "Sync when you open the app with fewer requests. Watch tracking keeps working if you hit the SIMKL limit.",
      "captionFr": "La synchro démarre à l’ouverture avec moins de requêtes. Le suivi continue même si vous atteignez la limite SIMKL."
    },
    {
      "id": "relay_privacy",
      "introducedVersionCode": 28,
      "icon": "relay_privacy",
      "badgeEn": "Privacy",
      "badgeFr": "Confidentialité",
      "titleEn": "TorBox Relay Protection",
      "titleFr": "Protection TorBox par relais",
      "captionEn": "With Hide my IP on, TorBox and its video require the relay. One small alert flags a direct Torrentio or Comet lookup.",
      "captionFr": "Avec Masquer mon IP, TorBox et ses vidéos exigent le relais. Une alerte signale une recherche directe Torrentio ou Comet.",
      "supersedesSlideIds": [
        "privacy_relay"
      ],
      "optInFeatureKey": "hide_ip",
      "optInPromptEn": "Enable Hide my IP protection?",
      "optInPromptFr": "Activer la protection Masquer mon IP ?",
      "optInDefaultEnabled": true
    },
    {
      "id": "new_avatars",
      "introducedVersionCode": 27,
      "icon": "avatars",
      "accentHex": "#F59E0B",
      "badgeEn": "New Avatars",
      "badgeFr": "Nouveaux avatars",
      "titleEn": "Redesigned Profile Avatars",
      "titleFr": "Nouveaux avatars de profil",
      "captionEn": "Choose one of eight colorful ink portraits to update your profile instantly.",
      "captionFr": "Choisissez parmi huit portraits à l’encre en couleur pour mettre à jour votre profil instantanément."
    },
    {
      "id": "ui_polish_simkl",
      "introducedVersionCode": 27,
      "icon": "polish",
      "accentHex": "#F59E0B",
      "badgeEn": "Visual Polish",
      "badgeFr": "Finition visuelle",
      "titleEn": "A Cleaner Interface",
      "titleFr": "Une interface plus épurée",
      "captionEn": "Unified Tabler icons, a sleeker profile menu and pure-OLED surfaces across the app.",
      "captionFr": "Icônes Tabler unifiées, menu de profil épuré et surfaces OLED dans toute l’application."
    },
    {
      "id": "device_optimization",
      "introducedVersionCode": 26,
      "icon": "speed",
      "accentHex": "#22C55E",
      "badgeEn": "Performance · All Devices",
      "badgeFr": "Performance · Tous les appareils",
      "titleEn": "Global Device Optimization",
      "titleFr": "Optimisation sur tous les appareils",
      "captionEn": "Faster lazy tab loading, lower RAM & GPU usage on macOS, Windows, and Android TV, plus smoother D-pad navigation.",
      "captionFr": "Chargement paresseux des onglets, RAM et GPU réduits sur macOS, Windows et Android TV, et navigation TV plus fluide."
    },
    {
      "id": "redesigned_tags",
      "introducedVersionCode": 26,
      "icon": "tag",
      "accentHex": "#EC4899",
      "badgeEn": "Visual Polish",
      "badgeFr": "Finition visuelle",
      "titleEn": "New Matte Tags & Badges",
      "titleFr": "Nouveaux badges mats",
      "captionEn": "Deep OLED-native tag colors with custom icons across cards, LIVE streams, server picker, and unreleased episodes.",
      "captionFr": "Badges OLED aux couleurs profondes avec icônes dédiées sur les cartes, flux LIVE, serveurs et épisodes à venir."
    },
    {
      "id": "live_hub",
      "introducedVersionCode": 23,
      "icon": "live",
      "accentHex": "#FF2E55",
      "badgeEn": "Previous Update · LIVE",
      "badgeFr": "Mise à jour · LIVE",
      "titleEn": "LIVE Streaming Hub",
      "titleFr": "Espace LIVE",
      "captionEn": "Watch Twitch, Kick, and YouTube live with smooth unified chat, phone QR sign-in, and multi-stream switching.",
      "captionFr": "Regardez Twitch, Kick et YouTube en direct avec chat unifié fluide, connexion QR et multi-flux.",
      "optInFeatureKey": "show_live_tab",
      "optInPromptEn": "Show the new LIVE tab in your navigation?",
      "optInPromptFr": "Afficher le nouvel onglet LIVE dans votre navigation ?",
      "optInDefaultEnabled": true
    },
    {
      "id": "universal_player",
      "introducedVersionCode": 25,
      "icon": "movie",
      "accentHex": "#8B5CF6",
      "badgeEn": "Universal Player",
      "badgeFr": "Lecteur universel",
      "titleEn": "Unified Cinema Player",
      "titleFr": "Lecteur cinéma unifié",
      "captionEn": "Consistent sleek controls across macOS, Windows, and Android TV with scrub preview, forced subtitles, and TV trailers.",
      "captionFr": "Contrôles unifiés sur macOS, Windows et Android TV avec aperçu de recherche, sous-titres forcés et bandes-annonces."
    },
    {
      "id": "simkl_lists",
      "introducedVersionCode": 25,
      "icon": "sparkles",
      "accentHex": "#38BDF8",
      "badgeEn": "Library & Simkl",
      "badgeFr": "Bibliothèque & Simkl",
      "titleEn": "Simkl Lists & Library Settings",
      "titleFr": "Listes Simkl et Bibliothèque",
      "captionEn": "Browse your own and shared SIMKL lists, with recent watches first and feedback when you add a title.",
      "captionFr": "Parcourez vos listes SIMKL et les listes partagées, avec les visionnements récents en premier."
    },
    {
      "id": "accent_wheel",
      "introducedVersionCode": 25,
      "icon": "palette",
      "accentHex": "#F59E0B",
      "badgeEn": "Personalization",
      "badgeFr": "Personnalisation",
      "titleEn": "Custom Accent Color Wheel",
      "titleFr": "Roue de couleur personnalisée",
      "captionEn": "Pick any color from the interactive HSV wheel with automatic contrast-safe labels across every screen.",
      "captionFr": "Choisissez n'importe quelle couleur depuis la roue HSV avec texte contrasté automatique partout."
    },
    {
      "id": "privacy_relay",
      "introducedVersionCode": 25,
      "icon": "shield",
      "accentHex": "#10B981",
      "badgeEn": "Privacy",
      "badgeFr": "Confidentialité",
      "titleEn": "Built-In IP Privacy",
      "titleFr": "Protection IP intégrée",
      "captionEn": "Hide your IP during addon lookups and playback via Andromeda's Cloudflare relay with seamless fallback.",
      "captionFr": "Masquez votre IP lors de la recherche et de la lecture via le relais Cloudflare avec bascule automatique.",
      "optInFeatureKey": "hide_ip",
      "optInPromptEn": "Enable Hide my IP protection?",
      "optInPromptFr": "Activer la protection Masquer mon IP ?",
      "optInDefaultEnabled": true
    },
    {
      "id": "movie_previews",
      "introducedVersionCode": 25,
      "icon": "home",
      "accentHex": "#06B6D4",
      "badgeEn": "Discovery",
      "badgeFr": "Découverte",
      "titleEn": "Dynamic Backdrops & Fresh Picks",
      "titleFr": "Décors dynamiques et sélections",
      "captionEn": "Auto-rotating HD movie stills on Details, Simkl cast portrait fallback, and fresher Home recommendations.",
      "captionFr": "Décors HD rotatifs sur les films, portraits Simkl manquants et recommandations renouvelées."
    }
  ],
  "carouselHistory": [
    {
      "version": "1.6.0",
      "versionCode": 29,
      "notes": "[fix] Continue Watching restores the next episode for caught-up shows at launch, without a manual SIMKL sync.\n[feature] Future updates can use smaller downloads on macOS, Windows and Android TV when a compatible installer is available.",
      "changes": [
        {
          "category": "fix",
          "en": "Continue Watching restores the next episode for caught-up shows at launch, without a manual SIMKL sync.",
          "fr": "À reprendre retrouve le prochain épisode des séries à jour à l’ouverture, sans synchro SIMKL manuelle."
        },
        {
          "category": "feature",
          "en": "Future updates can use smaller downloads on macOS, Windows and Android TV when a compatible installer is available.",
          "fr": "Les prochaines mises à jour pourront télécharger moins de données sur macOS, Windows et Android TV si un installateur compatible est disponible."
        }
      ]
    },
    {
      "version": "1.6.1",
      "versionCode": 30,
      "notes": "[ui] Smooth gliding scroll on TV and Chromecast whether Low Animation is on or off.\n[ui] Official Twitch, Kick, and YouTube logos on LIVE creator channel badges.\n[fix] Pressing Down or Up in grids and carousels on TV now stays in the same column instead of jumping back to the left.\n[fix] Top navigation bar stays visible while scrolling the Discover page on Android TV and Chromecast.",
      "changes": [
        {
          "category": "ui",
          "en": "Smooth gliding scroll on TV and Chromecast whether Low Animation is on or off."
        },
        {
          "category": "ui",
          "en": "Official Twitch, Kick, and YouTube logos on LIVE creator channel badges."
        },
        {
          "category": "fix",
          "en": "Pressing Down or Up in grids and carousels on TV now stays in the same column instead of jumping back to the left."
        },
        {
          "category": "fix",
          "en": "Top navigation bar stays visible while scrolling the Discover page on Android TV and Chromecast."
        }
      ]
    }
  ],
  "platforms": {
    "mac": {
      "url": "",
      "downloadUrl": "",
      "dmgUrl": "",
      "sha256": "",
      "signature": "",
      "sizeBytes": 0
    },
    "windows": {
      "url": "",
      "downloadUrl": "",
      "installerUrl": "",
      "sha256": "",
      "signature": "",
      "sizeBytes": 0
    },
    "androidTv": {
      "version": "1.3.1",
      "versionCode": 16,
      "url": "",
      "downloadUrl": "",
      "latestUrl": "",
      "sha256": "",
      "sizeBytes": 0
    }
  }
};
// <RELEASE_MANIFEST_END>

function assertHttpsIfPresent(val: string | undefined, fieldName: string): void {
  if (val && !val.startsWith("https://")) {
    throw new Error(`Platform ${fieldName} must use HTTPS.`);
  }
}

function sanitizeArtifact(raw: unknown, nativeOnly = false): PlatformArtifact | undefined {
  if (!raw || typeof raw !== "object") return undefined;
  const obj = raw as Record<string, unknown>;
  const url = typeof obj.url === "string" ? obj.url.trim() : "";
  const downloadUrl = typeof obj.downloadUrl === "string" ? obj.downloadUrl.trim() : "";
  const dmgUrl = typeof obj.dmgUrl === "string" ? obj.dmgUrl.trim() : undefined;
  const installerUrl = typeof obj.installerUrl === "string" ? obj.installerUrl.trim() : undefined;
  const latestUrl = typeof obj.latestUrl === "string" ? obj.latestUrl.trim() : undefined;
  const version = typeof obj.version === "string" ? obj.version.trim() : undefined;
  const versionCode =
    typeof obj.versionCode === "number" && Number.isInteger(obj.versionCode) && obj.versionCode > 0
      ? obj.versionCode
      : undefined;
  const sha256 = typeof obj.sha256 === "string" ? obj.sha256.trim().toLowerCase() : "";
  const signature = typeof obj.signature === "string" ? obj.signature.trim() : undefined;
  const sha256Signature = typeof obj.sha256Signature === "string" ? obj.sha256Signature.trim() : undefined;
  const sizeBytes =
    typeof obj.sizeBytes === "number" && Number.isFinite(obj.sizeBytes) && obj.sizeBytes >= 0
      ? Math.floor(obj.sizeBytes)
      : undefined;
  const dmgSizeBytes =
    typeof obj.dmgSizeBytes === "number" && Number.isFinite(obj.dmgSizeBytes) && obj.dmgSizeBytes >= 0
      ? Math.floor(obj.dmgSizeBytes)
      : undefined;

  assertHttpsIfPresent(url, "url");
  assertHttpsIfPresent(downloadUrl, "downloadUrl");
  assertHttpsIfPresent(dmgUrl, "dmgUrl");
  assertHttpsIfPresent(installerUrl, "installerUrl");
  assertHttpsIfPresent(latestUrl, "latestUrl");
  if (sha256 && !/^[0-9a-f]{64}$/.test(sha256)) {
    throw new Error("Platform sha256 must be a valid 64-character lowercase hex digest.");
  }

  if (nativeOnly) {
    const resolvedUrl = url || downloadUrl;
    return {
      url: resolvedUrl,
      ...(signature ? { signature } : {}),
      ...(sha256Signature ? { sha256Signature } : {}),
    };
  }

  const deltas: ReleaseDelta[] = Array.isArray(obj.deltas)
    ? obj.deltas.slice(0, 8).flatMap((value) => {
        if (!value || typeof value !== "object") return [];
        const d = value as Record<string, unknown>;
        if (typeof d.fromVersionCode !== "number" || !Number.isSafeInteger(d.fromVersionCode) ||
            d.fromVersionCode <= 0 ||
            typeof d.sizeBytes !== "number" || !Number.isSafeInteger(d.sizeBytes) ||
            d.sizeBytes <= 0 || d.sizeBytes >= (sizeBytes ?? 0) ||
            typeof d.baseSha256 !== "string" || !/^[0-9a-f]{64}$/.test(d.baseSha256) ||
            typeof d.sha256 !== "string" || !/^[0-9a-f]{64}$/.test(d.sha256) ||
            typeof d.url !== "string" || !d.url.startsWith("https://")) return [];
        return [{
          fromVersionCode: d.fromVersionCode,
          sizeBytes: d.sizeBytes,
          baseSha256: d.baseSha256,
          sha256: d.sha256,
          url: d.url,
        }];
      })
    : [];
  const resolvedDownloadUrl = downloadUrl || url;
  return {
    ...(version ? { version } : {}),
    ...(versionCode ? { versionCode } : {}),
    ...(url || resolvedDownloadUrl ? { url: url || resolvedDownloadUrl } : {}),
    downloadUrl: resolvedDownloadUrl,
    ...(dmgUrl ? { dmgUrl } : {}),
    ...(installerUrl ? { installerUrl } : {}),
    ...(latestUrl ? { latestUrl } : {}),
    sha256,
    ...(signature ? { signature } : {}),
    ...(sha256Signature ? { sha256Signature } : {}),
    sizeBytes: sizeBytes ?? 0,
    ...(deltas.length ? { deltas } : {}),
    ...(dmgSizeBytes ? { dmgSizeBytes } : {}),
  };
}

export function manifestHasAnyDownloadUrl(m: ReleaseManifest): boolean {
  const p = m.platforms || {};
  return Boolean(
    p.mac?.downloadUrl ||
      p.mac?.url ||
      p.mac?.dmgUrl ||
      p["darwin-aarch64"]?.url ||
      p.windows?.downloadUrl ||
      p.windows?.url ||
      p["windows-x86_64"]?.url ||
      p.androidTv?.downloadUrl ||
      p.androidTv?.url
  );
}

function normalizeStructuredChanges(value: unknown): ReleaseChangeEntry[] {
  const changes: ReleaseChangeEntry[] = [];
  if (Array.isArray(value)) {
    for (const item of value) {
      if (!item || typeof item !== "object") continue;
      const rec = item as Record<string, unknown>;
      const cat = normalizeCategory(rec.category);
      const en = typeof rec.en === "string" ? rec.en.trim() : typeof rec.text === "string" ? rec.text.trim() : "";
      const fr = typeof rec.fr === "string" ? rec.fr.trim() : "";
      if (cat && en) {
        changes.push({
          category: cat,
          en: en.slice(0, 240),
          ...(fr ? { fr: fr.slice(0, 240) } : {}),
        });
      }
    }
  }

  return changes;
}

export function validateAndNormalizeReleaseManifest(input: unknown): ReleaseManifest {
  if (!input || typeof input !== "object") {
    throw new Error("Release manifest must be a JSON object.");
  }
  const obj = input as Record<string, unknown>;
  const version = typeof obj.version === "string" ? obj.version.trim() : "";
  if (!version || version.length > 32) {
    throw new Error("Release version is required (e.g. '1.2.0').");
  }
  const versionCode = Number(obj.versionCode);
  if (!Number.isInteger(versionCode) || versionCode < 1) {
    throw new Error("Release versionCode must be a positive integer.");
  }
  const pubDateRaw = typeof obj.pub_date === "string" && obj.pub_date.trim()
    ? obj.pub_date.trim()
    : new Date().toISOString();

  let changes = normalizeStructuredChanges(obj.changes);

  let notes = typeof obj.notes === "string" ? obj.notes.trim() : "";
  if (changes.length === 0 && notes) {
    changes = parseChangesFromNotes(notes);
  }
  if (!notes && changes.length > 0) {
    notes = formatNotesFromChanges(changes);
  }

  const rawPlatforms = (obj.platforms && typeof obj.platforms === "object"
    ? obj.platforms
    : {}) as Record<string, unknown>;

  const mac = sanitizeArtifact(rawPlatforms.mac);
  const windows = sanitizeArtifact(rawPlatforms.windows);
  const androidTv = sanitizeArtifact(rawPlatforms.androidTv);
  const darwinAarch64 = sanitizeArtifact(rawPlatforms["darwin-aarch64"], true);
  const darwinX86_64 = sanitizeArtifact(rawPlatforms["darwin-x86_64"], true);
  const windowsX86_64 = sanitizeArtifact(rawPlatforms["windows-x86_64"], true);

  let slides: ReleaseFeatureSlide[] = [];
  if (Array.isArray(obj.slides)) {
    for (const item of obj.slides) {
      if (!item || typeof item !== "object") continue;
      const rec = item as Record<string, unknown>;
      const str = (k: string, max = 240) => typeof rec[k] === "string" ? String(rec[k]).trim().slice(0, max) : "";
      const titleEn = str("titleEn", 120);
      const titleFr = str("titleFr", 120);
      if (!titleEn && !titleFr) continue;
      const optInKey = str("optInFeatureKey", 64);
      const imageUrl = str("imageUrl", 512);
      const safeImageUrl = imageUrl.startsWith("https://") ? imageUrl : "";
      const accentHex = str("accentHex", 16);
      const supersedesSlideIds = Array.isArray(rec.supersedesSlideIds)
        ? [...new Set(rec.supersedesSlideIds
          .filter((id): id is string => typeof id === "string" && id.trim().length > 0)
          .map((id) => id.trim().slice(0, 64)))].slice(0, 16)
        : [];
      slides.push({
        id: str("id", 64) || `slide_${slides.length + 1}`,
        ...(typeof rec.introducedVersionCode === "number" && Number.isSafeInteger(rec.introducedVersionCode) &&
          rec.introducedVersionCode > 0 ? { introducedVersionCode: rec.introducedVersionCode } : {}),
        ...(supersedesSlideIds.length > 0 ? { supersedesSlideIds } : {}),
        icon: str("icon", 32) || "sparkles",
        ...(accentHex ? { accentHex } : {}),
        ...(safeImageUrl ? { imageUrl: safeImageUrl } : {}),
        badgeEn: str("badgeEn", 64),
        badgeFr: str("badgeFr", 64),
        titleEn,
        titleFr,
        captionEn: str("captionEn", 280),
        captionFr: str("captionFr", 280),
        ...(optInKey ? { optInFeatureKey: optInKey } : {}),
        ...(str("optInPromptEn", 180) ? { optInPromptEn: str("optInPromptEn", 180) } : {}),
        ...(str("optInPromptFr", 180) ? { optInPromptFr: str("optInPromptFr", 180) } : {}),
        ...(typeof rec.optInDefaultEnabled === "boolean" ? { optInDefaultEnabled: rec.optInDefaultEnabled } : {}),
      });
    }
  }

  const carouselHistory: ReleaseCarouselSummary[] = [];
  if (Array.isArray(obj.carouselHistory)) {
    const versions = new Set<number>();
    for (const item of obj.carouselHistory) {
      if (!item || typeof item !== "object") continue;
      const rec = item as Record<string, unknown>;
      if (typeof rec.version !== "string" || !/^\d+\.\d+\.\d+$/.test(rec.version) ||
          typeof rec.versionCode !== "number" || !Number.isSafeInteger(rec.versionCode) ||
          rec.versionCode <= 0 || versions.has(rec.versionCode)) continue;
      const historyNotes = typeof rec.notes === "string" ? rec.notes.trim() : "";
      const historyChanges = normalizeStructuredChanges(rec.changes);
      if (!historyNotes && historyChanges.length === 0) continue;
      versions.add(rec.versionCode);
      carouselHistory.push({
        version: rec.version,
        versionCode: rec.versionCode,
        notes: historyNotes,
        changes: historyChanges,
      });
    }
  }

  const silent = obj.silent === true;

  return {
    version,
    versionCode,
    pub_date: pubDateRaw,
    ...(silent ? { silent: true } : {}),
    notes,
    changes,
    ...(slides.length > 0 ? { slides } : {}),
    ...(carouselHistory.length > 0 ? { carouselHistory } : {}),
    platforms: {
      ...(mac ? { mac } : {}),
      ...(darwinAarch64 ? { "darwin-aarch64": darwinAarch64 } : {}),
      ...(darwinX86_64 ? { "darwin-x86_64": darwinX86_64 } : {}),
      ...(windows ? { windows } : {}),
      ...(windowsX86_64 ? { "windows-x86_64": windowsX86_64 } : {}),
      ...(androidTv ? { androidTv } : {}),
    },
  };
}
