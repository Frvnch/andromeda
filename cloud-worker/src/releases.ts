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
  "version": "1.1.2",
  "versionCode": 9,
  "pub_date": "2026-12-07T00:19:11Z",
  "notes": "[feature] Added the native Andromeda Windows Desktop App with dark mode styling and automatic in-app updates.\n[feature] Hold OK on any poster on Android TV to open a quick-actions menu for Watched, Watchlist, Favorites, and Continue Watching.\n[ui] Moved App Version & Updates to the top of Settings > General with an inline Update Now button and clear live status on every device.\n[ui] Simplified the Library toolbar into one clean Sync button across Android TV, macOS, and Windows.\n[fix] Added automatic encrypted DNS fallback (1.1.1.1 / 8.8.8.8) so signing in, requesting codes, and syncing work reliably even when a router or ISP blocks workers.dev DNS.\n[fix] Reworked the in-app auto-updater across Mac, Windows, and Chromecast / Android TV for reliable version detection, installation, and automatic relaunch.\n[fix] Fixed the Discover page showing no titles on Android TV when no filters are selected.\n[fix] Fixed thumbnails staying blank when scrolling down rows or sideways across carousels on Android TV.",
  "changes": [
    {
      "category": "feature",
      "en": "Added the native Andromeda Windows Desktop App with dark mode styling and automatic in-app updates.",
      "fr": "Ajout de l'application native Andromeda pour Windows avec thème sombre et mises à jour automatiques intégrées."
    },
    {
      "category": "feature",
      "en": "Hold OK on any poster on Android TV to open a quick-actions menu for Watched, Watchlist, Favorites, and Continue Watching.",
      "fr": "Maintenez OK sur une affiche sur Android TV pour ouvrir le menu rapide : Vu, Liste à voir, Favoris et En cours."
    },
    {
      "category": "ui",
      "en": "Moved App Version & Updates to the top of Settings > General with an inline Update Now button and clear live status on every device.",
      "fr": "Section Version et mises à jour placée en haut de Paramètres > Général avec bouton Mettre à jour direct et statut clair sur chaque appareil."
    },
    {
      "category": "ui",
      "en": "Simplified the Library toolbar into one clean Sync button across Android TV, macOS, and Windows.",
      "fr": "Simplification de la barre Bibliothèque avec un seul bouton Synchroniser sur Android TV, macOS et Windows."
    },
    {
      "category": "fix",
      "en": "Added automatic encrypted DNS fallback (1.1.1.1 / 8.8.8.8) so signing in, requesting codes, and syncing work reliably even when a router or ISP blocks workers.dev DNS.",
      "fr": "Ajout d'un DNS chiffré de secours automatique (1.1.1.1 / 8.8.8.8) pour que la connexion, les demandes de code et la synchronisation fonctionnent même si le routeur ou le FAI bloque workers.dev."
    },
    {
      "category": "fix",
      "en": "Reworked the in-app auto-updater across Mac, Windows, and Chromecast / Android TV for reliable version detection, installation, and automatic relaunch.",
      "fr": "Refonte complète du système de mise à jour sur Mac, Windows et Chromecast / Android TV pour une détection et une installation fiables."
    },
    {
      "category": "fix",
      "en": "Fixed the Discover page showing no titles on Android TV when no filters are selected.",
      "fr": "Correction de la page Découvrir affichant aucun titre sur Android TV lorsqu'aucun filtre n'est sélectionné."
    },
    {
      "category": "fix",
      "en": "Fixed thumbnails staying blank when scrolling down rows or sideways across carousels on Android TV.",
      "fr": "Correction des vignettes restant vides lors du défilement vertical ou horizontal sur Android TV."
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
      "version": "1.0.3",
      "versionCode": 6,
      "url": "",
      "downloadUrl": "",
      "latestUrl": "https://github.com/Frvnch/andromeda/releases/latest/download/Andromeda-TV.apk",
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

  return {
    version,
    versionCode,
    pub_date: pubDateRaw,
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
