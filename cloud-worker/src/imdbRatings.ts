/**
 * Daily IMDb non-commercial ratings dataset sync (`title.ratings.tsv.gz`) & batch lookup API.
 *
 * Streams and decompresses `https://datasets.imdbws.com/title.ratings.tsv.gz` on the fly via
 * Web Streams `DecompressionStream("gzip")` (zero full-file RAM buffering) and upserts titles
 * meeting the vote threshold into D1 `imdb_ratings` for instant rate-limit-free IMDb overlays.
 */

const IMDB_RATINGS_DATASET_URL = "https://datasets.imdbws.com/title.ratings.tsv.gz";
// Free-tier D1 safe defaults: >=2,500 votes (~40k popular movies/shows) + diff-only upsert
// keeps weekly sync well under Cloudflare D1's 100,000 rows/day free write limit.
const MIN_VOTES_THRESHOLD = 2500;
const MAX_UPSERT_CANDIDATES = 40_000;
const D1_BATCH_SIZE = 250;
const MAX_LOOKUP_IDS = 150;

export interface ImdbRatingEntry {
  rating: number;
  votes: number;
}

export async function syncDailyImdbRatings(
  db: D1Database,
  datasetUrl = IMDB_RATINGS_DATASET_URL,
  minVotes = MIN_VOTES_THRESHOLD,
  maxCandidates = MAX_UPSERT_CANDIDATES
): Promise<{ imported: number; skipped: number }> {
  const resp = await fetch(datasetUrl, {
    headers: { "User-Agent": "Andromeda/2.0 (IMDb Daily Ratings Sync)" },
  });
  if (!resp.ok || !resp.body) {
    throw new Error(`Failed to fetch IMDb ratings dataset (HTTP ${resp.status})`);
  }

  const isGzip = datasetUrl.endsWith(".gz") || (resp.headers.get("Content-Type") ?? "").includes("gzip");
  const textStream = (
    isGzip ? resp.body.pipeThrough(new DecompressionStream("gzip")) : resp.body
  ).pipeThrough(new TextDecoderStream());

  const reader = textStream.getReader();
  const now = Date.now();
  let leftover = "";
  let isFirstLine = true;
  let imported = 0;
  let skipped = 0;
  let pending: Array<{ tconst: string; rating: number; votes: number }> = [];

  const flushBatch = async () => {
    if (pending.length === 0) return;
    const stmts = pending.map((row) =>
      db
        .prepare(
          "INSERT INTO imdb_ratings (tconst, rating, votes, updated_at) VALUES (?, ?, ?, ?) ON CONFLICT(tconst) DO UPDATE SET rating = excluded.rating, votes = excluded.votes, updated_at = excluded.updated_at WHERE imdb_ratings.rating != excluded.rating OR abs(imdb_ratings.votes - excluded.votes) >= 500"
        )
        .bind(row.tconst, row.rating, row.votes, now)
    );
    await db.batch(stmts);
    imported += pending.length;
    pending = [];
  };

  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    leftover += value;
    const lines = leftover.split("\n");
    leftover = lines.pop() ?? "";

    for (const rawLine of lines) {
      if (isFirstLine) {
        isFirstLine = false;
        continue;
      }
      const line = rawLine.trim();
      if (!line) continue;
      const tab1 = line.indexOf("\t");
      const tab2 = tab1 > 0 ? line.indexOf("\t", tab1 + 1) : -1;
      if (tab1 <= 0 || tab2 <= tab1) continue;

      const tconst = line.slice(0, tab1);
      if (!tconst.startsWith("tt")) continue;
      const rating = Number(line.slice(tab1 + 1, tab2));
      const votes = Number(line.slice(tab2 + 1));
      if (!Number.isFinite(rating) || !Number.isFinite(votes) || votes < minVotes) {
        skipped++;
        continue;
      }
      if (imported + pending.length >= maxCandidates) {
        skipped++;
        continue;
      }
      pending.push({ tconst, rating, votes: Math.trunc(votes) });
      if (pending.length >= D1_BATCH_SIZE) {
        await flushBatch();
      }
    }
  }

  if (leftover.trim() && !isFirstLine) {
    const parts = leftover.trim().split("\t");
    if (parts.length >= 3 && parts[0].startsWith("tt")) {
      const rating = Number(parts[1]);
      const votes = Number(parts[2]);
      if (Number.isFinite(rating) && Number.isFinite(votes) && votes >= minVotes && imported + pending.length < maxCandidates) {
        pending.push({ tconst: parts[0], rating, votes: Math.trunc(votes) });
      }
    }
  }
  await flushBatch();

  await db
    .prepare(
      "INSERT INTO app_settings (key, value, updated_at) VALUES ('imdb_ratings_last_sync', ?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value, updated_at = excluded.updated_at"
    )
    .bind(String(now), now)
    .run();

  return { imported, skipped };
}

export async function lookupImdbRatings(
  db: D1Database,
  rawIds: string[]
): Promise<Record<string, ImdbRatingEntry>> {
  const cleanIds = Array.from(
    new Set(
      rawIds
        .map((id) => id.trim())
        .filter((id) => /^tt\d{5,12}$/.test(id))
    )
  ).slice(0, MAX_LOOKUP_IDS);

  if (cleanIds.length === 0) return {};

  const out: Record<string, ImdbRatingEntry> = {};
  // Query in safe SQLite bind parameter chunks (<= 50)
  for (let i = 0; i < cleanIds.length; i += 50) {
    const chunk = cleanIds.slice(i, i + 50);
    const placeholders = chunk.map(() => "?").join(",");
    const res = await db
      .prepare(`SELECT tconst, rating, votes FROM imdb_ratings WHERE tconst IN (${placeholders})`)
      .bind(...chunk)
      .all<{ tconst: string; rating: number; votes: number }>();
    for (const row of res.results ?? []) {
      out[row.tconst] = { rating: row.rating, votes: row.votes };
    }
  }
  return out;
}
