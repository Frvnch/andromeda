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
  "version": "1.3.4",
  "versionCode": 21,
  "pub_date": "2026-12-21T23:40:50Z",
  "silent": true,
  "notes": "[feature] Friends can now join your Watch Party right from their web browser with just a 6-character code — no app download required\n[feature] Synchronized host-controlled subtitles in Watch Party across macOS, Windows, Android TV, and web guests\n[ui] Redesigned Watch Party waiting room with a cleaner layout, compact room code, quick invite link copying, and live connection status\n[ui] Sharper full-resolution homepage spotlight artwork on Android TV\n[fix] Automatically provides browser-compatible Watch Party streams for web guests while keeping the host at full quality\n[fix] Android TV now checks for and shows app updates automatically when reopening from the TV Home menu without needing a fresh restart\n[feature] Continue Watching now automatically queues the next aired episode for profiles without SIMKL and preserves your watched history if you dismiss a show\n[feature] Unified Profile menu bringing together Notifications, Settings, Feedback, avatar changes, and profile switching, with auto-read notifications and action confirmations\n[ui] Redesigned split-screen Sign In, Sign Up, and Watch Party onboarding with a smarter ANDR invite code box (accepts full pasted codes) and all 30 avatars on one screen\n[ui] Updated Home spotlight carousel with a clickable segmented progress bar and a subtle pixel-star background\n[ui] Cleaner flat buttons, switches, search fields, and dialogs styled with your accent color, removing distracting focus outlines and corner dots\n[ui] Polished Discover filter pills, square watched badges, compact Library stats & filter pills, and neutral-toned Series Graph & SIMKL cards\n[fix] Sharper w1280 Android TV Home carousel backdrops, straight-to-genre Discover/Catalog entry focus, pure unwashed active tab & Library pill colors, no premature future watchlist episode alerts, and live Admin hidden-titles filtering\n[fix] Filtered out the placeholder \"Untitled War Machine Sequel\" entry from browse and search while keeping the original movie\n[feature] Watch Party Waiting Room with shareable Room Code, live pre-show chat, and synchronized Host start\n[feature] Full desktop player keyboard shortcuts, screen wake locks, and macOS cursor auto-hide\n[feature] TorBox duration validation & automatic failover for downloading/wrong-length streams\n[feature] Multi-provider Live Sports with Choose Provider picker, automatic backup failover, and unified movie-style server scanner\n[feature] Major-league Live Sports filtering with English & French verified working streams only, plus International and Olympics support\n[ui] Series Graph interactive horizontal slider, cleaner Notification Center, and unified Back arrow icon\n[ui] Redesigned Live Sports layout with vertical right-side team rail, custom team & country flag split thumbnails, globe icon for international games, dynamic accent colors, and grayed-out upcoming games\n[ui] Full Windows cinema player redesign with Pure OLED Black surfaces, dynamic accent colors, open full-width scrub bar, and sleek floating popovers\n[fix] Fixed movie & episode runtime parsing (e.g. Dune: Part Three, Avengers: Doomsday) and TorBox personal cloud title matching\n[fix] Fixed Simkl watched truth, 3-minute Continue Watching rule, desktop Play Next switching, and subtitles defaulting OFF\n[fix] Fixed Live Sports refresh reliability, hidden 24/7 static channels, proxy fallback playback, and WAF-protected sports addon setup\n[fix] Fixed Windows player flashing the old server-search box right after finding a stream",
  "changes": [
    {
      "category": "feature",
      "en": "Friends can now join your Watch Party right from their web browser with just a 6-character code — no app download required"
    },
    {
      "category": "feature",
      "en": "Synchronized host-controlled subtitles in Watch Party across macOS, Windows, Android TV, and web guests"
    },
    {
      "category": "ui",
      "en": "Redesigned Watch Party waiting room with a cleaner layout, compact room code, quick invite link copying, and live connection status"
    },
    {
      "category": "ui",
      "en": "Sharper full-resolution homepage spotlight artwork on Android TV"
    },
    {
      "category": "fix",
      "en": "Automatically provides browser-compatible Watch Party streams for web guests while keeping the host at full quality"
    },
    {
      "category": "fix",
      "en": "Android TV now checks for and shows app updates automatically when reopening from the TV Home menu without needing a fresh restart"
    },
    {
      "category": "feature",
      "en": "Continue Watching now automatically queues the next aired episode for profiles without SIMKL and preserves your watched history if you dismiss a show"
    },
    {
      "category": "feature",
      "en": "Unified Profile menu bringing together Notifications, Settings, Feedback, avatar changes, and profile switching, with auto-read notifications and action confirmations"
    },
    {
      "category": "ui",
      "en": "Redesigned split-screen Sign In, Sign Up, and Watch Party onboarding with a smarter ANDR invite code box (accepts full pasted codes) and all 30 avatars on one screen"
    },
    {
      "category": "ui",
      "en": "Updated Home spotlight carousel with a clickable segmented progress bar and a subtle pixel-star background"
    },
    {
      "category": "ui",
      "en": "Cleaner flat buttons, switches, search fields, and dialogs styled with your accent color, removing distracting focus outlines and corner dots"
    },
    {
      "category": "ui",
      "en": "Polished Discover filter pills, square watched badges, compact Library stats & filter pills, and neutral-toned Series Graph & SIMKL cards"
    },
    {
      "category": "fix",
      "en": "Sharper w1280 Android TV Home carousel backdrops, straight-to-genre Discover/Catalog entry focus, pure unwashed active tab & Library pill colors, no premature future watchlist episode alerts, and live Admin hidden-titles filtering"
    },
    {
      "category": "fix",
      "en": "Filtered out the placeholder \"Untitled War Machine Sequel\" entry from browse and search while keeping the original movie"
    },
    {
      "category": "feature",
      "en": "Watch Party Waiting Room with shareable Room Code, live pre-show chat, and synchronized Host start"
    },
    {
      "category": "feature",
      "en": "Full desktop player keyboard shortcuts, screen wake locks, and macOS cursor auto-hide"
    },
    {
      "category": "feature",
      "en": "TorBox duration validation & automatic failover for downloading/wrong-length streams"
    },
    {
      "category": "feature",
      "en": "Multi-provider Live Sports with Choose Provider picker, automatic backup failover, and unified movie-style server scanner"
    },
    {
      "category": "feature",
      "en": "Major-league Live Sports filtering with English & French verified working streams only, plus International and Olympics support"
    },
    {
      "category": "ui",
      "en": "Series Graph interactive horizontal slider, cleaner Notification Center, and unified Back arrow icon"
    },
    {
      "category": "ui",
      "en": "Redesigned Live Sports layout with vertical right-side team rail, custom team & country flag split thumbnails, globe icon for international games, dynamic accent colors, and grayed-out upcoming games"
    },
    {
      "category": "ui",
      "en": "Full Windows cinema player redesign with Pure OLED Black surfaces, dynamic accent colors, open full-width scrub bar, and sleek floating popovers"
    },
    {
      "category": "fix",
      "en": "Fixed movie & episode runtime parsing (e.g. Dune: Part Three, Avengers: Doomsday) and TorBox personal cloud title matching"
    },
    {
      "category": "fix",
      "en": "Fixed Simkl watched truth, 3-minute Continue Watching rule, desktop Play Next switching, and subtitles defaulting OFF"
    },
    {
      "category": "fix",
      "en": "Fixed Live Sports refresh reliability, hidden 24/7 static channels, proxy fallback playback, and WAF-protected sports addon setup"
    },
    {
      "category": "fix",
      "en": "Fixed Windows player flashing the old server-search box right after finding a stream"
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
