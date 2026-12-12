# Andromeda Project Status

**Last updated:** 2026-12-12
**Repo:** `CouchPlay/` (Kotlin Multiplatform: Android TV, macOS, Windows)

## Current State
Previous Android TV + global features, **Prompt 1** (Windows embedded `libmpv` player, stream proxy headers, cross-platform update popup & TV permission flow), **Prompt 2** (Discover-style Live Sports redesign, strict 8-sport whitelist & replay removal, full Live Sports isolation, and Settings > Live Sports with cached ESPN logo-only team picker), **Prompt 3** (macOS/Windows right-click card context menu, global Rewatch mode with Simkl/Cloud conflict protection, Discover-only `Films Québécois` movie filter, and Android TV/macOS/Windows headphone media button support), **Prompt 4** (Live Stream Playback Profile, safe live-edge join, clickable/D-pad-focusable `LIVE` / `DIRECT` jump-back button, discontinuity/PTS recovery, and live HLS proxy optimization), and **Prompt 5** (Series Graph Episode Ratings heatmap screen + Cloudflare Worker `/ratings/tv/:tmdbId` 12-hour edge proxy + `SERIESGRAPH_API_KEY` secret uploaded via Wrangler + TV Show Details `Ratings` / `Notes` entry point) are implemented and committed locally (unpushed). Per the stacked-prompts workflow, full app builds / APK packaging / `wrangler deploy` / ADB deploys are deferred until Prompt 10.

## Just Achieved (Prompt 5)
- **Cloudflare Worker Series Graph Proxy (`cloud-worker/src/index.ts`):**
  - Uploaded `SERIESGRAPH_API_KEY` to Worker `andromeda-cloud` via `npx wrangler secret put SERIESGRAPH_API_KEY` (confirmed present in `npx wrangler secret list`, never committed to any tracked file).
  - Declared `SERIESGRAPH_API_KEY?: string` on `Env` with zero key hardcoding or leakage in tracked files (`npx tsc --noEmit` verified clean).
  - Added `GET /ratings/tv/:tmdbId` (and `/v1/ratings/tv/:tmdbId` alias) calling `https://api.seriesgraph.com/v1/shows/{tmdbId}/episodes` with `X-API-Key`, optional `tt...` IMDb→TMDB fallback lookup when a client only has an IMDb ID, 12-hour Cloudflare edge caching (`caches.default` + `cf: { cacheTtl: 43200, cacheEverything: true }` + `Cache-Control: public, max-age=43200`), normalized per-episode `{ season, episode, rating, votes }` + grouped `seasons` + `attribution` (`text`, `icon`, `url`, `required`), and graceful HTTP `200` `{ notFound: true }` on 404/unrated/missing secret.
- **TV Show Details Entry Point & Routing (`DetailScreen.kt`, `CouchPlayController.kt`, `CouchPlayApp.kt`, `ImdbEnricher.kt`):**
  - Preserved resolved `tmdbId` inside `ImdbEnricher.buildMergedDetail`.
  - Added `SeriesGraphEpisodeRating`, `SeriesGraphAttribution`, `SeriesGraphShowRatings` in `CloudModels.kt`, `CloudAccountClient.fetchSeriesGraphRatings(...)`, and in-memory session caching in `CouchPlayController`.
  - Added D-pad-focusable `Ratings` / `Notes` button (`Icons.Rounded.GridView`) strictly on TV Show Details (`MediaType.SERIES` only — never on Movies), with deterministic Back navigation that restores D-pad focus straight back to the `Ratings` button.
- **Episode Ratings Heatmap Screen (`EpisodeRatingsScreen.kt`, `AppStrings.kt`):**
  - Dark-themed responsive screen with zero GPU blur, top header, localized EN/FR 6-tier color legend (`Awesome`/`Exceptionnel` `#186A3B` → `Garbage`/`Nul` `#62336B`), fixed-height interactive episode inspection strip (episode title, air date, rating + votes, watched checkmark, action hint — zero layout shift), sticky `S1..Sn` headers, sticky `E1..En` labels, `#BDBDBD` + `?` unrated TMDB tiles, blank non-focusable cells for shorter seasons, sticky bottom `AVG.` / `MOY.` row with tier-colored bottom bars, full 2D D-pad navigation with centered smooth scrolling, mouse hover/click on macOS/Windows, OK/click-to-play on aired episodes, and required unaltered Series Graph icon + `"Series Graph"` attribution linked to `attribution.url` (non-focus-trapping on Android TV).

## Previously Completed (Committed Locally)
- **Prompt 4:** Live Stream Playback Profile (`AndroidMedia3Player`, macOS `MpvEngine`, Windows `libmpv`), safe live-edge join, clickable/D-pad-focusable `LIVE` / `DIRECT` button & DVR rewind, discontinuity recovery, and zero-cache live HLS Worker proxy optimization.
- **Prompt 3:** Desktop right-click card context menu (macOS/Windows), global Rewatch (`Rewatch`/`Revoir`) mode with Simkl/Cloud conflict protection, Discover-only `Films Québécois` movie filter, and Android TV/macOS/Windows headphone media button controls.
- **Prompt 2:** Strict 8-sport Live Sports whitelist + replay removal, strict Live Sports isolation from Home/Search/Continue Watching/Simkl, Discover-style `LiveSportsScreen` redesign, and `Settings > Live Sports` with 7-day cached ESPN logo-only team picker.
- **Prompt 1:** Windows native in-app `libmpv-2.dll` (D3D11VA) video player, Windows installer/CI bundling, `cloud-worker/src/streamProxy.ts` media header & CORS hardening, cross-platform cold-launch Update Available popup parity, and Android TV first-time `ACTION_MANAGE_UNKNOWN_APP_SOURCES` permission flow.
- **Pre-Prompt Baseline:** Android TV Search IME, 90% auto-watched + removed manual TV pill, long-press → See Details focus trap fix, Currently Watching → Show Details, `ShowProgressResolver` resume / active season / dynamic CTA, Simkl episode-level watched sync + season checkmarks + strict 100% show Watched badge, Library smart default tab, EN/FR-only audio filter, Details language badges, and VFQ-first stream ranking.

## Next Steps
1. Proceed through remaining stacked prompts (**Prompt 6, Prompt 7, Prompt 9**).
2. Run combined build, unit tests, `wrangler deploy`, and Android TV ADB deploy in **Prompt 10**.
3. Push and release via `./scripts/release.sh patch` once all prompts are complete and verified.
