// Standalone Cloudflare Worker module for:
// 1. Admin CAM-badge overrides per movie/show (`cam_badge_overrides`)
// 2. Admin title-linked corner pop-up notifications (`title_corner_notifications`)
//
// Routed from index.ts alongside the hidden catalog controls.

export interface CamOverrideRow {
  id: string;
  tmdb_id: string;
  imdb_id: string;
  title: string;
  media_type: string;
  preferred_server: string;
  note: string;
  created_at: number;
  updated_at: number;
}

export interface CamOverrideRuleDto {
  id: string;
  tmdbId: string;
  imdbId: string;
  title: string;
  mediaType: string;
  preferredServer: string;
  note: string;
  createdAt: number;
  updatedAt: number;
}

export type TitleNotificationTriggerMode = "on_title_select" | "on_app_open" | "both";

export interface TitleCornerNotificationRow {
  id: string;
  tmdb_id: string;
  imdb_id: string;
  title: string;
  media_type: string;
  poster_url: string;
  year: number | null;
  headline: string;
  message: string;
  linked_server: string;
  trigger_mode: string;
  duration_ms: number;
  expires_at: number | null;
  active: number;
  created_at: number;
  updated_at: number;
}

export interface TitleCornerNotificationDto {
  id: string;
  tmdbId: string;
  imdbId: string;
  title: string;
  mediaType: string;
  posterUrl: string;
  year: number | null;
  headline: string;
  message: string;
  linkedServer: string;
  triggerMode: TitleNotificationTriggerMode;
  durationMs: number;
  expiresAt: number | null;
  createdAt: number;
  updatedAt: number;
}

export interface TitleAdminRouteDeps {
  db: D1Database;
  requireSession: (
    request: Request,
    requiredRole?: "admin" | "viewer"
  ) => Promise<{ session: { user_id: string; role: string } } | { response: Response }>;
  readJsonBody: <T>(request: Request) => Promise<T | null>;
  jsonResponse: (payload: unknown, status?: number) => Response;
  errorResponse: (message: string, status: number, code: string) => Response;
  randomId: (prefix: string, bytes?: number) => string;
  now?: () => number;
}

export const TITLE_ADMIN_OVERRIDES_SCHEMA_SQL = `
CREATE TABLE IF NOT EXISTS cam_badge_overrides (
    id TEXT PRIMARY KEY,
    tmdb_id TEXT NOT NULL DEFAULT '',
    imdb_id TEXT NOT NULL DEFAULT '',
    title TEXT NOT NULL DEFAULT '',
    media_type TEXT NOT NULL DEFAULT 'movie',
    preferred_server TEXT NOT NULL DEFAULT '',
    note TEXT NOT NULL DEFAULT '',
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_cam_badge_overrides_updated
    ON cam_badge_overrides(updated_at DESC);

CREATE TABLE IF NOT EXISTS title_corner_notifications (
    id TEXT PRIMARY KEY,
    tmdb_id TEXT NOT NULL DEFAULT '',
    imdb_id TEXT NOT NULL DEFAULT '',
    title TEXT NOT NULL DEFAULT '',
    media_type TEXT NOT NULL DEFAULT 'movie',
    poster_url TEXT NOT NULL DEFAULT '',
    year INTEGER,
    headline TEXT NOT NULL,
    message TEXT NOT NULL DEFAULT '',
    linked_server TEXT NOT NULL DEFAULT '',
    trigger_mode TEXT NOT NULL DEFAULT 'both',
    duration_ms INTEGER NOT NULL DEFAULT 5000,
    expires_at INTEGER,
    active INTEGER NOT NULL DEFAULT 1,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_title_corner_notifications_active_created
    ON title_corner_notifications(active, created_at DESC);
`;

const CAM_CACHE_TTL_MS = 60_000;
const MIN_DURATION_MS = 2_000;
const MAX_DURATION_MS = 15_000;
const DEFAULT_DURATION_MS = 5_000;

let tablesEnsured = false;
let camOverridesCache: { expiresAt: number; rules: CamOverrideRuleDto[] } | null = null;

export function resetTitleAdminOverridesModuleCacheForTests(): void {
  tablesEnsured = false;
  camOverridesCache = null;
}

export async function ensureTitleAdminOverrideTables(db: D1Database): Promise<void> {
  if (tablesEnsured) return;
  try {
    await db
      .prepare(
        `CREATE TABLE IF NOT EXISTS cam_badge_overrides (
          id TEXT PRIMARY KEY,
          tmdb_id TEXT NOT NULL DEFAULT '',
          imdb_id TEXT NOT NULL DEFAULT '',
          title TEXT NOT NULL DEFAULT '',
          media_type TEXT NOT NULL DEFAULT 'movie',
          preferred_server TEXT NOT NULL DEFAULT '',
          note TEXT NOT NULL DEFAULT '',
          created_at INTEGER NOT NULL,
          updated_at INTEGER NOT NULL
        )`
      )
      .run();
    await db
      .prepare(
        "CREATE INDEX IF NOT EXISTS idx_cam_badge_overrides_updated ON cam_badge_overrides(updated_at DESC)"
      )
      .run();
    await db
      .prepare(
        `CREATE TABLE IF NOT EXISTS title_corner_notifications (
          id TEXT PRIMARY KEY,
          tmdb_id TEXT NOT NULL DEFAULT '',
          imdb_id TEXT NOT NULL DEFAULT '',
          title TEXT NOT NULL DEFAULT '',
          media_type TEXT NOT NULL DEFAULT 'movie',
          poster_url TEXT NOT NULL DEFAULT '',
          year INTEGER,
          headline TEXT NOT NULL,
          message TEXT NOT NULL DEFAULT '',
          linked_server TEXT NOT NULL DEFAULT '',
          trigger_mode TEXT NOT NULL DEFAULT 'both',
          duration_ms INTEGER NOT NULL DEFAULT 5000,
          expires_at INTEGER,
          active INTEGER NOT NULL DEFAULT 1,
          created_at INTEGER NOT NULL,
          updated_at INTEGER NOT NULL
        )`
      )
      .run();
    await db
      .prepare(
        "CREATE INDEX IF NOT EXISTS idx_title_corner_notifications_active_created ON title_corner_notifications(active, created_at DESC)"
      )
      .run();
  } catch {
    // Already exists
  }
  tablesEnsured = true;
}

function normalizeTmdbId(raw: unknown): string {
  if (typeof raw !== "string" && typeof raw !== "number") return "";
  return String(raw).trim().replace(/^tmdb:/i, "").replace(/[^0-9]/g, "").slice(0, 24);
}

function normalizeImdbId(raw: unknown): string {
  if (typeof raw !== "string") return "";
  const trimmed = raw.trim();
  return /^tt\d+$/i.test(trimmed) ? trimmed.toLowerCase().slice(0, 24) : "";
}

function normalizeMediaType(raw: unknown, fallback = "movie"): string {
  if (typeof raw !== "string") return fallback;
  const lower = raw.trim().toLowerCase();
  if (lower === "movie") return "movie";
  if (lower === "series" || lower === "tv" || lower === "show") return "series";
  if (lower === "") return fallback;
  return fallback;
}

function normalizeTriggerMode(raw: unknown): TitleNotificationTriggerMode {
  if (typeof raw !== "string") return "both";
  const lower = raw.trim().toLowerCase();
  if (lower === "on_title_select") return "on_title_select";
  if (lower === "on_app_open") return "on_app_open";
  return "both";
}

function clampDurationMs(raw: unknown): number {
  const n = typeof raw === "number" ? raw : Number(raw);
  if (!Number.isFinite(n)) return DEFAULT_DURATION_MS;
  return Math.max(MIN_DURATION_MS, Math.min(MAX_DURATION_MS, Math.round(n)));
}

function normalizePosterUrl(raw: unknown): string {
  if (typeof raw !== "string") return "";
  const trimmed = raw.trim().slice(0, 500);
  if (!trimmed) return "";
  if (trimmed.startsWith("https://") || trimmed.startsWith("http://") || trimmed.startsWith("/")) {
    return trimmed;
  }
  return "";
}

function mapCamOverrideRow(row: CamOverrideRow): CamOverrideRuleDto {
  return {
    id: row.id,
    tmdbId: row.tmdb_id || "",
    imdbId: row.imdb_id || "",
    title: row.title || "",
    mediaType: row.media_type || "movie",
    preferredServer: row.preferred_server || "",
    note: row.note || "",
    createdAt: Number(row.created_at) || 0,
    updatedAt: Number(row.updated_at) || 0,
  };
}

function mapNotificationRow(row: TitleCornerNotificationRow): TitleCornerNotificationDto {
  return {
    id: row.id,
    tmdbId: row.tmdb_id || "",
    imdbId: row.imdb_id || "",
    title: row.title || "",
    mediaType: row.media_type || "movie",
    posterUrl: row.poster_url || "",
    year: row.year != null && Number.isFinite(Number(row.year)) ? Number(row.year) : null,
    headline: row.headline || "",
    message: row.message || "",
    linkedServer: row.linked_server || "",
    triggerMode: normalizeTriggerMode(row.trigger_mode),
    durationMs: clampDurationMs(row.duration_ms),
    expiresAt: row.expires_at != null && Number.isFinite(Number(row.expires_at)) ? Number(row.expires_at) : null,
    createdAt: Number(row.created_at) || 0,
    updatedAt: Number(row.updated_at) || 0,
  };
}

export async function loadCamBadgeOverrides(
  db: D1Database,
  nowMs: number = Date.now()
): Promise<CamOverrideRuleDto[]> {
  if (camOverridesCache && camOverridesCache.expiresAt > nowMs) {
    return camOverridesCache.rules;
  }
  await ensureTitleAdminOverrideTables(db);
  const res = await db
    .prepare(
      "SELECT id, tmdb_id, imdb_id, title, media_type, preferred_server, note, created_at, updated_at FROM cam_badge_overrides ORDER BY updated_at DESC LIMIT 200"
    )
    .all<CamOverrideRow>();
  const rules = (res.results ?? []).map(mapCamOverrideRow);
  camOverridesCache = { expiresAt: nowMs + CAM_CACHE_TTL_MS, rules };
  return rules;
}

export async function loadActiveTitleCornerNotifications(
  db: D1Database,
  nowMs: number = Date.now()
): Promise<TitleCornerNotificationDto[]> {
  await ensureTitleAdminOverrideTables(db);
  const res = await db
    .prepare(
      `SELECT id, tmdb_id, imdb_id, title, media_type, poster_url, year, headline, message,
              linked_server, trigger_mode, duration_ms, expires_at, active, created_at, updated_at
       FROM title_corner_notifications
       WHERE active = 1 AND (expires_at IS NULL OR expires_at > ?)
       ORDER BY created_at DESC
       LIMIT 50`
    )
    .bind(nowMs)
    .all<TitleCornerNotificationRow>();
  return (res.results ?? []).map(mapNotificationRow);
}

/**
 * Handles all CAM-badge override and title corner notification routes.
 * Returns `null` when `path` does not belong to this module so the main Worker router can continue.
 */
export async function handleTitleAdminOverridesRoute(
  request: Request,
  path: string,
  deps: TitleAdminRouteDeps
): Promise<Response | null> {
  const method = request.method.toUpperCase();
  const nowMs = (deps.now ?? Date.now)();

  // ── CAM Badge Overrides ──────────────────────────────────────────────────
  if (method === "GET" && (path === "/catalog/cam-overrides" || path === "/v1/catalog/cam-overrides")) {
    const rules = await loadCamBadgeOverrides(deps.db, nowMs);
    // Notes belong to the authenticated admin list only.
    return deps.jsonResponse({ ok: true, rules: rules.map(({ note, ...rule }) => rule) });
  }

  if (method === "GET" && (path === "/admin/cam-overrides" || path === "/v1/admin/cam-overrides")) {
    const auth = await deps.requireSession(request, "admin");
    if ("response" in auth) return auth.response;
    const rules = await loadCamBadgeOverrides(deps.db, nowMs);
    return deps.jsonResponse({ ok: true, rules });
  }

  if (method === "POST" && (path === "/admin/cam-overrides" || path === "/v1/admin/cam-overrides")) {
    const auth = await deps.requireSession(request, "admin");
    if ("response" in auth) return auth.response;

    await ensureTitleAdminOverrideTables(deps.db);
    const body = await deps.readJsonBody<{
      title?: unknown;
      tmdbId?: unknown;
      imdbId?: unknown;
      mediaType?: unknown;
      preferredServer?: unknown;
      note?: unknown;
    }>(request);

    const title = typeof body?.title === "string" ? body.title.trim().slice(0, 160) : "";
    const tmdbId = normalizeTmdbId(body?.tmdbId);
    const imdbId = normalizeImdbId(body?.imdbId);
    const mediaType = normalizeMediaType(body?.mediaType, "movie");
    const preferredServer =
      typeof body?.preferredServer === "string" ? body.preferredServer.trim().slice(0, 64) : "";
    const note = typeof body?.note === "string" ? body.note.trim().slice(0, 240) : "";

    if (!title && !tmdbId && !imdbId) {
      return deps.errorResponse("Provide a title, TMDB ID, or IMDb ID.", 400, "invalid_payload");
    }

    const id = deps.randomId("cam", 8);
    await deps.db
      .prepare(
        `INSERT INTO cam_badge_overrides
          (id, tmdb_id, imdb_id, title, media_type, preferred_server, note, created_at, updated_at)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)`
      )
      .bind(id, tmdbId, imdbId, title, mediaType, preferredServer, note, nowMs, nowMs)
      .run();
    camOverridesCache = null;

    return deps.jsonResponse(
      {
        ok: true,
        rule: {
          id,
          tmdbId,
          imdbId,
          title,
          mediaType,
          preferredServer,
          note,
          createdAt: nowMs,
          updatedAt: nowMs,
        } satisfies CamOverrideRuleDto,
      },
      201
    );
  }

  const deleteCamMatch = path.match(/^\/(?:v1\/)?admin\/cam-overrides\/([^/]+)$/);
  if (method === "DELETE" && deleteCamMatch) {
    const auth = await deps.requireSession(request, "admin");
    if ("response" in auth) return auth.response;

    await ensureTitleAdminOverrideTables(deps.db);
    const ruleId = decodeURIComponent(deleteCamMatch[1]);
    await deps.db.prepare("DELETE FROM cam_badge_overrides WHERE id = ?").bind(ruleId).run();
    camOverridesCache = null;
    return deps.jsonResponse({ ok: true, id: ruleId });
  }

  // ── Title-Linked Corner Pop-Up Notifications ─────────────────────────────
  if (
    method === "GET" &&
    (path === "/notifications/title-popups" || path === "/v1/notifications/title-popups")
  ) {
    const auth = await deps.requireSession(request);
    if ("response" in auth) return auth.response;
    const notifications = await loadActiveTitleCornerNotifications(deps.db, nowMs);
    return deps.jsonResponse({ ok: true, notifications });
  }

  if (method === "GET" && (path === "/admin/title-popups" || path === "/v1/admin/title-popups")) {
    const auth = await deps.requireSession(request, "admin");
    if ("response" in auth) return auth.response;
    const notifications = await loadActiveTitleCornerNotifications(deps.db, nowMs);
    return deps.jsonResponse({ ok: true, notifications });
  }

  if (method === "POST" && (path === "/admin/title-popups" || path === "/v1/admin/title-popups")) {
    const auth = await deps.requireSession(request, "admin");
    if ("response" in auth) return auth.response;

    await ensureTitleAdminOverrideTables(deps.db);
    const body = await deps.readJsonBody<{
      title?: unknown;
      tmdbId?: unknown;
      imdbId?: unknown;
      mediaType?: unknown;
      posterUrl?: unknown;
      year?: unknown;
      headline?: unknown;
      message?: unknown;
      linkedServer?: unknown;
      triggerMode?: unknown;
      durationMs?: unknown;
      expiresAt?: unknown;
    }>(request);

    const title = typeof body?.title === "string" ? body.title.trim().slice(0, 160) : "";
    const tmdbId = normalizeTmdbId(body?.tmdbId);
    const imdbId = normalizeImdbId(body?.imdbId);
    const mediaType = normalizeMediaType(body?.mediaType, "movie");
    const posterUrl = normalizePosterUrl(body?.posterUrl);
    const parsedYear =
      body?.year != null && Number.isInteger(Number(body.year)) && Number(body.year) > 1880
        ? Number(body.year)
        : null;
    const headline = typeof body?.headline === "string" ? body.headline.trim().slice(0, 140) : "";
    const message = typeof body?.message === "string" ? body.message.trim().slice(0, 400) : "";
    const linkedServer =
      typeof body?.linkedServer === "string" ? body.linkedServer.trim().slice(0, 64) : "";
    const triggerMode = normalizeTriggerMode(body?.triggerMode);
    const durationMs = clampDurationMs(body?.durationMs);
    const parsedExpires =
      body?.expiresAt != null && Number.isFinite(Number(body.expiresAt)) && Number(body.expiresAt) > nowMs
        ? Math.round(Number(body.expiresAt))
        : null;

    if (!title && !tmdbId && !imdbId) {
      return deps.errorResponse("Select a movie or show first.", 400, "invalid_payload");
    }
    if (!headline && !message) {
      return deps.errorResponse("Provide a notification headline or message.", 400, "invalid_payload");
    }

    const effectiveHeadline = headline || message.slice(0, 140);
    const id = deps.randomId("tpn", 8);

    await deps.db
      .prepare(
        `INSERT INTO title_corner_notifications
          (id, tmdb_id, imdb_id, title, media_type, poster_url, year, headline, message,
           linked_server, trigger_mode, duration_ms, expires_at, active, created_at, updated_at)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?, ?)`
      )
      .bind(
        id,
        tmdbId,
        imdbId,
        title,
        mediaType,
        posterUrl,
        parsedYear,
        effectiveHeadline,
        message,
        linkedServer,
        triggerMode,
        durationMs,
        parsedExpires,
        nowMs,
        nowMs
      )
      .run();

    return deps.jsonResponse(
      {
        ok: true,
        notification: {
          id,
          tmdbId,
          imdbId,
          title,
          mediaType,
          posterUrl,
          year: parsedYear,
          headline: effectiveHeadline,
          message,
          linkedServer,
          triggerMode,
          durationMs,
          expiresAt: parsedExpires,
          createdAt: nowMs,
          updatedAt: nowMs,
        } satisfies TitleCornerNotificationDto,
      },
      201
    );
  }

  const deletePopupMatch = path.match(/^\/(?:v1\/)?admin\/title-popups\/([^/]+)$/);
  if (method === "DELETE" && deletePopupMatch) {
    const auth = await deps.requireSession(request, "admin");
    if ("response" in auth) return auth.response;

    await ensureTitleAdminOverrideTables(deps.db);
    const popupId = decodeURIComponent(deletePopupMatch[1]);
    await deps.db.prepare("DELETE FROM title_corner_notifications WHERE id = ?").bind(popupId).run();
    return deps.jsonResponse({ ok: true, id: popupId });
  }

  return null;
}
