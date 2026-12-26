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

export interface PlatformArtifact {
  url?: string;
  downloadUrl?: string;
  dmgUrl?: string;
  installerUrl?: string;
  latestUrl?: string;
  version?: string;
  versionCode?: number;
  sha256?: string;
  signature?: string;
  sizeBytes?: number;
  dmgSizeBytes?: number;
}

export interface ReleaseFeatureSlide {
  id: string;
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

export interface ReleaseManifest {
  version: string;
  versionCode: number;
  pub_date: string;
  silent?: boolean;
  notes: string;
  changes: ReleaseChangeEntry[];
  slides?: ReleaseFeatureSlide[];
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
  "version": "1.5.0",
  "versionCode": 26,
  "pub_date": "2026-12-25T17:23:44Z",
  "notes": "[performance] Strict lazy top-bar tab loading across macOS, Windows, and Android TV with instant request cancellation when switching tabs and 300ms TV D-pad debounce so tabs never load while scrolling past them.\n[performance] Major RAM, CPU, and GPU reductions on every device: idle window pause and player cleanup on macOS, minimized RAM trimming on Windows, and hardware-backed low-memory rendering under 200 MB on Chromecast and Android TV.\n[ui] Redesigned the What's New carousel with a sleek onboarding dialog layout, added Global Device Optimization and Matte Tags preview slides, and cleaned up LIVE preview cards.\n[ui] Unified all in-app, IP fallback, error, Watchlist, and player notifications with a crisp new dark alert-toast design, and aligned Save Swatch and opt-in button labels cleanly with their icons.\n[ui] Clearer Upcoming state on Show Details for unreleased and TBA episodes, hiding playable buttons and replacing broken thumbnails with dimmed show artwork and release-date badges.\n[ui] Made the Discover \"Because You Watched\" carousel scroll edge-to-edge, aligned Android TV overscan margins and contrast, and restored crisp Full HD and Retina hero backdrops with sharp Android TV thumbnails.\n[fix] Eliminated vertical screen jumping when moving horizontally across buttons on Android TV and Chromecast.\n[fix] Fixed Simkl watched syncing for TMDB shows (like Invasion) and HTTP 429 rate-limit errors by removing redundant pre-search requests, adding automatic backoff and queued retry, and clearing stale dedupe locks on unmark.\n[fix] Excluded hidden Simkl lists from the Add to List modal and Details in-list indicator, added show-backdrop fallback for missing aired episode thumbnails, and fixed mid-parenthesis toast text splitting.",
  "changes": [
    {
      "category": "performance",
      "en": "Strict lazy top-bar tab loading across macOS, Windows, and Android TV with instant request cancellation when switching tabs and 300ms TV D-pad debounce so tabs never load while scrolling past them."
    },
    {
      "category": "performance",
      "en": "Major RAM, CPU, and GPU reductions on every device: idle window pause and player cleanup on macOS, minimized RAM trimming on Windows, and hardware-backed low-memory rendering under 200 MB on Chromecast and Android TV."
    },
    {
      "category": "ui",
      "en": "Redesigned the What's New carousel with a sleek onboarding dialog layout, added Global Device Optimization and Matte Tags preview slides, and cleaned up LIVE preview cards."
    },
    {
      "category": "ui",
      "en": "Unified all in-app, IP fallback, error, Watchlist, and player notifications with a crisp new dark alert-toast design, and aligned Save Swatch and opt-in button labels cleanly with their icons."
    },
    {
      "category": "ui",
      "en": "Clearer Upcoming state on Show Details for unreleased and TBA episodes, hiding playable buttons and replacing broken thumbnails with dimmed show artwork and release-date badges."
    },
    {
      "category": "ui",
      "en": "Made the Discover \"Because You Watched\" carousel scroll edge-to-edge, aligned Android TV overscan margins and contrast, and restored crisp Full HD and Retina hero backdrops with sharp Android TV thumbnails."
    },
    {
      "category": "fix",
      "en": "Eliminated vertical screen jumping when moving horizontally across buttons on Android TV and Chromecast."
    },
    {
      "category": "fix",
      "en": "Fixed Simkl watched syncing for TMDB shows (like Invasion) and HTTP 429 rate-limit errors by removing redundant pre-search requests, adding automatic backoff and queued retry, and clearing stale dedupe locks on unmark."
    },
    {
      "category": "fix",
      "en": "Excluded hidden Simkl lists from the Add to List modal and Details in-list indicator, added show-backdrop fallback for missing aired episode thumbnails, and fixed mid-parenthesis toast text splitting."
    }
  ],
  "slides": [
    {
      "id": "new_avatars",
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
      "icon": "polish",
      "accentHex": "#F59E0B",
      "badgeEn": "Polish & Sync",
      "badgeFr": "Finition & Synchro",
      "titleEn": "Cleaner UI, Visual Polish & Smarter Simkl Sync",
      "titleFr": "Interface épurée, finition OLED et Simkl plus rapide",
      "captionEn": "Unified Tabler icons, a sleeker profile menu, pure-OLED surfaces across all screens, and faster two-phase Simkl syncing without rate limits.",
      "captionFr": "Icônes Tabler unifiées, menu de profil épuré, surfaces OLED pures et synchronisation Simkl en deux phases sans limites de requêtes."
    },
    {
      "id": "device_optimization",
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
      "icon": "sparkles",
      "accentHex": "#38BDF8",
      "badgeEn": "Library & Simkl",
      "badgeFr": "Bibliothèque & Simkl",
      "titleEn": "Simkl Lists & Library Settings",
      "titleFr": "Listes Simkl et Bibliothèque",
      "captionEn": "Browse owned and shared Simkl lists, fixed newest-first Watched sorting, safe Rewatch, and Watchlist toasts.",
      "captionFr": "Parcourez vos listes Simkl, tri récent des vus corrigé, mode Revoir sécurisé et alertes de liste à voir."
    },
    {
      "id": "accent_wheel",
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
    };
  }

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
    sizeBytes: sizeBytes ?? 0,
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

  let changes: ReleaseChangeEntry[] = [];
  if (Array.isArray(obj.changes)) {
    for (const item of obj.changes) {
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
      slides.push({
        id: str("id", 64) || `slide_${slides.length + 1}`,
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

  const silent = obj.silent === true;

  return {
    version,
    versionCode,
    pub_date: pubDateRaw,
    ...(silent ? { silent: true } : {}),
    notes,
    changes,
    ...(slides.length > 0 ? { slides } : {}),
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
