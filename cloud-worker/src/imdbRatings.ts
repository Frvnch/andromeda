/**
 * Weekly IMDb non-commercial ratings dataset diff sync (`title.ratings.tsv.gz`) & batch lookup API.
 *
 * Streams and decompresses `https://datasets.imdbws.com/title.ratings.tsv.gz` on the fly via
 * Web Streams `DecompressionStream("gzip")` (zero full-file RAM buffering), reads existing D1 rows
 * first (5M free reads/day), and ONLY writes genuinely new or materially changed titles with a strict
 * 5,000-write ceiling so the cron never exhausts Cloudflare D1's 100,000 free daily row writes.
 */

const IMDB_RATINGS_DATASET_URL = "https://datasets.imdbws.com/title.ratings.tsv.gz";
const MIN_VOTES_THRESHOLD = 10_000;
const MAX_CANDIDATES_SCANNED = 25_000;
const MAX_ACTUAL_WRITES_PER_RUN = 5_000;
const LOOKUP_CHUNK_SIZE = 50;
const D1_WRITE_BATCH_SIZE = 100;
const MAX_LOOKUP_IDS = 150;

export interface ImdbRatingEntry {
  rating: number;
  votes: number;
}

export async function syncDailyImdbRatings(
  db: D1Database,
  datasetUrl = IMDB_RATINGS_DATASET_URL,
  minVotes = MIN_VOTES_THRESHOLD,
  maxWrites = MAX_ACTUAL_WRITES_PER_RUN
): Promise<{ imported: number; skipped: number; unchanged: number }> {
  const resp = await fetch(datasetUrl, {
    headers: { "User-Agent": "Andromeda/2.0 (IMDb Weekly Diff Ratings Sync)" },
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
  let scannedCandidates = 0;
  let imported = 0;
  let unchanged = 0;
  let skipped = 0;
  let pending: Array<{ tconst: string; rating: number; votes: number }> = [];

  const flushBatch = async () => {
    if (pending.length === 0 || imported >= maxWrites) {
      pending = [];
      return;
    }

    // Read existing ratings first (D1 free tier gives 5,000,000 reads/day vs 100,000 writes/day)
    const existing = new Map<string, ImdbRatingEntry>();
    for (let i = 0; i < pending.length; i += LOOKUP_CHUNK_SIZE) {
      const chunk = pending.slice(i, i + LOOKUP_CHUNK_SIZE);
      const placeholders = chunk.map(() => "?").join(",");
      const res = await db
        .prepare(`SELECT tconst, rating, votes FROM imdb_ratings WHERE tconst IN (${placeholders})`)
        .bind(...chunk.map((r) => r.tconst))
        .all<{ tconst: string; rating: number; votes: number }>();
      for (const row of res.results ?? []) {
        existing.set(row.tconst, { rating: row.rating, votes: row.votes });
      }
    }

    const dirty: Array<{ tconst: string; rating: number; votes: number }> = [];
    for (const row of pending) {
      const prev = existing.get(row.tconst);
      if (
        prev &&
        Math.abs(prev.rating - row.rating) < 0.05 &&
        Math.abs(prev.votes - row.votes) < 5_000
      ) {
        unchanged++;
        continue;
      }
      if (imported + dirty.length >= maxWrites) {
        skipped++;
        continue;
      }
      dirty.push(row);
    }

    pending = [];
    if (dirty.length === 0) return;

    for (let i = 0; i < dirty.length; i += D1_WRITE_BATCH_SIZE) {
      const slice = dirty.slice(i, i + D1_WRITE_BATCH_SIZE);
      const stmts = slice.map((row) =>
        db
          .prepare(
            "INSERT INTO imdb_ratings (tconst, rating, votes, updated_at) VALUES (?, ?, ?, ?) ON CONFLICT(tconst) DO UPDATE SET rating = excluded.rating, votes = excluded.votes, updated_at = excluded.updated_at"
          )
          .bind(row.tconst, row.rating, row.votes, now)
      );
      await db.batch(stmts);
      imported += slice.length;
    }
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
      if (scannedCandidates >= MAX_CANDIDATES_SCANNED || imported >= maxWrites) {
        skipped++;
        continue;
      }
      scannedCandidates++;
      pending.push({ tconst, rating, votes: Math.trunc(votes) });
      if (pending.length >= D1_WRITE_BATCH_SIZE) {
        await flushBatch();
      }
    }
  }

  if (leftover.trim() && !isFirstLine && scannedCandidates < MAX_CANDIDATES_SCANNED && imported < maxWrites) {
    const parts = leftover.trim().split("\t");
    if (parts.length >= 3 && parts[0].startsWith("tt")) {
      const rating = Number(parts[1]);
      const votes = Number(parts[2]);
      if (Number.isFinite(rating) && Number.isFinite(votes) && votes >= minVotes) {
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

  return { imported, skipped, unchanged };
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
  for (let i = 0; i < cleanIds.length; i += LOOKUP_CHUNK_SIZE) {
    const chunk = cleanIds.slice(i, i + LOOKUP_CHUNK_SIZE);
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
