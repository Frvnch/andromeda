# Andromeda Project Status

**Last updated:** 2026-12-12
**Repo:** `CouchPlay/` (Kotlin Multiplatform: Android TV, macOS, Windows)

## Current State
All Android TV + global features, **Prompts 1–10**, Smart Auto-AI Search, and the latest **3-part fix pass** (Quebec Movies & TV filters, French `fr-FR` TMDB + zero-key ElfHosted metadata localization, and 10s-locked Live Sports edge/anti-stall tuning) are implemented, verified with scoped builds/tests across all targets, and committed locally on `main` (unpushed). Remote Cloudflare Worker (`andromeda-cloud`, version `8ace3099-bb65-4d70-9b4b-e84a7473b7fe`) needs a `wrangler deploy` only when the user is ready to deploy the updated `fr-FR` + transient-retry `streamProxy.ts` Worker changes.

## Just Achieved (Quebec Discover Filters, French fr-FR Metadata & 10s Live Edge Tuning)
1. **Fixed `Films Québécois` 0 Results & Added `Télé Québécoise` (`TmdbCatalogProvider.kt`, `DiscoverScreen.kt`, `CouchPlayController.kt`, `AppStrings.kt`):**
   - Root cause: Worker `/v1/tmdb/...` returns `503 tmdb_not_configured` (no TMDB v3 key in Vault), and `fetchDiscoverSingleType` fell through to `isQuebecMovies -> emptyList()` with no fallback.
   - Primary TMDB v3 `/discover/movie` & `/discover/tv` queries send `with_origin_country=CA&with_original_language=fr&sort_by=popularity.desc` (no conflicting genre ID or high `vote_count.gte`), and zero-key fallback (`fetchQuebecFallback`) queries JustWatch CA across Quebec broadcasters (`tva`, `tvu`, `teq`) filtering French-original Quebec movies & shows.
   - Added `Télé Québécoise` pill to Discover TV Shows, cleared `quebecOnly` on tab/genre switches, and unified both under the default-off `Settings > General` toggle (`Show Quebec Content Filters` / `Afficher les filtres Québec (Films & Télé)`).
2. **Fixed French Metadata Across Titles, Synopses & Episodes (`ProfileModels.kt`, `LocalProfileStore.kt`, `ImdbEnricher.kt`, `SourceManager.kt`, `TmdbCatalogProvider.kt`, `CouchPlayController.kt`, `cloud-worker/src/index.ts`, `cloud-worker/src/webCatalog.ts`):**
   - Switched TMDB metadata language from `fr-CA` to `fr-FR` (keeping `VFQ`/`fr-CA` audio preference untouched) with per-field `en-US` fallback for missing overviews.
   - Routed zero-key `tmdb.elfhosted.com` calls through `/%7B%22language%22%3A%22fr-FR%22%7D` in French mode across `LocalProfileStore`, `SourceManager`, `ImdbEnricher`, `TmdbCatalogProvider`, and Worker fallbacks (delivering French titles, synopses, genres, and episode titles/descriptions even without a Worker TMDB key).
   - Scoped `SourceManager.detailCache`, `ImdbEnricher.detailCache`, `TmdbCatalogProvider.brandFallbackCatalogCache`, and `quebecFallbackCache` by language tag, and cleared + reloaded Home, Discover, and active Details live on language toggle.
3. **Locked Live Sports Edge to 10s & Eliminated ~15s Post-`LIVE` Stall (`AndroidMedia3Player.kt`, `MpvEngine.swift`, `PlayerViewModel.swift`, `WindowsMpvNativeBridge.kt`, `WindowsEmbeddedPlayerScreen.kt`, `cloud-worker/src/streamProxy.ts`):**
   - Android Media3: `targetOffsetMs=10_000L`, `minOffsetMs=8_000L`, `maxOffsetMs=18_000L`, speed capped to `0.98f..1.01f` (removed `1.05f`), live `DefaultLoadControl` set to `minBufferMs=10_000`, `maxBufferMs=30_000`, `bufferForPlaybackMs=3_500`, `bufferForPlaybackAfterRebufferMs=5_000`.
   - macOS & Windows `libmpv`: `cache=yes`, `cache-secs=20`, `demuxer-readahead-secs=10`, `demuxer-max-bytes=64MiB`, `cache-pause=yes`, `cache-pause-wait=4`, `speed=1.00`, `jumpToSafeLiveEdge` seeks explicitly to `liveEdge - 10s`.
   - Active `LIVE`/`DIRECT` threshold raised to `18s` across all 3 platforms so normal jitter around the 10s buffered point stays lit as `LIVE`.
   - Added 1-retry 250ms transient upstream recovery (`502`/`503`/`504`/network error) to `streamProxy.ts` while preserving `Cache-Control: no-store` on manifests and chunked segment streaming.
4. **Scoped Verification:** `:shared:desktopTest`, `:desktopApp:compileKotlin`, `:androidApp:compileDebugKotlin`, `./scripts/build-mac-native.sh`, and `cloud-worker` (`tsc --noEmit` + 10/10 Vitest) all passed cleanly.

## Previously Completed (Committed Locally)
- **French TMDB v3 Search/Details & Prompt 10 Verification:** Verified full builds across Android TV APK, macOS, Windows CI, and Cloudflare Worker; installed `/Applications/Andromeda.app` locally.
- **Smart Auto-AI Search:** Automatic 750ms post-typing AI rescue for typos/missing letters/empty/weak/natural-language queries, tighter similarity & 2-word typo heuristics, in-flight deduplication, localized `SearchScreen` pills, and Prompt 9 `LocalAppStrings` fixes.
- **Prompt 9:** Complete French UI localization audit & cleanup (536 keys with 1:1 EN/FR parity across 34 files, player UI overlays, French `fr-CA` TMDB metadata & dates).
- **Prompt 8:** Android TV strict Movie/TV TMDB genre filter isolation + `categoryLoadSeq`; Android TV carousel scroll reset to index `0`; `Films Québécois` query/sticky fix + off-by-default Settings toggle; removed VOD `LIVE` false-positive heuristics across all 3 platforms; `16:9` landscape Live Sports cards with `🔴` stripped.
- **Prompt 7:** Gemini 3.5 Flash-Lite Hybrid AI Search Worker route (`GET /search/ai`, 24h edge cache, `x-goog-api-key` only, `GEMINI_API_KEY` uploaded) + smart explicit-submit Hybrid Search UI + `AppStrings` `@Immutable interface` refactor.
- **Prompt 6:** 30 pre-generated character-only avatars (including Dune/Arrakis), first-login Account Setup avatar step, reusable Settings & Profile Switcher picker, local + remote D1 `avatar_id` sync.
- **Prompt 5:** Series Graph Episode Ratings heatmap screen (`EpisodeRatingsScreen.kt`), TV-only `Ratings`/`Notes` entry point, Cloudflare Worker `/ratings/tv/:tmdbId` 12-hour edge proxy (`SERIESGRAPH_API_KEY` uploaded).
- **Prompt 4:** Live Stream Playback Profile, safe live-edge join, clickable/D-pad-focusable `LIVE`/`DIRECT` jump-back button, discontinuity recovery, and live HLS Worker proxy optimization.
- **Prompt 3:** Desktop right-click card context menu, global Rewatch mode with Simkl/Cloud conflict protection, Discover `Films Québécois` filter, and Android TV/macOS/Windows headphone media buttons.
- **Prompt 2:** Strict 8-sport Live Sports whitelist + replay removal, full Live Sports isolation, Discover-style `LiveSportsScreen`, and `Settings > Live Sports` ESPN logo-only team picker.
- **Prompt 1:** Windows native `libmpv-2.dll` player + installer/CI bundling, stream proxy hardening, cross-platform update popup, Android TV `ACTION_MANAGE_UNKNOWN_APP_SOURCES` flow.
- **Pre-Prompt Baseline:** Android TV Search IME, 90% auto-watched + removed manual TV pill, long-press → See Details focus trap fix, Currently Watching → Show Details, `ShowProgressResolver`, Simkl episode-level sync + season checkmarks + strict 100% show Watched badge, Library smart default tab, EN/FR audio filter, Details language badges, VFQ-first stream ranking.

## Next Steps
1. When ready to test locally: rebuild/install `/Applications/Andromeda.app` (`./scripts/build-macos-app.sh`) and/or install `androidApp-debug.apk` on the connected Android TV via ADB.
2. When ready to ship publicly: run `./scripts/release.sh` (or push commits/tag to GitHub). Note: Cloudflare Worker production is already up to date at `8ace3099-bb65-4d70-9b4b-e84a7473b7fe` (no Worker code changed after Prompt 7).
