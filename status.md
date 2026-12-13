# Andromeda Project Status

**Last updated:** 2026-12-12
**Repo:** `CouchPlay/` (Kotlin Multiplatform: Android TV, macOS, Windows)

## Current State
All Android TV + global features, **Prompts 1–10**, Smart Auto-AI Search, and **French TMDB v3 Search & Details localization** are implemented, verified across every build target, and committed locally on `main` (unpushed). Remote Cloudflare Worker (`andromeda-cloud`, version `8ace3099-bb65-4d70-9b4b-e84a7473b7fe`), secrets (`SERIESGRAPH_API_KEY`, `GEMINI_API_KEY`), and remote D1 `users.avatar_id` migration are already live. Per Prompt 10, no public GitHub release, production `wrangler deploy`, or ADB APK push was performed.

## Just Achieved (French TMDB Search & Details + Prompt 10 Combined Build & Verification)
1. **French TMDB v3 Search & Details Localization (`TmdbCatalogProvider.kt`, `CouchPlayController.kt`):**
   - Added `TmdbCatalogProvider.searchLocalized(...)` querying `/v1/tmdb/search/{movie|tv|multi}` with `prefs.tmdbLanguageTag()` (`fr-CA` in French mode), returning French titles/synopses plus `originalTitle` for cross-provider deduplication.
   - Merged TMDB search hits into `CouchPlayController.fetchStandardSearchResults` (French hits prioritized first in French mode, enriching matched cards with IMDb ID/rating/logo instead of duplicating; English IMDb/Stremio ranking preserved in English mode). Updated `runAiSearch` to also honor `prefs.tmdbLanguageTag()`.
   - Added `TmdbCatalogProvider.fetchLocalizedDetailOverlay(...)` (`fr-CA` with `fr-FR` synopsis fallback + `/v1/tmdb/find/{imdbId}` fallback) running in parallel inside `CouchPlayController.openDetail` so Details pages display French titles & synopses immediately with zero English flash, plus background `localizeSeasons(...)` for French TV season names & episode titles/synopses.
2. **Prompt 10 Combined Build & Typecheck Verification (Zero Errors):**
   - **Shared Core & Desktop (macOS + Windows):** `:shared:desktopTest` (all tests passed, including French title & typo heuristics) and `:desktopApp:compileKotlin` passed.
   - **macOS Native Swift Player:** `./scripts/build-mac-native.sh` built `macos-player/.build/embed/libAndromedaMacPlayer.dylib` cleanly.
   - **Windows & macOS CI Workflow:** Verified `.github/workflows/release.yml` bundles and validates `libmpv-2.dll` + `Andromeda-Windows-Setup.exe(.sig)` on `windows-latest` and `libAndromedaMacPlayer.dylib` + `Andromeda-macOS.zip(.sig)`/`.dmg` on `macos-15`.
   - **Android TV:** `:androidApp:assembleDebug :androidApp:testDebugUnitTest` passed, generating `androidApp/build/outputs/apk/debug/androidApp-debug.apk` (32 MB).
   - **Cloudflare Worker:** `npx tsc --noEmit`, `npm test` (10/10 Vitest passed), and `npx wrangler deploy --dry-run` (286.47 KiB / 87.19 KiB gzip) all passed cleanly.

## Previously Completed (Committed Locally)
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
