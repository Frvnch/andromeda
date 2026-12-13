# Andromeda Project Status

**Last updated:** 2026-12-12
**Repo:** `CouchPlay/` (Kotlin Multiplatform: Android TV, macOS, Windows)

## Current State
Previous Android TV + global features and **Prompts 1–8** are implemented and committed locally on `main` (unpushed). Remote Cloudflare Worker secrets (`SERIESGRAPH_API_KEY`, `GEMINI_API_KEY`), remote D1 `users.avatar_id` migration, and a live test Worker deploy are in place; a Mac test build was installed after Prompt 7 (`AppStrings` converted to `@Immutable interface`). Per the stacked-prompts workflow, full combined builds, APK packaging, final `wrangler deploy`, and Android TV ADB installs are deferred until **Prompt 10**.

## Just Achieved (Prompt 8 — 5 Targeted Bug Fixes)
1. **[Android TV ONLY] Fixed Broken Genre & Category Filters (`TmdbCatalogProvider.kt`, `DiscoverScreen.kt`, `CouchPlayController.kt`):**
   - Added strict Movie vs. TV TMDB genre ID resolution (`resolveDiscoverGenreParam`, `resolveFallbackGenreName`, `genresForMediaFilter`, `normalizeGenreIdForMediaFilter`) so `/discover/tv` never receives Movie-only IDs (like `878` which TMDB ignored and returned unfiltered *Law & Order*) and `/discover/movie` never receives TV-only IDs (like `10765`, `10759`, `10762`, `10768`).
   - On Android TV (`isTv`), Discover filters its genre strip to valid genres for the active media tab and maps/resets incompatible genre IDs immediately on filter switch (keeping Desktop's working strip intact).
   - Scoped `CouchPlayController.loadCategoryTab` with monotonic `categoryLoadSeq` and `(category, tmdbLanguageTag, uiLanguage, animationEnabled)` cache keys to prevent cross-tab or stale in-flight query bleed.
2. **[Android TV Focus] Reset Carousel Scroll Positions to Index `0` Across All Tabs (`TvPlatformUi.kt`, `FluidShelfRow.kt`, `DiscoverScreen.kt`, `LiveSportsScreen.kt`, `CouchPlayApp.kt`):**
   - Added `registerCarouselReset` / `resetCarouselsToStart()` on `TvBrowseNavCoordinator`, invoked on `focusTopNav()`, `focusFirstContent()`, and Android TV tab switches (clearing horizontal shelf offsets in `BrowseViewStateStore` and snapping all TV `FluidShelfSection` / filter `LazyRow`s back to index `0` flush left, while keeping Browse → Detail → Back restoration and Mac/Windows mouse/trackpad scrolling untouched).
3. **[Global] Fixed `Films Québécois` Empty & Sticky Filter + Off-by-Default Settings Toggle (`ProfileModels.kt`, `AppStrings.kt`, `SettingsScreen.kt`, `DiscoverScreen.kt`, `CouchPlayController.kt`, `TmdbCatalogProvider.kt`):**
   - Fixed sticky state where clicking other genres or switching Discover tabs left `quebecOnly = true` (and where clicking `Films Québécois` retained a previously selected genre).
   - Fixed empty TMDB query by sending clean `with_origin_country=CA&with_original_language=fr` with modest vote thresholds (`vote_count.gte=10`), no restrictive 180-day trending window or conflicting `with_genres`, and falling back to `DEFAULT_CLOUD_BASE_URL` when `cloudBaseUrl` is blank.
   - Added per-profile `showQuebecFilmsFilter: Boolean = false` toggle in **Settings → General** (`Show "Films Québécois" Filter` / `Afficher le filtre « Films Québécois »`), completely hiding the pill and deactivating its query params when unchecked.
4. **[Global] Fixed `Return to LIVE` / `LIVE` Button on Regular Movies & TV Shows (`AndroidMedia3Player.kt`, `MpvEngine.swift`, `PlayerViewModel.swift`, `WindowsMpvNativeBridge.kt`, `WindowsEmbeddedPlayerScreen.kt`):**
   - Removed all heuristic `detectedLiveStream = true` triggers that promoted VOD movies/episodes to live whenever `duration` was temporarily `0`, `NaN`, `Infinity`, `isIndefinite`, or `isCurrentMediaItemDynamic` during load/remux.
   - Enforced strict explicit `isLive` (`item.isLiveEvent || stream.isLive` / `config.isLive`) across all three platforms and explicitly reset live metrics on unmount/cleanup.
5. **[Global] Horizontal `16:9` Live Sports Cards (`LiveSportsScreen.kt`, `LiveSportsProvider.kt`):**
   - Switched Live Sports grid to `GridCells.Adaptive(if (isTv) 260.dp else 280.dp)` (~4 cards per row) and `LiveSportEventCard` to `.aspectRatio(16f / 9f)` (`480×270` TV decode target, preferring landscape `backdropUrl`) so team logos, `VS`, league icons, and times render uncropped, with match title and subtitle below.
   - Stripped raw leading `🔴` emoji from upstream titles while preserving live-status detection.

## Previously Completed (Committed Locally)
- **Prompt 7:** Gemini 3.5 Flash-Lite Hybrid AI Search Worker route (`GET /search/ai`, 24h edge cache, `x-goog-api-key` only, `GEMINI_API_KEY` uploaded) + smart explicit-submit Hybrid Search UI + `AppStrings` `@Immutable interface` refactor.
- **Prompt 6:** 30 pre-generated character-only avatars (including Dune/Arrakis), first-login Account Setup avatar step, reusable Settings & Profile Switcher picker, local + remote D1 `avatar_id` sync.
- **Prompt 5:** Series Graph Episode Ratings heatmap screen (`EpisodeRatingsScreen.kt`), TV-only `Ratings`/`Notes` entry point, Cloudflare Worker `/ratings/tv/:tmdbId` 12-hour edge proxy (`SERIESGRAPH_API_KEY` uploaded).
- **Prompt 4:** Live Stream Playback Profile, safe live-edge join, clickable/D-pad-focusable `LIVE`/`DIRECT` jump-back button, discontinuity recovery, and live HLS Worker proxy optimization.
- **Prompt 3:** Desktop right-click card context menu, global Rewatch mode with Simkl/Cloud conflict protection, Discover `Films Québécois` filter, and Android TV/macOS/Windows headphone media buttons.
- **Prompt 2:** Strict 8-sport Live Sports whitelist + replay removal, full Live Sports isolation, Discover-style `LiveSportsScreen`, and `Settings > Live Sports` ESPN logo-only team picker.
- **Prompt 1:** Windows native `libmpv-2.dll` player + installer/CI bundling, stream proxy hardening, cross-platform update popup, Android TV `ACTION_MANAGE_UNKNOWN_APP_SOURCES` flow.
- **Pre-Prompt Baseline:** Android TV Search IME, 90% auto-watched + removed manual TV pill, long-press → See Details focus trap fix, Currently Watching → Show Details, `ShowProgressResolver`, Simkl episode-level sync + season checkmarks + strict 100% show Watched badge, Library smart default tab, EN/FR audio filter, Details language badges, VFQ-first stream ranking.

## Next Steps
1. Implement **Prompt 9** (`Promt 9 -French UI .txt`), update `status.md`, and commit locally.
2. Execute **Prompt 10** (`Prompt-10-final-build-fix-deploy.txt`): run full cross-platform builds & unit tests, fix any compile/test issues, run `wrangler deploy`, and deploy to Android TV via ADB if connected.
3. Push and release via `./scripts/release.sh patch` once explicitly requested.
