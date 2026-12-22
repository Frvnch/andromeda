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

export interface ReleaseManifest {
  version: string;
  versionCode: number;
  pub_date: string;
  silent?: boolean;
  notes: string;
  changes: ReleaseChangeEntry[];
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
  "version": "1.4.0",
  "versionCode": 22,
  "pub_date": "2026-12-22T05:45:18Z",
  "notes": "[feature] New LIVE tab on macOS and Windows: Watch Twitch, Kick, and YouTube streams directly inside Andromeda with unified cinema controls, automatic fullscreen, and auto-hiding HUD\n[feature] Cross-platform channel grouping, integrated chat & multi-stream switching: Combine a creator's Twitch, Kick, and YouTube channels into one card, pick independent video and chat sources, enjoy BetterTTV & 7TV emotes in Twitch chat, and switch simultaneous YouTube streams in-player\n[feature] Automatic live detection, following imports & private cloud sync: Sync your saved channels, groups, hidden channels, and LIVE playback preferences via Andromeda Cloud while keeping all provider logins, cookies, and browser sessions strictly on-device\n[option] LIVE visibility toggle & dedicated Settings section: Show or hide the LIVE navigation tab in General settings or onboarding, hide unwanted channels, and customize auto-grouping, chat visibility, and video mouse blocking\n[ui] Sharper Discover service logos & improved Chromecast menus: Upgraded to a crisp six-column logo-only service grid with wider Genre and Country dropdowns, improved Chromecast sizing and D-pad navigation, and compact Andromeda-styled menus in LIVE\n[ui] More frequent shooting stars across the background on macOS, Windows, and Android TV\n[fix] Persistent mute in LIVE playback: Muted streams now stay muted across reloads, buffering, and provider video replacements until you deliberately unmute\n[fix] Fixed YouTube live chat clipping on narrow sidebars with cleaner wrapping for long usernames and viewer counts while keeping the existing chat width and font size",
  "changes": [
    {
      "category": "feature",
      "en": "New LIVE tab on macOS and Windows: Watch Twitch, Kick, and YouTube streams directly inside Andromeda with unified cinema controls, automatic fullscreen, and auto-hiding HUD",
      "fr": "Nouvel onglet LIVE sur macOS et Windows : regardez Twitch, Kick et YouTube directement dans Andromeda avec des contrôles unifiés, plein écran automatique et barre masquée automatiquement"
    },
    {
      "category": "feature",
      "en": "Cross-platform channel grouping, integrated chat & multi-stream switching: Combine a creator's Twitch, Kick, and YouTube channels into one card, pick independent video and chat sources, enjoy BetterTTV & 7TV emotes in Twitch chat, and switch simultaneous YouTube streams in-player",
      "fr": "Regroupement multiplateforme, chat intégré et multi-flux : combinez les chaînes Twitch, Kick et YouTube d'un créateur, choisissez la vidéo et le chat séparément, profitez des emotes BetterTTV et 7TV sur Twitch et changez de flux YouTube en direct depuis le lecteur"
    },
    {
      "category": "feature",
      "en": "Automatic live detection, following imports & private cloud sync: Sync your saved channels, groups, hidden channels, and LIVE playback preferences via Andromeda Cloud while keeping all provider logins, cookies, and browser sessions strictly on-device",
      "fr": "Détection en direct, import des abonnements et synchro cloud privée : synchronisez vos chaînes, groupes, chaînes masquées et préférences LIVE via Andromeda Cloud tout en gardant vos sessions, cookies et identifiants uniquement sur l'appareil"
    },
    {
      "category": "option",
      "en": "LIVE visibility toggle & dedicated Settings section: Show or hide the LIVE navigation tab in General settings or onboarding, hide unwanted channels, and customize auto-grouping, chat visibility, and video mouse blocking",
      "fr": "Bouton d'affichage LIVE et réglages dédiés : affichez ou masquez l'onglet LIVE dans Général ou lors de la configuration, masquez des chaînes et personnalisez le regroupement automatique, le chat et le blocage de la souris sur la vidéo"
    },
    {
      "category": "ui",
      "en": "Sharper Discover service logos & improved Chromecast menus: Upgraded to a crisp six-column logo-only service grid with wider Genre and Country dropdowns, improved Chromecast sizing and D-pad navigation, and compact Andromeda-styled menus in LIVE",
      "fr": "Logos de services plus nets dans Découvrir et menus Chromecast améliorés : grille de logos à six colonnes haute qualité, menus Genre et Pays plus spacieux, meilleure navigation sur Chromecast et menus compacts dans LIVE"
    },
    {
      "category": "ui",
      "en": "More frequent shooting stars across the background on macOS, Windows, and Android TV",
      "fr": "Étoiles filantes plus fréquentes en arrière-plan sur macOS, Windows et Android TV"
    },
    {
      "category": "fix",
      "en": "Persistent mute in LIVE playback: Muted streams now stay muted across reloads, buffering, and provider video replacements until you deliberately unmute",
      "fr": "Mode muet persistant dans LIVE : le lecteur reste muet malgré les rechargements, la mise en mémoire tampon ou les remplacements vidéo jusqu'à ce que vous réactiviez le son"
    },
    {
      "category": "fix",
      "en": "Fixed YouTube live chat clipping on narrow sidebars with cleaner wrapping for long usernames and viewer counts while keeping the existing chat width and font size",
      "fr": "Correction du chat YouTube coupé dans les barres latérales étroites avec un meilleur retour à la ligne des pseudos longs et du nombre de spectateurs tout en conservant la largeur et la taille du texte"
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

  const silent = obj.silent === true;

  return {
    version,
    versionCode,
    pub_date: pubDateRaw,
    ...(silent ? { silent: true } : {}),
    notes,
    changes,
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
