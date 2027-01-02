import { handleTitleAdminOverridesRoute } from "./titleAdminOverrides";
import {
  decryptSecret,
  encryptSecret,
  generateOneTimeInviteCode,
  maskUsedInviteCode,
  normalizeInviteCode,
  randomId,
  randomTokenHex,
  sha256Hex,
  timingSafeEqual,
} from "./crypto";
import { ANDROMEDA_ICON_PNG_B64 } from "./pwaIcon";
import {
  renderAdminManifestJson,
  renderAdminPhoneAppHtml,
  renderAdminServiceWorkerJs,
} from "./phoneAppHtml";
import {
  DEFAULT_RELEASE_MANIFEST,
  manifestHasAnyDownloadUrl,
  validateAndNormalizeReleaseManifest,
} from "./releases";
import {
  generateVapidKeys,
  publicKeyB64UrlFromVapidJwk,
  sendWebPushNotification,
  type PushSubscriptionRecord,
  type VapidJwk,
} from "./webpush";
import {
  buildProxiedStreamUrl,
  buildTorBoxRelayStreamUrl,
  handleProxiedStreamRequest,
  handleTorBoxDirectStreamProxy,
  inferMediaContentType,
  isAllowedTorBoxHost,
  isSsrfSafeHttpUrl,
  isTorBoxPlaceholderStream,
  parseTotalMediaBytes,
  sanitizeProxyHeaders,
  signStreamToken,
  verifyStreamToken,
  type ProxyStreamKind,
} from "./streamProxy";
import { lookupImdbRatings, syncDailyImdbRatings } from "./imdbRatings";
import {
  fetchUserSimklLibrary,
  type SimklSecrets,
  type WebSimklLibraryResult,
} from "./simkl";
import {
  DISCOVER_GENRES,
  FILM_STUDIOS,
  STREAMING_NETWORKS,
  loadCategoryBundle,
  loadDetailedMeta,
  loadDiscoverItems,
  loadHomeBundle,
  loadLiveSportsSnapshot,
  resolveSportsEventStreams,
} from "./webCatalog";
import { WatchPartyRoom, type WatchPartyRoomState } from "./watchPartyRoom";

export { WatchPartyRoom };

export interface Env {
  DB: D1Database;
  WATCH_PARTY_ROOMS?: DurableObjectNamespace;
  ADMIN_PASSWORD: string;
  VAULT_ENCRYPTION_KEY: string;
  TMDB_API_KEY?: string;
  SERIESGRAPH_API_KEY?: string;
  MDBLIST_API_KEY?: string;
  GEMINI_API_KEY?: string;
  // Optional Twilio SMS secrets (if Admin prefers paid carrier SMS instead of free ntfy)
  TWILIO_ACCOUNT_SID?: string;
  TWILIO_AUTH_TOKEN?: string;
  TWILIO_FROM_NUMBER?: string;
  ADMIN_PHONE_NUMBER?: string;
}

interface SportsAddonRow {
  id: string;
  manifest_url: string;
  name: string;
  version: string;
  icon_url: string | null;
  description: string;
  capabilities_json: string;
  enabled: number;
  created_at: number;
  updated_at: number;
}

interface ParsedStremioManifest {
  manifestUrl: string;
  name: string;
  version: string;
  iconUrl: string | null;
  description: string;
  resources: string[];
  types: string[];
  catalogCount: number;
  catalogNames: string[];
  supportsCatalog: boolean;
  supportsStream: boolean;
}

interface UserRow {
  id: string;
  username: string;
  avatar_id?: string | null;
  avatar_color: string;
  avatar_image_url: string | null;
  role: string;
  status: string;
  profile_state_json: string;
  encrypted_secrets_json: string;
  last_code_generated_at: number | null;
  last_redeemed_at: number | null;
  last_synced_at: number | null;
  username_changed_at?: number | null;
  can_host_watch_party?: number | null;
  created_at: number;
  updated_at: number;
}

interface AdminAnnouncementRow {
  id: string;
  title: string;
  message: string;
  created_by: string;
  created_at: number;
  active: number;
}

interface InviteCodeRow {
  id: string;
  user_id: string;
  code_hash: string;
  code_display: string;
  code_type: string;
  created_at: number;
  used_at: number | null;
  revoked_at: number | null;
}

interface SessionRow {
  token_hash: string;
  user_id: string;
  role: string;
  device_name: string;
  created_at: number;
  last_seen_at: number;
  revoked_at: number | null;
}

interface VaultRow {
  key: string;
  encrypted_value: string;
  updated_at: number;
}

interface CodeRequestRow {
  id: string;
  requester_name: string;
  request_type: string;
  note: string;
  device_name: string;
  ip_hash: string;
  status: string;
  action_token_hash: string | null;
  resolved_user_id: string | null;
  generated_code_masked: string | null;
  created_at: number;
  resolved_at: number | null;
}

type FeedbackCategory = "bug" | "playback" | "live_sports" | "feature" | "other";
type FeedbackPlatform = "android-tv" | "macos" | "windows";
type FeedbackStatus = "open" | "in_progress" | "resolved";

interface FeedbackReportRow {
  id: string;
  user_id: string;
  username: string;
  profile_name: string;
  category: string;
  subject: string;
  message: string;
  platform: string;
  app_version: string;
  app_language: string;
  status: string;
  is_read: number;
  admin_note: string;
  created_at: number;
  updated_at: number;
}

const VALID_FEEDBACK_CATEGORIES = new Set<string>(["bug", "playback", "live_sports", "feature", "other"]);
const VALID_FEEDBACK_STATUSES = new Set<string>(["open", "in_progress", "resolved"]);
const FEEDBACK_RATE_LIMIT_MAX = 5;
const FEEDBACK_RATE_LIMIT_WINDOW_MS = 10 * 60 * 1000; // max 5 reports per user per 10 minutes
const FEEDBACK_MAX_MESSAGE_LEN = 2000;
const FEEDBACK_MAX_SUBJECT_LEN = 140;
const FEEDBACK_MAX_ADMIN_NOTE_LEN = 1000;

const AVATAR_PALETTE = ["#8AB4F8", "#30D158", "#F5C518", "#FF6B6B", "#BF5AF2"];

const VALID_AVATAR_IDS = new Set<string>([
  // Dune / Arrakis
  "dune_paul",
  "dune_sandworm",
  "dune_chani",
  "dune_stilgar",
  "dune_jessica",
  "dune_feyd",
  // Classic Faces
  "classic_red_smile",
  "classic_blue_cool",
  "classic_teal_wink",
  "classic_gold_joy",
  "classic_purple_chill",
  "classic_coral_star",
  // Animals
  "char_fox",
  "char_cat",
  "char_panda",
  "char_owl",
  "char_bear",
  "char_penguin",
  // Sci-Fi & Cosmic
  "char_astronaut",
  "char_alien",
  "char_robot",
  "char_cyber",
  "char_monster",
  "char_ghost",
  // Heroes & Legends
  "char_ninja",
  "char_wizard",
  "char_pirate",
  "char_dragon",
  "char_knight",
  "char_hero",
]);

function sanitizeAvatarId(raw: unknown): string | null {
  if (typeof raw !== "string") return null;
  const trimmed = raw.trim();
  return VALID_AVATAR_IDS.has(trimmed) ? trimmed : null;
}

const USERNAME_CHANGE_COOLDOWN_MS = 14 * 24 * 60 * 60 * 1000;
const USERNAME_REGEX = /^[A-Za-z0-9_.]{3,24}$/;

function validateStrictUsername(raw: unknown): { ok: true; username: string } | { ok: false; error: string } {
  if (typeof raw !== "string") {
    return { ok: false, error: "Username is required." };
  }
  const trimmed = raw.trim();
  if (trimmed.length < 3 || trimmed.length > 24) {
    return { ok: false, error: "Username must be between 3 and 24 characters." };
  }
  if (!USERNAME_REGEX.test(trimmed)) {
    return { ok: false, error: "Username may only contain letters, numbers, underscores, and dots." };
  }
  return { ok: true, username: trimmed };
}

let usersAvatarColumnEnsured = false;

async function ensureUsersAvatarColumn(env: Env): Promise<void> {
  if (usersAvatarColumnEnsured) return;
  try {
    await env.DB.prepare("ALTER TABLE users ADD COLUMN avatar_id TEXT").run();
  } catch {
    // Column already exists or handled by schema.sql
  }
  try {
    await env.DB.prepare("ALTER TABLE users ADD COLUMN username_changed_at INTEGER").run();
  } catch {
    // Column already exists
  }
  try {
    await env.DB.prepare("ALTER TABLE users ADD COLUMN can_host_watch_party INTEGER NOT NULL DEFAULT 0").run();
  } catch {
    // Column already exists
  }
  usersAvatarColumnEnsured = true;
}

let announcementsTableEnsured = false;

async function ensureAnnouncementsTable(env: Env): Promise<void> {
  if (announcementsTableEnsured) return;
  try {
    await env.DB.prepare(
      `CREATE TABLE IF NOT EXISTS admin_announcements (
        id TEXT PRIMARY KEY,
        title TEXT NOT NULL,
        message TEXT NOT NULL,
        created_by TEXT NOT NULL DEFAULT 'Admin',
        created_at INTEGER NOT NULL,
        active INTEGER NOT NULL DEFAULT 1
      )`
    ).run();
    await env.DB.prepare(
      "CREATE INDEX IF NOT EXISTS idx_admin_announcements_created ON admin_announcements(created_at DESC)"
    ).run();
  } catch {
    // Already exists
  }
  announcementsTableEnsured = true;
}

interface HiddenCatalogTitleRow {
  id: string;
  tmdb_id: string;
  imdb_id: string;
  title: string;
  media_type: string;
  reason: string;
  created_at: number;
}

interface HiddenCatalogRuleDto {
  id: string;
  tmdbId: string;
  imdbId: string;
  title: string;
  mediaType: string;
  reason: string;
  createdAt: number;
  builtIn?: boolean;
}

const BUILTIN_HIDDEN_CATALOG_RULES: HiddenCatalogRuleDto[] = [
  {
    id: "builtin_war_machine_sequel",
    tmdbId: "1707175",
    imdbId: "",
    title: "Untitled War Machine Sequel",
    mediaType: "movie",
    reason: "Planned placeholder entry",
    createdAt: 0,
    builtIn: true,
  },
  {
    id: "builtin_helldivers_2028",
    tmdbId: "",
    imdbId: "",
    title: "Helldivers",
    mediaType: "",
    reason: "Far-future unreleased placeholder",
    createdAt: 0,
    builtIn: true,
  },
];

let hiddenTitlesTableEnsured = false;
let hiddenTitlesCache: { expiresAt: number; rules: HiddenCatalogRuleDto[] } | null = null;

async function ensureHiddenTitlesTable(env: Env): Promise<void> {
  if (hiddenTitlesTableEnsured) return;
  try {
    await env.DB.prepare(
      `CREATE TABLE IF NOT EXISTS hidden_catalog_titles (
        id TEXT PRIMARY KEY,
        tmdb_id TEXT NOT NULL DEFAULT '',
        imdb_id TEXT NOT NULL DEFAULT '',
        title TEXT NOT NULL DEFAULT '',
        media_type TEXT NOT NULL DEFAULT '',
        reason TEXT NOT NULL DEFAULT '',
        created_at INTEGER NOT NULL
      )`
    ).run();
    await env.DB.prepare(
      "CREATE INDEX IF NOT EXISTS idx_hidden_catalog_titles_created ON hidden_catalog_titles(created_at DESC)"
    ).run();
  } catch {
    // Already exists
  }
  hiddenTitlesTableEnsured = true;
}

async function loadCustomHiddenCatalogRules(env: Env): Promise<HiddenCatalogRuleDto[]> {
  const now = Date.now();
  if (hiddenTitlesCache && hiddenTitlesCache.expiresAt > now) {
    return hiddenTitlesCache.rules;
  }
  try {
    await ensureHiddenTitlesTable(env);
    const res = await env.DB.prepare(
      "SELECT id, tmdb_id, imdb_id, title, media_type, reason, created_at FROM hidden_catalog_titles ORDER BY created_at DESC LIMIT 200"
    ).all<HiddenCatalogTitleRow>();
    const rules: HiddenCatalogRuleDto[] = (res.results ?? []).map((row) => ({
      id: row.id,
      tmdbId: row.tmdb_id || "",
      imdbId: row.imdb_id || "",
      title: row.title || "",
      mediaType: row.media_type || "",
      reason: row.reason || "",
      createdAt: Number(row.created_at) || 0,
      builtIn: false,
    }));
    hiddenTitlesCache = { expiresAt: now + 60_000, rules };
    return rules;
  } catch {
    return [];
  }
}

function matchesHiddenCatalogRule(
  item: Record<string, unknown>,
  rules: HiddenCatalogRuleDto[],
  defaultMediaType: "" | "movie" | "series"
): boolean {
  const rawId = item.id != null ? String(item.id).trim() : "";
  const rawMediaType = typeof item.media_type === "string" ? item.media_type.toLowerCase() : "";
  const itemType =
    rawMediaType === "tv" ? "series" : rawMediaType === "movie" ? "movie" : defaultMediaType;
  const rawTitle = (
    typeof item.title === "string"
      ? item.title
      : typeof item.name === "string"
        ? item.name
        : ""
  )
    .trim()
    .toLowerCase();

  for (const rule of rules) {
    const rt = (rule.mediaType || "").trim().toLowerCase();
    if (rt && itemType) {
      const normalizedRuleType = rt === "tv" ? "series" : rt;
      if (normalizedRuleType !== itemType) continue;
    }
    const ruleTmdb = (rule.tmdbId || "").trim().replace(/^tmdb:/i, "");
    if (ruleTmdb && rawId && ruleTmdb === rawId) return true;
    const ruleTitle = (rule.title || "").trim().toLowerCase();
    if (ruleTitle && rawTitle && ruleTitle === rawTitle) return true;
  }
  return false;
}

function filterTmdbProxyPayload(
  rawText: string,
  tmdbSubPath: string,
  rules: HiddenCatalogRuleDto[]
): string {
  try {
    const parsed = JSON.parse(rawText) as Record<string, unknown>;
    if (!parsed || typeof parsed !== "object") return rawText;
    const isRecommendationPath = /\/(recommendations|similar)(\/|$)/.test(tmdbSubPath);
    const todayIso = new Date().toISOString().slice(0, 10);
    const defaultType: "" | "movie" | "series" = tmdbSubPath.includes("/tv")
      ? "series"
      : tmdbSubPath.includes("/movie")
        ? "movie"
        : "";

    const filterArray = (arr: unknown[]): unknown[] =>
      arr.filter((entry) => {
        if (!entry || typeof entry !== "object") return true;
        const obj = entry as Record<string, unknown>;
        if (matchesHiddenCatalogRule(obj, rules, defaultType)) return false;
        if (isRecommendationPath) {
          const rd =
            typeof obj.release_date === "string"
              ? obj.release_date.slice(0, 10)
              : typeof obj.first_air_date === "string"
                ? obj.first_air_date.slice(0, 10)
                : "";
          if (rd.length === 10 && rd > todayIso) return false;
          if (!obj.backdrop_path) return false;
        }
        return true;
      });

    let changed = false;
    if (Array.isArray(parsed.results)) {
      parsed.results = filterArray(parsed.results);
      changed = true;
    }
    if (Array.isArray(parsed.parts)) {
      parsed.parts = filterArray(parsed.parts);
      changed = true;
    }
    if (parsed.recommendations && typeof parsed.recommendations === "object") {
      const recObj = parsed.recommendations as Record<string, unknown>;
      if (Array.isArray(recObj.results)) {
        recObj.results = filterArray(recObj.results);
        changed = true;
      }
    }
    if (parsed.similar && typeof parsed.similar === "object") {
      const simObj = parsed.similar as Record<string, unknown>;
      if (Array.isArray(simObj.results)) {
        simObj.results = filterArray(simObj.results);
        changed = true;
      }
    }
    return changed ? JSON.stringify(parsed) : rawText;
  } catch {
    return rawText;
  }
}

let watchPartiesTableEnsured = false;
const WATCH_PARTY_TTL_MS = 5 * 60 * 60 * 1000; // 5 hours max
const WATCH_PARTY_CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // unambiguous chars (no 0/O/1/I)
const watchPartyJoinRateMap = new Map<string, { count: number; resetAt: number }>();

async function ensureWatchPartiesTable(env: Env): Promise<void> {
  if (watchPartiesTableEnsured) return;
  try {
    await env.DB.prepare(
      `CREATE TABLE IF NOT EXISTS watch_parties (
        room_code TEXT PRIMARY KEY,
        host_user_id TEXT NOT NULL,
        host_name TEXT NOT NULL DEFAULT 'Host',
        media_type TEXT NOT NULL DEFAULT 'MOVIE',
        tmdb_id TEXT NOT NULL DEFAULT '',
        imdb_id TEXT NOT NULL DEFAULT '',
        season INTEGER NOT NULL DEFAULT 0,
        episode INTEGER NOT NULL DEFAULT 0,
        title TEXT NOT NULL DEFAULT '',
        episode_title TEXT NOT NULL DEFAULT '',
        poster_url TEXT NOT NULL DEFAULT '',
        backdrop_url TEXT NOT NULL DEFAULT '',
        stream_url TEXT NOT NULL DEFAULT '',
        stream_title TEXT NOT NULL DEFAULT '',
        guest_stream_urls TEXT NOT NULL DEFAULT '[]',
        allow_guest_controls INTEGER NOT NULL DEFAULT 0,
        allow_account_members INTEGER NOT NULL DEFAULT 0,
        created_at INTEGER NOT NULL,
        expires_at INTEGER NOT NULL,
        ended_at INTEGER
      )`
    ).run();
    await env.DB.prepare(
      "ALTER TABLE watch_parties ADD COLUMN guest_stream_urls TEXT NOT NULL DEFAULT '[]'"
    ).run().catch(() => {});
    await env.DB.prepare(
      "CREATE INDEX IF NOT EXISTS idx_watch_parties_active ON watch_parties(ended_at, expires_at DESC)"
    ).run();
  } catch {
    // Already exists
  }
  watchPartiesTableEnsured = true;
}

interface WatchPartyRow {
  room_code: string;
  host_user_id: string;
  host_name: string;
  media_type: string;
  tmdb_id: string;
  imdb_id: string;
  season: number;
  episode: number;
  title: string;
  episode_title: string;
  poster_url: string;
  backdrop_url: string;
  stream_url: string;
  stream_title: string;
  guest_stream_urls?: string;
  allow_guest_controls: number;
  allow_account_members: number;
  created_at: number;
  expires_at: number;
  ended_at: number | null;
}

interface WatchPartyGuestClaims {
  role: "guest";
  roomCode: string;
  mediaKey: string;
  guestName: string;
  pid: string;
  exp: number;
}

function generateWatchPartyCode(): string {
  const bytes = new Uint8Array(6);
  crypto.getRandomValues(bytes);
  let out = "";
  for (let i = 0; i < 6; i++) {
    out += WATCH_PARTY_CODE_CHARS[bytes[i] % WATCH_PARTY_CODE_CHARS.length];
  }
  return out;
}

function toBase64Url(bytes: Uint8Array): string {
  let bin = "";
  for (let i = 0; i < bytes.length; i++) bin += String.fromCharCode(bytes[i]);
  return btoa(bin).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function fromBase64Url(b64: string): Uint8Array<ArrayBuffer> {
  const pad = "=".repeat((4 - (b64.length % 4)) % 4);
  const std = (b64 + pad).replace(/-/g, "+").replace(/_/g, "/");
  const bin = atob(std);
  const out = new Uint8Array(new ArrayBuffer(bin.length));
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

async function signWatchPartyGuestToken(claims: WatchPartyGuestClaims, secret: string): Promise<string> {
  const enc = new TextEncoder();
  const payloadB64 = toBase64Url(enc.encode(JSON.stringify(claims)));
  const key = await crypto.subtle.importKey(
    "raw",
    enc.encode(`wp-guest:${secret}`),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const sig = new Uint8Array(await crypto.subtle.sign("HMAC", key, enc.encode(payloadB64)));
  return `wpg.${payloadB64}.${toBase64Url(sig)}`;
}

async function verifyWatchPartyGuestToken(
  token: string,
  secret: string
): Promise<WatchPartyGuestClaims | null> {
  if (!token.startsWith("wpg.")) return null;
  const parts = token.split(".");
  if (parts.length !== 3) return null;
  const [, payloadB64, sigB64] = parts;
  try {
    const enc = new TextEncoder();
    const key = await crypto.subtle.importKey(
      "raw",
      enc.encode(`wp-guest:${secret}`),
      { name: "HMAC", hash: "SHA-256" },
      false,
      ["verify"]
    );
    const valid = await crypto.subtle.verify("HMAC", key, fromBase64Url(sigB64), enc.encode(payloadB64));
    if (!valid) return null;
    const claims = JSON.parse(new TextDecoder().decode(fromBase64Url(payloadB64))) as WatchPartyGuestClaims;
    if (claims.role !== "guest" || !claims.roomCode || !claims.exp || Date.now() >= claims.exp) {
      return null;
    }
    return claims;
  } catch {
    return null;
  }
}

function isHostStreamLikelyBrowserCompatible(streamUrl: string, streamTitle: string): boolean {
  const combined = `${streamUrl} ${streamTitle}`;
  if (/\b(4k|2160p|dv|dovi|dolby[\s.]?vision|hdr(?:10\+?)?|hevc|x265|h\.?265|remux|mkv)\b/i.test(combined)) {
    return false;
  }
  return /\.mp4(\?|$)/i.test(streamUrl) || /\bmp4\b/i.test(streamTitle);
}

function scoreBrowserStreamCandidate(rawUrl: string, rawTitle: string): number {
  const text = `${rawUrl} ${rawTitle}`;
  // Reject cams, telesyncs, screener rips, and Dolby Vision MKV files that browsers cannot decode
  if (/\b(cam|hdcam|ts|telesync|tc|telecine|screener|scr|r5|workprint)\b/i.test(rawTitle)) {
    return -999;
  }
  const isMp4 = /\.mp4(\?|$)/i.test(rawUrl) || /\bmp4\b/i.test(rawTitle);
  const isMkv = /\.mkv(\?|$)/i.test(rawUrl) || /\bmkv\b/i.test(rawTitle);
  const isH264 = /\b(x264|h\.?264|avc)\b/i.test(rawTitle);
  const isHevc = /\b(x265|h\.?265|hevc)\b/i.test(rawTitle);
  const isDv = /\b(dv|dovi|dolby[\s.]?vision)\b/i.test(rawTitle);
  const isHdr = /\bhdr(?:10\+?)?\b/i.test(rawTitle);
  const isRemux = /\bremux\b/i.test(rawTitle);
  const isAac = /\baac\b/i.test(rawTitle);
  const hasBadAudio = /\b(dts(?:-hd)?|truehd|atmos)\b/i.test(rawTitle);
  const hasAc3 = /\b(e?ac3|ddp\d|dd5\.?1|dd\+)\b/i.test(rawTitle);

  if (isDv && !isMp4) return -999;
  if (isRemux) return -999;

  let score = 0;
  if (isMp4) score += 110;
  else if (isMkv) score -= 10;

  if (isH264) score += 70;
  else if (isHevc) score -= 35;

  if (isAac) score += 30;
  if (hasBadAudio) score -= 45;
  if (hasAc3) score -= 18;
  if (isDv) score -= 65;
  if (isHdr) score -= 25;

  if (/\b1080p\b/i.test(text)) score += 22;
  else if (/\b720p\b/i.test(text)) score += 14;
  else if (/\b(2160p|4k)\b/i.test(text)) score += 4;

  // Prefer smaller streams that buffer quickly in web browsers
  const gbMatch = /(\d+(?:\.\d+)?)\s*GB/i.exec(rawTitle);
  if (gbMatch) {
    const gb = Number(gbMatch[1]);
    if (Number.isFinite(gb) && gb > 12) score -= 25;
    else if (Number.isFinite(gb) && gb <= 4) score += 10;
  }

  return score;
}

function extractInfohashFromUrl(rawUrl: string): string | null {
  const m = /(?:resolve\/torbox\/[^/]+\/|btih:)([0-9a-f]{40})/i.exec(rawUrl);
  return m?.[1]?.toLowerCase() ?? null;
}

async function checkTorBoxCachedHashes(apiKey: string, hashes: string[]): Promise<Set<string> | null> {
  const unique = [...new Set(hashes.map((h) => h.toLowerCase()).filter((h) => /^[0-9a-f]{40}$/.test(h)))].slice(0, 20);
  if (!apiKey || unique.length === 0) return null;
  try {
    const resp = await fetchWithTimeout(
      `https://api.torbox.app/v1/api/torrents/checkcached?hash=${encodeURIComponent(unique.join(","))}&format=object&list_files=false`,
      {
        method: "GET",
        headers: {
          Accept: "application/json",
          Authorization: `Bearer ${apiKey}`,
          "User-Agent": "Andromeda/2.0",
        },
      },
      2500
    );
    if (!resp.ok) return null;
    const body = (await resp.json()) as { data?: unknown };
    const data = body?.data;
    if (data === null || data === undefined) return new Set<string>();
    if (Array.isArray(data)) {
      const cached = new Set<string>();
      for (const el of data) {
        const h = typeof (el as { hash?: unknown })?.hash === "string" ? (el as { hash: string }).hash.trim().toLowerCase() : "";
        if (h) cached.add(h);
      }
      return cached;
    }
    if (typeof data === "object") {
      const cached = new Set<string>();
      for (const [h, v] of Object.entries(data as Record<string, unknown>)) {
        if (v !== null && v !== false) cached.add(h.trim().toLowerCase());
      }
      return cached;
    }
    return null;
  } catch {
    return null;
  }
}

async function probeAndResolveGuestCandidate(
  candidateUrl: string
): Promise<{ finalUrl: string; score: number } | null> {
  try {
    const resp = await fetchWithTimeout(
      candidateUrl,
      {
        method: "GET",
        headers: { Range: "bytes=0-1023", "User-Agent": "Andromeda/2.0" },
        redirect: "follow",
      },
      3500
    );
    try {
      await resp.body?.cancel();
    } catch {
      // ignore cancel
    }
    if (!resp.ok) return null;
    const finalUrl = resp.url || candidateUrl;
    const ssrf = isSsrfSafeHttpUrl(finalUrl);
    if (!ssrf.ok || !isAllowedTorBoxHost(ssrf.parsed.hostname)) return null;
    const disp = resp.headers.get("Content-Disposition");
    const ct = inferMediaContentType(finalUrl, resp.headers.get("Content-Type"), disp);
    const totalBytes = parseTotalMediaBytes(
      resp.status,
      resp.headers.get("Content-Range"),
      resp.headers.get("Content-Length")
    );
    if (isTorBoxPlaceholderStream(finalUrl, ct, disp, totalBytes)) return null;
    const score = scoreBrowserStreamCandidate(finalUrl, `${disp ?? ""} ${ct}`) + (ct === "video/mp4" ? 150 : 0);
    return { finalUrl, score };
  } catch {
    return null;
  }
}

async function signHostSuppliedGuestStreams(
  row: WatchPartyRow,
  env: Env,
  origin: string,
  ttlMs: number
): Promise<string[]> {
  if (!row.guest_stream_urls) return [];
  let rawList: unknown;
  try {
    rawList = JSON.parse(row.guest_stream_urls);
  } catch {
    return [];
  }
  if (!Array.isArray(rawList)) return [];
  const seen = new Set<string>([row.stream_url]);
  const validCandidates: string[] = [];
  for (const item of rawList) {
    if (validCandidates.length >= 5) break;
    if (typeof item !== "string") continue;
    const candidate = item.trim();
    if (!candidate || seen.has(candidate)) continue;
    const ssrf = isSsrfSafeHttpUrl(candidate);
    if (!ssrf.ok || !isAllowedTorBoxHost(ssrf.parsed.hostname)) continue;
    seen.add(candidate);
    validCandidates.push(candidate);
  }
  if (validCandidates.length === 0) return [];

  // For Torrentio/Comet resolver URLs, filter out uncached torrents via TorBox's official API
  // and pre-resolve direct tb-cdn.io URLs in parallel so the browser never hits green-screen
  // "downloading to debrid" clips or slow redirect chains.
  const hashes = validCandidates.map(extractInfohashFromUrl).filter((h): h is string => !!h);
  let filtered = validCandidates;
  if (hashes.length > 0) {
    const vault = await getVaultTorboxKey(env).catch(() => ({ apiKey: "" }));
    const cachedSet = await checkTorBoxCachedHashes(vault.apiKey?.trim() ?? "", hashes);
    if (cachedSet !== null) {
      filtered = validCandidates.filter((u) => {
        const h = extractInfohashFromUrl(u);
        return !h || cachedSet.has(h);
      });
    }
  }

  // Only probe URLs that need redirect resolution (e.g. torrentio.strem.fun/resolve/... or comet)
  const needsProbe = filtered.some((u) => {
    try {
      const host = new URL(u).hostname.toLowerCase();
      return host.includes("torrentio") || host.includes("comet") || host.includes("mediafusion");
    } catch {
      return false;
    }
  });

  let finalUrls: string[] = filtered;
  if (needsProbe && filtered.length > 0) {
    const probed = (await Promise.all(filtered.map((u) => probeAndResolveGuestCandidate(u))))
      .filter((x): x is { finalUrl: string; score: number } => x !== null)
      .sort((a, b) => b.score - a.score);
    if (probed.length > 0) {
      const dedup = new Set<string>();
      finalUrls = [];
      for (const p of probed) {
        if (!dedup.has(p.finalUrl)) {
          dedup.add(p.finalUrl);
          finalUrls.push(p.finalUrl);
        }
      }
    } else {
      finalUrls = [];
    }
  }

  const signedUrls: string[] = [];
  for (const candidate of finalUrls.slice(0, 5)) {
    const tok = await signStreamToken({ u: candidate, k: "torbox", ttlMs }, env.VAULT_ENCRYPTION_KEY);
    signedUrls.push(buildProxiedStreamUrl(origin, tok));
  }
  return signedUrls;
}

async function resolveBrowserFriendlyWatchPartyStreams(
  row: WatchPartyRow,
  env: Env,
  origin: string,
  ttlMs: number
): Promise<string[]> {
  const imdbId = (row.imdb_id ?? "").trim();
  if (!/^tt\d+$/i.test(imdbId)) return [];

  const vault = await getVaultTorboxKey(env).catch(() => ({ apiKey: "" }));
  const apiKey = vault.apiKey?.trim() ?? "";
  if (!apiKey) return [];

  const mediaType = row.media_type.toUpperCase() === "SERIES" ? "series" : "movie";
  const season = Number(row.season) || 0;
  const episode = Number(row.episode) || 0;
  if (mediaType === "series" && (season <= 0 || episode <= 0)) return [];

  const streamId = mediaType === "series" ? `${imdbId}:${season}:${episode}` : imdbId;
  const cleanKey = encodeURIComponent(apiKey);
  const torrentioUrl = `https://torrentio.strem.fun/sort=qualitysize|debridoptions=nodownloadlinks|torbox=${cleanKey}/stream/${mediaType}/${encodeURIComponent(streamId)}.json`;
  const cometCfg = btoa(
    JSON.stringify({
      maxResultsPerResolution: 6,
      maxSize: 0,
      cachedOnly: true,
      removeTrash: true,
      resultFormat: ["all"],
      debridServices: [{ service: "torbox", apiKey }],
    })
  );
  const cometUrl = `https://comet.elfhosted.com/${cometCfg}/stream/${mediaType}/${encodeURIComponent(streamId)}.json`;

  const fetchCandidates = async (endpoint: string) => {
    try {
      const r = await fetchWithTimeout(endpoint, { method: "GET", headers: { Accept: "application/json" } }, 4500);
      if (!r.ok) return [] as Array<{ rawUrl: string; score: number }>;
      const d = (await r.json()) as { streams?: Array<Record<string, unknown>> };
      return (d.streams ?? [])
        .filter((s) => typeof s.url === "string" && (s.url as string).startsWith("http"))
        .map((s) => {
          const rawUrl = String(s.url);
          const rawTitle = `${String(s.name ?? "")} ${String(s.title ?? s.description ?? "")}`;
          return { rawUrl, score: scoreBrowserStreamCandidate(rawUrl, rawTitle) };
        })
        .filter((s) => s.score > 0);
    } catch {
      return [] as Array<{ rawUrl: string; score: number }>;
    }
  };

  const [torrentio, comet] = await Promise.all([fetchCandidates(torrentioUrl), fetchCandidates(cometUrl)]);
  const seen = new Set<string>([row.stream_url]);
  const ranked = [...comet, ...torrentio]
    .filter((s) => {
      if (seen.has(s.rawUrl)) return false;
      const ssrf = isSsrfSafeHttpUrl(s.rawUrl);
      if (!ssrf.ok || !isAllowedTorBoxHost(ssrf.parsed.hostname)) return false;
      seen.add(s.rawUrl);
      return true;
    })
    .sort((a, b) => b.score - a.score)
    .slice(0, 5);

  const signedUrls: string[] = [];
  for (const cand of ranked) {
    const tok = await signStreamToken({ u: cand.rawUrl, k: "torbox", ttlMs }, env.VAULT_ENCRYPTION_KEY);
    signedUrls.push(buildProxiedStreamUrl(origin, tok));
  }
  return signedUrls;
}

let feedbackTableEnsured = false;

async function ensureFeedbackTable(env: Env): Promise<void> {
  if (feedbackTableEnsured) return;
  try {
    await env.DB.prepare(
      `CREATE TABLE IF NOT EXISTS feedback_reports (
        id TEXT PRIMARY KEY,
        user_id TEXT NOT NULL,
        username TEXT NOT NULL DEFAULT '',
        profile_name TEXT NOT NULL DEFAULT '',
        category TEXT NOT NULL DEFAULT 'other',
        subject TEXT NOT NULL DEFAULT '',
        message TEXT NOT NULL,
        platform TEXT NOT NULL DEFAULT 'android-tv',
        app_version TEXT NOT NULL DEFAULT '',
        app_language TEXT NOT NULL DEFAULT 'en',
        status TEXT NOT NULL DEFAULT 'open',
        is_read INTEGER NOT NULL DEFAULT 0,
        admin_note TEXT NOT NULL DEFAULT '',
        created_at INTEGER NOT NULL,
        updated_at INTEGER NOT NULL
      )`
    ).run();
    await env.DB.prepare(
      "CREATE INDEX IF NOT EXISTS idx_feedback_reports_created ON feedback_reports(created_at DESC)"
    ).run();
    await env.DB.prepare(
      "CREATE INDEX IF NOT EXISTS idx_feedback_reports_status_read ON feedback_reports(status, is_read, created_at DESC)"
    ).run();
    await env.DB.prepare(
      "CREATE INDEX IF NOT EXISTS idx_feedback_reports_user_created ON feedback_reports(user_id, created_at DESC)"
    ).run();
  } catch {
    // Table/indexes already exist via schema.sql migration
  }
  feedbackTableEnsured = true;
}

function normalizeFeedbackCategory(raw: unknown): FeedbackCategory | null {
  if (raw === undefined || raw === null || raw === "") return "other";
  if (typeof raw !== "string") return null;
  const clean = raw.trim().toLowerCase();
  return VALID_FEEDBACK_CATEGORIES.has(clean) ? (clean as FeedbackCategory) : null;
}

function normalizeFeedbackPlatform(raw: unknown, deviceNameFallback = ""): FeedbackPlatform {
  const s = (typeof raw === "string" ? raw : "").trim().toLowerCase();
  if (s === "android-tv" || s === "android_tv" || s === "androidtv" || s === "android" || s === "tv") {
    return "android-tv";
  }
  if (s === "macos" || s === "mac" || s === "darwin") return "macos";
  if (s === "windows" || s === "win" || s === "win32") return "windows";
  const dev = deviceNameFallback.toLowerCase();
  if (dev.includes("mac")) return "macos";
  if (dev.includes("win")) return "windows";
  return "android-tv";
}

function normalizeFeedbackStatus(raw: unknown): FeedbackStatus | null {
  if (typeof raw !== "string") return null;
  const clean = raw.trim().toLowerCase();
  return VALID_FEEDBACK_STATUSES.has(clean) ? (clean as FeedbackStatus) : null;
}

function feedbackPlatformDisplayName(platform: string): string {
  switch (platform) {
    case "android-tv":
      return "Android TV";
    case "macos":
      return "macOS";
    case "windows":
      return "Windows";
    default:
      return platform || "Andromeda";
  }
}

function buildFeedbackReportDto(row: FeedbackReportRow) {
  return {
    id: row.id,
    userId: row.user_id,
    username: row.username,
    profileName: row.profile_name,
    category: row.category,
    subject: row.subject,
    message: row.message,
    platform: row.platform,
    appVersion: row.app_version,
    appLanguage: row.app_language,
    status: row.status,
    isRead: Number(row.is_read) === 1,
    adminNote: row.admin_note || "",
    createdAt: Number(row.created_at),
    updatedAt: Number(row.updated_at),
  };
}

async function getFeedbackCounts(
  env: Env
): Promise<{ unreadCount: number; openCount: number; activeCount: number; resolvedCount: number; totalCount: number }> {
  const row = await env.DB.prepare(
    "SELECT SUM(CASE WHEN is_read = 0 THEN 1 ELSE 0 END) AS unread_count, SUM(CASE WHEN status = 'open' THEN 1 ELSE 0 END) AS open_count, SUM(CASE WHEN status != 'resolved' THEN 1 ELSE 0 END) AS active_count, SUM(CASE WHEN status = 'resolved' THEN 1 ELSE 0 END) AS resolved_count, COUNT(*) AS total_count FROM feedback_reports"
  ).first<{
    unread_count: number | null;
    open_count: number | null;
    active_count: number | null;
    resolved_count: number | null;
    total_count: number | null;
  }>();
  return {
    unreadCount: Number(row?.unread_count ?? 0),
    openCount: Number(row?.open_count ?? 0),
    activeCount: Number(row?.active_count ?? 0),
    resolvedCount: Number(row?.resolved_count ?? 0),
    totalCount: Number(row?.total_count ?? 0),
  };
}
const IP_COOLDOWN_MS = 15 * 60 * 1000; // 1 request per 15 min per IP
const IP_DAILY_LIMIT = 3; // max 3 requests per 24h per IP
const NAME_COOLDOWN_MS = 30 * 60 * 1000; // 30 min per name
const GLOBAL_DAILY_ALERT_LIMIT = 15; // hard anti-spam ceiling per 24h
const DAY_MS = 24 * 60 * 60 * 1000;

const CORS_HEADERS: Record<string, string> = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET,HEAD,POST,PUT,PATCH,DELETE,OPTIONS",
  "Access-Control-Allow-Headers":
    "Content-Type,Authorization,Range,If-Range,X-Andromeda-Session,X-Upstream-Authorization",
  "Cache-Control": "no-store",
};

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      ...CORS_HEADERS,
    },
  });
}

function htmlResponse(html: string, status = 200): Response {
  return new Response(html, {
    status,
    headers: {
      "Content-Type": "text/html; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Frame-Options": "DENY",
    },
  });
}

function errorResponse(message: string, status = 400, code = "error"): Response {
  return jsonResponse({ ok: false, error: message, code }, status);
}

function escapeHtml(input: string): string {
  return input
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

async function readJsonBody<T>(request: Request): Promise<T | null> {
  try {
    return (await request.json()) as T;
  } catch {
    return null;
  }
}

function extractBearer(request: Request): string {
  const auth = request.headers.get("Authorization") ?? "";
  if (!auth.toLowerCase().startsWith("bearer ")) return "";
  return auth.slice(7).trim();
}

function extractSessionToken(request: Request): string {
  const dedicated = (request.headers.get("X-Andromeda-Session") ?? "").trim();
  if (dedicated) {
    return dedicated.toLowerCase().startsWith("bearer ") ? dedicated.slice(7).trim() : dedicated;
  }
  return extractBearer(request);
}

const SESSION_TOUCH_INTERVAL_MS = 60 * 60 * 1000; // Update sessions.last_seen_at at most once per hour

async function requireSession(
  request: Request,
  env: Env,
  requiredRole?: "admin" | "viewer"
): Promise<{ session: SessionRow } | { response: Response }> {
  const rawToken = extractSessionToken(request);
  if (!rawToken) {
    return { response: errorResponse("Authentication required.", 401, "unauthorized") };
  }
  const tokenHash = await sha256Hex(rawToken);
  const session = await env.DB.prepare(
    "SELECT token_hash, user_id, role, device_name, created_at, last_seen_at, revoked_at FROM sessions WHERE token_hash = ?"
  )
    .bind(tokenHash)
    .first<SessionRow>();

  if (!session || session.revoked_at !== null) {
    return { response: errorResponse("Session expired or revoked.", 401, "session_revoked") };
  }
  if (requiredRole === "admin" && session.role !== "admin") {
    return { response: errorResponse("Admin access required.", 403, "forbidden") };
  }
  const now = Date.now();
  // Throttle last_seen_at writes (at most 1x/hour) and never fail an authenticated read
  // if D1 writes are temporarily rate-limited (e.g. D1 free-tier daily row write quota).
  if (now - Number(session.last_seen_at || 0) >= SESSION_TOUCH_INTERVAL_MS) {
    try {
      await env.DB.prepare("UPDATE sessions SET last_seen_at = ? WHERE token_hash = ?")
        .bind(now, tokenHash)
        .run();
    } catch (err) {
      console.warn(JSON.stringify({ event: "session_touch_skipped", error: String(err) }));
    }
  }

  return { session };
}

async function getVaultValue(env: Env, vaultKey: string): Promise<{ value: string; updatedAt: number | null }> {
  const row = await env.DB.prepare(
    "SELECT key, encrypted_value, updated_at FROM app_vault WHERE key = ?"
  )
    .bind(vaultKey)
    .first<VaultRow>();
  if (!row || !row.encrypted_value) {
    return { value: "", updatedAt: null };
  }
  const decrypted = await decryptSecret(row.encrypted_value, env.VAULT_ENCRYPTION_KEY);
  return { value: decrypted, updatedAt: row.updated_at };
}

async function setVaultValue(env: Env, vaultKey: string, plaintext: string, now: number): Promise<void> {
  const encrypted = plaintext ? await encryptSecret(plaintext, env.VAULT_ENCRYPTION_KEY) : "";
  await env.DB.prepare(
    "INSERT INTO app_vault (key, encrypted_value, updated_at) VALUES (?, ?, ?) ON CONFLICT(key) DO UPDATE SET encrypted_value = excluded.encrypted_value, updated_at = excluded.updated_at"
  )
    .bind(vaultKey, encrypted, now)
    .run();
}

async function getVaultTorboxKey(env: Env): Promise<{ apiKey: string; updatedAt: number | null }> {
  const res = await getVaultValue(env, "torbox_api_key");
  return { apiKey: res.value, updatedAt: res.updatedAt };
}

async function getVaultTmdbKey(env: Env): Promise<{ apiKey: string; updatedAt: number | null }> {
  const res = await getVaultValue(env, "tmdb_api_key");
  if (res.value) return { apiKey: res.value, updatedAt: res.updatedAt };
  const fromEnv = (env.TMDB_API_KEY ?? "").trim();
  return { apiKey: fromEnv, updatedAt: null };
}

async function getAppSetting(env: Env, key: string): Promise<{ value: string; updatedAt: number | null }> {
  const row = await env.DB.prepare("SELECT value, updated_at FROM app_settings WHERE key = ?")
    .bind(key)
    .first<{ value: string; updated_at: number }>();
  if (!row) return { value: "", updatedAt: null };
  return { value: row.value, updatedAt: row.updated_at };
}

async function setAppSetting(env: Env, key: string, value: string, now: number): Promise<void> {
  await env.DB.prepare(
    "INSERT INTO app_settings (key, value, updated_at) VALUES (?, ?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value, updated_at = excluded.updated_at"
  )
    .bind(key, value, now)
    .run();
}

async function getStreamRoutingMode(env: Env): Promise<"direct" | "proxied"> {
  const setting = await getAppSetting(env, "stream_routing_mode");
  return setting.value === "proxied" ? "proxied" : "direct";
}

export function normalizeStremioManifestUrl(raw: string): string {
  let clean = raw.trim();
  if (!clean) return "";
  if (clean.toLowerCase().startsWith("stremio://")) {
    clean = "https://" + clean.slice("stremio://".length);
  }
  if (!/^https?:\/\//i.test(clean)) {
    clean = "https://" + clean;
  }
  clean = clean.replace(/\/+$/, "");
  if (!clean.toLowerCase().endsWith("/manifest.json")) {
    clean = `${clean}/manifest.json`;
  }
  return clean;
}

function parseSportsManifestObject(
  manifestUrl: string,
  obj: Record<string, unknown>
): { ok: true; manifest: ParsedStremioManifest } | { ok: false; error: string } {
  const name = typeof obj.name === "string" && obj.name.trim() ? obj.name.trim().slice(0, 80) : "";
  if (!name) {
    return { ok: false, error: "Invalid Stremio manifest: missing add-on name." };
  }
  const version = typeof obj.version === "string" ? obj.version.trim().slice(0, 32) : "";
  const description = typeof obj.description === "string" ? obj.description.trim().slice(0, 280) : "";
  const iconRaw = typeof obj.logo === "string" ? obj.logo.trim() : typeof obj.icon === "string" ? obj.icon.trim() : "";
  const iconUrl = /^https?:\/\//i.test(iconRaw) ? iconRaw : null;

  const rawResources = Array.isArray(obj.resources) ? obj.resources : [];
  const resources: string[] = [];
  for (const r of rawResources) {
    if (typeof r === "string") resources.push(r);
    else if (r && typeof r === "object" && typeof (r as { name?: unknown }).name === "string") {
      resources.push((r as { name: string }).name);
    }
  }
  const types = Array.isArray(obj.types)
    ? obj.types.filter((t): t is string => typeof t === "string")
    : [];
  const catalogs = Array.isArray(obj.catalogs) ? obj.catalogs : [];
  const catalogNames = catalogs
    .map((c) => {
      if (!c || typeof c !== "object") return "";
      const rec = c as Record<string, unknown>;
      return typeof rec.name === "string" ? rec.name : typeof rec.id === "string" ? rec.id : "";
    })
    .filter(Boolean)
    .slice(0, 12);

  const supportsCatalog = resources.includes("catalog") || catalogs.length > 0;
  const supportsStream = resources.includes("stream");

  return {
    ok: true,
    manifest: {
      manifestUrl,
      name,
      version,
      iconUrl,
      description,
      resources: Array.from(new Set(resources)),
      types: Array.from(new Set(types)),
      catalogCount: catalogs.length,
      catalogNames,
      supportsCatalog,
      supportsStream,
    },
  };
}

async function fetchAndValidateSportsManifest(
  rawUrl: string,
  clientManifestJson?: Record<string, unknown> | null
): Promise<{ ok: true; manifest: ParsedStremioManifest } | { ok: false; error: string }> {
  const manifestUrl = normalizeStremioManifestUrl(rawUrl);
  const ssrf = isSsrfSafeHttpUrl(manifestUrl);
  if (!ssrf.ok) return { ok: false, error: ssrf.reason };

  try {
    const resp = await fetchWithTimeout(
      manifestUrl,
      {
        method: "GET",
        headers: { Accept: "application/json", "User-Agent": "Andromeda/2.0" },
      },
      7000
    );
    if (!resp.ok) {
      // Some Stremio addons sit behind Cloudflare/WAF and return 403 to Worker datacenter IPs
      // while working normally from client devices. Accept the Admin client's fetched manifest JSON.
      if (clientManifestJson && typeof clientManifestJson === "object") {
        const fallback = parseSportsManifestObject(manifestUrl, clientManifestJson);
        if (fallback.ok) return fallback;
      }
      return { ok: false, error: `Manifest returned HTTP ${resp.status}.` };
    }
    const obj = (await resp.json()) as Record<string, unknown>;
    return parseSportsManifestObject(manifestUrl, obj);
  } catch (e) {
    if (clientManifestJson && typeof clientManifestJson === "object") {
      const fallback = parseSportsManifestObject(manifestUrl, clientManifestJson);
      if (fallback.ok) return fallback;
    }
    return {
      ok: false,
      error: `Could not reach manifest: ${e instanceof Error ? e.message : "network error"}`,
    };
  }
}

function buildSportsAddonDto(row: SportsAddonRow) {
  let caps: {
    resources?: string[];
    types?: string[];
    catalogCount?: number;
    catalogNames?: string[];
    supportsCatalog?: boolean;
    supportsStream?: boolean;
  } = {};
  try {
    caps = JSON.parse(row.capabilities_json || "{}");
  } catch {
    caps = {};
  }
  return {
    id: row.id,
    manifestUrl: row.manifest_url,
    name: row.name,
    version: row.version,
    iconUrl: row.icon_url,
    description: row.description,
    enabled: row.enabled === 1,
    resources: caps.resources ?? [],
    types: caps.types ?? [],
    catalogCount: caps.catalogCount ?? 0,
    catalogNames: caps.catalogNames ?? [],
    supportsCatalog: Boolean(caps.supportsCatalog),
    supportsStream: Boolean(caps.supportsStream),
    createdAt: row.created_at,
    updatedAt: row.updated_at,
  };
}

async function listSportsAddons(env: Env, onlyEnabled = false) {
  const sql = onlyEnabled
    ? "SELECT * FROM sports_addons WHERE enabled = 1 ORDER BY created_at ASC"
    : "SELECT * FROM sports_addons ORDER BY created_at ASC";
  const res = await env.DB.prepare(sql).all<SportsAddonRow>();
  return (res.results ?? []).map(buildSportsAddonDto);
}

async function getOrCreateVapidKeys(env: Env): Promise<{ jwk: VapidJwk; publicKeyB64Url: string }> {
  const existing = await getVaultValue(env, "vapid_jwk");
  if (existing.value) {
    try {
      const parsed = JSON.parse(existing.value) as VapidJwk;
      if (parsed?.kty === "EC" && parsed?.crv === "P-256" && parsed.x && parsed.y && parsed.d) {
        return { jwk: parsed, publicKeyB64Url: publicKeyB64UrlFromVapidJwk(parsed) };
      }
    } catch {
      // Regenerate below if corrupted
    }
  }
  const created = await generateVapidKeys();
  await setVaultValue(env, "vapid_jwk", JSON.stringify(created.jwk), Date.now());
  return created;
}

async function listPushSubscriptions(env: Env): Promise<PushSubscriptionRecord[]> {
  const res = await env.DB.prepare(
    "SELECT id, endpoint, p256dh, auth, device_label FROM push_subscriptions ORDER BY created_at DESC"
  ).all<PushSubscriptionRecord>();
  return res.results ?? [];
}

function buildNotificationsDto(
  subs: PushSubscriptionRecord[],
  env: Env,
  origin: string
) {
  const webPushCount = subs.length;
  const twilioEnabled = hasTwilioConfig(env);
  return {
    enabled: webPushCount > 0 || twilioEnabled,
    channel: webPushCount > 0 ? "webpush" : twilioEnabled ? "sms" : "none",
    subscribedCount: webPushCount,
    deviceLabels: subs.map((s) => s.device_label || "Admin Phone"),
    phoneSetupUrl: `${origin}/admin/phone`,
    // Kept empty for backwards compatibility with older clients
    ntfyTopic: "",
    ntfyServerUrl: "",
  };
}

function decodeBase64Bytes(b64: string): Uint8Array {
  const binary = atob(b64);
  const out = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) out[i] = binary.charCodeAt(i);
  return out;
}

function hasTwilioConfig(env: Env): boolean {
  return Boolean(
    env.TWILIO_ACCOUNT_SID?.trim() &&
      env.TWILIO_AUTH_TOKEN?.trim() &&
      env.TWILIO_FROM_NUMBER?.trim() &&
      env.ADMIN_PHONE_NUMBER?.trim()
  );
}

const SERIESGRAPH_CACHE_TTL_SEC = 43200; // 12 hours (matches Series Graph API cache limit)

interface NormalizedSeriesGraphEpisode {
  season: number;
  episode: number;
  rating: number;
  votes: number;
}

interface NormalizedSeriesGraphAttribution {
  text: string;
  icon: string;
  url: string;
  required: boolean;
}

interface SeriesGraphRatingsPayload {
  ok: true;
  tmdbId: number | null;
  notFound: boolean;
  showRating: number | null;
  showVotes: number;
  episodes: NormalizedSeriesGraphEpisode[];
  seasons: Record<string, NormalizedSeriesGraphEpisode[]>;
  attribution: NormalizedSeriesGraphAttribution | null;
}

function seriesGraphJsonResponse(payload: SeriesGraphRatingsPayload, cacheMaxAgeSec: number): Response {
  const cacheControl = cacheMaxAgeSec > 0 ? `public, max-age=${cacheMaxAgeSec}` : "no-store";
  return new Response(JSON.stringify(payload), {
    status: 200,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      ...CORS_HEADERS,
      "Cache-Control": cacheControl,
    },
  });
}

function emptySeriesGraphPayload(tmdbId: number | null): SeriesGraphRatingsPayload {
  return {
    ok: true,
    tmdbId,
    notFound: true,
    showRating: null,
    showVotes: 0,
    episodes: [],
    seasons: {},
    attribution: null,
  };
}

async function resolveTmdbTvIdFromImdb(env: Env, imdbId: string): Promise<string | null> {
  const tmdbVault = await getVaultTmdbKey(env);
  if (!tmdbVault.apiKey) return null;
  try {
    const target = new URL(`https://api.themoviedb.org/3/find/${encodeURIComponent(imdbId)}`);
    target.searchParams.set("external_source", "imdb_id");
    const headers: Record<string, string> = { Accept: "application/json" };
    if (tmdbVault.apiKey.length > 40 && tmdbVault.apiKey.includes(".")) {
      headers["Authorization"] = `Bearer ${tmdbVault.apiKey}`;
    } else {
      target.searchParams.set("api_key", tmdbVault.apiKey);
    }
    const resp = await fetchWithTimeout(target.toString(), { method: "GET", headers }, 6000);
    if (!resp.ok) return null;
    const data = (await resp.json()) as { tv_results?: Array<{ id?: number }> };
    const firstId = data.tv_results?.[0]?.id;
    return typeof firstId === "number" && Number.isFinite(firstId) && firstId > 0 ? String(firstId) : null;
  } catch {
    return null;
  }
}

const SEGMENTS_CACHE_TTL_SEC = 64_800; // 18 hours edge cache

interface NormalizedSegment {
  type: "recap" | "intro" | "credits" | "preview";
  startMs: number;
  endMs: number;
}

function segmentsJsonResponse(segments: NormalizedSegment[], ttlSec: number): Response {
  const headers: Record<string, string> = {
    "Content-Type": "application/json; charset=utf-8",
    ...CORS_HEADERS,
  };
  headers["Cache-Control"] = ttlSec > 0 ? `public, max-age=${ttlSec}, s-maxage=${ttlSec}` : "no-store";
  return new Response(JSON.stringify({ segments }), { status: 200, headers });
}

function parseSegmentMs(raw: unknown, isSecondsFallback: boolean): number | null {
  const n = typeof raw === "number" ? raw : Number(raw);
  if (!Number.isFinite(n) || n < 0) return null;
  return isSecondsFallback ? Math.round(n * 1000) : Math.round(n);
}

async function handleIntroDbSegments(
  rawMediaType: string,
  rawTmdbId: string,
  seasonParam: string | null,
  episodeParam: string | null,
  origin: string,
  ctx?: ExecutionContext
): Promise<Response> {
  const cleanTmdbId = rawTmdbId.trim().replace(/^tmdb:/i, "");
  if (!/^\d+$/.test(cleanTmdbId)) {
    return segmentsJsonResponse([], 0);
  }
  const normalizedType = rawMediaType.trim().toLowerCase();
  const isTv = normalizedType === "tv" || normalizedType === "show" || normalizedType === "series";
  const season = seasonParam && /^\d+$/.test(seasonParam.trim()) ? Number(seasonParam.trim()) : null;
  const episode = episodeParam && /^\d+$/.test(episodeParam.trim()) ? Number(episodeParam.trim()) : null;
  if (isTv && (!season || !episode || season <= 0 || episode <= 0)) {
    return segmentsJsonResponse([], 0);
  }

  const cacheQuery = isTv ? `?season=${season}&episode=${episode}&v=2` : "?v=2";
  const edgeCache =
    typeof caches !== "undefined" ? (caches as unknown as { default?: Cache }).default : undefined;
  const cacheKey = new Request(
    `${origin}/v1/segments/${isTv ? "tv" : "movie"}/${cleanTmdbId}${cacheQuery}`,
    { method: "GET" }
  );
  if (edgeCache) {
    const cached = await edgeCache.match(cacheKey);
    if (cached) return cached;
  }

  try {
    const target = new URL("https://api.theintrodb.org/v2/media");
    target.searchParams.set("tmdb_id", cleanTmdbId);
    if (isTv && season && episode) {
      target.searchParams.set("season", String(season));
      target.searchParams.set("episode", String(episode));
    }

    const upstreamResp = await fetchWithTimeout(
      target.toString(),
      {
        method: "GET",
        headers: {
          Accept: "application/json",
          "User-Agent": "Andromeda/2.0",
        },
      },
      2500
    );

    if (upstreamResp.status === 404) {
      const emptyResp = segmentsJsonResponse([], 3600);
      if (edgeCache && ctx) ctx.waitUntil(edgeCache.put(cacheKey, emptyResp.clone()));
      return emptyResp;
    }
    if (!upstreamResp.ok) {
      return segmentsJsonResponse([], 0);
    }

    const raw = (await upstreamResp.json()) as Record<string, unknown>;
    const segments: NormalizedSegment[] = [];
    const allowedTypes = ["recap", "intro", "credits", "preview"] as const;

    const pushInterval = (
      type: "recap" | "intro" | "credits" | "preview",
      obj: Record<string, unknown> | null | undefined
    ) => {
      if (!obj || typeof obj !== "object") return;
      let startMs =
        parseSegmentMs(obj.start_ms ?? obj.startMs, false) ??
        parseSegmentMs(obj.start_sec ?? obj.start ?? obj.startTime, true);
      let endMs =
        parseSegmentMs(obj.end_ms ?? obj.endMs, false) ??
        parseSegmentMs(obj.end_sec ?? obj.end ?? obj.endTime, true);

      // TheIntroDB v2 returns `end_ms: null` for `credits` (runs to end of episode)
      // and occasionally `start_ms: null` for `intro`/`recap` starting at 00:00.
      if (type === "credits" && startMs !== null && startMs > 1000 && (endMs === null || endMs <= startMs)) {
        endMs = startMs + 600_000;
      }
      if ((type === "intro" || type === "recap") && startMs === null && endMs !== null && endMs > 1000) {
        startMs = 0;
      }

      if (startMs !== null && endMs !== null && endMs > startMs + 1000) {
        segments.push({ type, startMs, endMs });
      }
    };

    // Format A: top-level keyed arrays/objects { intro: [...], recap: [...], credits: [...], preview: [...] }
    for (const segType of allowedTypes) {
      const val = raw[segType];
      if (Array.isArray(val)) {
        for (const item of val) {
          pushInterval(segType, item as Record<string, unknown>);
        }
      } else if (val && typeof val === "object") {
        pushInterval(segType, val as Record<string, unknown>);
      }
    }

    // Format B: { segments: [{ type/category, start_ms, end_ms, ... }] }
    if (segments.length === 0 && Array.isArray(raw.segments)) {
      for (const item of raw.segments as Array<Record<string, unknown>>) {
        const rawType = String(item?.type ?? item?.category ?? "").toLowerCase().trim();
        const mapped =
          rawType === "recap"
            ? "recap"
            : rawType === "intro" || rawType === "opening"
              ? "intro"
              : rawType === "credits" || rawType === "outro" || rawType === "ending"
                ? "credits"
                : rawType === "preview"
                  ? "preview"
                  : null;
        if (mapped) pushInterval(mapped, item);
      }
    }

    segments.sort((a, b) => a.startMs - b.startMs);
    const resp = segmentsJsonResponse(segments, SEGMENTS_CACHE_TTL_SEC);
    if (edgeCache && ctx) {
      ctx.waitUntil(edgeCache.put(cacheKey, resp.clone()));
    }
    return resp;
  } catch {
    return segmentsJsonResponse([], 0);
  }
}

const MULTI_RATINGS_CACHE_TTL_SEC = 86_400; // 24 hours edge cache

interface MultiSourceRatingsPayload {
  fallback: boolean;
  imdb?: { score: number; votes?: number } | null;
  rottenTomatoes?: { critics?: number | null; audience?: number | null } | null;
  metacritic?: { score: number } | null;
  tmdb?: { score: number } | null;
}

function multiRatingsJsonResponse(payload: MultiSourceRatingsPayload, ttlSec: number): Response {
  const headers: Record<string, string> = {
    "Content-Type": "application/json; charset=utf-8",
    ...CORS_HEADERS,
  };
  if (ttlSec > 0) {
    headers["Cache-Control"] = `public, max-age=${ttlSec}, s-maxage=${ttlSec}`;
  } else {
    headers["Cache-Control"] = "no-store";
  }
  return new Response(JSON.stringify(payload), { status: 200, headers });
}

async function handleMultiSourceRatings(
  rawMediaType: string,
  rawTmdbId: string,
  imdbIdHint: string | null,
  origin: string,
  env: Env,
  ctx?: ExecutionContext
): Promise<Response> {
  const normalizedType = rawMediaType.trim().toLowerCase();
  const mdbType =
    normalizedType === "movie" || normalizedType === "movies"
      ? "movie"
      : normalizedType === "tv" || normalizedType === "show" || normalizedType === "series"
        ? "show"
        : null;
  const cleanTmdbId = rawTmdbId.trim().replace(/^tmdb:/i, "");
  if (!mdbType || !/^\d+$/.test(cleanTmdbId)) {
    return multiRatingsJsonResponse({ fallback: true }, 0);
  }

  const cleanImdbHint =
    imdbIdHint && /^tt\d{5,}$/.test(imdbIdHint.trim()) ? imdbIdHint.trim() : null;

  const fallbackWithD1 = async (): Promise<Response> => {
    if (cleanImdbHint) {
      try {
        const d1Map = await lookupImdbRatings(env.DB, [cleanImdbHint]);
        const entry = d1Map[cleanImdbHint];
        if (entry && Number.isFinite(entry.rating) && entry.rating > 0) {
          return multiRatingsJsonResponse(
            {
              fallback: true,
              imdb: {
                score: Math.round(entry.rating * 10) / 10,
                votes: Number.isFinite(entry.votes) ? entry.votes : undefined,
              },
            },
            3600
          );
        }
      } catch {
        // Ignore D1 fallback failure
      }
    }
    return multiRatingsJsonResponse({ fallback: true }, 0);
  };

  const apiKey = (env.MDBLIST_API_KEY ?? "").trim();
  if (!apiKey) {
    return fallbackWithD1();
  }

  const edgeCache =
    typeof caches !== "undefined" ? (caches as unknown as { default?: Cache }).default : undefined;
  const cacheKey = new Request(`${origin}/v1/ratings/multi/${mdbType}/${cleanTmdbId}`, {
    method: "GET",
  });
  if (edgeCache) {
    const cached = await edgeCache.match(cacheKey);
    if (cached) {
      return cached;
    }
  }

  try {
    const upstreamUrl = `https://api.mdblist.com/tmdb/${mdbType}/${encodeURIComponent(cleanTmdbId)}?apikey=${encodeURIComponent(apiKey)}`;
    const upstreamResp = await fetchWithTimeout(
      upstreamUrl,
      {
        method: "GET",
        headers: {
          Accept: "application/json",
          "User-Agent": "Andromeda/2.0",
        },
      },
      3000
    );

    if (!upstreamResp.ok) {
      return fallbackWithD1();
    }

    const raw = (await upstreamResp.json()) as {
      ratings?: Array<{
        source?: string;
        value?: number | string | null;
        score?: number | string | null;
        votes?: number | string | null;
      }>;
    };

    const ratingsArr = Array.isArray(raw?.ratings) ? raw.ratings : [];
    let imdb: { score: number; votes?: number } | null = null;
    let rtCritics: number | null = null;
    let rtAudience: number | null = null;
    let metacritic: { score: number } | null = null;
    let tmdb: { score: number } | null = null;

    for (const entry of ratingsArr) {
      const src = String(entry?.source ?? "").toLowerCase().trim();
      const rawVal = entry?.value ?? entry?.score;
      const numVal = typeof rawVal === "number" ? rawVal : Number(rawVal);
      if (!Number.isFinite(numVal) || numVal <= 0) continue;

      if (src === "imdb") {
        const votesNum = Number(entry?.votes);
        imdb = {
          score: Math.round(numVal * 10) / 10,
          votes: Number.isFinite(votesNum) && votesNum > 0 ? Math.round(votesNum) : undefined,
        };
      } else if (src === "tomatoes" || src === "rottentomatoes") {
        rtCritics = Math.round(numVal);
      } else if (src === "tomatoesaudience" || src === "popcorn" || src === "popcornmeter") {
        rtAudience = Math.round(numVal);
      } else if (src === "metacritic") {
        metacritic = { score: Math.round(numVal) };
      } else if (src === "tmdb") {
        const normalizedTmdb = numVal > 10 ? numVal / 10 : numVal;
        tmdb = { score: Math.round(normalizedTmdb * 10) / 10 };
      }
    }

    // If MDBList didn't include IMDb score, supplement from D1 if hint exists
    if (!imdb && cleanImdbHint) {
      try {
        const d1Map = await lookupImdbRatings(env.DB, [cleanImdbHint]);
        const d1Entry = d1Map[cleanImdbHint];
        if (d1Entry && Number.isFinite(d1Entry.rating) && d1Entry.rating > 0) {
          imdb = {
            score: Math.round(d1Entry.rating * 10) / 10,
            votes: Number.isFinite(d1Entry.votes) ? d1Entry.votes : undefined,
          };
        }
      } catch {
        // Ignore D1 supplement failure
      }
    }

    const rottenTomatoes =
      rtCritics !== null || rtAudience !== null
        ? { critics: rtCritics, audience: rtAudience }
        : null;

    const payload: MultiSourceRatingsPayload = {
      fallback: !imdb && !rottenTomatoes && !metacritic && !tmdb,
      imdb,
      rottenTomatoes,
      metacritic,
      tmdb,
    };

    const ttl = payload.fallback ? 1800 : MULTI_RATINGS_CACHE_TTL_SEC;
    const response = multiRatingsJsonResponse(payload, ttl);
    if (edgeCache && !payload.fallback && ctx) {
      ctx.waitUntil(edgeCache.put(cacheKey, response.clone()));
    }
    return response;
  } catch {
    return fallbackWithD1();
  }
}

async function handleSeriesGraphTvRatings(
  rawIdParam: string,
  origin: string,
  env: Env,
  ctx?: ExecutionContext
): Promise<Response> {
  const cleanedRaw = rawIdParam.trim().replace(/^tmdb:/i, "");
  let resolvedTmdbId: string | null = null;
  if (/^\d+$/.test(cleanedRaw)) {
    resolvedTmdbId = cleanedRaw;
  } else if (/^tt\d{5,10}$/i.test(cleanedRaw)) {
    resolvedTmdbId = await resolveTmdbTvIdFromImdb(env, cleanedRaw.toLowerCase());
  }

  if (!resolvedTmdbId) {
    return seriesGraphJsonResponse(emptySeriesGraphPayload(null), 0);
  }

  const numericTmdbId = Number.parseInt(resolvedTmdbId, 10);
  const apiKey = (env.SERIESGRAPH_API_KEY ?? "").trim();
  if (!apiKey) {
    return seriesGraphJsonResponse(emptySeriesGraphPayload(numericTmdbId), 0);
  }

  const edgeCache =
    typeof caches !== "undefined" ? (caches as unknown as { default?: Cache }).default : undefined;
  const cacheKey = new Request(`${origin}/ratings/tv/${resolvedTmdbId}`, { method: "GET" });
  if (edgeCache) {
    const cached = await edgeCache.match(cacheKey);
    if (cached) {
      return cached;
    }
  }

  try {
    const upstreamInit: RequestInit & { cf?: { cacheTtl?: number; cacheEverything?: boolean } } = {
      method: "GET",
      headers: {
        "X-API-Key": apiKey,
        Accept: "application/json",
        "User-Agent": "Andromeda/2.0",
      },
      cf: {
        cacheTtl: SERIESGRAPH_CACHE_TTL_SEC,
        cacheEverything: true,
      },
    };
    const upstreamResp = await fetchWithTimeout(
      `https://api.seriesgraph.com/v1/shows/${encodeURIComponent(resolvedTmdbId)}/episodes`,
      upstreamInit,
      8000
    );

    if (upstreamResp.status === 404) {
      return seriesGraphJsonResponse(emptySeriesGraphPayload(numericTmdbId), 1800);
    }
    if (!upstreamResp.ok) {
      return seriesGraphJsonResponse(emptySeriesGraphPayload(numericTmdbId), 0);
    }

    const raw = (await upstreamResp.json()) as {
      show?: { tmdb_id?: number; url?: string };
      community?: { rating?: unknown; votes?: unknown };
      episodes?: Array<Record<string, unknown>>;
      seasons?: Array<{ season?: unknown; season_number?: unknown; episodes?: Array<Record<string, unknown>> }>;
      attribution?: { text?: unknown; icon?: unknown; url?: unknown; required?: unknown };
    };

    const rawEpisodeRows: Array<Record<string, unknown>> = [];
    if (Array.isArray(raw.episodes)) {
      rawEpisodeRows.push(...raw.episodes);
    } else if (Array.isArray(raw.seasons)) {
      for (const s of raw.seasons) {
        const sNum = Number(s.season ?? s.season_number ?? 0);
        if (Array.isArray(s.episodes)) {
          for (const ep of s.episodes) {
            rawEpisodeRows.push({ season: sNum, ...ep });
          }
        }
      }
    }

    const dedup = new Map<string, NormalizedSeriesGraphEpisode>();
    for (const row of rawEpisodeRows) {
      const season = Number(row.season ?? row.season_number ?? 0);
      const episode = Number(row.episode ?? row.episode_number ?? 0);
      const ratingRaw = row.rating ?? row.average_rating ?? row.score;
      const rating = typeof ratingRaw === "number" ? ratingRaw : Number(ratingRaw);
      const votesRaw = row.votes ?? row.vote_count ?? 0;
      const votes = typeof votesRaw === "number" ? votesRaw : Number(votesRaw);
      if (
        !Number.isInteger(season) ||
        season <= 0 ||
        !Number.isInteger(episode) ||
        episode <= 0 ||
        !Number.isFinite(rating) ||
        rating <= 0
      ) {
        continue;
      }
      dedup.set(`${season}:${episode}`, {
        season,
        episode,
        rating: Math.round(rating * 100) / 100,
        votes: Number.isFinite(votes) && votes > 0 ? Math.round(votes) : 0,
      });
    }

    const episodes = Array.from(dedup.values()).sort((a, b) =>
      a.season !== b.season ? a.season - b.season : a.episode - b.episode
    );

    const seasons: Record<string, NormalizedSeriesGraphEpisode[]> = {};
    for (const ep of episodes) {
      const key = String(ep.season);
      if (!seasons[key]) seasons[key] = [];
      seasons[key].push(ep);
    }

    const commRating = Number(raw.community?.rating);
    const commVotes = Number(raw.community?.votes);
    const attrRaw = raw.attribution;
    const attrUrl =
      typeof attrRaw?.url === "string" && attrRaw.url.trim()
        ? attrRaw.url.trim()
        : typeof raw.show?.url === "string" && raw.show.url.trim()
          ? raw.show.url.trim()
          : `https://seriesgraph.com/show/${resolvedTmdbId}`;
    const attrIcon =
      typeof attrRaw?.icon === "string" && attrRaw.icon.trim()
        ? attrRaw.icon.trim()
        : "https://seriesgraph.com/brand/series-graph-icon.png";
    const attrText =
      typeof attrRaw?.text === "string" && attrRaw.text.trim()
        ? attrRaw.text.trim()
        : "Series Graph";

    const payload: SeriesGraphRatingsPayload = {
      ok: true,
      tmdbId: numericTmdbId,
      notFound: episodes.length === 0,
      showRating: Number.isFinite(commRating) && commRating > 0 ? Math.round(commRating * 100) / 100 : null,
      showVotes: Number.isFinite(commVotes) && commVotes > 0 ? Math.round(commVotes) : 0,
      episodes,
      seasons,
      attribution: {
        text: attrText,
        icon: attrIcon,
        url: attrUrl,
        required: attrRaw?.required !== false,
      },
    };

    const response = seriesGraphJsonResponse(payload, SERIESGRAPH_CACHE_TTL_SEC);
    if (edgeCache && episodes.length > 0) {
      ctx?.waitUntil(edgeCache.put(cacheKey, response.clone()));
    }
    return response;
  } catch {
    return seriesGraphJsonResponse(emptySeriesGraphPayload(numericTmdbId), 0);
  }
}

// ── Hybrid AI Search (Gemini 3.5 Flash-Lite + Parallel TMDB Resolution, 24h Edge Cache) ──
const AI_SEARCH_CACHE_TTL_SEC = 86400; // 24 hours
const AI_SEARCH_MAX_QUERY_LEN = 160;
const AI_SEARCH_MAX_CANDIDATES = 10;
const GEMINI_SEARCH_MODEL_URL =
  "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent";

type AiSearchMode = "typo_fix" | "recommendations";

interface AiSearchCandidate {
  title: string;
  year: number | null;
  mediaType: "movie" | "tv";
}

interface AiSearchMediaCard {
  id: string;
  tmdbId: number | null;
  imdbId?: string;
  type: "movie" | "series";
  mediaType: "movie" | "tv";
  title: string;
  overview: string;
  year: number | null;
  releaseDate: string;
  rating: number | null;
  posterUrl: string;
  backdropUrl: string;
  genres: string[];
  originalLanguage: string | null;
}

interface AiSearchResponsePayload {
  ok: boolean;
  mode?: AiSearchMode;
  correctedQuery?: string | null;
  results: AiSearchMediaCard[];
  fallback?: boolean;
  error?: string;
}

const TMDB_GENRE_ID_NAMES: Record<number, string> = {
  28: "Action",
  12: "Adventure",
  16: "Animation",
  35: "Comedy",
  80: "Crime",
  99: "Documentary",
  18: "Drama",
  10751: "Family",
  14: "Fantasy",
  36: "History",
  27: "Horror",
  10402: "Music",
  9648: "Mystery",
  10749: "Romance",
  878: "Science Fiction",
  10770: "TV Movie",
  53: "Thriller",
  10752: "War",
  37: "Western",
  10759: "Action & Adventure",
  10762: "Kids",
  10763: "News",
  10764: "Reality",
  10765: "Sci-Fi & Fantasy",
  10766: "Soap",
  10767: "Talk",
  10768: "War & Politics",
};

function mapTmdbGenreIds(raw: unknown): string[] {
  if (!Array.isArray(raw)) return [];
  const out: string[] = [];
  for (const id of raw) {
    const num = typeof id === "number" ? id : Number(id);
    const label = TMDB_GENRE_ID_NAMES[num];
    if (label && !out.includes(label)) out.push(label);
  }
  return out;
}

function normalizeTitleForCompare(raw: string): string {
  return raw
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, " ")
    .trim();
}

function aiSearchJsonResponse(
  payload: AiSearchResponsePayload,
  status: number,
  cacheMaxAgeSec: number
): Response {
  const headers: Record<string, string> = {
    "Content-Type": "application/json; charset=utf-8",
    "Access-Control-Allow-Origin": "*",
    "Cache-Control": cacheMaxAgeSec > 0 ? `public, max-age=${cacheMaxAgeSec}` : "no-store",
  };
  return new Response(JSON.stringify(payload), { status, headers });
}

function aiSearchFallbackResponse(): Response {
  return aiSearchJsonResponse(
    {
      ok: true,
      mode: "recommendations",
      correctedQuery: null,
      results: [],
      fallback: true,
    },
    200,
    0
  );
}

const AI_SEARCH_SYSTEM_INSTRUCTION = [
  "You are Andromeda's media search interpreter strictly for movies and TV shows.",
  "Interpret the user's query (English or French) into real, existing movie or TV show titles.",
  "Two modes:",
  '1) "typo_fix": when the query is a misspelled, phonetic, or slightly garbled title (e.g. "Intrestelar" -> "Interstellar"). Set "correctedQuery" to the exact intended title and list that exact title FIRST in "candidates", followed by close matching titles.',
  '2) "recommendations": when the query is natural language, plot description, vibe, genre, or similarity request (e.g. "sci-fi movies like Interstellar", "film d\'espace comme Dune", "movie where guy is stuck on Mars"). Set "correctedQuery" to null and return up to 10 highly relevant movies or TV shows.',
  "STRICT RULES:",
  '- Return ONLY a valid JSON object matching: { "mode": "typo_fix" | "recommendations", "correctedQuery": string | null, "candidates": [ { "title": "Exact Movie or Show Title", "year": 2014, "mediaType": "movie" | "tv" } ] }',
  "- Return at most 10 candidates.",
  "- NEVER invent TMDB IDs, IMDb IDs, or poster URLs.",
  "- NEVER return live sports games, matches, broadcasts, channels, or non-media answers.",
  "- Use the official release title (English or well-known localized title) and accurate 4-digit release year when known.",
].join("\n");

function parseGeminiAiSearchJson(rawText: string): {
  mode: AiSearchMode;
  correctedQuery: string | null;
  candidates: AiSearchCandidate[];
} | null {
  const cleaned = rawText
    .trim()
    .replace(/^```(?:json)?\s*/i, "")
    .replace(/\s*```$/i, "")
    .trim();
  if (!cleaned) return null;

  let parsed: Record<string, unknown>;
  try {
    parsed = JSON.parse(cleaned) as Record<string, unknown>;
  } catch {
    const start = cleaned.indexOf("{");
    const end = cleaned.lastIndexOf("}");
    if (start < 0 || end <= start) return null;
    try {
      parsed = JSON.parse(cleaned.slice(start, end + 1)) as Record<string, unknown>;
    } catch {
      return null;
    }
  }

  const mode: AiSearchMode = parsed.mode === "typo_fix" ? "typo_fix" : "recommendations";
  const correctedRaw = typeof parsed.correctedQuery === "string" ? parsed.correctedQuery.trim() : "";
  const correctedQuery = mode === "typo_fix" && correctedRaw.length > 0 ? correctedRaw.slice(0, 140) : null;

  const rawCandidates = Array.isArray(parsed.candidates) ? parsed.candidates : [];
  const candidates: AiSearchCandidate[] = [];
  const seen = new Set<string>();

  for (const entry of rawCandidates) {
    if (!entry || typeof entry !== "object") continue;
    const obj = entry as Record<string, unknown>;
    const title = typeof obj.title === "string" ? obj.title.trim() : "";
    if (!title) continue;

    const rawType = typeof obj.mediaType === "string" ? obj.mediaType.trim().toLowerCase() : "movie";
    const mediaType: "movie" | "tv" =
      rawType === "tv" || rawType === "series" || rawType === "show" ? "tv" : "movie";

    const yearNum = typeof obj.year === "number" ? obj.year : Number(obj.year);
    const year =
      Number.isInteger(yearNum) && yearNum >= 1888 && yearNum <= 2100 ? yearNum : null;

    const dedupKey = `${mediaType}:${normalizeTitleForCompare(title)}:${year ?? ""}`;
    if (seen.has(dedupKey)) continue;
    seen.add(dedupKey);

    candidates.push({ title: title.slice(0, 140), year, mediaType });
    if (candidates.length >= AI_SEARCH_MAX_CANDIDATES) break;
  }

  return { mode, correctedQuery, candidates };
}

function pickBestTmdbMatch(
  candidate: AiSearchCandidate,
  rows: Array<Record<string, unknown>>,
  isTv: boolean
): Record<string, unknown> | null {
  if (!rows.length) return null;
  const targetNorm = normalizeTitleForCompare(candidate.title);
  let bestRow: Record<string, unknown> | null = null;
  let bestScore = -Infinity;

  for (let i = 0; i < Math.min(rows.length, 8); i++) {
    const r = rows[i];
    const idNum = Number(r.id);
    if (!Number.isInteger(idNum) || idNum <= 0) continue;

    const title = String(r.title ?? r.name ?? "").trim();
    const origTitle = String(r.original_title ?? r.original_name ?? "").trim();
    const normTitle = normalizeTitleForCompare(title);
    const normOrig = normalizeTitleForCompare(origTitle);
    const rel = String(r.release_date ?? r.first_air_date ?? "");
    const relYear = /^\d{4}/.test(rel) ? Number.parseInt(rel.slice(0, 4), 10) : null;
    const popularity = typeof r.popularity === "number" ? r.popularity : 0;
    const voteCount = typeof r.vote_count === "number" ? r.vote_count : 0;

    let score = Math.max(0, 40 - i * 5);
    if (normTitle === targetNorm || normOrig === targetNorm) {
      score += 120;
    } else if (
      (normTitle && targetNorm && (normTitle.startsWith(targetNorm) || targetNorm.startsWith(normTitle))) ||
      (normOrig && targetNorm && (normOrig.startsWith(targetNorm) || targetNorm.startsWith(normOrig)))
    ) {
      score += 65;
    } else if (
      (normTitle && targetNorm && (normTitle.includes(targetNorm) || targetNorm.includes(normTitle))) ||
      (normOrig && targetNorm && (normOrig.includes(targetNorm) || targetNorm.includes(normOrig)))
    ) {
      score += 35;
    }

    if (candidate.year !== null && relYear !== null) {
      const diff = Math.abs(candidate.year - relYear);
      if (diff === 0) score += 75;
      else if (diff === 1) score += 35;
      else if (diff <= 3) score += 10;
      else score -= 30;
    }

    if (r.poster_path) score += 20;
    if (voteCount >= 100) score += 25;
    else if (voteCount >= 15) score += 10;
    score += Math.min(30, Math.log10(Math.max(1, popularity + 1)) * 12);

    // Slight preference for matching media type (already queried by endpoint, kept for clarity)
    if (isTv && r.name) score += 2;
    if (!isTv && r.title) score += 2;

    if (score > bestScore) {
      bestScore = score;
      bestRow = r;
    }
  }

  return bestRow;
}

async function fetchTmdbSearchRows(
  tmdbApiKey: string,
  endpoint: "/search/movie" | "/search/tv",
  query: string,
  tmdbLang: string,
  year: number | null
): Promise<Array<Record<string, unknown>>> {
  const target = new URL(`https://api.themoviedb.org/3${endpoint}`);
  target.searchParams.set("query", query);
  target.searchParams.set("language", tmdbLang);
  target.searchParams.set("include_adult", "false");
  target.searchParams.set("page", "1");
  if (year !== null) {
    target.searchParams.set(endpoint === "/search/tv" ? "first_air_date_year" : "year", String(year));
  }

  const headers: Record<string, string> = { Accept: "application/json" };
  if (tmdbApiKey.length > 40 && tmdbApiKey.includes(".")) {
    headers["Authorization"] = `Bearer ${tmdbApiKey}`;
  } else {
    target.searchParams.set("api_key", tmdbApiKey);
  }

  const resp = await fetchWithTimeout(target.toString(), { method: "GET", headers }, 6000);
  if (!resp.ok) return [];
  const data = (await resp.json()) as { results?: Array<Record<string, unknown>> };
  return Array.isArray(data.results) ? data.results : [];
}

async function resolveAiCandidateToTmdbCard(
  candidate: AiSearchCandidate,
  tmdbApiKey: string,
  tmdbLang: string
): Promise<AiSearchMediaCard | null> {
  const isTv = candidate.mediaType === "tv";
  const endpoint: "/search/movie" | "/search/tv" = isTv ? "/search/tv" : "/search/movie";

  try {
    if (tmdbApiKey) {
      let rows = await fetchTmdbSearchRows(tmdbApiKey, endpoint, candidate.title, tmdbLang, candidate.year);
      if (rows.length === 0 && candidate.year !== null) {
        rows = await fetchTmdbSearchRows(tmdbApiKey, endpoint, candidate.title, tmdbLang, null);
      }
      const best = pickBestTmdbMatch(candidate, rows, isTv);
      if (!best) return null;

      const tmdbId = Number(best.id);
      if (!Number.isInteger(tmdbId) || tmdbId <= 0) return null;
      const rel = String(best.release_date ?? best.first_air_date ?? "");
      const parsedYear = /^\d{4}/.test(rel) ? Number.parseInt(rel.slice(0, 4), 10) : candidate.year;
      const voteAvg = typeof best.vote_average === "number" && best.vote_average > 0
        ? Number(best.vote_average.toFixed(1))
        : null;

      return {
        id: `tmdb:${tmdbId}`,
        tmdbId,
        type: isTv ? "series" : "movie",
        mediaType: isTv ? "tv" : "movie",
        title: String(best.title ?? best.name ?? candidate.title),
        overview: String(best.overview ?? ""),
        year: parsedYear,
        releaseDate: rel,
        rating: voteAvg,
        posterUrl: best.poster_path ? `https://image.tmdb.org/t/p/w500${best.poster_path}` : "",
        backdropUrl: best.backdrop_path ? `https://image.tmdb.org/t/p/w1280${best.backdrop_path}` : "",
        genres: mapTmdbGenreIds(best.genre_ids),
        originalLanguage: typeof best.original_language === "string" ? best.original_language : null,
      };
    }

    // Fallback when Worker has no TMDB API key configured: resolve via public ElfHosted TMDB catalog
    const stremioType = isTv ? "series" : "movie";
    const elfPrefix = tmdbLang.toLowerCase().startsWith("fr") ? "/%7B%22language%22%3A%22fr-FR%22%7D" : "";
    const stremioUrl = `https://tmdb.elfhosted.com${elfPrefix}/catalog/${stremioType}/tmdb.search/search=${encodeURIComponent(candidate.title)}.json`;
    const r = await fetchWithTimeout(stremioUrl, { method: "GET", headers: { Accept: "application/json" } }, 6000);
    if (!r.ok) return null;
    const data = (await r.json()) as { metas?: Array<Record<string, unknown>> };
    const first = Array.isArray(data.metas) ? data.metas[0] : null;
    if (!first) return null;

    const rawId = String(first.id ?? "");
    const imdbId =
      typeof first.imdb_id === "string" && first.imdb_id.startsWith("tt")
        ? first.imdb_id
        : rawId.startsWith("tt")
          ? rawId
          : undefined;
    const tmdbMatch = /^tmdb:(\d+)$/i.exec(rawId);
    const tmdbId = tmdbMatch ? Number.parseInt(tmdbMatch[1], 10) : null;
    const yearStr = String(first.releaseInfo ?? first.year ?? "").slice(0, 4);
    const parsedYear = /^\d{4}$/.test(yearStr) ? Number.parseInt(yearStr, 10) : candidate.year;
    const parsedRating = first.imdbRating ? Number(first.imdbRating) : NaN;

    return {
      id: imdbId ?? rawId,
      tmdbId,
      imdbId,
      type: stremioType,
      mediaType: isTv ? "tv" : "movie",
      title: String(first.name ?? candidate.title),
      overview: String(first.description ?? ""),
      year: parsedYear,
      releaseDate: String(first.released ?? "").slice(0, 10),
      rating: Number.isFinite(parsedRating) && parsedRating > 0 ? Number(parsedRating.toFixed(1)) : null,
      posterUrl: typeof first.poster === "string" && !first.poster.endsWith("null") ? first.poster : "",
      backdropUrl: typeof first.background === "string" && !first.background.endsWith("null") ? first.background : "",
      genres: Array.isArray(first.genres)
        ? first.genres.filter((g): g is string => typeof g === "string")
        : [],
      originalLanguage: null,
    };
  } catch {
    return null;
  }
}

async function handleAiSearch(
  rawQuery: string,
  rawLang: string,
  origin: string,
  env: Env,
  ctx?: ExecutionContext
): Promise<Response> {
  const trimmedRaw = rawQuery.trim();
  const normalizedQuery = trimmedRaw.toLowerCase().replace(/\s+/g, " ");
  if (!normalizedQuery || normalizedQuery.length > AI_SEARCH_MAX_QUERY_LEN) {
    return aiSearchJsonResponse(
      {
        ok: false,
        error:
          !normalizedQuery
            ? "Query parameter 'q' is required."
            : `Query must be ${AI_SEARCH_MAX_QUERY_LEN} characters or fewer.`,
        results: [],
      },
      400,
      0
    );
  }

  const lang: "en" | "fr" = rawLang.trim().toLowerCase().startsWith("fr") ? "fr" : "en";
  const edgeCache =
    typeof caches !== "undefined" ? (caches as unknown as { default?: Cache }).default : undefined;
  const cacheKey = new Request(
    `${origin}/search/ai?q=${encodeURIComponent(normalizedQuery)}&lang=${lang}`,
    { method: "GET" }
  );

  if (edgeCache) {
    const cached = await edgeCache.match(cacheKey);
    if (cached) {
      return cached;
    }
  }

  // Treat GEMINI_API_KEY as an opaque string (modern Google AI Studio Auth keys use the AQ. prefix)
  const geminiApiKey = (env.GEMINI_API_KEY ?? "").trim();
  if (!geminiApiKey) {
    return aiSearchFallbackResponse();
  }

  try {
    const geminiResp = await fetchWithTimeout(
      GEMINI_SEARCH_MODEL_URL,
      {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "x-goog-api-key": geminiApiKey,
        },
        body: JSON.stringify({
          systemInstruction: {
            parts: [{ text: AI_SEARCH_SYSTEM_INSTRUCTION }],
          },
          contents: [
            {
              role: "user",
              parts: [{ text: `User language: ${lang}\nSearch query: ${trimmedRaw}` }],
            },
          ],
          generationConfig: {
            responseMimeType: "application/json",
            temperature: 0.2,
          },
        }),
      },
      9000
    );

    if (!geminiResp.ok) {
      return aiSearchFallbackResponse();
    }

    const geminiJson = (await geminiResp.json()) as {
      candidates?: Array<{
        content?: {
          parts?: Array<{ text?: string }>;
        };
      }>;
    };

    const rawText = (geminiJson.candidates?.[0]?.content?.parts ?? [])
      .map((p) => (typeof p.text === "string" ? p.text : ""))
      .join("")
      .trim();

    const interpreted = parseGeminiAiSearchJson(rawText);
    if (!interpreted || interpreted.candidates.length === 0) {
      return aiSearchFallbackResponse();
    }

    const tmdbVault = await getVaultTmdbKey(env);
    const tmdbLang = lang === "fr" ? "fr-FR" : "en-US";
    const resolvedList = await Promise.all(
      interpreted.candidates.map((candidate) =>
        resolveAiCandidateToTmdbCard(candidate, tmdbVault.apiKey, tmdbLang)
      )
    );

    const deduped: AiSearchMediaCard[] = [];
    const seenIds = new Set<string>();
    for (const card of resolvedList) {
      if (!card) continue;
      const dedupKey = `${card.mediaType}:${card.tmdbId ?? card.id}`;
      if (seenIds.has(dedupKey)) continue;
      seenIds.add(dedupKey);
      deduped.push(card);
    }

    const payload: AiSearchResponsePayload = {
      ok: true,
      mode: interpreted.mode,
      correctedQuery: interpreted.correctedQuery,
      results: deduped,
      fallback: false,
    };

    const response = aiSearchJsonResponse(
      payload,
      200,
      deduped.length > 0 ? AI_SEARCH_CACHE_TTL_SEC : 0
    );
    if (edgeCache && deduped.length > 0) {
      ctx?.waitUntil(edgeCache.put(cacheKey, response.clone()));
    }
    return response;
  } catch {
    return aiSearchFallbackResponse();
  }
}

async function fetchWithTimeout(
  url: string,
  init: RequestInit,
  timeoutMs: number
): Promise<Response> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(new Error(`Request timed out after ${timeoutMs}ms`)), timeoutMs);
  try {
    return await fetch(url, { ...init, signal: controller.signal });
  } finally {
    clearTimeout(timer);
  }
}

async function dispatchAdminPhoneAlert(
  env: Env,
  title: string,
  message: string,
  reviewUrl?: string,
  tag = "andromeda-code-request"
): Promise<{ delivered: boolean; channel: string; sentCount?: number; error?: string }> {
  // 1. Native iPhone/Android Web Push (direct Apple APNs / Google FCM — 100% free, unlimited, zero 3rd-party relays!)
  const subs = await listPushSubscriptions(env);
  if (subs.length > 0) {
    const vapid = await getOrCreateVapidKeys(env);
    const subject = "mailto:admin@andromeda-cinema.workers.dev";
    const payload = {
      title,
      body: reviewUrl ? `${message}\nTap to accept or decline.` : message,
      url: reviewUrl || "/admin/phone",
      tag,
    };

    const results = await Promise.all(
      subs.map(async (sub) => {
        const res = await sendWebPushNotification(sub, payload, vapid.jwk, subject, 5000);
        if (res.gone) {
          // Prune expired / uninstalled phone subscriptions automatically
          await env.DB.prepare("DELETE FROM push_subscriptions WHERE id = ?")
            .bind(sub.id)
            .run()
            .catch(() => {});
        } else if (res.ok) {
          await env.DB.prepare("UPDATE push_subscriptions SET last_used_at = ? WHERE id = ?")
            .bind(Date.now(), sub.id)
            .run()
            .catch(() => {});
        }
        return res;
      })
    );

    const deliveredCount = results.filter((r) => r.ok).length;
    if (deliveredCount > 0) {
      return { delivered: true, channel: "webpush", sentCount: deliveredCount };
    }
    const firstErr = results.find((r) => r.error)?.error ?? "Could not reach phone push service.";
    return { delivered: false, channel: "webpush", sentCount: 0, error: firstErr };
  }

  // 2. Optional carrier SMS via Twilio if secrets are configured
  if (hasTwilioConfig(env)) {
    try {
      const sid = env.TWILIO_ACCOUNT_SID!.trim();
      const token = env.TWILIO_AUTH_TOKEN!.trim();
      const from = env.TWILIO_FROM_NUMBER!.trim();
      const to = env.ADMIN_PHONE_NUMBER!.trim();
      const bodyText = reviewUrl ? `${title}: ${message}\nApprove: ${reviewUrl}` : `${title}: ${message}`;
      const form = new URLSearchParams({ From: from, To: to, Body: bodyText });
      const resp = await fetchWithTimeout(
        `https://api.twilio.com/2010-04-01/Accounts/${encodeURIComponent(sid)}/Messages.json`,
        {
          method: "POST",
          headers: {
            Authorization: `Basic ${btoa(`${sid}:${token}`)}`,
            "Content-Type": "application/x-www-form-urlencoded",
          },
          body: form.toString(),
        },
        5000
      );
      await resp.text().catch(() => "");
      if (resp.ok) {
        return { delivered: true, channel: "sms", sentCount: 1 };
      }
      return { delivered: false, channel: "sms", error: `Twilio returned HTTP ${resp.status}` };
    } catch (e) {
      return { delivered: false, channel: "sms", error: e instanceof Error ? e.message : "SMS failed" };
    }
  }

  return { delivered: false, channel: "inbox_only" };
}

function extractSimklSummary(profileStateJson: string): { connected: boolean; username: string } {
  try {
    const parsed = JSON.parse(profileStateJson || "{}") as {
      simkl?: { connected?: boolean; username?: string };
    };
    return {
      connected: Boolean(parsed?.simkl?.connected),
      username: typeof parsed?.simkl?.username === "string" ? parsed.simkl.username : "",
    };
  } catch {
    return { connected: false, username: "" };
  }
}

async function createUniqueInviteCode(
  env: Env,
  userId: string,
  codeType: "initial" | "relogin",
  now: number
): Promise<{ id: string; codeDisplay: string }> {
  await env.DB.prepare(
    "UPDATE invite_codes SET revoked_at = ? WHERE user_id = ? AND used_at IS NULL AND revoked_at IS NULL"
  )
    .bind(now, userId)
    .run();

  let inserted: { id: string; codeDisplay: string } | null = null;
  for (let attempt = 0; attempt < 5; attempt++) {
    const codeDisplay = generateOneTimeInviteCode();
    const codeHash = await sha256Hex(normalizeInviteCode(codeDisplay));
    const codeId = randomId("code", 8);
    try {
      await env.DB.prepare(
        "INSERT INTO invite_codes (id, user_id, code_hash, code_display, code_type, created_at, used_at, revoked_at) VALUES (?, ?, ?, ?, ?, ?, NULL, NULL)"
      )
        .bind(codeId, userId, codeHash, codeDisplay, codeType, now)
        .run();
      inserted = { id: codeId, codeDisplay };
      break;
    } catch (err) {
      const msg = err instanceof Error ? err.message : String(err);
      if (msg.includes("7500") || /daily row write limit/i.test(msg)) {
        throw new Error(
          "Cloudflare's free daily database write limit was reached. It resets automatically at midnight UTC (7:00 PM EST)."
        );
      }
      if (!/UNIQUE constraint failed/i.test(msg)) {
        throw err;
      }
      // Retry only on rare code_hash UNIQUE collision
    }
  }

  if (!inserted) {
    throw new Error("Could not generate unique invite code");
  }

  try {
    await env.DB.prepare(
      "UPDATE users SET last_code_generated_at = ?, updated_at = ? WHERE id = ?"
    )
      .bind(now, now, userId)
      .run();
  } catch (err) {
    console.warn(JSON.stringify({ event: "user_last_code_ts_skipped", error: String(err) }));
  }

  return inserted;
}

async function buildManagedUserDto(env: Env, user: UserRow) {
  const latestCode = await env.DB.prepare(
    "SELECT id, user_id, code_hash, code_display, code_type, created_at, used_at, revoked_at FROM invite_codes WHERE user_id = ? ORDER BY created_at DESC LIMIT 1"
  )
    .bind(user.id)
    .first<InviteCodeRow>();

  const simkl = extractSimklSummary(user.profile_state_json);
  const isUnusedActive =
    latestCode !== null && latestCode.used_at === null && latestCode.revoked_at === null && user.status === "active";

  return {
    id: user.id,
    username: user.username,
    avatarId: sanitizeAvatarId(user.avatar_id),
    avatarColorHex: user.avatar_color,
    avatarImageUrl: user.avatar_image_url,
    status: user.status,
    role: user.role,
    usernameChangedAt: user.username_changed_at ?? null,
    canHostWatchParty: user.role === "admin" ? true : Boolean(user.can_host_watch_party),
    createdAt: user.created_at,
    lastCodeGeneratedAt: user.last_code_generated_at ?? latestCode?.created_at ?? null,
    lastRedeemedAt: user.last_redeemed_at,
    lastSyncedAt: user.last_synced_at,
    hasSimklConnected: simkl.connected,
    simklUsername: simkl.username,
    activeCode: isUnusedActive ? latestCode!.code_display : null,
    latestCodeMasked: latestCode ? maskUsedInviteCode(latestCode.code_display) : null,
    latestCodeUsed: latestCode !== null && latestCode.used_at !== null,
    latestCodeUsedAt: latestCode?.used_at ?? null,
    latestCodeRevoked: latestCode !== null && latestCode.revoked_at !== null && latestCode.used_at === null,
  };
}

function buildCodeRequestDto(row: CodeRequestRow) {
  return {
    id: row.id,
    requesterName: row.requester_name,
    requestType: row.request_type,
    note: row.note,
    deviceName: row.device_name,
    status: row.status,
    createdAt: row.created_at,
    resolvedAt: row.resolved_at,
  };
}

/**
 * Approves a pending code request: finds existing viewer by name (or creates a new one),
 * generates a strict one-time code, updates last_code_generated_at, and marks the request approved.
 */
async function approveCodeRequestInternal(
  env: Env,
  reqRow: CodeRequestRow,
  overrideUsername?: string
): Promise<{ code: string; user: ReturnType<typeof buildManagedUserDto> extends Promise<infer T> ? T : never; isExistingUser: boolean }> {
  const now = Date.now();
  const targetName = (overrideUsername ?? reqRow.requester_name).trim().slice(0, 32) || "Viewer";

  const existing = await env.DB.prepare(
    "SELECT * FROM users WHERE username = ? COLLATE NOCASE AND role = 'viewer'"
  )
    .bind(targetName)
    .first<UserRow>();

  let userId: string;
  let isExistingUser: boolean;
  if (existing) {
    userId = existing.id;
    isExistingUser = true;
    if (existing.status !== "active") {
      await env.DB.prepare("UPDATE users SET status = 'active', updated_at = ? WHERE id = ?")
        .bind(now, userId)
        .run();
    }
  } else {
    userId = randomId("usr", 8);
    isExistingUser = false;
    const color = AVATAR_PALETTE[Math.abs(targetName.charCodeAt(0) || 0) % AVATAR_PALETTE.length];
    await env.DB.prepare(
      "INSERT INTO users (id, username, avatar_color, avatar_image_url, role, status, profile_state_json, encrypted_secrets_json, last_code_generated_at, last_redeemed_at, last_synced_at, created_at, updated_at) VALUES (?, ?, ?, NULL, 'viewer', 'active', '{}', '', ?, NULL, NULL, ?, ?)"
    )
      .bind(userId, targetName, color, now, now, now)
      .run();
  }

  const { codeDisplay } = await createUniqueInviteCode(
    env,
    userId,
    isExistingUser ? "relogin" : "initial",
    now
  );

  await env.DB.prepare(
    "UPDATE code_requests SET status = 'approved', resolved_user_id = ?, generated_code_masked = ?, action_token_hash = NULL, resolved_at = ? WHERE id = ?"
  )
    .bind(userId, maskUsedInviteCode(codeDisplay), now, reqRow.id)
    .run();

  const updatedUser = await env.DB.prepare("SELECT * FROM users WHERE id = ?")
    .bind(userId)
    .first<UserRow>();

  if (!updatedUser) {
    throw new Error("Approved user record not found");
  }
  return {
    code: codeDisplay,
    user: await buildManagedUserDto(env, updatedUser),
    isExistingUser,
  };
}

function renderMobileReviewPage(opts: {
  title: string;
  bodyHtml: string;
}): string {
  return `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<meta name="theme-color" content="#06070b">
<meta name="apple-mobile-web-app-capable" content="yes">
<meta name="apple-mobile-web-app-status-bar-style" content="black-translucent">
<link rel="manifest" href="/admin/manifest.json">
<link rel="apple-touch-icon" href="/admin/icon-192.png">
<title>${escapeHtml(opts.title)} · Andromeda Admin</title>
<style>
  * { box-sizing: border-box; }
  body {
    margin: 0; min-height: 100vh; display: flex; align-items: center; justify-content: center;
    background: radial-gradient(circle at top, #14192b 0%, #06070b 65%);
    color: #f5f6fa; font-family: -apple-system, BlinkMacSystemFont, "SF Pro Display", sans-serif;
    padding: 20px;
  }
  .card {
    width: 100%; max-width: 440px;
    background: rgba(18, 21, 32, 0.88); backdrop-filter: blur(22px);
    border: 1px solid rgba(255,255,255,0.14); border-radius: 24px;
    padding: 26px; box-shadow: 0 24px 64px rgba(0,0,0,0.65);
  }
  .eyebrow { font-size: 11px; letter-spacing: 1.4px; text-transform: uppercase; color: #f59e0b; font-weight: 700; margin-bottom: 6px; }
  h1 { margin: 0 0 8px; font-size: 22px; font-weight: 700; }
  p { margin: 0 0 14px; color: #a8b0c4; font-size: 14.5px; line-height: 1.45; }
  .meta { background: rgba(255,255,255,0.05); border: 1px solid rgba(255,255,255,0.08); border-radius: 14px; padding: 14px; margin: 16px 0; }
  .row { display: flex; justify-content: space-between; gap: 12px; padding: 5px 0; font-size: 13.5px; }
  .lbl { color: #8c95aa; }
  .val { color: #fff; font-weight: 600; text-align: right; }
  .code-box {
    background: #080a10; border: 1px solid rgba(48, 209, 88, 0.45); border-radius: 16px;
    padding: 18px; text-align: center; margin: 16px 0;
  }
  .code {
    font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
    font-size: 24px; font-weight: 800; letter-spacing: 2px; color: #fff;
  }
  .actions { display: flex; flex-direction: column; gap: 10px; margin-top: 18px; }
  button, a.btn {
    width: 100%; border: 0; border-radius: 14px; padding: 14px 18px;
    font-size: 15px; font-weight: 700; cursor: pointer; text-align: center; text-decoration: none;
    display: inline-block;
  }
  .btn-approve { background: #30d158; color: #06120a; }
  .btn-primary { background: #f5f7fc; color: #06070b; }
  .btn-sms { background: #f59e0b; color: #1a1000; }
  .btn-decline { background: rgba(255,107,107,0.16); color: #ff7b7b; border: 1px solid rgba(255,107,107,0.3); }
  .small { font-size: 12px; color: #8c95aa; text-align: center; margin-top: 12px; }
</style>
</head>
<body>
  <div class="card">
    <div class="eyebrow">Andromeda Admin</div>
    ${opts.bodyHtml}
  </div>
</body>
</html>`;
}

const WORKER_DAILY_LIMIT = 100_000;
const USAGE_FLUSH_BATCH_SIZE = 20;
const USAGE_FLUSH_INTERVAL_MS = 15_000;
const pendingWorkerUsage = new Map<string, number>();
let lastWorkerUsageFlushMs = 0;
let workerUsageTableEnsured = false;

export function resetWorkerUsageStateForTests(): void {
  pendingWorkerUsage.clear();
  lastWorkerUsageFlushMs = 0;
  workerUsageTableEnsured = false;
}

function utcDayKey(nowMs = Date.now()): string {
  return new Date(nowMs).toISOString().slice(0, 10);
}

async function ensureWorkerUsageTable(env: Env): Promise<void> {
  if (workerUsageTableEnsured) return;
  try {
    await env.DB.prepare(
      `CREATE TABLE IF NOT EXISTS worker_daily_usage (
        day_utc TEXT PRIMARY KEY,
        request_count INTEGER NOT NULL DEFAULT 0,
        updated_at INTEGER NOT NULL
      )`
    ).run();
  } catch {
    // Already exists
  }
  workerUsageTableEnsured = true;
}

type WorkerUsageStatus = "ok" | "warning_70" | "critical_90" | "limit_reached";

function computeWorkerUsagePayload(day: string, requestsToday: number): {
  ok: true;
  date: string;
  requestsToday: number;
  dailyLimit: number;
  percentUsed: number;
  status: WorkerUsageStatus;
} {
  const safeCount = Math.max(0, Math.floor(Number.isFinite(requestsToday) ? requestsToday : 0));
  const percentUsed = Math.round((safeCount / WORKER_DAILY_LIMIT) * 1000) / 10;
  const status: WorkerUsageStatus =
    safeCount >= WORKER_DAILY_LIMIT
      ? "limit_reached"
      : percentUsed >= 90
        ? "critical_90"
        : percentUsed >= 70
          ? "warning_70"
          : "ok";
  return {
    ok: true,
    date: day,
    requestsToday: safeCount,
    dailyLimit: WORKER_DAILY_LIMIT,
    percentUsed,
    status,
  };
}

async function checkAndSendWorkerUsageThresholdAlert(
  env: Env,
  day: string,
  requestsToday: number
): Promise<void> {
  if (requestsToday < 70_000) return;
  const thresholds: Array<{ threshold: 90 | 70; minCount: number; title: string; body: string }> = [
    {
      threshold: 90,
      minCount: 90_000,
      title: "Andromeda Worker Usage at 90%+",
      body: `${requestsToday.toLocaleString()} / 100,000 requests today (${day} UTC). Exceeding 100,000/day triggers direct fallback unless upgraded to the $5/month Workers Paid plan.`,
    },
    {
      threshold: 70,
      minCount: 70_000,
      title: "Andromeda Worker Usage at 70%+",
      body: `${requestsToday.toLocaleString()} / 100,000 requests today (${day} UTC). Exceeding 100,000/day triggers direct fallback unless upgraded to the $5/month Workers Paid plan.`,
    },
  ];
  for (const t of thresholds) {
    if (requestsToday < t.minCount) continue;
    const settingKey = `worker_usage_alert_${day}_${t.threshold}`;
    try {
      const existing = await getAppSetting(env, settingKey);
      if (existing) break;
      await setAppSetting(env, settingKey, String(requestsToday), Date.now());
      await dispatchAdminPhoneAlert(env, t.title, t.body, "/admin/phone", `andromeda-worker-usage-${t.threshold}`);
    } catch {
      // Never fail requests due to usage alert side-effect
    }
    break;
  }
}

async function flushWorkerUsage(env: Env, targetDay?: string): Promise<void> {
  const days = targetDay ? [targetDay] : [...pendingWorkerUsage.keys()];
  if (days.length === 0) return;
  lastWorkerUsageFlushMs = Date.now();
  await ensureWorkerUsageTable(env);
  for (const day of days) {
    const delta = pendingWorkerUsage.get(day) ?? 0;
    if (delta <= 0) continue;
    pendingWorkerUsage.delete(day);
    try {
      await env.DB.prepare(
        `INSERT INTO worker_daily_usage (day_utc, request_count, updated_at)
         VALUES (?, ?, ?)
         ON CONFLICT(day_utc) DO UPDATE SET
           request_count = worker_daily_usage.request_count + excluded.request_count,
           updated_at = excluded.updated_at`
      )
        .bind(day, delta, Date.now())
        .run();
      const row = await env.DB.prepare(
        "SELECT request_count FROM worker_daily_usage WHERE day_utc = ?"
      )
        .bind(day)
        .first<{ request_count: number }>();
      const total = Number(row?.request_count ?? 0);
      if (total >= 70_000) {
        await checkAndSendWorkerUsageThresholdAlert(env, day, total);
      }
    } catch {
      pendingWorkerUsage.set(day, (pendingWorkerUsage.get(day) ?? 0) + delta);
    }
  }
}

function recordWorkerUsage(env: Env, ctx?: ExecutionContext): void {
  const now = Date.now();
  const day = utcDayKey(now);
  const nextCount = (pendingWorkerUsage.get(day) ?? 0) + 1;
  pendingWorkerUsage.set(day, nextCount);
  if (nextCount >= USAGE_FLUSH_BATCH_SIZE || now - lastWorkerUsageFlushMs >= USAGE_FLUSH_INTERVAL_MS) {
    const p = flushWorkerUsage(env, day).catch(() => {});
    if (ctx) {
      ctx.waitUntil(p);
    }
  }
}

const RELAY_ADDON_ORIGINS: Record<"torrentio" | "comet", string> = {
  torrentio: "https://torrentio.strem.fun",
  comet: "https://comet.elfhosted.com",
};

const ADDON_RELAY_CACHE_TTL_MS = 5 * 60 * 1000;
// Keep cached payloads under 8 MiB per isolate, even with large results.
const ADDON_RELAY_CACHE_MAX_ENTRIES = 16;
const ADDON_RELAY_CACHE_MAX_BODY_BYTES = 512 * 1024;
const ADDON_RATE_LIMIT_BANNER_RE = /\brate[\s_-]*limit(?:ed|ing|s)?\b|too many requests/i;
const addonRelayCache = new Map<string, { expiresAt: number; body: string }>();
const addonUpstreamCooldownUntil = new Map<"torrentio" | "comet", number>();

function isCacheableAddonStreamJson(bodyText: string): boolean {
  if (!bodyText || bodyText.length > ADDON_RELAY_CACHE_MAX_BODY_BYTES ||
      new TextEncoder().encode(bodyText).byteLength > ADDON_RELAY_CACHE_MAX_BODY_BYTES) return false;
  try {
    const parsed = JSON.parse(bodyText) as { streams?: unknown };
    if (!Array.isArray(parsed?.streams) || parsed.streams.length === 0) return false;
    let hasStream = false;
    for (const row of parsed.streams) {
      if (!row || typeof row !== "object") continue;
      const obj = row as Record<string, unknown>;
      const msg = `${typeof obj.name === "string" ? obj.name : ""} ${typeof obj.title === "string" ? obj.title : ""} ${typeof obj.description === "string" ? obj.description : ""}`;
      if (ADDON_RATE_LIMIT_BANNER_RE.test(msg)) return false;
      if ((typeof obj.url === "string" && obj.url.trim()) ||
          (typeof obj.infoHash === "string" && obj.infoHash.trim())) hasStream = true;
    }
    return hasStream;
  } catch {
    return false;
  }
}

function parseRetryAfterMs(headerVal: string | null): number {
  const secs = headerVal ? Number(headerVal.trim()) : NaN;
  if (Number.isFinite(secs) && secs > 0) {
    return Math.min(60_000, Math.max(15_000, Math.round(secs * 1000)));
  }
  return 30_000;
}

function isCloudflareBlockHtml(contentType: string, bodyText: string): boolean {
  const ct = contentType.toLowerCase();
  const sample = bodyText.slice(0, 4096).trim().toLowerCase();
  if (ct.includes("text/html") || sample.startsWith("<!doctype html") || sample.startsWith("<html") || sample.startsWith("<")) {
    return true;
  }
  return (
    sample.includes("just a moment") ||
    sample.includes("cf-browser-verification") ||
    sample.includes("challenge-platform") ||
    sample.includes("attention required") ||
    sample.includes("access denied")
  );
}

const SIMKL_LIBRARY_CACHE_TTL_MS = 2 * 60 * 1000;
const simklLibraryCache = new Map<
  string,
  { expiresAt: number; data: Omit<WebSimklLibraryResult, "refreshedSecrets"> }
>();

export async function handleRequest(
  request: Request,
  env: Env,
  ctx?: ExecutionContext
): Promise<Response> {
  if (request.method === "OPTIONS") {
    return new Response(null, { status: 204, headers: CORS_HEADERS });
  }

  recordWorkerUsage(env, ctx);

  const url = new URL(request.url);
  const path = url.pathname.replace(/\/+$/, "") || "/";
  const method = request.method.toUpperCase();

  try {
    // ── Public Web App / PWA removed — redirect visitors straight to the native Download Website ──
    if (method === "GET" && (path === "/" || path === "/index.html" || path === "/download" || path === "/download/")) {
      return Response.redirect("https://frvnch.github.io/andromeda/", 302);
    }
    if (method === "GET" && (path === "/manifest.webmanifest" || path === "/manifest.json")) {
      return new Response("Not Found", {
        status: 404,
        headers: { "Cache-Control": "no-store" },
      });
    }
    if (method === "GET" && path === "/sw.js") {
      // Self-unregistering cleanup worker so any previously installed browser PWA clears caches cleanly
      const unregisterSw = [
        "self.addEventListener('install', () => self.skipWaiting());",
        "self.addEventListener('activate', (event) => {",
        "  event.waitUntil((async () => {",
        "    const keys = await caches.keys();",
        "    await Promise.all(keys.map((k) => caches.delete(k)));",
        "    await self.registration.unregister();",
        "  })());",
        "});",
      ].join("\n");
      return new Response(unregisterSw, {
        status: 200,
        headers: {
          "Content-Type": "application/javascript; charset=utf-8",
          "Service-Worker-Allowed": "/",
          "Cache-Control": "no-store, no-cache, must-revalidate",
        },
      });
    }

    // ── Cloud Release Manifest (latest.json) for macOS, Windows & Android TV In-App Updates ──
    if (method === "GET" && (path === "/releases/latest.json" || path === "/v1/releases/latest.json")) {
      let manifest = DEFAULT_RELEASE_MANIFEST;
      try {
        const stored = await env.DB.prepare(
          "SELECT value, updated_at FROM app_settings WHERE key = ?"
        )
          .bind("release_latest_manifest")
          .first<{ value: string; updated_at: number }>();
        if (stored?.value) {
          manifest = validateAndNormalizeReleaseManifest(JSON.parse(stored.value));
        }
      } catch (err) {
        console.warn(JSON.stringify({ event: "release_manifest_fallback", error: String(err) }));
      }

      // Auto-sync live signed releases from GitHub Releases & GitHub Pages with cache-busting
      if (url.hostname !== "andromeda-cloud.test") {
        const bust = Date.now();
        const upstreamUrls = [
          `https://github.com/Frvnch/andromeda/releases/latest/download/latest.json?t=${bust}`,
          `https://frvnch.github.io/andromeda/latest.json?t=${bust}`,
        ];
        for (const upstream of upstreamUrls) {
          try {
            const upstreamResp = await fetch(upstream, {
              headers: {
                Accept: "application/json",
                "Cache-Control": "no-store, no-cache",
              },
              cache: "no-store",
              signal: AbortSignal.timeout(3000),
            });
            if (upstreamResp.ok) {
              const live = validateAndNormalizeReleaseManifest(await upstreamResp.json());
              const localHasUrl = manifestHasAnyDownloadUrl(manifest);
              const liveHasUrl = manifestHasAnyDownloadUrl(live);
              if (
                live.versionCode > manifest.versionCode ||
                (live.versionCode === manifest.versionCode && liveHasUrl && !localHasUrl)
              ) {
                manifest = live;
              }
              if (liveHasUrl) break;
            }
          } catch (err) {
            console.warn(JSON.stringify({ event: "release_manifest_upstream_sync_skipped", upstream, error: String(err) }));
          }
        }
      }

      return new Response(JSON.stringify(manifest, null, 2), {
        status: 200,
        headers: {
          "Content-Type": "application/json; charset=utf-8",
          ...CORS_HEADERS,
          "Cache-Control": "no-store, no-cache, must-revalidate",
          Pragma: "no-cache",
        },
      });
    }

    if (method === "PUT" && path === "/v1/admin/releases/latest") {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;
      const body = await readJsonBody<unknown>(request);
      if (!body) {
        return errorResponse("Invalid JSON payload.", 400);
      }
      try {
        const normalized = validateAndNormalizeReleaseManifest(body);
        const now = Date.now();
        await env.DB.prepare(
          "INSERT INTO app_settings (key, value, updated_at) VALUES (?, ?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value, updated_at = excluded.updated_at"
        )
          .bind("release_latest_manifest", JSON.stringify(normalized), now)
          .run();
        return jsonResponse({ ok: true, manifest: normalized, updatedAt: now });
      } catch (err) {
        return errorResponse(err instanceof Error ? err.message : "Invalid release manifest.", 400);
      }
    }

    // ── Public health check ──────────────────────────────────────────────────
    if (method === "GET" && path === "/v1/health") {
      return jsonResponse({
        ok: true,
        service: "andromeda-cloud",
        version: "2.1.0",
        timestamp: Date.now(),
      });
    }

    // ── Signed Zero-Buffer HTTP Range / HLS Stream Proxy ─────────────────────
    if ((method === "GET" || method === "HEAD") && path === "/v1/stream/proxy") {
      return handleProxiedStreamRequest(request, url.origin, env.VAULT_ENCRYPTION_KEY);
    }

    // ── TorBox API IP-Hiding Relay (Allowlisted to api.torbox.app only) ──────
    if ((method === "GET" || method === "POST" || method === "HEAD") && path.startsWith("/proxy/torbox/api/")) {
      const auth = await requireSession(request, env);
      if ("response" in auth) return auth.response;

      // Check raw pathname before URL normalization so `%2e%2e` or `..` traversal is rejected cleanly
      const rawPathMatch = /^https?:\/\/[^/]+([^?#]*)/i.exec(request.url);
      const rawSubPath = rawPathMatch?.[1]?.startsWith("/proxy/torbox/api/")
        ? rawPathMatch[1].slice("/proxy/torbox/api/".length)
        : path.slice("/proxy/torbox/api/".length);
      let decodedSubPath = rawSubPath;
      try {
        decodedSubPath = decodeURIComponent(rawSubPath);
      } catch {
        return errorResponse("Invalid TorBox API relay path.", 400, "invalid_relay_path");
      }
      if (
        !rawSubPath ||
        rawSubPath.includes("..") ||
        decodedSubPath.includes("..") ||
        rawSubPath.includes("\\") ||
        decodedSubPath.includes("\\") ||
        /^[a-z]+:/i.test(decodedSubPath) ||
        decodedSubPath.startsWith("/")
      ) {
        return errorResponse("Invalid TorBox API relay path.", 400, "invalid_relay_path");
      }
      const subPath = path.slice("/proxy/torbox/api/".length);

      const target = new URL(`/${subPath}${url.search}`, "https://api.torbox.app");
      if (target.protocol !== "https:" || target.hostname !== "api.torbox.app") {
        return errorResponse("Blocked non-allowlisted TorBox API target.", 403, "host_not_allowed");
      }

      // Brand-new Headers() guarantees zero user-identifying IP headers or Andromeda session tokens leak upstream
      const outboundHeaders = new Headers();
      outboundHeaders.set("Accept", request.headers.get("Accept") ?? "application/json");
      const clientUa = (request.headers.get("User-Agent") ?? "").replace(/[\r\n]/g, "").trim().slice(0, 256);
      outboundHeaders.set("User-Agent", clientUa || "Andromeda/2.0");
      const contentType = request.headers.get("Content-Type");
      if (contentType) outboundHeaders.set("Content-Type", contentType);
      const range = request.headers.get("Range");
      if (range) outboundHeaders.set("Range", range);
      const ifRange = request.headers.get("If-Range");
      if (ifRange) outboundHeaders.set("If-Range", ifRange);

      const upstreamAuth = (request.headers.get("X-Upstream-Authorization") ?? "").replace(/[\r\n]/g, "").trim();
      const hasSeparateSession = Boolean((request.headers.get("X-Andromeda-Session") ?? "").trim());
      if (upstreamAuth) {
        outboundHeaders.set("Authorization", upstreamAuth);
      } else if (hasSeparateSession) {
        const bearerAuth = (request.headers.get("Authorization") ?? "").replace(/[\r\n]/g, "").trim();
        if (bearerAuth) outboundHeaders.set("Authorization", bearerAuth);
      }

      try {
        const upstream = await fetch(target.toString(), {
          method,
          headers: outboundHeaders,
          body: method === "GET" || method === "HEAD" ? undefined : request.body,
          redirect: "follow",
        });
        const respHeaders = new Headers(CORS_HEADERS);
        const upCt = upstream.headers.get("Content-Type");
        if (upCt) respHeaders.set("Content-Type", upCt);
        const upLen = upstream.headers.get("Content-Length");
        if (upLen) respHeaders.set("Content-Length", upLen);
        respHeaders.set("Cache-Control", "no-store");
        return new Response(method === "HEAD" ? null : upstream.body, {
          status: upstream.status,
          statusText: upstream.statusText,
          headers: respHeaders,
        });
      } catch {
        return jsonResponse({ ok: false, error: "upstream_unreachable", provider: "torbox" }, 502);
      }
    }

    // ── TorBox Video Stream Zero-Buffer Relay (Allowlisted domains only) ─────
    if ((method === "GET" || method === "HEAD") && path === "/proxy/torbox/stream") {
      const rawUrl = (url.searchParams.get("url") ?? "").trim();
      const token = (url.searchParams.get("token") ?? "").trim();
      let targetUrl = rawUrl;
      let customHeaders: Record<string, string> | undefined;
      let forwardUpstreamAuth = false;

      if (token) {
        const verified = await verifyStreamToken(token, env.VAULT_ENCRYPTION_KEY);
        if (!verified || verified.k !== "torbox") {
          return errorResponse("Invalid or expired stream token.", 403, "invalid_stream_token");
        }
        if (rawUrl && rawUrl !== verified.u) {
          return errorResponse("Stream URL does not match signed token.", 403, "stream_url_mismatch");
        }
        targetUrl = verified.u;
        customHeaders = verified.h;
        forwardUpstreamAuth = true;
      } else {
        const auth = await requireSession(request, env);
        if ("response" in auth) return auth.response;
        if (!rawUrl) {
          return errorResponse("Missing url parameter.", 400, "missing_url");
        }
        forwardUpstreamAuth = true;
      }

      return handleTorBoxDirectStreamProxy(
        request,
        url.origin,
        env.VAULT_ENCRYPTION_KEY,
        targetUrl,
        customHeaders,
        forwardUpstreamAuth
      );
    }

    // ── Torrentio & Comet Stream Lookup Relay (Zero IP Headers + Block Detect)
    const addonRelayMatch = /^\/proxy\/addon\/(torrentio|comet)\/(.+)$/.exec(path);
    if (method === "GET" && addonRelayMatch) {
      const auth = await requireSession(request, env);
      if ("response" in auth) return auth.response;

      const provider = addonRelayMatch[1] as "torrentio" | "comet";
      const subPath = addonRelayMatch[2];
      let decodedSubPath = subPath;
      try {
        decodedSubPath = decodeURIComponent(subPath);
      } catch {
        return errorResponse("Invalid addon relay path.", 400, "invalid_relay_path");
      }
      if (
        !subPath ||
        subPath.includes("..") ||
        decodedSubPath.includes("..") ||
        subPath.includes("\\") ||
        decodedSubPath.includes("\\") ||
        /^[a-z]+:/i.test(decodedSubPath) ||
        decodedSubPath.startsWith("/")
      ) {
        return errorResponse("Invalid addon relay path.", 400, "invalid_relay_path");
      }

      const originBase = RELAY_ADDON_ORIGINS[provider];
      const allowedHost = new URL(originBase).hostname;
      const target = new URL(`/${subPath}${url.search}`, originBase);
      if (target.protocol !== "https:" || target.hostname !== allowedHost) {
        return errorResponse("Blocked non-allowlisted addon target.", 403, "host_not_allowed");
      }

      const cacheKey = await sha256Hex(JSON.stringify([auth.session.user_id, provider, target.href]));
      const nowMs = Date.now();
      const cached = addonRelayCache.get(cacheKey);
      if (cached) {
        if (cached.expiresAt > nowMs) {
          return new Response(cached.body, {
            status: 200,
            headers: {
              ...CORS_HEADERS,
              "Content-Type": "application/json; charset=utf-8",
              "Cache-Control": "no-store",
              "X-Andromeda-Relay-Cache": "HIT",
            },
          });
        }
        addonRelayCache.delete(cacheKey);
      }

      const cooldownUntil = addonUpstreamCooldownUntil.get(provider) ?? 0;
      if (cooldownUntil > nowMs) {
        return jsonResponse(
          { ok: false, error: "upstream_blocked", provider, upstreamStatus: 429, cachedCooldown: true },
          502
        );
      }

      const outboundHeaders = new Headers();
      outboundHeaders.set("Accept", "application/json, text/plain, */*");
      outboundHeaders.set("Accept-Language", "en-US,en;q=0.9");
      outboundHeaders.set(
        "User-Agent",
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
      );

      try {
        const upstream = await fetch(target.toString(), {
          method: "GET",
          headers: outboundHeaders,
          redirect: "follow",
          signal: AbortSignal.timeout(8000),
        });
        if (upstream.status === 403 || upstream.status === 429 || upstream.status === 503) {
          if (upstream.status === 429) {
            addonUpstreamCooldownUntil.set(
              provider,
              Date.now() + parseRetryAfterMs(upstream.headers.get("Retry-After"))
            );
          }
          try {
            await upstream.body?.cancel();
          } catch {
            // ignore cancel errors
          }
          return jsonResponse(
            { ok: false, error: "upstream_blocked", provider, upstreamStatus: upstream.status },
            502
          );
        }
        const upCt = upstream.headers.get("Content-Type") ?? "";
        const bodyText = await upstream.text();
        if (isCloudflareBlockHtml(upCt, bodyText)) {
          return jsonResponse(
            { ok: false, error: "upstream_blocked", provider, upstreamStatus: upstream.status },
            502
          );
        }
        if (upstream.status === 200 && isCacheableAddonStreamJson(bodyText)) {
          if (addonRelayCache.size >= ADDON_RELAY_CACHE_MAX_ENTRIES) {
            const oldestKey = addonRelayCache.keys().next().value;
            if (oldestKey) addonRelayCache.delete(oldestKey);
          }
          addonRelayCache.set(cacheKey, {
            expiresAt: Date.now() + ADDON_RELAY_CACHE_TTL_MS,
            body: bodyText,
          });
        }
        return new Response(bodyText, {
          status: upstream.status,
          headers: {
            ...CORS_HEADERS,
            "Content-Type": "application/json; charset=utf-8",
            "Cache-Control": "no-store",
            "X-Andromeda-Relay-Cache": "MISS",
          },
        });
      } catch {
        return jsonResponse({ ok: false, error: "upstream_unreachable", provider }, 502);
      }
    }

    // ── Admin Daily Cloudflare Worker Usage Endpoint ─────────────────────────
    if (method === "GET" && (path === "/admin/worker-usage" || path === "/v1/admin/worker-usage")) {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;
      const today = utcDayKey();
      await flushWorkerUsage(env, today);
      await ensureWorkerUsageTable(env);
      const row = await env.DB.prepare(
        "SELECT request_count FROM worker_daily_usage WHERE day_utc = ?"
      )
        .bind(today)
        .first<{ request_count: number }>();
      return jsonResponse(computeWorkerUsagePayload(today, Number(row?.request_count ?? 0)));
    }

    // ── Built-In Mobile Admin PWA Assets (Direct Native iOS/Android Push) ────
    if (method === "GET" && path === "/admin") {
      return Response.redirect(`${url.origin}/admin/phone`, 302);
    }
    if (method === "GET" && path === "/admin/phone") {
      return htmlResponse(renderAdminPhoneAppHtml());
    }
    if (method === "GET" && path === "/admin/manifest.json") {
      return new Response(renderAdminManifestJson(), {
        status: 200,
        headers: {
          "Content-Type": "application/manifest+json; charset=utf-8",
          "Cache-Control": "no-cache",
        },
      });
    }
    if (method === "GET" && path === "/admin/sw.js") {
      return new Response(renderAdminServiceWorkerJs(), {
        status: 200,
        headers: {
          "Content-Type": "application/javascript; charset=utf-8",
          "Service-Worker-Allowed": "/admin/",
          "Cache-Control": "no-cache",
        },
      });
    }
    if (method === "GET" && path === "/admin/icon-192.png") {
      const pngBytes = decodeBase64Bytes(ANDROMEDA_ICON_PNG_B64);
      return new Response(pngBytes as unknown as BodyInit, {
        status: 200,
        headers: {
          "Content-Type": "image/png",
          "Cache-Control": "public, max-age=86400",
        },
      });
    }

    // ── Public Spam-Protected Viewer Code Request ────────────────────────────
    if (method === "POST" && path === "/v1/requests/code") {
      const body = await readJsonBody<{
        name?: string;
        requestType?: string;
        note?: string;
        deviceName?: string;
        website?: string; // honeypot field — must stay empty
      }>(request);

      // Silently reject bots filling hidden honeypot
      if (body?.website && body.website.trim().length > 0) {
        return jsonResponse({ ok: true, message: "Request received." });
      }

      const rawName = (body?.name ?? "").trim().replace(/\s+/g, " ");
      if (rawName.length < 2 || rawName.length > 32) {
        return errorResponse("Please enter your real name (2 to 32 characters).", 400, "invalid_name");
      }
      if (!/^[a-zA-Z0-9\u00C0-\u024F ._'-]+$/.test(rawName)) {
        return errorResponse("Name contains invalid characters.", 400, "invalid_name");
      }

      const requestType = body?.requestType === "returning" ? "returning" : "new";
      const note = (body?.note ?? "").trim().slice(0, 140);
      const deviceName = (body?.deviceName ?? "Andromeda App").trim().slice(0, 60);

      const clientIp =
        request.headers.get("CF-Connecting-IP") ??
        request.headers.get("X-Forwarded-For")?.split(",")[0]?.trim() ??
        "unknown";
      const ipHash = await sha256Hex(`ip:${clientIp}`);
      const now = Date.now();

      // Spam Guard 1: Per-IP 15-minute cooldown
      const recentFromIp = await env.DB.prepare(
        "SELECT id, created_at FROM code_requests WHERE ip_hash = ? AND created_at > ? ORDER BY created_at DESC LIMIT 1"
      )
        .bind(ipHash, now - IP_COOLDOWN_MS)
        .first<{ id: string; created_at: number }>();
      if (recentFromIp) {
        const waitMin = Math.max(1, Math.ceil((recentFromIp.created_at + IP_COOLDOWN_MS - now) / 60000));
        return errorResponse(
          `A request was already sent recently from this network. Please wait ${waitMin} minute${waitMin === 1 ? "" : "s"} before trying again.`,
          429,
          "rate_limited_cooldown"
        );
      }

      // Spam Guard 2: Per-IP 24-hour cap (max 3/day)
      const ipDayCountRow = await env.DB.prepare(
        "SELECT COUNT(*) AS cnt FROM code_requests WHERE ip_hash = ? AND created_at > ?"
      )
        .bind(ipHash, now - DAY_MS)
        .first<{ cnt: number }>();
      if ((ipDayCountRow?.cnt ?? 0) >= IP_DAILY_LIMIT) {
        return errorResponse(
          "Daily request limit reached for this network. Please contact your Admin directly.",
          429,
          "rate_limited_daily"
        );
      }

      // Spam Guard 3: Per-name duplicate pending or 30-min cooldown
      const dupName = await env.DB.prepare(
        "SELECT id, status, created_at FROM code_requests WHERE requester_name = ? COLLATE NOCASE AND (status = 'pending' OR created_at > ?) ORDER BY created_at DESC LIMIT 1"
      )
        .bind(rawName, now - NAME_COOLDOWN_MS)
        .first<{ id: string; status: string; created_at: number }>();
      if (dupName) {
        if (dupName.status === "pending") {
          return errorResponse(
            `A code request for "${rawName}" is already waiting for Admin approval.`,
            409,
            "duplicate_pending"
          );
        }
        return errorResponse(
          `A request for "${rawName}" was recently handled. Please wait before requesting again.`,
          429,
          "rate_limited_name"
        );
      }

      // Spam Guard 4: Global 24-hour cap across entire Worker
      const globalDayCountRow = await env.DB.prepare(
        "SELECT COUNT(*) AS cnt FROM code_requests WHERE created_at > ?"
      )
        .bind(now - DAY_MS)
        .first<{ cnt: number }>();
      if ((globalDayCountRow?.cnt ?? 0) >= GLOBAL_DAILY_ALERT_LIMIT) {
        return errorResponse(
          "Too many code requests today. Please contact your Admin directly.",
          429,
          "rate_limited_global"
        );
      }

      const reqId = randomId("req", 8);
      const rawActionToken = randomTokenHex(24);
      const actionTokenHash = await sha256Hex(rawActionToken);

      await env.DB.prepare(
        "INSERT INTO code_requests (id, requester_name, request_type, note, device_name, ip_hash, status, action_token_hash, resolved_user_id, generated_code_masked, created_at, resolved_at) VALUES (?, ?, ?, ?, ?, ?, 'pending', ?, NULL, NULL, ?, NULL)"
      )
        .bind(reqId, rawName, requestType, note, deviceName, ipHash, actionTokenHash, now)
        .run();

      const reviewUrl = `${url.origin}/admin/review/${rawActionToken}`;
      const typeLabel = requestType === "returning" ? "Returning Viewer" : "New Viewer";
      const alertBody = note
        ? `${rawName} (${typeLabel}) requested an access code.\nNote: "${note}"`
        : `${rawName} (${typeLabel}) requested an access code.`;

      const alertPromise = dispatchAdminPhoneAlert(
        env,
        `Andromeda Code Request: ${rawName}`,
        alertBody,
        reviewUrl
      );
      // Keep Worker alive so push delivery + retry always complete even after we respond
      ctx?.waitUntil(alertPromise);

      // Wait up to 3.5s for fast delivery confirmation, never blocking the caller into a timeout
      let raceTimer: ReturnType<typeof setTimeout> | undefined;
      const alertResult = await Promise.race([
        alertPromise.finally(() => {
          if (raceTimer !== undefined) clearTimeout(raceTimer);
        }),
        new Promise<{ delivered: boolean; channel: string }>((resolve) => {
          raceTimer = setTimeout(() => resolve({ delivered: true, channel: "background" }), 3500);
        }),
      ]);

      return jsonResponse(
        {
          ok: true,
          requestId: reqId,
          notifiedPhone: alertResult.delivered,
          message: `Request sent for ${rawName}. Your Admin will review it and text you your one-time access code.`,
        },
        201
      );
    }

    // ── Mobile 1-Tap Admin Review Page (Opened From Phone Notification!) ─────
    const reviewGetMatch = path.match(/^\/admin\/review\/([a-f0-9]{24,96})$/i);
    if (method === "GET" && reviewGetMatch) {
      const tokenHash = await sha256Hex(reviewGetMatch[1]);
      const reqRow = await env.DB.prepare("SELECT * FROM code_requests WHERE action_token_hash = ?")
        .bind(tokenHash)
        .first<CodeRequestRow>();

      if (!reqRow || reqRow.status !== "pending") {
        return htmlResponse(
          renderMobileReviewPage({
            title: "Already Handled",
            bodyHtml: `<h1>Request Already Handled</h1>
              <p>This approval link has already been used or expired. Open <b>Settings &rarr; Admin</b> in Andromeda to view all managed accounts and codes.</p>
              <div class="actions"><a class="btn btn-primary" href="/admin/phone">Open Admin Inbox</a></div>`,
          }),
          410
        );
      }

      const typeLabel = reqRow.request_type === "returning" ? "Returning Viewer (Re-login)" : "New Viewer";
      const noteRow = reqRow.note
        ? `<div class="row"><span class="lbl">Note</span><span class="val">${escapeHtml(reqRow.note)}</span></div>`
        : "";
      const safeToken = escapeHtml(reviewGetMatch[1]);

      return htmlResponse(
        renderMobileReviewPage({
          title: `Request from ${reqRow.requester_name}`,
          bodyHtml: `<h1>Code Request</h1>
            <p><b>${escapeHtml(reqRow.requester_name)}</b> is requesting a one-time Andromeda access code.</p>
            <div class="meta">
              <div class="row"><span class="lbl">Name</span><span class="val">${escapeHtml(reqRow.requester_name)}</span></div>
              <div class="row"><span class="lbl">Type</span><span class="val">${escapeHtml(typeLabel)}</span></div>
              <div class="row"><span class="lbl">Device</span><span class="val">${escapeHtml(reqRow.device_name || "Andromeda")}</span></div>
              ${noteRow}
            </div>
            <div class="actions">
              <form method="POST" action="/admin/review/${safeToken}/accept">
                <button type="submit" class="btn-approve">Accept &amp; Generate 1-Time Code</button>
              </form>
              <form method="POST" action="/admin/review/${safeToken}/decline">
                <button type="submit" class="btn-decline">Decline Request</button>
              </form>
            </div>
            <p class="small">Accepting creates or updates this viewer in your Admin panel and generates a single-use code you can text back.</p>`,
        })
      );
    }

    const reviewActionMatch = path.match(/^\/admin\/review\/([a-f0-9]{24,96})\/(accept|decline)$/i);
    if (method === "POST" && reviewActionMatch) {
      const tokenHash = await sha256Hex(reviewActionMatch[1]);
      const action = reviewActionMatch[2];
      const reqRow = await env.DB.prepare("SELECT * FROM code_requests WHERE action_token_hash = ?")
        .bind(tokenHash)
        .first<CodeRequestRow>();

      if (!reqRow || reqRow.status !== "pending") {
        return htmlResponse(
          renderMobileReviewPage({
            title: "Already Handled",
            bodyHtml: `<h1>Request Already Handled</h1>
              <p>This request was already approved or declined.</p>`,
          }),
          410
        );
      }

      if (action === "decline") {
        await env.DB.prepare(
          "UPDATE code_requests SET status = 'declined', action_token_hash = NULL, resolved_at = ? WHERE id = ?"
        )
          .bind(Date.now(), reqRow.id)
          .run();
        return htmlResponse(
          renderMobileReviewPage({
            title: "Request Declined",
            bodyHtml: `<h1>Request Declined</h1>
              <p>Declined the access request from <b>${escapeHtml(reqRow.requester_name)}</b>. No code was generated.</p>
              <div class="actions"><a class="btn btn-primary" href="/admin/phone">Open Admin Inbox</a></div>`,
          })
        );
      }

      try {
        const approved = await approveCodeRequestInternal(env, reqRow);
        const smsText = encodeURIComponent(
          `Hi ${approved.user.username}! Here is your one-time Andromeda access code: ${approved.code}`
        );
        const safeCode = escapeHtml(approved.code);
        const safeName = escapeHtml(approved.user.username);

        return htmlResponse(
          renderMobileReviewPage({
            title: `Code Ready for ${approved.user.username}`,
            bodyHtml: `<h1>Code Generated</h1>
              <p>Account <b>${safeName}</b> is saved in your Admin panel with a single-use access code:</p>
              <div class="code-box">
                <div class="code" id="codeVal">${safeCode}</div>
              </div>
              <div class="actions">
                <button type="button" class="btn-primary" onclick="navigator.clipboard.writeText('${safeCode}').then(()=>{this.textContent='Copied!'})">Copy Code</button>
                <a class="btn btn-sms" href="sms:?&body=${smsText}">Send by Text Message</a>
                <a class="btn" style="background:rgba(255,255,255,0.08);color:#e8ecf5;border:1px solid rgba(255,255,255,0.12);" href="/admin/phone">Back to Admin Inbox</a>
              </div>
              <p class="small">Single-use only. This user and code also appear in Settings &rarr; Admin inside Andromeda.</p>`,
          })
        );
      } catch (err) {
        const rawMsg = err instanceof Error ? err.message : String(err);
        const friendly = rawMsg.includes("7500") || /daily row write limit/i.test(rawMsg)
          ? "Cloudflare's free daily database write limit was reached for today. It resets automatically at midnight UTC (7:00 PM EST) — tap Accept again after reset."
          : rawMsg;
        return htmlResponse(
          renderMobileReviewPage({
            title: "Unable to Generate Code",
            bodyHtml: `<h1>Temporary Server Limit</h1>
              <p>${escapeHtml(friendly)}</p>
              <div class="actions">
                <a class="btn btn-primary" href="/admin/phone">Open Admin Inbox</a>
              </div>`,
          }),
          503
        );
      }
    }

    // ── Admin Login ──────────────────────────────────────────────────────────
    if (method === "POST" && path === "/v1/admin/login") {
      const body = await readJsonBody<{ passcode?: string; deviceName?: string }>(request);
      const passcode = (body?.passcode ?? "").trim();
      const configured = (env.ADMIN_PASSWORD ?? "").trim();
      if (!configured) {
        return errorResponse("Server ADMIN_PASSWORD secret is not configured.", 500, "misconfigured");
      }
      if (!passcode || !timingSafeEqual(passcode, configured)) {
        return errorResponse("Invalid admin passcode.", 401, "invalid_credentials");
      }

      const now = Date.now();
      const token = randomTokenHex(32);
      const tokenHash = await sha256Hex(token);
      await env.DB.prepare(
        "INSERT INTO sessions (token_hash, user_id, role, device_name, created_at, last_seen_at, revoked_at) VALUES (?, 'admin', 'admin', ?, ?, ?, NULL)"
      )
        .bind(tokenHash, (body?.deviceName ?? "Admin Device").slice(0, 80), now, now)
        .run();

      const vault = await getVaultTorboxKey(env);
      return jsonResponse({
        ok: true,
        adminToken: token,
        hasTorboxKey: vault.apiKey.length > 0,
        torboxUpdatedAt: vault.updatedAt,
      });
    }

    // ── Admin Overview (Managed Users + Pending Requests + Vault + Phone Alerts) ─
    if (method === "GET" && path === "/v1/admin/overview") {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;

      await ensureUsersAvatarColumn(env);
      await ensureAnnouncementsTable(env);
      const vault = await getVaultTorboxKey(env);
      const tmdbVault = await getVaultTmdbKey(env);
      const streamRoutingMode = await getStreamRoutingMode(env);
      const sportsAddons = await listSportsAddons(env, false);
      const imdbSyncSetting = await getAppSetting(env, "imdb_ratings_last_sync");
      const subs = await listPushSubscriptions(env);
      const res = await env.DB.prepare(
        "SELECT * FROM users WHERE role = 'viewer' ORDER BY created_at DESC"
      ).all<UserRow>();

      const users = [];
      for (const row of res.results ?? []) {
        users.push(await buildManagedUserDto(env, row));
      }

      const reqRes = await env.DB.prepare(
        "SELECT * FROM code_requests WHERE status = 'pending' ORDER BY created_at DESC LIMIT 30"
      ).all<CodeRequestRow>();
      const pendingRequests = (reqRes.results ?? []).map(buildCodeRequestDto);

      await ensureFeedbackTable(env);
      const feedbackCounts = await getFeedbackCounts(env).catch(() => ({
        unreadCount: 0,
        openCount: 0,
        totalCount: 0,
      }));
      let announcements: Array<{
        id: string;
        title: string;
        message: string;
        createdBy: string;
        createdAt: number;
      }> = [];
      try {
        const annRes = await env.DB.prepare(
          "SELECT id, title, message, created_by, created_at, active FROM admin_announcements WHERE active = 1 ORDER BY created_at DESC LIMIT 30"
        ).all<AdminAnnouncementRow>();
        announcements = (annRes.results ?? []).map((row) => ({
          id: row.id,
          title: row.title,
          message: row.message,
          createdBy: row.created_by || "Admin",
          createdAt: Number(row.created_at) || 0,
        }));
      } catch {
        announcements = [];
      }

      const hiddenTitles = await loadCustomHiddenCatalogRules(env);

      return jsonResponse({
        ok: true,
        announcements,
        hiddenTitles,
        adminPasscode: (env.ADMIN_PASSWORD ?? "").trim(),
        hasTorboxKey: vault.apiKey.length > 0,
        torboxUpdatedAt: vault.updatedAt,
        hasTmdbKey: tmdbVault.apiKey.length > 0,
        streamRoutingMode,
        sportsAddons,
        imdbRatingsLastSync: imdbSyncSetting.value ? Number(imdbSyncSetting.value) : null,
        notifications: buildNotificationsDto(subs, env, url.origin),
        pendingRequests,
        users,
        feedbackUnreadCount: feedbackCounts.unreadCount,
        feedbackOpenCount: feedbackCounts.openCount,
      });
    }

    // ── Admin Live Sports Stremio Add-ons Connector ──────────────────────────
    if (method === "GET" && path === "/v1/admin/sports-addons") {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;
      const sportsAddons = await listSportsAddons(env, false);
      return jsonResponse({ ok: true, sportsAddons });
    }

    if (method === "POST" && path === "/v1/admin/sports-addons/verify") {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;
      const body = await readJsonBody<{ manifestUrl?: string; manifestJson?: Record<string, unknown> }>(request);
      const rawUrl = (body?.manifestUrl ?? "").trim();
      if (!rawUrl) return errorResponse("Enter a Stremio add-on manifest URL.", 400);

      const checked = await fetchAndValidateSportsManifest(rawUrl, body?.manifestJson ?? null);
      if (!checked.ok) return errorResponse(checked.error, 400, "invalid_manifest");
      return jsonResponse({ ok: true, manifest: checked.manifest });
    }

    if (method === "POST" && path === "/v1/admin/sports-addons") {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;
      const body = await readJsonBody<{ manifestUrl?: string; manifestJson?: Record<string, unknown> }>(request);
      const rawUrl = (body?.manifestUrl ?? "").trim();
      if (!rawUrl) return errorResponse("Enter a Stremio add-on manifest URL.", 400);

      const checked = await fetchAndValidateSportsManifest(rawUrl, body?.manifestJson ?? null);
      if (!checked.ok) return errorResponse(checked.error, 400, "invalid_manifest");

      const m = checked.manifest;
      const now = Date.now();
      const addonId = randomId("sport", 8);
      const capsJson = JSON.stringify({
        resources: m.resources,
        types: m.types,
        catalogCount: m.catalogCount,
        catalogNames: m.catalogNames,
        supportsCatalog: m.supportsCatalog,
        supportsStream: m.supportsStream,
      });

      await env.DB.prepare(
        "INSERT INTO sports_addons (id, manifest_url, name, version, icon_url, description, capabilities_json, enabled, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, 1, ?, ?) ON CONFLICT(manifest_url) DO UPDATE SET name = excluded.name, version = excluded.version, icon_url = excluded.icon_url, description = excluded.description, capabilities_json = excluded.capabilities_json, enabled = 1, updated_at = excluded.updated_at"
      )
        .bind(addonId, m.manifestUrl, m.name, m.version, m.iconUrl, m.description, capsJson, now, now)
        .run();

      const sportsAddons = await listSportsAddons(env, false);
      return jsonResponse({ ok: true, manifest: m, sportsAddons }, 201);
    }

    const sportsAddonMatch = /^\/v1\/admin\/sports-addons\/([^/]+)$/.exec(path);
    if (sportsAddonMatch) {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;
      const targetId = decodeURIComponent(sportsAddonMatch[1]);

      if (method === "DELETE") {
        await env.DB.prepare("DELETE FROM sports_addons WHERE id = ?").bind(targetId).run();
        const sportsAddons = await listSportsAddons(env, false);
        return jsonResponse({ ok: true, sportsAddons });
      }

      if (method === "PATCH") {
        const existing = await env.DB.prepare("SELECT * FROM sports_addons WHERE id = ?")
          .bind(targetId)
          .first<SportsAddonRow>();
        if (!existing) return errorResponse("Sports add-on not found.", 404, "not_found");

        const body = await readJsonBody<{ enabled?: boolean; refresh?: boolean }>(request);
        const now = Date.now();
        let nextEnabled = existing.enabled;
        if (typeof body?.enabled === "boolean") {
          nextEnabled = body.enabled ? 1 : 0;
        }
        let nextName = existing.name;
        let nextVersion = existing.version;
        let nextIcon = existing.icon_url;
        let nextDesc = existing.description;
        let nextCaps = existing.capabilities_json;

        if (body?.refresh) {
          const checked = await fetchAndValidateSportsManifest(existing.manifest_url);
          if (!checked.ok) return errorResponse(checked.error, 502, "refresh_failed");
          const m = checked.manifest;
          nextName = m.name;
          nextVersion = m.version;
          nextIcon = m.iconUrl;
          nextDesc = m.description;
          nextCaps = JSON.stringify({
            resources: m.resources,
            types: m.types,
            catalogCount: m.catalogCount,
            catalogNames: m.catalogNames,
            supportsCatalog: m.supportsCatalog,
            supportsStream: m.supportsStream,
          });
        }

        await env.DB.prepare(
          "UPDATE sports_addons SET name = ?, version = ?, icon_url = ?, description = ?, capabilities_json = ?, enabled = ?, updated_at = ? WHERE id = ?"
        )
          .bind(nextName, nextVersion, nextIcon, nextDesc, nextCaps, nextEnabled, now, targetId)
          .run();

        const sportsAddons = await listSportsAddons(env, false);
        return jsonResponse({ ok: true, sportsAddons });
      }
    }

    // ── Admin Stream Routing Mode (Direct | Proxied) ─────────────────────────
    if (method === "PUT" && path === "/v1/admin/stream-routing") {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;
      const body = await readJsonBody<{ mode?: string }>(request);
      const mode = body?.mode === "proxied" ? "proxied" : body?.mode === "direct" ? "direct" : "";
      if (!mode) return errorResponse("mode must be 'direct' or 'proxied'.", 400);
      const now = Date.now();
      await setAppSetting(env, "stream_routing_mode", mode, now);
      return jsonResponse({ ok: true, streamRoutingMode: mode, updatedAt: now });
    }

    // ── Admin TMDB API v3 Vault Key ──────────────────────────────────────────
    if (method === "POST" && path === "/v1/admin/tmdb-key") {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;
      const body = await readJsonBody<{ apiKey?: string }>(request);
      const apiKey = (body?.apiKey ?? "").trim();
      const now = Date.now();
      await setVaultValue(env, "tmdb_api_key", apiKey, now);
      return jsonResponse({ ok: true, hasTmdbKey: apiKey.length > 0, updatedAt: now });
    }

    // ── Admin Manual IMDb Ratings Sync Trigger ───────────────────────────────
    if (method === "POST" && path === "/v1/admin/imdb-ratings/sync") {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;
      const res = await syncDailyImdbRatings(env.DB);
      return jsonResponse({ ok: true, ...res });
    }

    // ── Authenticated Runtime Config (Sports Add-ons + Stream Routing Mode) ──
    if (method === "GET" && path === "/v1/config/runtime") {
      const auth = await requireSession(request, env);
      if ("response" in auth) return auth.response;
      const streamRoutingMode = await getStreamRoutingMode(env);
      const sportsAddons = await listSportsAddons(env, true);
      const tmdbVault = await getVaultTmdbKey(env);
      return jsonResponse({
        ok: true,
        streamRoutingMode,
        hasTmdbKey: tmdbVault.apiKey.length > 0,
        sportsAddons,
      });
    }

    // ── Sign Proxied Stream URL (Authenticated Sessions Only, Anti-Open-Proxy) ─
    if (method === "POST" && path === "/v1/stream/sign") {
      const auth = await requireSession(request, env);
      if ("response" in auth) return auth.response;

      const body = await readJsonBody<{
        url?: string;
        kind?: ProxyStreamKind;
        headers?: Record<string, string>;
      }>(request);

      const rawStreamUrl = (body?.url ?? "").trim();
      const kind: ProxyStreamKind = body?.kind === "sports" ? "sports" : "torbox";
      const ssrf = isSsrfSafeHttpUrl(rawStreamUrl);
      if (!ssrf.ok) {
        return errorResponse(ssrf.reason, 400, "invalid_stream_url");
      }

      if (kind === "torbox") {
        if (!isAllowedTorBoxHost(ssrf.parsed.hostname)) {
          return errorResponse(
            "Stream host is not on the validated TorBox CDN allowlist.",
            403,
            "host_not_allowed"
          );
        }
      } else {
        // Sports stream signing requires at least one enabled Admin-configured Stremio sports add-on
        const enabledAddons = await listSportsAddons(env, true);
        if (enabledAddons.length === 0) {
          return errorResponse(
            "No Live Sports Stremio add-ons are enabled by Admin.",
            403,
            "sports_disabled"
          );
        }
      }

      const cleanHeaders = sanitizeProxyHeaders(body?.headers);
      const token = await signStreamToken(
        { u: rawStreamUrl, h: cleanHeaders, k: kind },
        env.VAULT_ENCRYPTION_KEY
      );
      const proxiedUrl =
        kind === "torbox"
          ? buildTorBoxRelayStreamUrl(url.origin, rawStreamUrl, token)
          : buildProxiedStreamUrl(url.origin, token);
      return jsonResponse({
        ok: true,
        proxiedUrl,
        expiresInSec: 14400,
      });
    }

    // ── Batch Sign TorBox Stream Relay URLs (1 Worker call for full server list)
    if (method === "POST" && path === "/v1/stream/sign-batch") {
      const auth = await requireSession(request, env);
      if ("response" in auth) return auth.response;

      const body = await readJsonBody<{
        urls?: string[];
        headers?: Record<string, string>;
      }>(request);

      const rawUrls = Array.isArray(body?.urls) ? body.urls.slice(0, 30) : [];
      const cleanHeaders = sanitizeProxyHeaders(body?.headers);
      const proxiedUrls: Array<string | null> = await Promise.all(
        rawUrls.map(async (raw) => {
          const trimmed = typeof raw === "string" ? raw.trim() : "";
          if (!trimmed) return null;
          const ssrf = isSsrfSafeHttpUrl(trimmed);
          if (!ssrf.ok || !isAllowedTorBoxHost(ssrf.parsed.hostname)) return null;
          const tok = await signStreamToken(
            { u: trimmed, h: cleanHeaders, k: "torbox" },
            env.VAULT_ENCRYPTION_KEY
          );
          return buildTorBoxRelayStreamUrl(url.origin, trimmed, tok);
        })
      );

      return jsonResponse({
        ok: true,
        proxiedUrls,
        expiresInSec: 14400,
      });
    }

    // ── TheIntroDB API v4 Segments Proxy (Intro / Recap / Credits / Preview, 18h Edge Cache) ──
    const segmentsMatch = /^\/(?:v1\/)?segments\/(movie|tv|show|series)\/([^/]+)$/.exec(path);
    if (method === "GET" && segmentsMatch) {
      return handleIntroDbSegments(
        segmentsMatch[1],
        decodeURIComponent(segmentsMatch[2]),
        url.searchParams.get("season"),
        url.searchParams.get("episode"),
        url.origin,
        ctx
      );
    }

    // ── Multi-Source Ratings Proxy (MDBList + D1 IMDb Fallback, 24h Edge Cache) ──
    const multiRatingsMatch = /^\/(?:v1\/)?ratings\/multi\/(movie|show|tv|series)\/([^/]+)$/.exec(path);
    if (method === "GET" && multiRatingsMatch) {
      return handleMultiSourceRatings(
        multiRatingsMatch[1],
        decodeURIComponent(multiRatingsMatch[2]),
        url.searchParams.get("imdbId"),
        url.origin,
        env,
        ctx
      );
    }
    const directMultiRatingsMatch = /^\/(?:v1\/)?ratings\/(movie|show)\/([^/]+)$/.exec(path);
    if (method === "GET" && directMultiRatingsMatch) {
      return handleMultiSourceRatings(
        directMultiRatingsMatch[1],
        decodeURIComponent(directMultiRatingsMatch[2]),
        url.searchParams.get("imdbId"),
        url.origin,
        env,
        ctx
      );
    }

    // ── Series Graph Community Episode Ratings Proxy (12h Edge Cache) ────────
    const seriesGraphMatch = /^\/(?:v1\/)?ratings\/tv\/([^/]+)$/.exec(path);
    if (method === "GET" && seriesGraphMatch) {
      return handleSeriesGraphTvRatings(decodeURIComponent(seriesGraphMatch[1]), url.origin, env, ctx);
    }

    // ── Hybrid AI Search (Gemini 3.5 Flash-Lite + Parallel TMDB Resolution, 24h Edge Cache) ──
    if (method === "GET" && (path === "/search/ai" || path === "/v1/search/ai")) {
      return handleAiSearch(
        url.searchParams.get("q") ?? "",
        url.searchParams.get("lang") ?? "en",
        url.origin,
        env,
        ctx
      );
    }

    // ── Batch IMDb Ratings Lookup (Daily Dataset Join on tt... IDs) ──────────
    if (method === "POST" && path === "/v1/ratings/imdb") {
      const body = await readJsonBody<{ ids?: string[] }>(request);
      const ids = Array.isArray(body?.ids) ? body.ids.filter((x): x is string => typeof x === "string") : [];
      const ratings = await lookupImdbRatings(env.DB, ids);
      return jsonResponse({ ok: true, ratings });
    }

    // ── Authenticated TMDB API v3 Proxy (keeps TMDB key encrypted server-side) ─
    if (method === "GET" && path.startsWith("/v1/tmdb/")) {
      const tmdbVault = await getVaultTmdbKey(env);
      if (!tmdbVault.apiKey) {
        return errorResponse("TMDB API v3 key is not configured.", 503, "tmdb_not_configured");
      }
      const tmdbSubPath = path.slice("/v1/tmdb".length);
      if (!/^\/[a-zA-Z0-9/_-]+$/.test(tmdbSubPath)) {
        return errorResponse("Invalid TMDB path.", 400);
      }
      const target = new URL(`https://api.themoviedb.org/3${tmdbSubPath}`);
      url.searchParams.forEach((v, k) => {
        if (k !== "api_key") target.searchParams.set(k, v);
      });
      const isBearer = tmdbVault.apiKey.length > 40 && tmdbVault.apiKey.includes(".");
      const headers: Record<string, string> = { Accept: "application/json" };
      if (isBearer) {
        headers["Authorization"] = `Bearer ${tmdbVault.apiKey}`;
      } else {
        target.searchParams.set("api_key", tmdbVault.apiKey);
      }
      const tmdbResp = await fetchWithTimeout(target.toString(), { method: "GET", headers }, 8000);
      const rawText = await tmdbResp.text();
      let responseText = rawText;
      if (tmdbResp.ok) {
        const customRules = await loadCustomHiddenCatalogRules(env);
        responseText = filterTmdbProxyPayload(rawText, tmdbSubPath, [
          ...BUILTIN_HIDDEN_CATALOG_RULES,
          ...customRules,
        ]);
      }
      return new Response(responseText, {
        status: tmdbResp.status,
        headers: {
          "Content-Type": "application/json; charset=utf-8",
          "Cache-Control": "public, max-age=300",
          "Access-Control-Allow-Origin": "*",
        },
      });
    }

    // ── Authenticated Web App Catalog Browse / Meta / Streams (TMDB v3 + ElfHosted Fallback + TorBox Vault) ─
    if (method === "GET" && path === "/v1/catalog/browse") {
      const auth = await requireSession(request, env);
      if ("response" in auth) return auth.response;

      const mediaType = url.searchParams.get("type") === "series" ? "series" : "movie";
      const catalog = (url.searchParams.get("catalog") ?? "trending").toLowerCase();
      const query = (url.searchParams.get("q") ?? "").trim();
      const genreId = (url.searchParams.get("genre") ?? "").trim();
      const langParam = url.searchParams.get("lang") === "fr" ? "fr-FR" : "en-US";
      const tmdbType = mediaType === "series" ? "tv" : "movie";
      const tmdbVault = await getVaultTmdbKey(env);

      // 1. Prefer Admin-configured TMDB v3 key if available
      if (tmdbVault.apiKey) {
        try {
          let tmdbEndpoint = `/trending/${tmdbType}/week`;
          const qs = new URLSearchParams({ language: langParam, page: "1" });
          if (catalog === "search" && query) {
            tmdbEndpoint = `/search/multi`;
            qs.set("query", query);
          } else if (genreId && /^\d+$/.test(genreId)) {
            tmdbEndpoint = `/discover/${tmdbType}`;
            qs.set("with_genres", genreId);
            qs.set("sort_by", "popularity.desc");
          } else if (catalog === "popular") {
            tmdbEndpoint = `/${tmdbType}/popular`;
          } else if (catalog === "top") {
            tmdbEndpoint = `/${tmdbType}/top_rated`;
          } else if (catalog === "upcoming") {
            tmdbEndpoint = tmdbType === "movie" ? `/movie/upcoming` : `/tv/on_the_air`;
          }
          const target = new URL(`https://api.themoviedb.org/3${tmdbEndpoint}?${qs.toString()}`);
          const headers: Record<string, string> = { Accept: "application/json" };
          if (tmdbVault.apiKey.length > 40 && tmdbVault.apiKey.includes(".")) {
            headers["Authorization"] = `Bearer ${tmdbVault.apiKey}`;
          } else {
            target.searchParams.set("api_key", tmdbVault.apiKey);
          }
          const r = await fetchWithTimeout(target.toString(), { method: "GET", headers }, 8000);
          if (r.ok) {
            const raw = (await r.json()) as { results?: Array<Record<string, unknown>> };
            const items = (raw.results ?? [])
              .filter((x) => {
                if (catalog === "search") return x.media_type === "movie" || x.media_type === "tv";
                return true;
              })
              .slice(0, 24)
              .map((x) => {
                const isTv = catalog === "search" ? x.media_type === "tv" : tmdbType === "tv";
                const rel = String(x.release_date ?? x.first_air_date ?? "");
                return {
                  id: `tmdb:${x.id}`,
                  tmdbId: Number(x.id),
                  type: isTv ? "series" : "movie",
                  title: String(x.title ?? x.name ?? "Untitled"),
                  overview: String(x.overview ?? ""),
                  year: rel.slice(0, 4),
                  releaseDate: rel,
                  rating: typeof x.vote_average === "number" && x.vote_average > 0 ? Number(x.vote_average.toFixed(1)) : null,
                  posterUrl: x.poster_path ? `https://image.tmdb.org/t/p/w500${x.poster_path}` : "",
                  backdropUrl: x.backdrop_path ? `https://image.tmdb.org/t/p/w1280${x.backdrop_path}` : "",
                };
              });
            return jsonResponse({ ok: true, source: "tmdb_v3", items });
          }
        } catch {
          // Fall through cleanly to built-in free Stremio TMDB catalog
        }
      }

      // 2. Built-in free fallback catalog (same tmdb.elfhosted.com source as native Mac/TV app)
      try {
        const stremioType = mediaType === "series" ? "series" : "movie";
        const elfPrefix = langParam.startsWith("fr") ? "/%7B%22language%22%3A%22fr-FR%22%7D" : "";
        let stremioUrl: string;
        if (catalog === "search" && query) {
          stremioUrl = `https://tmdb.elfhosted.com${elfPrefix}/catalog/${stremioType}/tmdb.search/search=${encodeURIComponent(query)}.json`;
        } else if (catalog === "top") {
          stremioUrl = `https://tmdb.elfhosted.com${elfPrefix}/catalog/${stremioType}/tmdb.top.json`;
        } else {
          stremioUrl = `https://tmdb.elfhosted.com${elfPrefix}/catalog/${stremioType}/tmdb.popular.json`;
        }
        const r = await fetchWithTimeout(stremioUrl, { method: "GET", headers: { Accept: "application/json" } }, 8000);
        if (r.ok) {
          const data = (await r.json()) as { metas?: Array<Record<string, unknown>> };
          const items = (data.metas ?? []).slice(0, 24).map((m) => ({
            id: String(m.imdb_id ?? m.id ?? ""),
            imdbId: typeof m.imdb_id === "string" ? m.imdb_id : String(m.id ?? "").startsWith("tt") ? String(m.id) : "",
            type: stremioType,
            title: String(m.name ?? "Untitled"),
            overview: String(m.description ?? ""),
            year: String(m.releaseInfo ?? m.year ?? "").slice(0, 4),
            releaseDate: String(m.released ?? "").slice(0, 10),
            rating: m.imdbRating ? Number(m.imdbRating) : null,
            posterUrl: typeof m.poster === "string" && !m.poster.endsWith("null") ? m.poster : "",
            backdropUrl: typeof m.background === "string" && !m.background.endsWith("null") ? m.background : "",
          }));
          return jsonResponse({ ok: true, source: "tmdb_addon", items });
        }
      } catch {
        // Ignore
      }
      return jsonResponse({ ok: true, source: "empty", items: [] });
    }

    // ── Authenticated Web App Full-Parity Catalog Routes (Home / Categories / Discover / Sports / Meta) ─
    if (method === "GET" && path === "/v1/catalog/home") {
      const auth = await requireSession(request, env);
      if ("response" in auth) return auth.response;

      const lang = url.searchParams.get("lang") === "fr" ? "fr" : "en";
      const rawCats = (url.searchParams.get("categories") ?? "MOVIES,TV_SERIES,ANIME,DOCUMENTARY,LIVE_SPORTS,ANIMATION").trim();
      const enabledCats = new Set(rawCats.split(",").map((c) => c.trim().toUpperCase()).filter(Boolean));
      const tmdbVault = await getVaultTmdbKey(env);
      const bundle = await loadHomeBundle(env.DB, tmdbVault.apiKey, lang, enabledCats);
      return jsonResponse({ ok: true, ...bundle });
    }

    if (method === "GET" && path === "/v1/catalog/category") {
      const auth = await requireSession(request, env);
      if ("response" in auth) return auth.response;

      const category = (url.searchParams.get("category") ?? "movies").toLowerCase();
      const lang = url.searchParams.get("lang") === "fr" ? "fr" : "en";
      const includeAnimation = url.searchParams.get("animation") !== "0";
      const tmdbVault = await getVaultTmdbKey(env);
      const rows = await loadCategoryBundle(env.DB, tmdbVault.apiKey, category, lang, includeAnimation);
      return jsonResponse({ ok: true, category, rows });
    }

    if (method === "GET" && path === "/v1/catalog/discover") {
      const auth = await requireSession(request, env);
      if ("response" in auth) return auth.response;

      const filter = (url.searchParams.get("filter") ?? "all").toLowerCase();
      const sort = (url.searchParams.get("sort") ?? "popular").toLowerCase();
      const genreRaw = url.searchParams.get("genre");
      const genreId = genreRaw && /^\d+$/.test(genreRaw) ? Number.parseInt(genreRaw, 10) : undefined;
      const brandId = (url.searchParams.get("brand") ?? "").trim() || undefined;
      const brandMedia = (url.searchParams.get("brandMedia") ?? "").trim().toLowerCase() || undefined;
      const rowId = (url.searchParams.get("rowId") ?? "").trim() || undefined;
      const page = Math.max(1, Number.parseInt(url.searchParams.get("page") ?? "1", 10) || 1);
      const lang = url.searchParams.get("lang") === "fr" ? "fr" : "en";
      const includeAnimation = url.searchParams.get("animation") !== "0";

      if (filter === "brands" && !brandId) {
        return jsonResponse({
          ok: true,
          genres: DISCOVER_GENRES,
          networks: STREAMING_NETWORKS,
          studios: FILM_STUDIOS,
          items: [],
        });
      }

      const tmdbVault = await getVaultTmdbKey(env);
      const res = await loadDiscoverItems(env.DB, tmdbVault.apiKey, {
        filter,
        sort,
        genreId,
        brandId,
        brandMedia,
        rowId,
        page,
        lang,
        includeAnimation,
      });
      return jsonResponse({ ok: true, page, genres: DISCOVER_GENRES, ...res });
    }

    if (method === "GET" && path === "/v1/catalog/sports") {
      const auth = await requireSession(request, env);
      if ("response" in auth) return auth.response;

      const addons = await listSportsAddons(env, true);
      const snapshot = await loadLiveSportsSnapshot(addons);
      return jsonResponse({ ok: true, ...snapshot });
    }

    if (method === "GET" && path === "/v1/catalog/sports/streams") {
      const auth = await requireSession(request, env);
      if ("response" in auth) return auth.response;

      const addonId = (url.searchParams.get("addonId") ?? "").trim();
      const stremioType = (url.searchParams.get("type") ?? "").trim();
      const stremioId = (url.searchParams.get("id") ?? "").trim();
      if (!addonId || !stremioType || !stremioId) {
        return errorResponse("Missing addonId, type, or id.", 400);
      }
      const addons = await listSportsAddons(env, true);
      const streams = await resolveSportsEventStreams(addons, {
        addonId,
        stremioType,
        stremioId,
        origin: url.origin,
        vaultKey: env.VAULT_ENCRYPTION_KEY,
      });
      return jsonResponse({ ok: true, streams });
    }

    if (method === "GET" && path === "/v1/catalog/meta") {
      const auth = await requireSession(request, env);
      if ("response" in auth) return auth.response;

      const mediaType = url.searchParams.get("type") === "series" ? "series" : "movie";
      const rawId = (url.searchParams.get("id") ?? "").trim();
      const lang = url.searchParams.get("lang") === "fr" ? "fr" : "en";
      const seasonRaw = url.searchParams.get("season");
      const season = seasonRaw && /^\d+$/.test(seasonRaw) ? Number.parseInt(seasonRaw, 10) : undefined;
      const titleHint = (url.searchParams.get("title") ?? "").trim() || undefined;
      if (!rawId) return errorResponse("Missing id parameter.", 400);

      const tmdbVault = await getVaultTmdbKey(env);
      const meta = await loadDetailedMeta(env.DB, tmdbVault.apiKey, {
        id: rawId,
        type: mediaType,
        lang,
        season,
        titleHint,
      });
      return jsonResponse({ ok: true, meta });
    }

    if (method === "GET" && path === "/v1/catalog/streams") {
      const auth = await requireSession(request, env);
      if ("response" in auth) return auth.response;

      const mediaType = url.searchParams.get("type") === "series" ? "series" : "movie";
      const imdbId = (url.searchParams.get("imdbId") ?? "").trim();
      const season = Number.parseInt(url.searchParams.get("season") ?? "1", 10) || 1;
      const episode = Number.parseInt(url.searchParams.get("episode") ?? "1", 10) || 1;
      if (!/^tt\d{5,10}$/.test(imdbId)) {
        return errorResponse("Valid IMDb ID (tt...) is required to resolve streams.", 400);
      }

      const vault = await getVaultTorboxKey(env);
      if (!vault.apiKey) {
        return errorResponse("TorBox streaming key is not configured in Admin Settings yet.", 503, "torbox_not_configured");
      }

      const streamId = mediaType === "series" ? `${imdbId}:${season}:${episode}` : imdbId;
      const routingMode = await getStreamRoutingMode(env);
      const cleanKey = encodeURIComponent(vault.apiKey.trim());
      const torrentioUrl = `https://torrentio.strem.fun/sort=qualitysize|debridoptions=nodownloadlinks|torbox=${cleanKey}/stream/${mediaType}/${encodeURIComponent(streamId)}.json`;

      const cometCfg = btoa(
        JSON.stringify({
          maxResultsPerResolution: 4,
          maxSize: 0,
          cachedOnly: true,
          removeTrash: true,
          resultFormat: ["all"],
          debridServices: [{ service: "torbox", apiKey: vault.apiKey.trim() }],
        })
      );
      const cometUrl = `https://comet.elfhosted.com/${cometCfg}/stream/${mediaType}/${encodeURIComponent(streamId)}.json`;

      const fetchAddonStreams = async (endpoint: string, sourceLabel: string) => {
        try {
          const r = await fetchWithTimeout(endpoint, { method: "GET", headers: { Accept: "application/json" } }, 9000);
          if (!r.ok) return [];
          const d = (await r.json()) as { streams?: Array<Record<string, unknown>> };
          return (d.streams ?? [])
            .filter((s) => typeof s.url === "string" && (s.url as string).startsWith("http"))
            .map((s) => {
              const rawTitle = `${String(s.name ?? "")} ${String(s.title ?? s.description ?? "")}`;
              const qualMatch = rawTitle.match(/\b(2160p|4K|1080p|720p|480p)\b/i);
              const sizeMatch = rawTitle.match(/(\d+(?:\.\d+)?\s*(?:GB|MB))/i);
              const isMp4 = /\.mp4(\?|$)/i.test(String(s.url)) || /\bmp4\b/i.test(rawTitle);
              return {
                source: sourceLabel,
                quality: qualMatch ? qualMatch[1].toUpperCase() : "HD",
                size: sizeMatch ? sizeMatch[1] : "",
                label: `${sourceLabel} · ${qualMatch ? qualMatch[1].toUpperCase() : "HD"}${sizeMatch ? ` · ${sizeMatch[1]}` : ""}${isMp4 ? " · Safari Ready" : ""}`,
                rawUrl: String(s.url),
                isMp4,
              };
            });
        } catch {
          return [];
        }
      };

      const [torrentio, comet] = await Promise.all([
        fetchAddonStreams(torrentioUrl, "Torrentio TB"),
        fetchAddonStreams(cometUrl, "Comet TB"),
      ]);

      const seen = new Set<string>();
      const combined = [...comet, ...torrentio]
        .filter((s) => {
          if (seen.has(s.rawUrl)) return false;
          seen.add(s.rawUrl);
          return true;
        })
        .sort((a, b) => Number(b.isMp4) - Number(a.isMp4))
        .slice(0, 12);

      const streams = [];
      for (const s of combined) {
        let playUrl = s.rawUrl;
        if (routingMode === "proxied") {
          const ssrf = isSsrfSafeHttpUrl(s.rawUrl);
          if (ssrf.ok && isAllowedTorBoxHost(ssrf.parsed.hostname)) {
            const tok = await signStreamToken({ u: s.rawUrl, k: "torbox" }, env.VAULT_ENCRYPTION_KEY);
            playUrl = buildProxiedStreamUrl(url.origin, tok);
          }
        }
        streams.push({
          source: s.source,
          quality: s.quality,
          size: s.size,
          label: s.label,
          url: playUrl,
        });
      }

      return jsonResponse({ ok: true, streamRoutingMode: routingMode, streams });
    }

    // ── Admin Native Web Push Config (VAPID Public Key + Paired Phones) ──────
    if (method === "GET" && path === "/v1/admin/push/config") {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;

      const vapid = await getOrCreateVapidKeys(env);
      const subs = await listPushSubscriptions(env);
      return jsonResponse({
        ok: true,
        vapidPublicKey: vapid.publicKeyB64Url,
        subscribedCount: subs.length,
        deviceLabels: subs.map((s) => s.device_label || "Admin Phone"),
        phoneSetupUrl: `${url.origin}/admin/phone`,
      });
    }

    // ── Admin Register Phone Push Subscription ───────────────────────────────
    if (method === "POST" && path === "/v1/admin/push/subscribe") {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;

      const body = await readJsonBody<{
        endpoint?: string;
        p256dh?: string;
        auth?: string;
        deviceLabel?: string;
      }>(request);

      const endpoint = (body?.endpoint ?? "").trim();
      const p256dh = (body?.p256dh ?? "").trim();
      const authSecret = (body?.auth ?? "").trim();
      const deviceLabel = (body?.deviceLabel ?? "Admin Phone").trim().slice(0, 48) || "Admin Phone";

      if (!endpoint.startsWith("https://") || p256dh.length < 40 || authSecret.length < 12) {
        return errorResponse("Invalid push subscription keys.", 400);
      }

      const now = Date.now();
      const subId = randomId("sub", 8);
      await env.DB.prepare(
        "INSERT INTO push_subscriptions (id, endpoint, p256dh, auth, device_label, created_at, last_used_at) VALUES (?, ?, ?, ?, ?, ?, NULL) ON CONFLICT(endpoint) DO UPDATE SET p256dh = excluded.p256dh, auth = excluded.auth, device_label = excluded.device_label"
      )
        .bind(subId, endpoint, p256dh, authSecret, deviceLabel, now)
        .run();

      // Ensure VAPID keypair is initialized
      await getOrCreateVapidKeys(env);

      const subs = await listPushSubscriptions(env);
      return jsonResponse({
        ok: true,
        notifications: buildNotificationsDto(subs, env, url.origin),
      });
    }

    // ── Admin Unsubscribe One or All Phones ──────────────────────────────────
    if (method === "POST" && path === "/v1/admin/push/unsubscribe") {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;

      const body = await readJsonBody<{ endpoint?: string; all?: boolean }>(request);
      if (body?.all) {
        await env.DB.prepare("DELETE FROM push_subscriptions").run();
      } else if (body?.endpoint) {
        await env.DB.prepare("DELETE FROM push_subscriptions WHERE endpoint = ?")
          .bind(body.endpoint.trim())
          .run();
      }

      const subs = await listPushSubscriptions(env);
      return jsonResponse({
        ok: true,
        notifications: buildNotificationsDto(subs, env, url.origin),
      });
    }

    // ── Admin Setup / Disconnect Phone Push Notifications ────────────────────
    if (method === "POST" && path === "/v1/admin/notifications/setup") {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;

      const body = await readJsonBody<{ enabled?: boolean }>(request);
      if (body?.enabled === false) {
        await env.DB.prepare("DELETE FROM push_subscriptions").run();
      } else {
        await getOrCreateVapidKeys(env);
      }

      const subs = await listPushSubscriptions(env);
      return jsonResponse({
        ok: true,
        notifications: buildNotificationsDto(subs, env, url.origin),
      });
    }

    // ── Admin Send Test Phone Push Notification ──────────────────────────────
    if (method === "POST" && path === "/v1/admin/notifications/test") {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;

      const sent = await dispatchAdminPhoneAlert(
        env,
        "Andromeda Test Alert",
        "Direct phone push alerts are connected! Tap any future alert to accept or decline a code request.",
        `${url.origin}/admin/phone`,
        "andromeda-test"
      );
      if (!sent.delivered) {
        return errorResponse(
          sent.error ?? `No phone is paired yet. Open ${url.origin}/admin/phone on your phone to enable push alerts.`,
          400
        );
      }
      return jsonResponse({ ok: true, channel: sent.channel, sentCount: sent.sentCount ?? 1 });
    }

    // ── Admin Approve / Decline Pending Request From In-App Admin Panel ──────
    const adminReqMatch = path.match(/^\/v1\/admin\/requests\/([^/]+)\/(approve|decline)$/);
    if (method === "POST" && adminReqMatch) {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;

      const reqId = decodeURIComponent(adminReqMatch[1]);
      const action = adminReqMatch[2];
      const reqRow = await env.DB.prepare("SELECT * FROM code_requests WHERE id = ?")
        .bind(reqId)
        .first<CodeRequestRow>();
      if (!reqRow) {
        return errorResponse("Request not found.", 404);
      }
      if (reqRow.status !== "pending") {
        return errorResponse("This request has already been handled.", 409);
      }

      if (action === "decline") {
        await env.DB.prepare(
          "UPDATE code_requests SET status = 'declined', action_token_hash = NULL, resolved_at = ? WHERE id = ?"
        )
          .bind(Date.now(), reqId)
          .run();
        return jsonResponse({ ok: true });
      }

      const body = await readJsonBody<{ username?: string }>(request);
      const approved = await approveCodeRequestInternal(env, reqRow, body?.username);
      return jsonResponse({
        ok: true,
        code: approved.code,
        user: approved.user,
        isExistingUser: approved.isExistingUser,
      });
    }

    // ── Admin Save/Update TorBox Streaming Key in Cloud Vault ────────────────
    if (method === "POST" && path === "/v1/admin/torbox-key") {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;

      const body = await readJsonBody<{ apiKey?: string }>(request);
      const apiKey = (body?.apiKey ?? "").trim();
      if (!apiKey) {
        return errorResponse("TorBox API key cannot be empty.", 400);
      }
      if (!env.VAULT_ENCRYPTION_KEY) {
        return errorResponse("Server VAULT_ENCRYPTION_KEY secret is not configured.", 500);
      }

      const now = Date.now();
      await setVaultValue(env, "torbox_api_key", apiKey, now);
      return jsonResponse({ ok: true, hasTorboxKey: true, torboxUpdatedAt: now });
    }

    // ── Admin Create New Viewer Account + First One-Time Invite Code ─────────
    if (method === "POST" && path === "/v1/admin/users") {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;

      const body = await readJsonBody<{ username?: string; avatarColorHex?: string; avatarId?: string | null }>(request);
      const username = (body?.username ?? "").trim();
      if (username.length < 2 || username.length > 32) {
        return errorResponse("Username must be between 2 and 32 characters.", 400);
      }
      const color = (body?.avatarColorHex ?? "#8AB4F8").trim() || "#8AB4F8";
      const avatarId = sanitizeAvatarId(body?.avatarId);

      const existing = await env.DB.prepare(
        "SELECT id FROM users WHERE username = ? COLLATE NOCASE"
      )
        .bind(username)
        .first<{ id: string }>();
      if (existing) {
        return errorResponse(`A viewer named "${username}" already exists.`, 409, "duplicate_username");
      }

      await ensureUsersAvatarColumn(env);
      const now = Date.now();
      const userId = randomId("usr", 8);
      await env.DB.prepare(
        "INSERT INTO users (id, username, avatar_id, avatar_color, avatar_image_url, role, status, profile_state_json, encrypted_secrets_json, last_code_generated_at, last_redeemed_at, last_synced_at, created_at, updated_at) VALUES (?, ?, ?, ?, NULL, 'viewer', 'active', '{}', '', ?, NULL, NULL, ?, ?)"
      )
        .bind(userId, username, avatarId, color, now, now, now)
        .run();

      const { codeDisplay } = await createUniqueInviteCode(env, userId, "initial", now);
      const userRow = await env.DB.prepare("SELECT * FROM users WHERE id = ?")
        .bind(userId)
        .first<UserRow>();

      return jsonResponse(
        {
          ok: true,
          code: codeDisplay,
          user: userRow ? await buildManagedUserDto(env, userRow) : null,
        },
        201
      );
    }

    // ── Admin Generate Fresh One-Time Code for Existing User ─────────────────
    const genCodeMatch = path.match(/^\/v1\/admin\/users\/([^/]+)\/generate-code$/);
    if (method === "POST" && genCodeMatch) {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;

      const userId = decodeURIComponent(genCodeMatch[1]);
      const userRow = await env.DB.prepare("SELECT * FROM users WHERE id = ? AND role = 'viewer'")
        .bind(userId)
        .first<UserRow>();
      if (!userRow) {
        return errorResponse("User not found.", 404);
      }

      const now = Date.now();
      if (userRow.status !== "active") {
        await env.DB.prepare("UPDATE users SET status = 'active', updated_at = ? WHERE id = ?")
          .bind(now, userId)
          .run();
      }
      const { codeDisplay } = await createUniqueInviteCode(env, userId, "relogin", now);
      const updated = await env.DB.prepare("SELECT * FROM users WHERE id = ?")
        .bind(userId)
        .first<UserRow>();

      return jsonResponse({
        ok: true,
        code: codeDisplay,
        lastCodeGeneratedAt: now,
        user: updated ? await buildManagedUserDto(env, updated) : null,
      });
    }

    // ── Admin Rename User (Bypasses Cooldown, Strict Admin RBAC) ──────────────
    const adminRenameMatch = path.match(/^\/(?:v1\/)?admin\/users\/([^/]+)\/username$/);
    if (method === "PATCH" && adminRenameMatch) {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;

      await ensureUsersAvatarColumn(env);
      const userId = decodeURIComponent(adminRenameMatch[1]);
      const body = await readJsonBody<{ username?: unknown }>(request);
      const checked = validateStrictUsername(body?.username);
      if (!checked.ok) {
        return errorResponse(checked.error, 400, "invalid_username");
      }

      const target = await env.DB.prepare("SELECT * FROM users WHERE id = ?")
        .bind(userId)
        .first<UserRow>();
      if (!target) {
        return errorResponse("User not found.", 404, "not_found");
      }

      const duplicate = await env.DB.prepare(
        "SELECT id FROM users WHERE LOWER(username) = LOWER(?) AND id != ?"
      )
        .bind(checked.username, userId)
        .first<{ id: string }>();
      if (duplicate) {
        return errorResponse(`Username "${checked.username}" is already taken.`, 409, "duplicate_username");
      }

      const now = Date.now();
      await env.DB.prepare("UPDATE users SET username = ?, updated_at = ? WHERE id = ?")
        .bind(checked.username, now, userId)
        .run();

      const updated = await env.DB.prepare("SELECT * FROM users WHERE id = ?")
        .bind(userId)
        .first<UserRow>();

      return jsonResponse({
        ok: true,
        user: updated ? await buildManagedUserDto(env, updated) : null,
      });
    }

    // ── Admin Update User Permissions (e.g. can_host_watch_party) ─────────────
    const adminPermsMatch = path.match(/^\/(?:v1\/)?admin\/users\/([^/]+)\/permissions$/);
    if (method === "PATCH" && adminPermsMatch) {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;

      await ensureUsersAvatarColumn(env);
      const userId = decodeURIComponent(adminPermsMatch[1]);
      const body = await readJsonBody<{ canHostWatchParty?: unknown; can_host_watch_party?: unknown }>(request);
      const rawFlag = body?.canHostWatchParty ?? body?.can_host_watch_party;
      if (typeof rawFlag !== "boolean") {
        return errorResponse("canHostWatchParty boolean is required.", 400, "invalid_payload");
      }

      const target = await env.DB.prepare("SELECT * FROM users WHERE id = ?")
        .bind(userId)
        .first<UserRow>();
      if (!target) {
        return errorResponse("User not found.", 404, "not_found");
      }

      const now = Date.now();
      const value = target.role === "admin" ? 1 : rawFlag ? 1 : 0;
      await env.DB.prepare(
        "UPDATE users SET can_host_watch_party = ?, updated_at = ? WHERE id = ?"
      )
        .bind(value, now, userId)
        .run();

      const updated = await env.DB.prepare("SELECT * FROM users WHERE id = ?")
        .bind(userId)
        .first<UserRow>();

      return jsonResponse({
        ok: true,
        user: updated ? await buildManagedUserDto(env, updated) : null,
      });
    }

    // ── Watch Together: Create Room (Admin or can_host_watch_party=1 ONLY) ───
    if (method === "POST" && (path === "/watch-party/create" || path === "/v1/watch-party/create")) {
      const auth = await requireSession(request, env);
      if ("response" in auth) return auth.response;

      await ensureUsersAvatarColumn(env);
      await ensureWatchPartiesTable(env);

      const userRow = await env.DB.prepare("SELECT * FROM users WHERE id = ?")
        .bind(auth.session.user_id)
        .first<UserRow>();
      const canHost =
        auth.session.role === "admin" ||
        (userRow !== null && userRow.status === "active" && Boolean(userRow.can_host_watch_party));
      if (!canHost) {
        return errorResponse(
          "You do not have permission to host Watch Parties. Ask your Admin to enable it.",
          403,
          "watch_party_forbidden"
        );
      }

      if (!env.WATCH_PARTY_ROOMS) {
        return errorResponse("Watch Party Durable Object binding is not configured.", 503, "not_configured");
      }

      const body = await readJsonBody<{
        mediaType?: string;
        tmdbId?: string;
        imdbId?: string;
        season?: number;
        episode?: number;
        title?: string;
        episodeTitle?: string;
        posterUrl?: string;
        backdropUrl?: string;
        streamUrl?: string;
        streamTitle?: string;
        guestStreamUrls?: string[];
        allowGuestControls?: boolean;
        allowAccountMembers?: boolean;
        positionSec?: number;
        startInLobby?: boolean;
      }>(request);

      const title = (body?.title ?? "").trim().slice(0, 180);
      const streamUrl = (body?.streamUrl ?? "").trim();
      if (!title || !streamUrl) {
        return errorResponse("Title and stream URL are required to start a Watch Party.", 400, "invalid_payload");
      }

      const now = Date.now();
      const expiresAt = now + WATCH_PARTY_TTL_MS;
      const hostName = userRow?.username?.trim() || (auth.session.role === "admin" ? "Admin" : "Host");
      const mediaType = (body?.mediaType ?? "MOVIE").toUpperCase() === "SERIES" ? "SERIES" : "MOVIE";
      const tmdbId = (body?.tmdbId ?? "").trim().slice(0, 40);
      const imdbId = (body?.imdbId ?? "").trim().slice(0, 40);
      const season = Math.max(0, Number(body?.season) || 0);
      const episode = Math.max(0, Number(body?.episode) || 0);
      const episodeTitle = (body?.episodeTitle ?? "").trim().slice(0, 180);
      const posterUrl = (body?.posterUrl ?? "").trim().slice(0, 500);
      const backdropUrl = (body?.backdropUrl ?? "").trim().slice(0, 500);
      const streamTitle = (body?.streamTitle ?? "").trim().slice(0, 180);
      const guestStreamUrlsList: string[] = [];
      if (Array.isArray(body?.guestStreamUrls)) {
        const seenGuest = new Set<string>([streamUrl]);
        for (const raw of body.guestStreamUrls) {
          if (guestStreamUrlsList.length >= 5) break;
          if (typeof raw !== "string") continue;
          const cleaned = raw.trim();
          if (!cleaned || seenGuest.has(cleaned)) continue;
          const ssrf = isSsrfSafeHttpUrl(cleaned);
          if (!ssrf.ok || !isAllowedTorBoxHost(ssrf.parsed.hostname)) continue;
          seenGuest.add(cleaned);
          guestStreamUrlsList.push(cleaned);
        }
      }
      const guestStreamUrlsJson = JSON.stringify(guestStreamUrlsList);
      const allowGuestControls = Boolean(body?.allowGuestControls);
      const allowAccountMembers = Boolean(body?.allowAccountMembers);
      const startInLobby = body?.startInLobby === true;
      const initialPos = startInLobby ? 0 : Math.max(0, Number(body?.positionSec) || 0);

      let roomCode = generateWatchPartyCode();
      for (let attempt = 0; attempt < 5; attempt++) {
        const existing = await env.DB.prepare(
          "SELECT room_code FROM watch_parties WHERE room_code = ? AND ended_at IS NULL AND expires_at > ?"
        )
          .bind(roomCode, now)
          .first<{ room_code: string }>();
        if (!existing) break;
        roomCode = generateWatchPartyCode();
      }

      await env.DB.prepare(
        `INSERT OR REPLACE INTO watch_parties (
          room_code, host_user_id, host_name, media_type, tmdb_id, imdb_id, season, episode,
          title, episode_title, poster_url, backdrop_url, stream_url, stream_title, guest_stream_urls,
          allow_guest_controls, allow_account_members, created_at, expires_at, ended_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NULL)`
      )
        .bind(
          roomCode,
          auth.session.user_id,
          hostName,
          mediaType,
          tmdbId,
          imdbId,
          season,
          episode,
          title,
          episodeTitle,
          posterUrl,
          backdropUrl,
          streamUrl,
          streamTitle,
          guestStreamUrlsJson,
          allowGuestControls ? 1 : 0,
          allowAccountMembers ? 1 : 0,
          now,
          expiresAt
        )
        .run();

      const roomState: WatchPartyRoomState = {
        roomCode,
        hostUserId: auth.session.user_id,
        hostName,
        mediaType,
        tmdbId,
        imdbId,
        season,
        episode,
        title,
        episodeTitle,
        posterUrl,
        backdropUrl,
        streamUrl,
        streamTitle,
        phase: startInLobby ? "lobby" : "playing",
        isPlaying: !startInLobby,
        positionSec: initialPos,
        updatedAt: now,
        playbackRate: 1.0,
        revision: 1,
        updatedBy: auth.session.user_id,
        allowGuestControls,
        allowAccountMembers,
        expiresAt,
        ended: false,
        bufferingPauseBy: null,
        bufferingPauseUntil: 0,
        chatMessages: [],
      };

      const doId = env.WATCH_PARTY_ROOMS.idFromName(roomCode);
      const stub = env.WATCH_PARTY_ROOMS.get(doId);
      await stub.fetch("https://watch-party.internal/init", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(roomState),
      });

      const bearerToken = request.headers.get("Authorization")?.replace(/^Bearer\s+/i, "").trim() ?? "";
      return jsonResponse(
        {
          ok: true,
          roomCode,
          wsToken: bearerToken,
          phase: roomState.phase,
          expiresAt,
          allowGuestControls,
          allowAccountMembers,
        },
        201
      );
    }

    // ── Watch Together: Active Public-to-Friends Rooms (Authenticated Only) ──
    if (method === "GET" && (path === "/watch-party/active" || path === "/v1/watch-party/active")) {
      const auth = await requireSession(request, env);
      if ("response" in auth) return auth.response;

      await ensureWatchPartiesTable(env);
      const now = Date.now();
      const res = await env.DB.prepare(
        `SELECT room_code, host_name, media_type, tmdb_id, imdb_id, season, episode, title, episode_title,
                poster_url, allow_guest_controls, created_at, expires_at
         FROM watch_parties
         WHERE ended_at IS NULL AND expires_at > ? AND allow_account_members = 1
         ORDER BY created_at DESC
         LIMIT 15`
      )
        .bind(now)
        .all<WatchPartyRow>();

      const rooms = (res.results ?? []).map((r) => ({
        roomCode: r.room_code,
        hostName: r.host_name,
        mediaType: r.media_type,
        tmdbId: r.tmdb_id,
        imdbId: r.imdb_id,
        season: Number(r.season) || 0,
        episode: Number(r.episode) || 0,
        title: r.title,
        episodeTitle: r.episode_title,
        posterUrl: r.poster_url,
        allowGuestControls: Boolean(r.allow_guest_controls),
        createdAt: Number(r.created_at) || 0,
        expiresAt: Number(r.expires_at) || 0,
      }));
      return jsonResponse({ ok: true, rooms });
    }

    // ── Watch Together: Join Room (Public Rate-Limited Guest OR Signed-In Member) ─
    if (method === "POST" && (path === "/watch-party/join" || path === "/v1/watch-party/join")) {
      const ip = request.headers.get("CF-Connecting-IP") || "unknown";
      const now = Date.now();
      const rl = watchPartyJoinRateMap.get(ip);
      if (rl && now < rl.resetAt && rl.count >= 25) {
        return errorResponse("Too many join attempts. Please wait a minute.", 429, "rate_limited");
      }
      if (!rl || now >= rl.resetAt) {
        watchPartyJoinRateMap.set(ip, { count: 1, resetAt: now + 60_000 });
      } else {
        rl.count += 1;
      }

      await ensureWatchPartiesTable(env);
      const body = await readJsonBody<{ roomCode?: string; guestName?: string; client?: string }>(request);
      const isWebClient = (body?.client ?? "").trim().toLowerCase() === "web";
      const roomCode = (body?.roomCode ?? "").trim().toUpperCase().replace(/[^A-Z0-9]/g, "");
      if (roomCode.length !== 6) {
        return errorResponse("Please enter a valid 6-character room code.", 400, "invalid_room_code");
      }

      const row = await env.DB.prepare(
        "SELECT * FROM watch_parties WHERE room_code = ? AND ended_at IS NULL AND expires_at > ?"
      )
        .bind(roomCode, now)
        .first<WatchPartyRow>();
      if (!row) {
        return errorResponse("Watch Party not found or already ended.", 404, "room_not_found");
      }

      // Check if caller is an authenticated Andromeda member
      const authHeader = request.headers.get("Authorization")?.trim() ?? "";
      let isGuest = true;
      let displayName = (body?.guestName ?? "").trim().slice(0, 28);
      let wsToken = "";
      let isHost = false;

      if (authHeader.toLowerCase().startsWith("bearer ")) {
        const authCheck = await requireSession(request, env);
        if (!("response" in authCheck)) {
          isGuest = false;
          isHost = authCheck.session.user_id === row.host_user_id;
          const memberRow = await env.DB.prepare("SELECT username FROM users WHERE id = ?")
            .bind(authCheck.session.user_id)
            .first<{ username: string }>();
          displayName = displayName || memberRow?.username || (authCheck.session.role === "admin" ? "Admin" : "Member");
          wsToken = authHeader.replace(/^Bearer\s+/i, "").trim();
        }
      }

      if (isGuest) {
        if (displayName.length < 2) {
          return errorResponse("Please enter a guest name (at least 2 characters).", 400, "invalid_guest_name");
        }
        const mediaKey = `${row.media_type}:${row.tmdb_id || row.imdb_id || row.title}:S${row.season}E${row.episode}`;
        wsToken = await signWatchPartyGuestToken(
          {
            role: "guest",
            roomCode: row.room_code,
            mediaKey,
            guestName: displayName,
            pid: randomId("gst", 6),
            exp: row.expires_at,
          },
          env.VAULT_ENCRYPTION_KEY
        );
      }

      // Sign a scoped single-stream proxy URL for guests (never exposes raw debrid keys or other catalog items)
      const roomStreamUrl = isGuest
        ? `${url.origin}/v1/watch-party/${encodeURIComponent(row.room_code)}/stream?token=${encodeURIComponent(wsToken)}`
        : row.stream_url;

      let scopedStreamUrl = roomStreamUrl;
      let fallbackStreamUrls: string[] = [];

      // Browser <video> cannot decode 4K Dolby Vision / HDR10 MKV streams that desktop/TV mpv plays.
      // Prefer host-supplied browser-friendly streams (fetched from the host's residential IP, zero WAF block),
      // falling back to server-side addon lookup for older host builds.
      if (isGuest && isWebClient) {
        const guestTtlMs = Math.max(60_000, row.expires_at - now);
        const hostSupplied = await signHostSuppliedGuestStreams(row, env, url.origin, guestTtlMs);
        const webCandidates = hostSupplied.length > 0
          ? hostSupplied
          : await resolveBrowserFriendlyWatchPartyStreams(row, env, url.origin, guestTtlMs);
        if (webCandidates.length > 0) {
          const hostLooksBrowserReady = isHostStreamLikelyBrowserCompatible(row.stream_url, row.stream_title);
          if (hostLooksBrowserReady) {
            scopedStreamUrl = roomStreamUrl;
            fallbackStreamUrls = webCandidates;
          } else {
            scopedStreamUrl = webCandidates[0];
            fallbackStreamUrls = [...webCandidates.slice(1), roomStreamUrl];
          }
        }
      }

      // Fetch live authoritative playback snapshot from Durable Object so late joiners land at exact room time
      let livePhase: "lobby" | "playing" = "playing";
      let liveIsPlaying = true;
      let livePositionSeconds = 0;
      let liveUpdatedAtMs = now;
      let liveServerNowMs = now;
      let livePlaybackRate = 1.0;
      let liveRevision = 1;
      let liveUpdatedBy = row.host_user_id;
      let liveAllowGuestControls = Boolean(row.allow_guest_controls);
      let liveBufferingPauseBy: string | null = null;
      let liveChatMessages: unknown[] = [];
      if (env.WATCH_PARTY_ROOMS) {
        try {
          const doId = env.WATCH_PARTY_ROOMS.idFromName(row.room_code);
          const stub = env.WATCH_PARTY_ROOMS.get(doId);
          const stateResp = await stub.fetch("https://watch-party.internal/state");
          if (stateResp.ok) {
            const snap = (await stateResp.json()) as {
              ok?: boolean;
              phase?: string;
              isPlaying?: boolean;
              positionSeconds?: number;
              positionSec?: number;
              updatedAtMs?: number;
              serverNowMs?: number;
              playbackRate?: number;
              revision?: number;
              updatedBy?: string;
              allowGuestControls?: boolean;
              bufferingPauseBy?: string | null;
              chatMessages?: unknown[];
            };
            if (snap.ok) {
              if (snap.phase === "lobby" || snap.phase === "playing") livePhase = snap.phase;
              if (typeof snap.isPlaying === "boolean") liveIsPlaying = snap.isPlaying;
              if (typeof snap.positionSeconds === "number") livePositionSeconds = snap.positionSeconds;
              else if (typeof snap.positionSec === "number") livePositionSeconds = snap.positionSec;
              if (typeof snap.updatedAtMs === "number") liveUpdatedAtMs = snap.updatedAtMs;
              if (typeof snap.serverNowMs === "number") liveServerNowMs = snap.serverNowMs;
              if (typeof snap.playbackRate === "number" && snap.playbackRate > 0) livePlaybackRate = snap.playbackRate;
              if (typeof snap.revision === "number") liveRevision = snap.revision;
              if (typeof snap.updatedBy === "string") liveUpdatedBy = snap.updatedBy;
              if (typeof snap.allowGuestControls === "boolean") liveAllowGuestControls = snap.allowGuestControls;
              liveBufferingPauseBy = snap.bufferingPauseBy ?? null;
              if (Array.isArray(snap.chatMessages)) liveChatMessages = snap.chatMessages;
            }
          }
        } catch {
          // Safe fallback to defaults if DO cold-start read fails; WebSocket state snapshot corrects on connect
        }
      }

      return jsonResponse({
        ok: true,
        roomCode: row.room_code,
        wsToken,
        isGuest,
        isHost,
        displayName,
        hostName: row.host_name,
        mediaType: row.media_type,
        tmdbId: row.tmdb_id,
        imdbId: row.imdb_id,
        season: Number(row.season) || 0,
        episode: Number(row.episode) || 0,
        title: row.title,
        episodeTitle: row.episode_title,
        posterUrl: row.poster_url,
        backdropUrl: row.backdrop_url,
        streamUrl: scopedStreamUrl,
        fallbackStreamUrls,
        streamTitle: row.stream_title,
        allowGuestControls: liveAllowGuestControls,
        allowAccountMembers: Boolean(row.allow_account_members),
        expiresAt: Number(row.expires_at) || 0,
        phase: livePhase,
        chatMessages: liveChatMessages,
        isPlaying: liveIsPlaying,
        positionSec: livePositionSeconds,
        positionSeconds: livePositionSeconds,
        updatedAtMs: liveUpdatedAtMs,
        serverNowMs: liveServerNowMs,
        playbackRate: livePlaybackRate,
        revision: liveRevision,
        updatedBy: liveUpdatedBy,
        bufferingPauseBy: liveBufferingPauseBy,
      });
    }

    // ── Watch Together: WebSocket Upgrade into WatchPartyRoom DO ─────────────
    const wpWsMatch = path.match(/^\/(?:v1\/)?watch-party\/([A-Za-z0-9]{6})\/ws$/);
    if (method === "GET" && wpWsMatch) {
      if (!env.WATCH_PARTY_ROOMS) {
        return errorResponse("Watch Party Durable Object not configured.", 503);
      }
      await ensureWatchPartiesTable(env);
      const roomCode = wpWsMatch[1].toUpperCase();
      const token =
        url.searchParams.get("token")?.trim() ||
        request.headers.get("Authorization")?.replace(/^Bearer\s+/i, "").trim() ||
        "";
      if (!token) {
        return errorResponse("Authentication token required.", 401);
      }

      const now = Date.now();
      const row = await env.DB.prepare(
        "SELECT * FROM watch_parties WHERE room_code = ? AND ended_at IS NULL AND expires_at > ?"
      )
        .bind(roomCode, now)
        .first<WatchPartyRow>();
      if (!row) {
        return errorResponse("Watch Party not found or ended.", 410);
      }

      let pid = "";
      let name = "Guest";
      let isHost = false;
      let isGuest = false;

      if (token.startsWith("wpg.")) {
        const claims = await verifyWatchPartyGuestToken(token, env.VAULT_ENCRYPTION_KEY);
        if (!claims || claims.roomCode !== roomCode) {
          return errorResponse("Invalid or expired guest token for this room.", 403);
        }
        pid = claims.pid;
        name = claims.guestName;
        isGuest = true;
      } else {
        const authReq = new Request(request.url, {
          headers: { Authorization: `Bearer ${token}` },
        });
        const auth = await requireSession(authReq, env);
        if ("response" in auth) return auth.response;
        pid = auth.session.user_id;
        isHost = auth.session.user_id === row.host_user_id;
        const memberRow = await env.DB.prepare("SELECT username FROM users WHERE id = ?")
          .bind(auth.session.user_id)
          .first<{ username: string }>();
        name = memberRow?.username || (auth.session.role === "admin" ? "Admin" : "Member");
      }

      const doId = env.WATCH_PARTY_ROOMS.idFromName(roomCode);
      const stub = env.WATCH_PARTY_ROOMS.get(doId);
      const doUrl = new URL("https://watch-party.internal/ws");
      doUrl.searchParams.set("pid", pid);
      doUrl.searchParams.set("name", name);
      doUrl.searchParams.set("host", isHost ? "1" : "0");
      doUrl.searchParams.set("guest", isGuest ? "1" : "0");
      return stub.fetch(doUrl.toString(), request);
    }

    // ── Watch Together: Scoped Single-Media Stream Proxy for Guests ──────────
    const wpStreamMatch = path.match(/^\/(?:v1\/)?watch-party\/([A-Za-z0-9]{6})\/stream$/);
    if ((method === "GET" || method === "HEAD") && wpStreamMatch) {
      await ensureWatchPartiesTable(env);
      const roomCode = wpStreamMatch[1].toUpperCase();
      const token =
        url.searchParams.get("token")?.trim() ||
        request.headers.get("Authorization")?.replace(/^Bearer\s+/i, "").trim() ||
        "";
      const claims = await verifyWatchPartyGuestToken(token, env.VAULT_ENCRYPTION_KEY);
      if (!claims || claims.roomCode !== roomCode) {
        return errorResponse("Forbidden: invalid or mismatched Watch Party guest token.", 403);
      }
      const now = Date.now();
      const row = await env.DB.prepare(
        "SELECT stream_url, ended_at, expires_at FROM watch_parties WHERE room_code = ?"
      )
        .bind(roomCode)
        .first<{ stream_url: string; ended_at: number | null; expires_at: number }>();
      if (!row || row.ended_at !== null || now >= row.expires_at || !row.stream_url) {
        return errorResponse("Watch Party has ended.", 403);
      }

      // Forward Range/HTTP stream strictly for this room's single streamUrl
      const signedTok = await signStreamToken({ u: row.stream_url, k: "torbox" }, env.VAULT_ENCRYPTION_KEY);
      const proxyUrl = buildProxiedStreamUrl(url.origin, signedTok);
      const proxyHeaders = new Headers();
      const rangeHeader = request.headers.get("Range");
      if (rangeHeader) proxyHeaders.set("Range", rangeHeader);
      const clientUa = request.headers.get("User-Agent");
      if (clientUa) proxyHeaders.set("User-Agent", clientUa);
      const proxyReq = new Request(proxyUrl, { method, headers: proxyHeaders });
      return handleProxiedStreamRequest(proxyReq, url.origin, env.VAULT_ENCRYPTION_KEY);
    }

    // ── Watch Together: End Room (Host or Admin Only) ────────────────────────
    const wpEndMatch = path.match(/^\/(?:v1\/)?watch-party\/([A-Za-z0-9]{6})\/end$/);
    if (method === "POST" && wpEndMatch) {
      const auth = await requireSession(request, env);
      if ("response" in auth) return auth.response;

      await ensureWatchPartiesTable(env);
      const roomCode = wpEndMatch[1].toUpperCase();
      const row = await env.DB.prepare("SELECT host_user_id FROM watch_parties WHERE room_code = ?")
        .bind(roomCode)
        .first<{ host_user_id: string }>();
      if (!row) {
        return errorResponse("Watch Party not found.", 404);
      }
      if (auth.session.role !== "admin" && auth.session.user_id !== row.host_user_id) {
        return errorResponse("Only the host or Admin can end this Watch Party.", 403);
      }

      const now = Date.now();
      await env.DB.prepare("UPDATE watch_parties SET ended_at = ? WHERE room_code = ?")
        .bind(now, roomCode)
        .run();

      if (env.WATCH_PARTY_ROOMS) {
        const doId = env.WATCH_PARTY_ROOMS.idFromName(roomCode);
        const stub = env.WATCH_PARTY_ROOMS.get(doId);
        await stub.fetch("https://watch-party.internal/end", { method: "POST" }).catch(() => {});
      }

      return jsonResponse({ ok: true, roomCode });
    }

    // ── Admin Broadcast Announcements (Wired to Notification Center 'From Admin') ──
    if (method === "GET" && (path === "/announcements" || path === "/v1/announcements")) {
      const auth = await requireSession(request, env);
      if ("response" in auth) return auth.response;

      await ensureAnnouncementsTable(env);
      const res = await env.DB.prepare(
        "SELECT id, title, message, created_by, created_at, active FROM admin_announcements WHERE active = 1 ORDER BY created_at DESC LIMIT 20"
      ).all<AdminAnnouncementRow>();

      const announcements = (res.results ?? []).map((row) => ({
        id: row.id,
        title: row.title,
        message: row.message,
        createdBy: row.created_by || "Admin",
        createdAt: Number(row.created_at) || 0,
      }));
      return jsonResponse({ ok: true, announcements });
    }

    if (method === "GET" && (path === "/admin/announcements" || path === "/v1/admin/announcements")) {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;

      await ensureAnnouncementsTable(env);
      const res = await env.DB.prepare(
        "SELECT id, title, message, created_by, created_at, active FROM admin_announcements WHERE active = 1 ORDER BY created_at DESC LIMIT 50"
      ).all<AdminAnnouncementRow>();

      const announcements = (res.results ?? []).map((row) => ({
        id: row.id,
        title: row.title,
        message: row.message,
        createdBy: row.created_by || "Admin",
        createdAt: Number(row.created_at) || 0,
      }));
      return jsonResponse({ ok: true, announcements });
    }

    if (method === "POST" && (path === "/admin/announcements" || path === "/v1/admin/announcements")) {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;

      await ensureAnnouncementsTable(env);
      const body = await readJsonBody<{ title?: unknown; message?: unknown }>(request);
      const title = typeof body?.title === "string" ? body.title.trim().slice(0, 120) : "";
      const message = typeof body?.message === "string" ? body.message.trim().slice(0, 1000) : "";
      if (!title || !message) {
        return errorResponse("Both title and message are required.", 400, "invalid_payload");
      }

      const id = randomId("ann", 8);
      const now = Date.now();
      await env.DB.prepare(
        "INSERT INTO admin_announcements (id, title, message, created_by, created_at, active) VALUES (?, ?, ?, 'Admin', ?, 1)"
      )
        .bind(id, title, message, now)
        .run();

      return jsonResponse(
        {
          ok: true,
          announcement: { id, title, message, createdBy: "Admin", createdAt: now },
        },
        201
      );
    }

    const deleteAnnouncementMatch = path.match(/^\/(?:v1\/)?admin\/announcements\/([^/]+)$/);
    if (method === "DELETE" && deleteAnnouncementMatch) {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;

      await ensureAnnouncementsTable(env);
      const annId = decodeURIComponent(deleteAnnouncementMatch[1]);
      await env.DB.prepare("DELETE FROM admin_announcements WHERE id = ?").bind(annId).run();
      return jsonResponse({ ok: true, id: annId });
    }

    const titleAdminResponse = await handleTitleAdminOverridesRoute(request, path, {
      db: env.DB,
      requireSession: (req, role) => requireSession(req, env, role),
      readJsonBody,
      jsonResponse,
      errorResponse,
      randomId,
    });
    if (titleAdminResponse) return titleAdminResponse;

    // ── Hidden Catalog Titles (Live Zero-Update Blocklist Across All Clients) ─
    if (method === "GET" && (path === "/catalog/hidden-titles" || path === "/v1/catalog/hidden-titles")) {
      const customRules = await loadCustomHiddenCatalogRules(env);
      return jsonResponse({
        ok: true,
        rules: [...BUILTIN_HIDDEN_CATALOG_RULES, ...customRules],
      });
    }

    if (method === "GET" && (path === "/admin/hidden-titles" || path === "/v1/admin/hidden-titles")) {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;

      const rules = await loadCustomHiddenCatalogRules(env);
      return jsonResponse({ ok: true, rules });
    }

    if (method === "POST" && (path === "/admin/hidden-titles" || path === "/v1/admin/hidden-titles")) {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;

      await ensureHiddenTitlesTable(env);
      const body = await readJsonBody<{
        title?: unknown;
        tmdbId?: unknown;
        imdbId?: unknown;
        mediaType?: unknown;
        reason?: unknown;
      }>(request);
      const title = typeof body?.title === "string" ? body.title.trim().slice(0, 160) : "";
      const tmdbId =
        typeof body?.tmdbId === "string"
          ? body.tmdbId.trim().replace(/^tmdb:/i, "").replace(/[^0-9]/g, "").slice(0, 24)
          : "";
      const imdbId =
        typeof body?.imdbId === "string" && /^tt\d+$/i.test(body.imdbId.trim())
          ? body.imdbId.trim().toLowerCase().slice(0, 24)
          : "";
      const rawMediaType = typeof body?.mediaType === "string" ? body.mediaType.trim().toLowerCase() : "";
      const mediaType =
        rawMediaType === "movie" || rawMediaType === "series" || rawMediaType === "tv"
          ? rawMediaType === "tv"
            ? "series"
            : rawMediaType
          : "";
      const reason = typeof body?.reason === "string" ? body.reason.trim().slice(0, 240) : "";

      if (!title && !tmdbId && !imdbId) {
        return errorResponse("Provide a title, TMDB ID, or IMDb ID to hide.", 400, "invalid_payload");
      }

      const id = randomId("hid", 8);
      const now = Date.now();
      await env.DB.prepare(
        "INSERT INTO hidden_catalog_titles (id, tmdb_id, imdb_id, title, media_type, reason, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)"
      )
        .bind(id, tmdbId, imdbId, title, mediaType, reason, now)
        .run();
      hiddenTitlesCache = null;

      return jsonResponse(
        {
          ok: true,
          rule: { id, tmdbId, imdbId, title, mediaType, reason, createdAt: now, builtIn: false },
        },
        201
      );
    }

    const deleteHiddenTitleMatch = path.match(/^\/(?:v1\/)?admin\/hidden-titles\/([^/]+)$/);
    if (method === "DELETE" && deleteHiddenTitleMatch) {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;

      await ensureHiddenTitlesTable(env);
      const ruleId = decodeURIComponent(deleteHiddenTitleMatch[1]);
      await env.DB.prepare("DELETE FROM hidden_catalog_titles WHERE id = ?").bind(ruleId).run();
      hiddenTitlesCache = null;
      return jsonResponse({ ok: true, id: ruleId });
    }

    // ── User Self-Service Username Change (Strict 14-Day Cooldown) ────────────
    if (method === "PATCH" && (path === "/profile/username" || path === "/v1/profile/username")) {
      const auth = await requireSession(request, env);
      if ("response" in auth) return auth.response;

      await ensureUsersAvatarColumn(env);
      const body = await readJsonBody<{ username?: unknown }>(request);
      const checked = validateStrictUsername(body?.username);
      if (!checked.ok) {
        return errorResponse(checked.error, 400, "invalid_username");
      }

      const userRow = await env.DB.prepare("SELECT * FROM users WHERE id = ?")
        .bind(auth.session.user_id)
        .first<UserRow>();
      if (!userRow) {
        return errorResponse("Account not found.", 404, "not_found");
      }
      if (auth.session.role !== "admin" && userRow.status !== "active") {
        return errorResponse("Account disabled by Admin.", 403, "account_revoked");
      }

      if (userRow.username.toLowerCase() === checked.username.toLowerCase()) {
        return jsonResponse({
          ok: true,
          username: userRow.username,
          usernameChangedAt: userRow.username_changed_at ?? null,
          nextAllowedAt: userRow.username_changed_at
            ? userRow.username_changed_at + USERNAME_CHANGE_COOLDOWN_MS
            : null,
        });
      }

      const now = Date.now();
      if (auth.session.role !== "admin" && userRow.username_changed_at) {
        const nextAllowedAt = userRow.username_changed_at + USERNAME_CHANGE_COOLDOWN_MS;
        if (now < nextAllowedAt) {
          const remainingDays = Math.max(1, Math.ceil((nextAllowedAt - now) / (24 * 60 * 60 * 1000)));
          return jsonResponse(
            {
              ok: false,
              code: "username_cooldown",
              error: `You can change your username again in ${remainingDays} day${remainingDays === 1 ? "" : "s"}.`,
              nextAllowedAt,
              remainingDays,
            },
            429
          );
        }
      }

      const duplicate = await env.DB.prepare(
        "SELECT id FROM users WHERE LOWER(username) = LOWER(?) AND id != ?"
      )
        .bind(checked.username, userRow.id)
        .first<{ id: string }>();
      if (duplicate) {
        return errorResponse(`Username "${checked.username}" is already taken.`, 409, "duplicate_username");
      }

      await env.DB.prepare(
        "UPDATE users SET username = ?, username_changed_at = ?, updated_at = ? WHERE id = ?"
      )
        .bind(checked.username, now, now, userRow.id)
        .run();

      return jsonResponse({
        ok: true,
        username: checked.username,
        usernameChangedAt: now,
        nextAllowedAt: auth.session.role === "admin" ? null : now + USERNAME_CHANGE_COOLDOWN_MS,
      });
    }

    // ── Admin Revoke / Restore User Access ───────────────────────────────────
    const revokeMatch = path.match(/^\/v1\/admin\/users\/([^/]+)\/(revoke|restore)$/);
    if (method === "POST" && revokeMatch) {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;

      const userId = decodeURIComponent(revokeMatch[1]);
      const action = revokeMatch[2];
      const now = Date.now();

      const existing = await env.DB.prepare("SELECT id FROM users WHERE id = ? AND role = 'viewer'")
        .bind(userId)
        .first<{ id: string }>();
      if (!existing) {
        return errorResponse("User not found.", 404);
      }

      if (action === "revoke") {
        await env.DB.prepare("UPDATE users SET status = 'revoked', updated_at = ? WHERE id = ?")
          .bind(now, userId)
          .run();
        await env.DB.prepare(
          "UPDATE sessions SET revoked_at = ? WHERE user_id = ? AND revoked_at IS NULL"
        )
          .bind(now, userId)
          .run();
        await env.DB.prepare(
          "UPDATE invite_codes SET revoked_at = ? WHERE user_id = ? AND used_at IS NULL AND revoked_at IS NULL"
        )
          .bind(now, userId)
          .run();
      } else {
        await env.DB.prepare("UPDATE users SET status = 'active', updated_at = ? WHERE id = ?")
          .bind(now, userId)
          .run();
      }

      const updated = await env.DB.prepare("SELECT * FROM users WHERE id = ?")
        .bind(userId)
        .first<UserRow>();
      return jsonResponse({
        ok: true,
        user: updated ? await buildManagedUserDto(env, updated) : null,
      });
    }

    // ── Admin Delete User ────────────────────────────────────────────────────
    const deleteUserMatch = path.match(/^\/v1\/admin\/users\/([^/]+)$/);
    if (method === "DELETE" && deleteUserMatch) {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;

      const userId = decodeURIComponent(deleteUserMatch[1]);
      await env.DB.prepare("DELETE FROM sessions WHERE user_id = ?").bind(userId).run();
      await env.DB.prepare("DELETE FROM invite_codes WHERE user_id = ?").bind(userId).run();
      await env.DB.prepare("DELETE FROM users WHERE id = ? AND role = 'viewer'").bind(userId).run();
      return jsonResponse({ ok: true });
    }

    // ── Viewer Redeem One-Time-Only Invite Code ──────────────────────────────
    if (method === "POST" && path === "/v1/auth/redeem") {
      const body = await readJsonBody<{
        code?: string;
        mode?: string;
        deviceName?: string;
      }>(request);
      const rawCode = (body?.code ?? "").trim();
      if (!rawCode) {
        return errorResponse("Please enter your one-time invite code.", 400, "missing_code");
      }

      const normalized = normalizeInviteCode(rawCode);
      const codeHash = await sha256Hex(normalized);
      const codeRow = await env.DB.prepare(
        "SELECT id, user_id, code_hash, code_display, code_type, created_at, used_at, revoked_at FROM invite_codes WHERE code_hash = ?"
      )
        .bind(codeHash)
        .first<InviteCodeRow>();

      if (!codeRow) {
        return errorResponse(
          "Invalid access code. Please double-check your code or request one from your Admin.",
          404,
          "invalid_code"
        );
      }
      if (codeRow.used_at !== null) {
        return errorResponse(
          "This one-time code has already been used. Please ask your Admin to generate a new code.",
          409,
          "code_already_used"
        );
      }
      if (codeRow.revoked_at !== null) {
        return errorResponse(
          "This access code has expired or been replaced. Please ask your Admin for your latest code.",
          410,
          "code_revoked"
        );
      }

      const userRow = await env.DB.prepare("SELECT * FROM users WHERE id = ?")
        .bind(codeRow.user_id)
        .first<UserRow>();
      if (!userRow || userRow.status !== "active") {
        return errorResponse(
          "This account is currently disabled. Please contact your Admin.",
          403,
          "account_revoked"
        );
      }

      const now = Date.now();
      const masked = maskUsedInviteCode(codeRow.code_display);
      const burnRes = await env.DB.prepare(
        "UPDATE invite_codes SET used_at = ?, code_display = ? WHERE id = ? AND used_at IS NULL AND revoked_at IS NULL"
      )
        .bind(now, masked, codeRow.id)
        .run();

      if ((burnRes.meta?.changes ?? 0) !== 1) {
        return errorResponse(
          "This one-time code has already been used. Please ask your Admin to generate a new code.",
          409,
          "code_already_used"
        );
      }

      const wasPreviouslyActivated = userRow.last_redeemed_at !== null || userRow.last_synced_at !== null;
      await env.DB.prepare("UPDATE users SET last_redeemed_at = ?, updated_at = ? WHERE id = ?")
        .bind(now, now, userRow.id)
        .run();

      const sessionToken = randomTokenHex(32);
      const sessionHash = await sha256Hex(sessionToken);
      await env.DB.prepare(
        "INSERT INTO sessions (token_hash, user_id, role, device_name, created_at, last_seen_at, revoked_at) VALUES (?, ?, 'viewer', ?, ?, ?, NULL)"
      )
        .bind(sessionHash, userRow.id, (body?.deviceName ?? "Andromeda Client").slice(0, 80), now, now)
        .run();

      const vault = await getVaultTorboxKey(env);
      const decryptedSecretsRaw = userRow.encrypted_secrets_json
        ? await decryptSecret(userRow.encrypted_secrets_json, env.VAULT_ENCRYPTION_KEY)
        : "";

      let simklSecrets: Record<string, string> = {};
      if (decryptedSecretsRaw) {
        try {
          simklSecrets = JSON.parse(decryptedSecretsRaw) as Record<string, string>;
        } catch {
          simklSecrets = {};
        }
      }

      let profileState: Record<string, unknown> = {};
      try {
        profileState = JSON.parse(userRow.profile_state_json || "{}") as Record<string, unknown>;
      } catch {
        profileState = {};
      }

      return jsonResponse({
        ok: true,
        sessionToken,
        isReturningUser: wasPreviouslyActivated,
        user: {
          id: userRow.id,
          username: userRow.username,
          avatarId: sanitizeAvatarId(userRow.avatar_id),
          avatarColorHex: userRow.avatar_color,
          avatarImageUrl: userRow.avatar_image_url,
          usernameChangedAt: userRow.username_changed_at ?? null,
          canHostWatchParty: userRow.role === "admin" ? true : Boolean(userRow.can_host_watch_party),
          lastCodeGeneratedAt: userRow.last_code_generated_at,
          lastSyncedAt: userRow.last_synced_at,
        },
        torboxApiKey: vault.apiKey,
        profileState,
        simklSecrets,
      });
    }

    // ── Viewer or Admin Pull Latest Cloud State ──────────────────────────────
    if (method === "GET" && path === "/v1/me/state") {
      const auth = await requireSession(request, env);
      if ("response" in auth) return auth.response;

      await ensureUsersAvatarColumn(env);
      const vault = await getVaultTorboxKey(env);
      const userRow = await env.DB.prepare("SELECT * FROM users WHERE id = ?")
        .bind(auth.session.user_id)
        .first<UserRow>();

      if (!userRow) {
        if (auth.session.role === "admin") {
          return jsonResponse({
            ok: true,
            user: null,
            torboxApiKey: vault.apiKey,
            profileState: {},
            simklSecrets: {},
            hasSimklCredentials: false,
          });
        }
        return errorResponse("Account disabled by Admin.", 403, "account_revoked");
      }
      if (auth.session.role !== "admin" && userRow.status !== "active") {
        return errorResponse("Account disabled by Admin.", 403, "account_revoked");
      }

      const decryptedSecretsRaw = userRow.encrypted_secrets_json
        ? await decryptSecret(userRow.encrypted_secrets_json, env.VAULT_ENCRYPTION_KEY)
        : "";
      let simklSecrets: Record<string, string> = {};
      if (decryptedSecretsRaw) {
        try {
          simklSecrets = JSON.parse(decryptedSecretsRaw) as Record<string, string>;
        } catch {
          simklSecrets = {};
        }
      }
      let profileState: Record<string, unknown> = {};
      try {
        profileState = JSON.parse(userRow.profile_state_json || "{}") as Record<string, unknown>;
      } catch {
        profileState = {};
      }
      const hasSimklCredentials = Boolean(
        simklSecrets.clientId && (simklSecrets.accessToken || simklSecrets.refreshToken)
      );

      return jsonResponse({
        ok: true,
        user: {
          id: userRow.id,
          username: userRow.username,
          avatarId: sanitizeAvatarId(userRow.avatar_id),
          avatarColorHex: userRow.avatar_color,
          avatarImageUrl: userRow.avatar_image_url,
          usernameChangedAt: userRow.username_changed_at ?? null,
          canHostWatchParty: userRow.role === "admin" ? true : Boolean(userRow.can_host_watch_party),
          lastCodeGeneratedAt: userRow.last_code_generated_at,
          lastSyncedAt: userRow.last_synced_at,
        },
        torboxApiKey: vault.apiKey,
        profileState,
        simklSecrets,
        hasSimklCredentials,
      });
    }

    // ── Viewer or Admin Live Simkl Library Sync (Web App & Browser Transport) ─
    if (method === "GET" && path === "/v1/me/simkl/library") {
      const auth = await requireSession(request, env);
      if ("response" in auth) return auth.response;

      const userRow = await env.DB.prepare("SELECT * FROM users WHERE id = ?")
        .bind(auth.session.user_id)
        .first<UserRow>();

      if (!userRow) {
        if (auth.session.role === "admin") {
          return jsonResponse({
            ok: true,
            connected: false,
            username: "Admin",
            syncedAt: Date.now(),
            stats: { moviesWatched: 0, episodesWatched: 0, totalHoursWatched: 0 },
            watching: [],
            watchlist: [],
            watched: [],
            favorites: [],
            watchedKeys: [],
          });
        }
        return errorResponse("Account disabled by Admin.", 403, "account_revoked");
      }
      if (auth.session.role !== "admin" && userRow.status !== "active") {
        return errorResponse("Account disabled by Admin.", 403, "account_revoked");
      }

      const forceRefresh = url.searchParams.get("refresh") === "1";
      const cacheKey = `${userRow.id}:${userRow.last_synced_at ?? 0}`;
      const cached = !forceRefresh ? simklLibraryCache.get(cacheKey) : undefined;
      if (cached && cached.expiresAt > Date.now()) {
        return jsonResponse(cached.data);
      }

      const decryptedSecretsRaw = userRow.encrypted_secrets_json
        ? await decryptSecret(userRow.encrypted_secrets_json, env.VAULT_ENCRYPTION_KEY)
        : "";
      let simklSecrets: SimklSecrets = {};
      if (decryptedSecretsRaw) {
        try {
          simklSecrets = JSON.parse(decryptedSecretsRaw) as SimklSecrets;
        } catch {
          simklSecrets = {};
        }
      }

      const simklSummary = extractSimklSummary(userRow.profile_state_json);
      const fallbackUsername = simklSummary.username || userRow.username || "";
      const result = await fetchUserSimklLibrary(simklSecrets, fallbackUsername);

      if (result.refreshedSecrets) {
        try {
          const encryptedNext = await encryptSecret(
            JSON.stringify(result.refreshedSecrets),
            env.VAULT_ENCRYPTION_KEY
          );
          await env.DB.prepare("UPDATE users SET encrypted_secrets_json = ?, updated_at = ? WHERE id = ?")
            .bind(encryptedNext, Date.now(), userRow.id)
            .run();
        } catch {
          // Best-effort token refresh persistence
        }
      }

      const { refreshedSecrets: _omitSecrets, ...publicPayload } = result;
      if (publicPayload.ok && publicPayload.connected) {
        simklLibraryCache.set(cacheKey, {
          expiresAt: Date.now() + SIMKL_LIBRARY_CACHE_TTL_MS,
          data: publicPayload,
        });
      }
      return jsonResponse(publicPayload);
    }

    // ── Viewer or Admin Push Cloud State ─────────────────────────────────────
    if (method === "PUT" && path === "/v1/me/state") {
      const auth = await requireSession(request, env);
      if ("response" in auth) return auth.response;

      const body = await readJsonBody<{
        username?: string;
        avatarId?: string | null;
        avatarColorHex?: string;
        avatarImageUrl?: string | null;
        profileState?: Record<string, unknown>;
        simklSecrets?: Record<string, string>;
      }>(request);
      if (!body) {
        return errorResponse("Invalid JSON payload.", 400);
      }

      await ensureUsersAvatarColumn(env);
      const now = Date.now();
      const userRow = await env.DB.prepare("SELECT * FROM users WHERE id = ?")
        .bind(auth.session.user_id)
        .first<UserRow>();

      if (!userRow) {
        if (auth.session.role !== "admin") {
          return errorResponse("Account disabled by Admin.", 403, "account_revoked");
        }
        const adminName = (body.username ?? "Admin").trim().slice(0, 32) || "Admin";
        const adminAvatarId = sanitizeAvatarId(body.avatarId);
        const adminColor = (body.avatarColorHex ?? "#8AB4F8").trim() || "#8AB4F8";
        const rawImg = body.avatarImageUrl;
        const adminImg =
          typeof rawImg === "string" && (rawImg.startsWith("http://") || rawImg.startsWith("https://"))
            ? rawImg
            : null;
        const profileStateJson = JSON.stringify(body.profileState ?? {});
        const encryptedSecrets =
          body.simklSecrets !== undefined
            ? await encryptSecret(JSON.stringify(body.simklSecrets), env.VAULT_ENCRYPTION_KEY)
            : "";

        await env.DB.prepare(
          "INSERT INTO users (id, username, avatar_id, avatar_color, avatar_image_url, role, status, profile_state_json, encrypted_secrets_json, last_code_generated_at, last_redeemed_at, last_synced_at, created_at, updated_at) VALUES (?, ?, ?, ?, ?, 'admin', 'active', ?, ?, NULL, NULL, ?, ?, ?)"
        )
          .bind(auth.session.user_id, adminName, adminAvatarId, adminColor, adminImg, profileStateJson, encryptedSecrets, now, now, now)
          .run();

        return jsonResponse({ ok: true, lastSyncedAt: now });
      }

      if (auth.session.role !== "admin" && userRow.status !== "active") {
        return errorResponse("Account disabled by Admin.", 403, "account_revoked");
      }

      const nextUsername =
        auth.session.role === "admin" && body.username && body.username.trim().length > 0
          ? body.username.trim().slice(0, 32)
          : userRow.username;
      const nextAvatarId =
        body.avatarId !== undefined
          ? (sanitizeAvatarId(body.avatarId) ?? (body.avatarId === null ? null : sanitizeAvatarId(userRow.avatar_id)))
          : sanitizeAvatarId(userRow.avatar_id);
      const nextColor = (body.avatarColorHex ?? userRow.avatar_color).trim() || userRow.avatar_color;
      const rawImg = body.avatarImageUrl;
      const nextImg =
        typeof rawImg === "string" && (rawImg.startsWith("http://") || rawImg.startsWith("https://"))
          ? rawImg
          : rawImg === null
            ? null
            : userRow.avatar_image_url;

      // Old clients upload a complete profile without LIVE. Preserve the newest
      // library for this authenticated user, including explicit empty libraries.
      const incoming = body.profileState ?? {};
      const preferences = incoming.preferences as Record<string, unknown> | undefined;
      let prior: { updatedAtMs?: number } | undefined;
      try {
        prior = JSON.parse(userRow.profile_state_json || "{}")?.preferences?.liveLibrary;
      } catch {
        // A broken previous snapshot must not block a fresh backup.
      }
      const next = preferences?.liveLibrary as { updatedAtMs?: number } | undefined;
      if (prior && Number(prior.updatedAtMs) > Number(next?.updatedAtMs ?? 0)) {
        incoming.preferences = { ...preferences, liveLibrary: prior };
      }
      const profileStateJson = JSON.stringify(incoming);
      const encryptedSecrets =
        body.simklSecrets !== undefined
          ? await encryptSecret(JSON.stringify(body.simklSecrets), env.VAULT_ENCRYPTION_KEY)
          : userRow.encrypted_secrets_json;

      await env.DB.prepare(
        "UPDATE users SET username = ?, avatar_id = ?, avatar_color = ?, avatar_image_url = ?, profile_state_json = ?, encrypted_secrets_json = ?, last_synced_at = ?, updated_at = ? WHERE id = ?"
      )
        .bind(nextUsername, nextAvatarId, nextColor, nextImg, profileStateJson, encryptedSecrets, now, now, userRow.id)
        .run();

      for (const key of simklLibraryCache.keys()) {
        if (key.startsWith(`${userRow.id}:`)) simklLibraryCache.delete(key);
      }

      return jsonResponse({ ok: true, lastSyncedAt: now });
    }

    // ── User's Own Feedback Updates (Admin Replies / Resolutions) ─────────────
    if (method === "GET" && (path === "/feedback/mine" || path === "/v1/feedback/mine")) {
      const auth = await requireSession(request, env);
      if ("response" in auth) return auth.response;

      await ensureFeedbackTable(env);
      const res = await env.DB.prepare(
        `SELECT id, category, subject, status, admin_note, created_at, updated_at
         FROM feedback_reports
         WHERE user_id = ?
         ORDER BY updated_at DESC
         LIMIT 25`
      )
        .bind(auth.session.user_id)
        .all<{
          id: string;
          category: string;
          subject: string;
          status: string;
          admin_note: string;
          created_at: number;
          updated_at: number;
        }>();

      const reports = (res.results ?? []).map((row) => ({
        id: row.id,
        category: row.category,
        subject: row.subject ?? "",
        status: row.status,
        adminNote: row.admin_note ?? "",
        createdAt: Number(row.created_at) || 0,
        updatedAt: Number(row.updated_at) || 0,
      }));
      return jsonResponse({ ok: true, reports });
    }

    // ── Feedback & Problem Reports (Authenticated Users + Strict Admin RBAC) ──
    if (method === "POST" && (path === "/feedback" || path === "/v1/feedback")) {
      const auth = await requireSession(request, env);
      if ("response" in auth) return auth.response;

      await ensureFeedbackTable(env);

      const body = await readJsonBody<{
        category?: unknown;
        subject?: unknown;
        message?: unknown;
        profileName?: unknown;
        profile_name?: unknown;
        platform?: unknown;
        appVersion?: unknown;
        app_version?: unknown;
        appLanguage?: unknown;
        app_language?: unknown;
      }>(request);
      if (!body || typeof body !== "object") {
        return errorResponse("Invalid JSON payload.", 400, "invalid_payload");
      }

      const category = normalizeFeedbackCategory(body.category);
      if (!category) {
        return errorResponse(
          "Invalid category. Expected bug, playback, live_sports, feature, or other.",
          400,
          "invalid_category"
        );
      }

      const rawMessage = typeof body.message === "string" ? body.message.trim() : "";
      if (!rawMessage) {
        return errorResponse("Please describe the problem or feedback.", 400, "message_required");
      }
      if (rawMessage.length > FEEDBACK_MAX_MESSAGE_LEN) {
        return errorResponse(
          `Message must be at most ${FEEDBACK_MAX_MESSAGE_LEN} characters.`,
          400,
          "message_too_long"
        );
      }

      const subject =
        typeof body.subject === "string" ? body.subject.trim().slice(0, FEEDBACK_MAX_SUBJECT_LEN) : "";
      const platform = normalizeFeedbackPlatform(body.platform, auth.session.device_name);
      const rawAppVersion = body.appVersion ?? body.app_version;
      const appVersion =
        typeof rawAppVersion === "string" ? rawAppVersion.trim().slice(0, 40) : "";
      const rawAppLanguage = body.appLanguage ?? body.app_language;
      const appLanguage =
        typeof rawAppLanguage === "string" && rawAppLanguage.trim().toLowerCase().startsWith("fr")
          ? "fr"
          : "en";

      // Authoritative submitter identity strictly from verified session (never trust body user_id)
      const verifiedUserId = auth.session.user_id;
      const userRow = await env.DB.prepare("SELECT id, username, status FROM users WHERE id = ?")
        .bind(verifiedUserId)
        .first<{ id: string; username: string; status: string }>();
      if (userRow && userRow.status === "revoked") {
        return errorResponse("This account has been revoked.", 403, "account_revoked");
      }
      const verifiedUsername =
        userRow?.username?.trim() || (auth.session.role === "admin" ? "Admin" : "Viewer");
      const rawProfileName = body.profileName ?? body.profile_name;
      const profileName =
        typeof rawProfileName === "string" && rawProfileName.trim().length > 0
          ? rawProfileName.trim().slice(0, 60)
          : verifiedUsername;

      const now = Date.now();
      const recentCountRow = await env.DB.prepare(
        "SELECT COUNT(*) AS cnt FROM feedback_reports WHERE user_id = ? AND created_at > ?"
      )
        .bind(verifiedUserId, now - FEEDBACK_RATE_LIMIT_WINDOW_MS)
        .first<{ cnt: number }>();
      if (Number(recentCountRow?.cnt ?? 0) >= FEEDBACK_RATE_LIMIT_MAX) {
        return errorResponse(
          "Too many reports submitted recently. Please wait a few minutes before sending another.",
          429,
          "rate_limited"
        );
      }

      const id =
        typeof crypto !== "undefined" && typeof crypto.randomUUID === "function"
          ? crypto.randomUUID()
          : randomId("fb");

      await env.DB.prepare(
        `INSERT INTO feedback_reports (
          id, user_id, username, profile_name, category, subject, message,
          platform, app_version, app_language, status, is_read, admin_note, created_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'open', 0, '', ?, ?)`
      )
        .bind(
          id,
          verifiedUserId,
          verifiedUsername,
          profileName,
          category,
          subject,
          rawMessage,
          platform,
          appVersion,
          appLanguage,
          now,
          now
        )
        .run();

      const createdRow: FeedbackReportRow = {
        id,
        user_id: verifiedUserId,
        username: verifiedUsername,
        profile_name: profileName,
        category,
        subject,
        message: rawMessage,
        platform,
        app_version: appVersion,
        app_language: appLanguage,
        status: "open",
        is_read: 0,
        admin_note: "",
        created_at: now,
        updated_at: now,
      };

      // Best-effort phone Web Push alert for paired Admin phones (non-blocking)
      if (ctx) {
        const preview = (subject || rawMessage).slice(0, 90);
        const pushTitle = `New report from ${verifiedUsername} · ${feedbackPlatformDisplayName(platform)}`;
        ctx.waitUntil(
          dispatchAdminPhoneAlert(env, pushTitle, preview, undefined, `andromeda-feedback-${id}`).catch(
            () => {}
          )
        );
      }

      return jsonResponse({ ok: true, report: buildFeedbackReportDto(createdRow) }, 201);
    }

    if (
      method === "GET" &&
      (path === "/admin/feedback/unread-count" || path === "/v1/admin/feedback/unread-count")
    ) {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;

      await ensureFeedbackTable(env);
      const counts = await getFeedbackCounts(env);
      const latestRow = await env.DB.prepare(
        "SELECT id, username, profile_name, category, subject, platform, app_version, created_at FROM feedback_reports WHERE is_read = 0 ORDER BY created_at DESC LIMIT 1"
      ).first<{
        id: string;
        username: string;
        profile_name: string;
        category: string;
        subject: string;
        platform: string;
        app_version: string;
        created_at: number;
      }>();

      return jsonResponse({
        ok: true,
        unreadCount: counts.unreadCount,
        openCount: counts.openCount,
        latestReport: latestRow
          ? {
              id: latestRow.id,
              username: latestRow.username,
              profileName: latestRow.profile_name,
              category: latestRow.category,
              subject: latestRow.subject,
              platform: latestRow.platform,
              appVersion: latestRow.app_version,
              createdAt: Number(latestRow.created_at),
            }
          : null,
      });
    }

    if (method === "GET" && (path === "/admin/feedback" || path === "/v1/admin/feedback")) {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;

      await ensureFeedbackTable(env);
      const statusParam = (url.searchParams.get("status") ?? "").trim().toLowerCase();
      const unreadOnlyParam = (url.searchParams.get("unreadOnly") ?? "").trim().toLowerCase();
      const unreadOnly = unreadOnlyParam === "1" || unreadOnlyParam === "true";
      const limitRaw = Number.parseInt(url.searchParams.get("limit") ?? "100", 10);
      const limit = Number.isFinite(limitRaw) ? Math.min(Math.max(limitRaw, 1), 200) : 100;

      const whereClauses: string[] = [];
      const binds: unknown[] = [];
      if (statusParam && statusParam !== "all") {
        const validStatus = normalizeFeedbackStatus(statusParam);
        if (!validStatus) {
          return errorResponse("Invalid status filter.", 400, "invalid_status");
        }
        whereClauses.push("status = ?");
        binds.push(validStatus);
      } else {
        // Default "All" view excludes resolved/solved reports; those live under status=resolved.
        whereClauses.push("status != 'resolved'");
      }
      if (unreadOnly) {
        whereClauses.push("is_read = 0");
      }

      const whereSql = whereClauses.length > 0 ? `WHERE ${whereClauses.join(" AND ")}` : "";
      const listRes = await env.DB.prepare(
        `SELECT * FROM feedback_reports ${whereSql} ORDER BY created_at DESC LIMIT ?`
      )
        .bind(...binds, limit)
        .all<FeedbackReportRow>();
      const counts = await getFeedbackCounts(env);

      return jsonResponse({
        ok: true,
        reports: (listRes.results ?? []).map(buildFeedbackReportDto),
        unreadCount: counts.unreadCount,
        openCount: counts.openCount,
        activeCount: counts.activeCount,
        resolvedCount: counts.resolvedCount,
        totalCount: counts.totalCount,
      });
    }

    const adminFeedbackPatchMatch = path.match(/^\/(?:v1\/)?admin\/feedback\/([^/]+)$/);
    if (method === "PATCH" && adminFeedbackPatchMatch) {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;

      await ensureFeedbackTable(env);
      const reportId = decodeURIComponent(adminFeedbackPatchMatch[1]);
      const existing = await env.DB.prepare("SELECT * FROM feedback_reports WHERE id = ?")
        .bind(reportId)
        .first<FeedbackReportRow>();
      if (!existing) {
        return errorResponse("Feedback report not found.", 404, "not_found");
      }

      const body = await readJsonBody<{
        isRead?: unknown;
        is_read?: unknown;
        status?: unknown;
        adminNote?: unknown;
        admin_note?: unknown;
      }>(request);
      if (!body || typeof body !== "object") {
        return errorResponse("Invalid JSON payload.", 400, "invalid_payload");
      }

      let nextIsRead = Number(existing.is_read) === 1 ? 1 : 0;
      const rawIsRead = body.isRead !== undefined ? body.isRead : body.is_read;
      if (rawIsRead !== undefined) {
        if (typeof rawIsRead === "boolean") {
          nextIsRead = rawIsRead ? 1 : 0;
        } else if (rawIsRead === 0 || rawIsRead === 1) {
          nextIsRead = rawIsRead;
        } else {
          return errorResponse("isRead must be a boolean.", 400, "invalid_is_read");
        }
      }

      let nextStatus = existing.status;
      if (body.status !== undefined) {
        const parsedStatus = normalizeFeedbackStatus(body.status);
        if (!parsedStatus) {
          return errorResponse("Invalid status. Expected open, in_progress, or resolved.", 400, "invalid_status");
        }
        nextStatus = parsedStatus;
      }

      let nextAdminNote = existing.admin_note ?? "";
      const rawAdminNote = body.adminNote !== undefined ? body.adminNote : body.admin_note;
      if (rawAdminNote !== undefined) {
        if (typeof rawAdminNote !== "string") {
          return errorResponse("adminNote must be a string.", 400, "invalid_admin_note");
        }
        nextAdminNote = rawAdminNote.trim().slice(0, FEEDBACK_MAX_ADMIN_NOTE_LEN);
      }

      const now = Date.now();
      await env.DB.prepare(
        "UPDATE feedback_reports SET is_read = ?, status = ?, admin_note = ?, updated_at = ? WHERE id = ?"
      )
        .bind(nextIsRead, nextStatus, nextAdminNote, now, reportId)
        .run();

      const updated: FeedbackReportRow = {
        ...existing,
        is_read: nextIsRead,
        status: nextStatus,
        admin_note: nextAdminNote,
        updated_at: now,
      };
      const counts = await getFeedbackCounts(env);
      return jsonResponse({
        ok: true,
        report: buildFeedbackReportDto(updated),
        unreadCount: counts.unreadCount,
        openCount: counts.openCount,
        activeCount: counts.activeCount,
        resolvedCount: counts.resolvedCount,
      });
    }

    const adminFeedbackDeleteMatch = path.match(/^\/(?:v1\/)?admin\/feedback\/([^/]+)$/);
    if (method === "DELETE" && adminFeedbackDeleteMatch) {
      const auth = await requireSession(request, env, "admin");
      if ("response" in auth) return auth.response;

      await ensureFeedbackTable(env);
      const reportId = decodeURIComponent(adminFeedbackDeleteMatch[1]);
      const existing = await env.DB.prepare("SELECT id FROM feedback_reports WHERE id = ?")
        .bind(reportId)
        .first<{ id: string }>();
      if (!existing) {
        return errorResponse("Feedback report not found.", 404, "not_found");
      }

      await env.DB.prepare("DELETE FROM feedback_reports WHERE id = ?").bind(reportId).run();
      const counts = await getFeedbackCounts(env);
      return jsonResponse({
        ok: true,
        deletedId: reportId,
        unreadCount: counts.unreadCount,
        openCount: counts.openCount,
        activeCount: counts.activeCount,
        resolvedCount: counts.resolvedCount,
      });
    }

    return errorResponse("Endpoint not found.", 404, "not_found");
  } catch (err) {
    const message = err instanceof Error ? err.message : "Internal server error";
    return errorResponse(message, 500, "internal_error");
  }
}

export default {
  fetch(request: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
    return handleRequest(request, env, ctx);
  },
  async scheduled(_controller: ScheduledController, env: Env, ctx: ExecutionContext): Promise<void> {
    ctx.waitUntil(
      syncDailyImdbRatings(env.DB).catch((err) => {
        console.error(JSON.stringify({ event: "imdb_ratings_sync_failed", error: String(err) }));
      })
    );
  },
};
