/**
 * Cloud-hosted Release Manifest (`latest.json`) for Andromeda macOS & Android TV in-app updates.
 * Schema is safe for both Andromeda's structured categorized changelog AND standard Tauri-style
 * string `notes` parsing (`[feature]`, `[option]`, `[performance]`, `[ui]`, `[fix]`).
 */

export type ReleaseChangeCategory = "feature" | "option" | "performance" | "ui" | "fix";

export interface ReleaseChangeEntry {
  category: ReleaseChangeCategory;
  en: string;
  fr?: string;
}

export interface PlatformArtifact {
  downloadUrl: string;
  dmgUrl?: string;
  sha256: string;
  signature?: string;
  sizeBytes?: number;
}

export interface ReleaseManifest {
  version: string;
  versionCode: number;
  pub_date: string;
  notes: string;
  changes: ReleaseChangeEntry[];
  platforms: {
    mac?: PlatformArtifact;
    androidTv?: PlatformArtifact;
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
  "version": "1.0.1",
  "versionCode": 4,
  "pub_date": "2026-12-06T19:39:24Z",
  "notes": "[feature] Upgraded Web App to match Mac and Chromecast with Discover, Networks & Studios, Anime, Documentaries, Live Sports, and full-screen episode details\n[feature] New Andromeda Download Portal with automatic Mac, Chromecast QR code, and iPhone/iPad Safari install guides\n[option] Synced Home row ordering, all 6 content category toggles, player quality, and 8 accent colours in Web App Settings\n[ui] Concept 1 obsidian cinema header, full-bleed hero showcase with trailers, and 16:9 widescreen cards across the Web App\n[fix] Fixed invite code approval reliability by capping weekly IMDb rating database updates",
  "changes": [
    {
      "category": "feature",
      "en": "Upgraded Web App to match Mac and Chromecast with Discover, Networks & Studios, Anime, Documentaries, Live Sports, and full-screen episode details",
      "fr": "Application Web mise à niveau à l'identique du Mac et Chromecast avec Découvrir, Plateformes & Studios, Anime, Documentaires, Sports en direct et fiches complètes"
    },
    {
      "category": "feature",
      "en": "New Andromeda Download Portal with automatic Mac, Chromecast QR code, and iPhone/iPad Safari install guides",
      "fr": "Nouveau portail de téléchargement Andromeda avec liens automatiques Mac, code QR Chromecast et guides iPhone/iPad Safari"
    },
    {
      "category": "option",
      "en": "Synced Home row ordering, all 6 content category toggles, player quality, and 8 accent colours in Web App Settings",
      "fr": "Ordre de l'accueil, 6 catégories de contenu, qualité du lecteur et 8 couleurs d'accent synchronisés dans l'app Web"
    },
    {
      "category": "ui",
      "en": "Concept 1 obsidian cinema header, full-bleed hero showcase with trailers, and 16:9 widescreen cards across the Web App",
      "fr": "En-tête cinéma obsidienne Concept 1, carrousel plein écran avec bandes-annonces et cartes 16:9 dans l'app Web"
    },
    {
      "category": "fix",
      "en": "Fixed invite code approval reliability by capping weekly IMDb rating database updates",
      "fr": "Fiabilité de l'approbation des demandes de code corrigée grâce à la mise à jour incrémentielle des notes IMDb"
    }
  ],
  "platforms": {
    "mac": {
      "downloadUrl": "",
      "dmgUrl": "",
      "sha256": "",
      "signature": "",
      "sizeBytes": 0
    },
    "androidTv": {
      "downloadUrl": "",
      "sha256": "",
      "sizeBytes": 0
    }
  }
};
// <RELEASE_MANIFEST_END>

function sanitizeArtifact(raw: unknown): PlatformArtifact | undefined {
  if (!raw || typeof raw !== "object") return undefined;
  const obj = raw as Record<string, unknown>;
  const downloadUrl = typeof obj.downloadUrl === "string" ? obj.downloadUrl.trim() : "";
  const dmgUrl = typeof obj.dmgUrl === "string" ? obj.dmgUrl.trim() : undefined;
  const sha256 = typeof obj.sha256 === "string" ? obj.sha256.trim().toLowerCase() : "";
  const signature = typeof obj.signature === "string" ? obj.signature.trim() : undefined;
  const sizeBytes =
    typeof obj.sizeBytes === "number" && Number.isFinite(obj.sizeBytes) && obj.sizeBytes >= 0
      ? Math.floor(obj.sizeBytes)
      : 0;

  if (downloadUrl && !downloadUrl.startsWith("https://")) {
    throw new Error("Platform downloadUrl must use HTTPS.");
  }
  if (dmgUrl && !dmgUrl.startsWith("https://")) {
    throw new Error("Platform dmgUrl must use HTTPS.");
  }
  if (sha256 && !/^[0-9a-f]{64}$/.test(sha256)) {
    throw new Error("Platform sha256 must be a valid 64-character lowercase hex digest.");
  }
  return {
    downloadUrl,
    ...(dmgUrl ? { dmgUrl } : {}),
    sha256,
    ...(signature ? { signature } : {}),
    sizeBytes,
  };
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
  const androidTv = sanitizeArtifact(rawPlatforms.androidTv);

  return {
    version,
    versionCode,
    pub_date: pubDateRaw,
    notes,
    changes,
    platforms: {
      ...(mac ? { mac } : {}),
      ...(androidTv ? { androidTv } : {}),
    },
  };
}
