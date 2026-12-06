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
  version: "1.0.0",
  versionCode: 3,
  pub_date: "2026-12-06T18:00:00Z",
  notes: [
    "[feature] Native macOS desktop packaging sharing Andromeda's single core codebase",
    "[option] Check for Updates button and build version status in Settings > General",
    "[performance] Lightweight zero-blur TV update dialog optimized for Chromecast HD",
    "[ui] Categorized What's New release prompt with color-coded EN/FR badges",
    "[fix] Verified SHA-256 checksum & persistent Android TV release signing upgrades",
  ].join("\n"),
  changes: [
    {
      category: "feature",
      en: "Native macOS desktop app sharing Andromeda's single core codebase with AirPlay & PiP preserved",
      fr: "Application native macOS partageant le cœur unique d'Andromeda avec AirPlay et PiP préservés",
    },
    {
      category: "option",
      en: 'Manual "Check for Updates" button and version status inside Settings > General',
      fr: "Bouton « Vérifier les mises à jour » et numéro de version dans Paramètres > Général",
    },
    {
      category: "performance",
      en: "Lightweight zero-blur TV update modal tuned for 60 FPS Chromecast HD navigation",
      fr: "Fenêtre de mise à jour allégée sans flou optimisée à 60 FPS sur Chromecast HD",
    },
    {
      category: "ui",
      en: "Color-coded What's New badges that remain visible alongside live download progress",
      fr: "Pastilles colorées « Nouveautés » visibles en direct pendant le téléchargement",
    },
    {
      category: "fix",
      en: "SHA-256 package verification and persistent release signing for in-place updates",
      fr: "Vérification SHA-256 des paquets et signature persistante pour les mises à jour sur place",
    },
  ],
  platforms: {
    mac: {
      downloadUrl: "",
      dmgUrl: "",
      sha256: "",
      signature: "",
      sizeBytes: 0,
    },
    androidTv: {
      downloadUrl: "",
      sha256: "",
      sizeBytes: 0,
    },
  },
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
