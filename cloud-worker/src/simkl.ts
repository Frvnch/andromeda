/**
 * Server-side Simkl API integration for Andromeda Cloud Worker & Web App.
 *
 * Mirrors `SimklClient.kt` / `SimklManager.kt` on macOS & Android TV so logging into
 * the hosted Web App (as Admin or Viewer) hydrates the exact same Simkl library
 * (Watching, Watchlist, Watched, Favorites, and Stats) directly in standard browsers
 * without CORS restrictions or exposing OAuth refresh flows to client JS.
 */

export interface SimklSecrets {
  clientId?: string;
  accessToken?: string;
  refreshToken?: string;
  expiresAt?: string;
}

export interface WebSimklLibraryItem {
  id: string;
  imdbId: string;
  tmdbId?: number;
  simklId?: number;
  type: "movie" | "series";
  isAnime?: boolean;
  title: string;
  year: string;
  rating: string;
  posterUrl: string;
  backdropUrl: string;
  genres: string[];
  listStatus: "watching" | "watchlist" | "watched" | "favorite";
  watchedEpisodes?: number;
  totalEpisodes?: number;
  nextToWatch?: string;
  lastWatchedAtMs: number;
  playlistRank?: number;
  badgeLabel?: string;
}

export interface WebSimklStats {
  moviesWatched: number;
  episodesWatched: number;
  totalHoursWatched: number;
}

export interface WebSimklLibraryResult {
  ok: boolean;
  connected: boolean;
  authExpired?: boolean;
  rateLimited?: boolean;
  retryAfterSec?: number;
  error?: string;
  username: string;
  syncedAt: number;
  stats: WebSimklStats;
  watching: WebSimklLibraryItem[];
  watchlist: WebSimklLibraryItem[];
  watched: WebSimklLibraryItem[];
  favorites: WebSimklLibraryItem[];
  watchedKeys: string[];
  refreshedSecrets?: SimklSecrets;
}

const SIMKL_API_BASE = "https://api.simkl.com";
const SIMKL_USER_AGENT = "Andromeda/1.0";

function asRecord(v: unknown): Record<string, unknown> | null {
  return v && typeof v === "object" && !Array.isArray(v) ? (v as Record<string, unknown>) : null;
}

function asString(v: unknown): string {
  return typeof v === "string" ? v.trim() : typeof v === "number" && Number.isFinite(v) ? String(v) : "";
}

function asInt(v: unknown): number {
  if (typeof v === "number" && Number.isFinite(v)) return Math.trunc(v);
  if (typeof v === "string" && v.trim()) {
    const n = Number.parseInt(v.trim(), 10);
    return Number.isFinite(n) ? n : 0;
  }
  return 0;
}

function asRating(v: unknown): string {
  const n = typeof v === "number" ? v : typeof v === "string" ? Number.parseFloat(v) : Number.NaN;
  if (!Number.isFinite(n) || n <= 0) return "";
  return n.toFixed(1);
}

function parseTimestampMs(raw: unknown): number {
  if (typeof raw === "number" && Number.isFinite(raw)) {
    return raw > 1e12 ? raw : raw * 1000;
  }
  if (typeof raw === "string" && raw.trim()) {
    const ms = Date.parse(raw.trim());
    return Number.isFinite(ms) ? ms : 0;
  }
  return 0;
}

function normalizeTitleSlug(title: string): string {
  return title
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "_")
    .replace(/^_+|_+$/g, "");
}

function simklHeaders(clientId: string, accessToken?: string): Record<string, string> {
  const headers: Record<string, string> = {
    Accept: "application/json",
    "User-Agent": SIMKL_USER_AGENT,
    "simkl-api-key": clientId,
  };
  if (accessToken) {
    headers["Authorization"] = `Bearer ${accessToken}`;
  }
  return headers;
}

async function refreshSimklAccessToken(
  clientId: string,
  refreshToken: string,
  fetchImpl: typeof fetch
): Promise<SimklSecrets | null> {
  if (!clientId || !refreshToken) return null;
  try {
    const body =
      `grant_type=refresh_token&client_id=${encodeURIComponent(clientId)}` +
      `&refresh_token=${encodeURIComponent(refreshToken)}`;
    const resp = await fetchImpl(`${SIMKL_API_BASE}/oauth2/token`, {
      method: "POST",
      headers: {
        ...simklHeaders(clientId),
        "Content-Type": "application/x-www-form-urlencoded",
      },
      body,
    });
    if (!resp.ok) return null;
    const data = asRecord(await resp.json().catch(() => null));
    const accessToken = asString(data?.access_token);
    if (!accessToken) return null;
    const nextRefresh = asString(data?.refresh_token) || refreshToken;
    const expiresInSec = asInt(data?.expires_in) || 604800;
    const expiresAt = String(Date.now() + expiresInSec * 1000);
    return {
      clientId,
      accessToken,
      refreshToken: nextRefresh,
      expiresAt,
    };
  } catch {
    return null;
  }
}

function parseSimklMediaObject(
  media: Record<string, unknown>,
  mediaType: "movie" | "series",
  isAnime: boolean,
  listStatus: WebSimklLibraryItem["listStatus"],
  extra?: {
    watchedEpisodes?: number;
    totalEpisodes?: number;
    nextToWatch?: string;
    lastWatchedAtMs?: number;
    playlistRank?: number;
    badgeLabel?: string;
  }
): WebSimklLibraryItem | null {
  const title = asString(media.title);
  if (!title) return null;

  const ids = asRecord(media.ids) ?? {};
  const simklId = asInt(ids.simkl ?? ids.simkl_id) || undefined;
  const rawImdb = asString(ids.imdb);
  const imdbId = rawImdb.startsWith("tt") ? rawImdb : "";
  const rawTmdb = asInt(ids.tmdb);
  const tmdbId = rawTmdb > 0 ? rawTmdb : undefined;

  const yearNum = asInt(media.year);
  const year = yearNum > 1900 ? String(yearNum) : "";

  const posterSlug = asString(media.poster);
  const fanartSlug = asString(media.fanart);

  const posterUrl = posterSlug
    ? `https://simkl.in/posters/${posterSlug}_m.jpg`
    : imdbId
      ? `https://images.metahub.space/poster/medium/${imdbId}/img`
      : "";

  const backdropUrl = fanartSlug
    ? `https://simkl.in/fanart/${fanartSlug}_medium.jpg`
    : imdbId
      ? `https://images.metahub.space/background/medium/${imdbId}/img`
      : posterSlug
        ? `https://simkl.in/posters/${posterSlug}_w.jpg`
        : "";

  const ratingsObj = asRecord(media.ratings);
  const imdbRating = asRating(asRecord(ratingsObj?.imdb)?.rating);
  const simklRating = asRating(asRecord(ratingsObj?.simkl)?.rating);
  const rating = imdbRating || simklRating;

  const genres = Array.isArray(media.genres)
    ? media.genres.map((g) => asString(g)).filter(Boolean)
    : [];

  const canonicalId =
    imdbId ||
    (tmdbId ? `tmdb:${tmdbId}` : simklId ? `simkl_${simklId}` : `simkl_${normalizeTitleSlug(title)}`);

  return {
    id: canonicalId,
    imdbId,
    tmdbId,
    simklId,
    type: mediaType,
    isAnime,
    title,
    year,
    rating,
    posterUrl,
    backdropUrl,
    genres,
    listStatus,
    watchedEpisodes: extra?.watchedEpisodes,
    totalEpisodes: extra?.totalEpisodes,
    nextToWatch: extra?.nextToWatch || undefined,
    lastWatchedAtMs: extra?.lastWatchedAtMs ?? 0,
    playlistRank: extra?.playlistRank,
    badgeLabel: extra?.badgeLabel,
  };
}

function collectWatchedKeys(item: WebSimklLibraryItem, out: Set<string>): void {
  if (item.id) out.add(item.id);
  if (item.imdbId) out.add(item.imdbId);
  if (item.tmdbId) {
    out.add(`tmdb:${item.tmdbId}`);
    out.add(`tmdb:${item.type}:${item.tmdbId}`);
  }
  if (item.simklId) out.add(`simkl_${item.simklId}`);
}

function dedupeItems(items: WebSimklLibraryItem[]): WebSimklLibraryItem[] {
  const seen = new Set<string>();
  const out: WebSimklLibraryItem[] = [];
  for (const it of items) {
    const key = `${it.type}:${it.imdbId || it.tmdbId || it.simklId || it.id}`;
    if (seen.has(key)) continue;
    seen.add(key);
    out.push(it);
  }
  return out;
}

export function parseSimklAllItemsPayload(payload: unknown): {
  watching: WebSimklLibraryItem[];
  watchlist: WebSimklLibraryItem[];
  watched: WebSimklLibraryItem[];
  watchedKeys: string[];
  episodesCount: number;
} {
  const root = asRecord(payload);
  if (!root) {
    return { watching: [], watchlist: [], watched: [], watchedKeys: [], episodesCount: 0 };
  }

  const watching: WebSimklLibraryItem[] = [];
  const watchlist: WebSimklLibraryItem[] = [];
  const watched: WebSimklLibraryItem[] = [];
  const watchedKeySet = new Set<string>();
  let episodesCount = 0;

  const buckets: Array<{
    arrayKey: string;
    entryKey: string;
    mediaType: "movie" | "series";
    isAnime: boolean;
  }> = [
    { arrayKey: "movies", entryKey: "movie", mediaType: "movie", isAnime: false },
    { arrayKey: "shows", entryKey: "show", mediaType: "series", isAnime: false },
    { arrayKey: "anime", entryKey: "show", mediaType: "series", isAnime: true },
  ];

  for (const bucket of buckets) {
    const arr = root[bucket.arrayKey];
    if (!Array.isArray(arr)) continue;

    for (const rawEntry of arr) {
      const entry = asRecord(rawEntry);
      if (!entry) continue;
      const status = asString(entry.status).toLowerCase();
      const media =
        asRecord(entry[bucket.entryKey]) ??
        asRecord(entry.movie) ??
        asRecord(entry.show) ??
        asRecord(entry.anime);
      if (!media) continue;

      const watchedEps = asInt(entry.watched_episodes_count);
      const totalEps = asInt(entry.total_episodes_count);
      const nextToWatch = asString(entry.next_to_watch);
      const lastWatchedAtMs =
        parseTimestampMs(entry.last_watched_at) ||
        parseTimestampMs(entry.added_to_watchlist_at) ||
        parseTimestampMs(entry.user_rated_at);

      episodesCount += Math.max(0, watchedEps);

      if (status === "completed") {
        const item = parseSimklMediaObject(media, bucket.mediaType, bucket.isAnime, "watched", {
          watchedEpisodes: watchedEps || undefined,
          totalEpisodes: totalEps || undefined,
          lastWatchedAtMs,
        });
        if (item) {
          watched.push(item);
          collectWatchedKeys(item, watchedKeySet);
        }
      } else if (status === "watching") {
        const item = parseSimklMediaObject(media, bucket.mediaType, bucket.isAnime, "watching", {
          watchedEpisodes: watchedEps || undefined,
          totalEpisodes: totalEps || undefined,
          nextToWatch,
          lastWatchedAtMs,
          badgeLabel: nextToWatch || undefined,
        });
        if (item) {
          watching.push(item);
          if (bucket.mediaType === "series" && watchedEps > 0 && totalEps > 0 && watchedEps >= totalEps) {
            collectWatchedKeys(item, watchedKeySet);
          }
        }
      } else if (status === "plantowatch" || status === "hold") {
        const item = parseSimklMediaObject(media, bucket.mediaType, bucket.isAnime, "watchlist", {
          watchedEpisodes: watchedEps || undefined,
          totalEpisodes: totalEps || undefined,
          nextToWatch,
          lastWatchedAtMs,
        });
        if (item) {
          watchlist.push(item);
        }
      }
    }
  }

  const sortRecent = (a: WebSimklLibraryItem, b: WebSimklLibraryItem) =>
    (b.lastWatchedAtMs || 0) - (a.lastWatchedAtMs || 0);

  return {
    watching: dedupeItems(watching.sort(sortRecent)),
    watchlist: dedupeItems(watchlist.sort(sortRecent)),
    watched: dedupeItems(watched.sort(sortRecent)),
    watchedKeys: [...watchedKeySet],
    episodesCount,
  };
}

export function parseSimklUserStats(payload: unknown): WebSimklStats {
  const root = asRecord(payload);
  if (!root) return { moviesWatched: 0, episodesWatched: 0, totalHoursWatched: 0 };

  const totalMins = asInt(root.total_mins);
  const moviesObj = asRecord(root.movies);
  const tvObj = asRecord(root.tv);
  const animeObj = asRecord(root.anime);

  const moviesWatched = Math.max(0, asInt(asRecord(moviesObj?.completed)?.count));
  const sumSectionEps = (sec: Record<string, unknown> | null): number => {
    if (!sec) return 0;
    const direct = asInt(sec.watched_episodes_count);
    if (direct > 0) return direct;
    return (
      asInt(asRecord(sec.watching)?.watched_episodes_count) +
      asInt(asRecord(sec.completed)?.watched_episodes_count) +
      asInt(asRecord(sec.hold)?.watched_episodes_count)
    );
  };

  const episodesWatched = Math.max(0, sumSectionEps(tvObj) + sumSectionEps(animeObj));
  const totalHoursWatched = Math.max(0, Math.floor(totalMins / 60));

  return { moviesWatched, episodesWatched, totalHoursWatched };
}

async function fetchSimklFavorites(
  clientId: string,
  accessToken: string,
  userId: number,
  fetchImpl: typeof fetch
): Promise<WebSimklLibraryItem[]> {
  try {
    const listsResp = await fetchImpl(`${SIMKL_API_BASE}/lists/user/${userId}?limit=50`, {
      headers: simklHeaders(clientId, accessToken),
    });
    if (!listsResp.ok) return [];
    const listsRoot = asRecord(await listsResp.json().catch(() => null));
    if (!listsRoot || listsRoot.error || !Array.isArray(listsRoot.lists)) return [];

    const favLists = listsRoot.lists
      .map((el) => asRecord(el))
      .filter((obj): obj is Record<string, unknown> => {
        if (!obj) return false;
        const t = asString(obj.type).toLowerCase();
        return (t === "favorite" || t === "favorites") && asInt(obj.id) > 0;
      })
      .slice(0, 4);

    if (favLists.length === 0) return [];

    const pageResults = await Promise.allSettled(
      favLists.map(async (desc) => {
        const listId = asInt(desc.id);
        const name = asString(desc.name).toLowerCase();
        const rawMedia = asString(desc.media_type).toLowerCase();
        const defaultType: "movie" | "series" =
          rawMedia.startsWith("movie") || (!rawMedia && name.includes("movie")) ? "movie" : "series";
        const defaultAnime = rawMedia === "anime" || name.includes("anime");

        const resp = await fetchImpl(`${SIMKL_API_BASE}/lists/${listId}?page=1&limit=50`, {
          headers: simklHeaders(clientId, accessToken),
        });
        if (!resp.ok) return [] as Array<{ pos: number; item: WebSimklLibraryItem }>;
        const root = asRecord(await resp.json().catch(() => null));
        if (!root || root.error || !Array.isArray(root.items)) return [];

        const items: Array<{ pos: number; item: WebSimklLibraryItem }> = [];
        root.items.forEach((rawItem, idx) => {
          const obj = asRecord(rawItem);
          if (!obj) return;
          const nestedMovie = asRecord(obj.movie);
          const nestedShow = asRecord(obj.show);
          const nestedAnime = asRecord(obj.anime);
          const mediaObj = nestedMovie ?? nestedShow ?? nestedAnime ?? obj;
          const rawType = asString(obj.type ?? mediaObj.type).toLowerCase();
          const itemType: "movie" | "series" =
            nestedMovie || rawType === "movie" || rawType === "movies"
              ? "movie"
              : nestedShow || nestedAnime || rawType === "tv" || rawType === "show" || rawType === "shows" || rawType === "anime"
                ? "series"
                : defaultType;
          const itemAnime = defaultAnime || Boolean(nestedAnime) || rawType === "anime";
          const pos = asInt(obj.user_position ?? obj.position) || idx + 1;
          const parsed = parseSimklMediaObject(mediaObj, itemType, itemAnime, "favorite", {
            playlistRank: pos,
            badgeLabel: `#${pos}`,
          });
          if (parsed) items.push({ pos, item: parsed });
        });
        items.sort((a, b) => a.pos - b.pos);
        return items;
      })
    );

    const merged: WebSimklLibraryItem[] = [];
    for (const r of pageResults) {
      if (r.status === "fulfilled") {
        r.value.forEach((entry, idx) => {
          merged.push({ ...entry.item, playlistRank: idx + 1, badgeLabel: `#${idx + 1}` });
        });
      }
    }
    return dedupeItems(merged);
  } catch {
    return [];
  }
}

export async function fetchUserSimklLibrary(
  rawSecrets: SimklSecrets,
  fallbackUsername = "",
  fetchImpl: typeof fetch = fetch
): Promise<WebSimklLibraryResult> {
  const now = Date.now();
  const clientId = asString(rawSecrets.clientId);
  let accessToken = asString(rawSecrets.accessToken);
  let refreshToken = asString(rawSecrets.refreshToken);
  const expiresAtMs = asInt(rawSecrets.expiresAt);
  let refreshedSecrets: SimklSecrets | undefined;

  if (!clientId || (!accessToken && !refreshToken)) {
    return {
      ok: true,
      connected: false,
      username: fallbackUsername,
      syncedAt: now,
      stats: { moviesWatched: 0, episodesWatched: 0, totalHoursWatched: 0 },
      watching: [],
      watchlist: [],
      watched: [],
      favorites: [],
      watchedKeys: [],
    };
  }

  const tokenExpiredOrMissing = !accessToken || (expiresAtMs > 0 && now > expiresAtMs - 300_000);
  if (tokenExpiredOrMissing && refreshToken) {
    const refreshed = await refreshSimklAccessToken(clientId, refreshToken, fetchImpl);
    if (refreshed?.accessToken) {
      accessToken = refreshed.accessToken;
      refreshToken = refreshed.refreshToken ?? refreshToken;
      refreshedSecrets = refreshed;
    }
  }

  if (!accessToken) {
    return {
      ok: true,
      connected: false,
      authExpired: true,
      error: "Simkl session expired. Reconnect Simkl on Mac or Chromecast.",
      username: fallbackUsername,
      syncedAt: now,
      stats: { moviesWatched: 0, episodesWatched: 0, totalHoursWatched: 0 },
      watching: [],
      watchlist: [],
      watched: [],
      favorites: [],
      watchedKeys: [],
    };
  }

  const allItemsUrl =
    `${SIMKL_API_BASE}/sync/all-items/?extended=full&episode_watched_at=yes&allow_rewatch=yes` +
    `&client_id=${encodeURIComponent(clientId)}`;

  let allResp = await fetchImpl(allItemsUrl, {
    headers: simklHeaders(clientId, accessToken),
  });

  if (allResp.status === 401 && refreshToken && !refreshedSecrets) {
    const refreshed = await refreshSimklAccessToken(clientId, refreshToken, fetchImpl);
    if (refreshed?.accessToken) {
      accessToken = refreshed.accessToken;
      refreshToken = refreshed.refreshToken ?? refreshToken;
      refreshedSecrets = refreshed;
      allResp = await fetchImpl(allItemsUrl, {
        headers: simklHeaders(clientId, accessToken),
      });
    }
  }

  if (allResp.status === 401) {
    return {
      ok: true,
      connected: false,
      authExpired: true,
      error: "Simkl session expired. Reconnect Simkl on Mac or Chromecast.",
      username: fallbackUsername,
      syncedAt: now,
      stats: { moviesWatched: 0, episodesWatched: 0, totalHoursWatched: 0 },
      watching: [],
      watchlist: [],
      watched: [],
      favorites: [],
      watchedKeys: [],
    };
  }

  if (allResp.status === 429) {
    const retryAfterSec = Math.max(60, asInt(allResp.headers.get("Retry-After")) || 60);
    return {
      ok: false,
      connected: true,
      rateLimited: true,
      retryAfterSec,
      error: "Simkl API rate limit reached — please retry shortly.",
      username: fallbackUsername,
      syncedAt: now,
      stats: { moviesWatched: 0, episodesWatched: 0, totalHoursWatched: 0 },
      watching: [],
      watchlist: [],
      watched: [],
      favorites: [],
      watchedKeys: [],
    };
  }

  if (!allResp.ok) {
    return {
      ok: false,
      connected: true,
      error: `Simkl returned HTTP ${allResp.status}`,
      username: fallbackUsername,
      syncedAt: now,
      stats: { moviesWatched: 0, episodesWatched: 0, totalHoursWatched: 0 },
      watching: [],
      watchlist: [],
      watched: [],
      favorites: [],
      watchedKeys: [],
    };
  }

  const allJson = await allResp.json().catch(() => null);
  const parsed = parseSimklAllItemsPayload(allJson);

  // Fetch user profile settings (userId + real Simkl display name), then stats & favorites in parallel
  let username = fallbackUsername;
  let userId = 0;
  try {
    const settingsResp = await fetchImpl(`${SIMKL_API_BASE}/users/settings`, {
      headers: simklHeaders(clientId, accessToken),
    });
    if (settingsResp.ok) {
      const settingsObj = asRecord(await settingsResp.json().catch(() => null));
      const userObj = asRecord(settingsObj?.user);
      const accountObj = asRecord(settingsObj?.account);
      const liveName = asString(userObj?.name);
      if (liveName) username = liveName;
      userId = asInt(accountObj?.id ?? userObj?.id);
    }
  } catch {
    // Non-fatal: fallback to cached username and local counts
  }

  let stats: WebSimklStats = {
    moviesWatched: parsed.watched.filter((i) => i.type === "movie").length,
    episodesWatched: parsed.episodesCount,
    totalHoursWatched: 0,
  };
  let favorites: WebSimklLibraryItem[] = [];

  if (userId > 0) {
    const [statsRes, favsRes] = await Promise.allSettled([
      fetchImpl(`${SIMKL_API_BASE}/users/${userId}/stats`, {
        headers: simklHeaders(clientId, accessToken),
      }).then(async (r) => (r.ok ? parseSimklUserStats(await r.json().catch(() => null)) : null)),
      fetchSimklFavorites(clientId, accessToken, userId, fetchImpl),
    ]);

    if (statsRes.status === "fulfilled" && statsRes.value) {
      const s = statsRes.value;
      if (s.moviesWatched > 0 || s.episodesWatched > 0 || s.totalHoursWatched > 0) {
        stats = s;
      }
    }
    if (favsRes.status === "fulfilled" && Array.isArray(favsRes.value)) {
      favorites = favsRes.value;
    }
  }

  return {
    ok: true,
    connected: true,
    username,
    syncedAt: Date.now(),
    stats,
    watching: parsed.watching,
    watchlist: parsed.watchlist,
    watched: parsed.watched,
    favorites,
    watchedKeys: parsed.watchedKeys,
    refreshedSecrets,
  };
}
