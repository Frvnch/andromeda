# Andromeda Project Status

**Last updated:** 2026-12-12
**Repo:** `CouchPlay/` (Kotlin Multiplatform: Android TV, macOS, Windows)

## Current State
**Prompt 10 Final Build & Verification Pass is COMPLETE (`BUILD SUCCESSFUL` across all targets, 0 errors).** All Android TV + global features, Prompts 1–10, Smart Auto-AI Search, French `fr-FR` TMDB + zero-key ElfHosted localization, 10s Live Sports cushion, Discover cross-tab filter persistence, `Québécois`/`Télé Québécoise` pills, and cursor-paginated `Load More` are committed locally on `main` (unpushed, clean working tree) and installed locally at `/Applications/Andromeda.app`. Remote Cloudflare Worker `andromeda-cloud` now has `TMDB_API_KEY`, `SERIESGRAPH_API_KEY`, and `GEMINI_API_KEY` uploaded and verified live.

## Just Achieved (Discover Cross-Tab Filter Persistence, Quebec Labels & Load More Pagination)
1. **Cross-Tab Filter Preservation (Movies ↔ TV Shows) (`DiscoverScreen.kt`, `TmdbCatalogProvider.kt`, `CouchPlayController.kt`):**
   - Switching between **Movies** and **TV Shows** now preserves and maps the active filter across Android TV, macOS, and Windows instead of resetting to All:
     - Shared 1:1 IDs: `16` Animation, `35` Comedy, `80` Crime, `99` Documentary, `18` Drama, `10751` Family, `9648` Mystery, `37` Western.
     - Cross-type mapped IDs: Movie `878` (Sci-Fi) / `14` (Fantasy) ↔ TV `10765` (Sci-Fi & Fantasy); Movie `28` (Action) / `12` (Adventure) ↔ TV `10759` (Action & Adventure); Movie `10752` (War) ↔ TV `10768` (War & Politics).
     - Quebec filter: Movies `Québécois` ↔ TV Shows `Télé Québécoise` seamlessly re-queries `/discover/movie` or `/discover/tv`.
     - Unsupported counterparts (e.g., Horror/Romance/Thriller on TV, Kids/Reality/Talk/News/Soap on Movies) cleanly fall back to `All`.
   - Tab switches reset `page = 1`, clear previous tab items, cancel stale in-flight requests, scroll the preserved pill into view in the genre strip, and keep caches scoped by `(mediaType, lang)`.
2. **Quebec Pill Labels (`AppStrings.kt`, `DiscoverScreen.kt`):**
   - Updated Movies pill label from `Films Québécois` → **`Québécois`** while keeping TV Shows pill as **`Télé Québécoise`**, controlled by the existing default-off `Settings > General` toggle; clicking any other genre pill immediately clears `quebecOnly`.
3. **Fixed `Load More` / `Charger plus` Pagination (`TmdbCatalogProvider.kt`, `CouchPlayController.kt`, `DiscoverScreen.kt`):**
   - Added `PagedMediaResult(items, hasMore)` + `fetchTmdbV3Page` reading TMDB `page < total_pages`.
   - Upgraded `fetchQuebecFallbackPaged` to real JustWatch GraphQL `after`-cursor pagination (`CursorPagedPool`, `pageInfo { endCursor hasNextPage }`) so page `2+` loads smoothly on `Québécois` and `Télé Québécoise` instead of returning empty after batch 1.
   - Added `loadingMore` and `hasMore` to `DiscoverUiState`, prevented duplicate/cancelling page loads, incremented `activeDiscoverPage` only on newly added items, and hid `Load More` / `Charger plus` once the final page is reached without resetting scroll/D-pad focus.
   - Wired `loadBrandCatalogPaged` into `CouchPlayController.fetchBrandCatalogPage` for accurate `hasMore` across all `Networks & Studios` brands.
4. **Scoped Verification:** `:shared:desktopTest`, `:desktopApp:compileKotlin`, and `:androidApp:compileDebugKotlin` all passed (`BUILD SUCCESSFUL`).

## Previously Completed (Committed Locally)
- **Quebec Discover Filters, French `fr-FR` Metadata & 10s Live Edge Tuning:** Added `Télé Québécoise`, switched TMDB + zero-key `tmdb.elfhosted.com` to `fr-FR`, scoped all metadata caches by language, and locked Live Sports cushion to 10s across Android TV, macOS, Windows, and `streamProxy.ts`.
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
1. **Deploy Cloudflare Worker** (`cd CouchPlay/cloud-worker && npx wrangler deploy`) when ready to push the `fr-FR` metadata & `streamProxy.ts` transient-retry updates to production.
2. **Test on Android TV** (optional local ADB install of `androidApp/build/outputs/apk/debug/androidApp-debug.apk`) or **ship public release across macOS, Windows, and Android TV** via `/release-andromeda` (`./scripts/release.sh`) when explicitly requested.
