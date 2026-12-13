# Andromeda Project Status

**Last updated:** 2026-12-12
**Repo:** `CouchPlay/` (Kotlin Multiplatform: Android TV, macOS, Windows)

## Current State
Previous Android TV + global features and **Prompts 1–7** are implemented and committed locally on `main` (unpushed). Remote Cloudflare Worker secrets (`SERIESGRAPH_API_KEY`, `GEMINI_API_KEY`) and the remote D1 `users.avatar_id` column migration are already in place. Per the stacked-prompts workflow, full app builds, APK packaging, `wrangler deploy`, and Android TV ADB installs are deferred until **Prompt 10**.

## Just Achieved (Prompt 7 — Hybrid AI Search)
- **Uploaded `GEMINI_API_KEY` Secret via Wrangler:**
  - Piped the opaque `AQ.` key non-interactively via `wrangler secret put GEMINI_API_KEY` for Worker `andromeda-cloud` (`Success! Uploaded secret GEMINI_API_KEY`). Zero raw key values exist in any tracked file.
- **Cloudflare Worker `GET /search/ai?q=...&lang=...` (`cloud-worker/src/index.ts`, `cloud-worker/test/worker.test.ts`):**
  - Declared `GEMINI_API_KEY?: string` on `Env` (treated as opaque string; no `AIza` regex).
  - Normalizes `q` (`trim().toLowerCase().replace(/\s+/g, " ")`) and `lang` (`en`/`fr`), rejects empty or `> 160` char queries with `400`, and checks `caches.default` with a **24-hour TTL** (`Cache-Control: public, max-age=86400`) before calling Gemini.
  - Calls native `POST https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent` using **only** the `x-goog-api-key` header (never `Authorization: Bearer` or `/v1beta/openai/`) with structured JSON output (`responseMimeType: "application/json"`) strictly scoped to movies/TV (`typo_fix` and `recommendations`, max 10 candidates, no Live Sports).
  - Resolves every candidate in parallel against TMDB (`/search/movie` / `/search/tv` with year-aware best-match scoring + deduplication by `(mediaType, tmdbId)`), returning real TMDB media card objects plus `{ ok, mode, correctedQuery, results, fallback }`.
  - Gracefully degrades to HTTP `200` `{ results: [], fallback: true }` if `GEMINI_API_KEY` is missing, Gemini returns `401`/`429`, or upstream times out. Verified TypeScript cleanly via `npx tsc --noEmit`.
- **Hybrid Search UI & Smart Triggers (`HybridSearchHeuristics.kt`, `CloudModels.kt`, `CloudAccountClient.kt`, `CouchPlayController.kt`, `CouchPlayApp.kt`, `SearchScreen.kt`, `AppStrings.kt`, `HybridSearchHeuristicsTest.kt`):**
  - Live typing (`updateSearchQuery`) stays 100% instant TMDB/provider search with **zero per-keystroke AI calls**; toggling `All / Movies / Shows` filters active AI results locally without re-calling Gemini.
  - Explicit submit (`Enter` / `Search` / `Done`) triggers `/search/ai` ONLY on natural-language / similarity queries (4+ words or EN/FR discovery keywords) OR zero/weak TMDB matches (typo recovery).
  - Added compact, D-pad-focusable **`AI Search`** / **`Recherche IA`** pill beside the search bar (zero GPU blur, crisp focus border), lightweight non-blocking loading state, stale-request cancellation, Live Sports exclusion, and localized status banners (`Showing results for "..."` / `Résultats pour « ... »` and `Smart matches for "..."` / `Suggestions pour « ... »`) above Andromeda's existing `PosterCard` grid.

## Previously Completed (Committed Locally)
- **Prompt 6:** 30 pre-generated character-only avatars (including Dune/Arrakis), first-login Account Setup avatar step with returning-user auto-skip, reusable Settings & Profile Switcher avatar picker, local + remote D1 `avatar_id` sync (`ALTER TABLE users ADD COLUMN avatar_id TEXT` migrated).
- **Prompt 5:** Series Graph Episode Ratings heatmap screen (`EpisodeRatingsScreen.kt`), TV-only `Ratings` / `Notes` entry point on `DetailScreen.kt`, Cloudflare Worker `/ratings/tv/:tmdbId` 12-hour edge proxy (`SERIESGRAPH_API_KEY` secret uploaded via Wrangler).
- **Prompt 4:** Live Stream Playback Profile (`AndroidMedia3Player`, macOS `MpvEngine`, Windows `libmpv`), safe live-edge join, clickable/D-pad-focusable `LIVE` / `DIRECT` button & DVR rewind, discontinuity recovery, and zero-cache live HLS Worker proxy optimization.
- **Prompt 3:** Desktop right-click card context menu (macOS/Windows), global Rewatch (`Rewatch`/`Revoir`) mode with Simkl/Cloud conflict protection, Discover-only `Films Québécois` movie filter, and Android TV/macOS/Windows headphone media button controls.
- **Prompt 2:** Strict 8-sport Live Sports whitelist + replay removal, strict Live Sports isolation from Home/Search/Continue Watching/Simkl, Discover-style `LiveSportsScreen` redesign, and `Settings > Live Sports` with 7-day cached ESPN logo-only team picker.
- **Prompt 1:** Windows native in-app `libmpv-2.dll` (D3D11VA) video player, Windows installer/CI bundling, `cloud-worker/src/streamProxy.ts` media header & CORS hardening, cross-platform cold-launch Update Available popup parity, and Android TV first-time `ACTION_MANAGE_UNKNOWN_APP_SOURCES` permission flow.
- **Pre-Prompt Baseline:** Android TV Search IME, 90% auto-watched + removed manual TV pill, long-press → See Details focus trap fix, Currently Watching → Show Details, `ShowProgressResolver` resume / active season / dynamic CTA, Simkl episode-level watched sync + season checkmarks + strict 100% show Watched badge, Library smart default tab, EN/FR-only audio filter, Details language badges, and VFQ-first stream ranking.

## Next Steps
1. Implement **Prompt 9** (`Promt 9 -French UI .txt`), update `status.md`, and commit locally.
2. Execute **Prompt 10** (`Prompt-10-final-build-fix-deploy.txt`): run full cross-platform builds & unit tests, fix any compile/test issues, run `wrangler deploy`, and deploy to Android TV via ADB if connected.
3. Push and release via `./scripts/release.sh patch` once explicitly requested.
