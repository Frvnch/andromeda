# Andromeda Project Status

**Last updated:** 2026-12-12
**Repo:** `CouchPlay/` (Kotlin Multiplatform: Android TV, macOS, Windows)

## Current State
Previous Android TV + global features and **Prompts 1–9** are implemented and committed locally on `main` (unpushed). Remote Cloudflare Worker secrets (`SERIESGRAPH_API_KEY`, `GEMINI_API_KEY`), remote D1 `users.avatar_id` migration, and a live test Worker deploy are in place; a Mac test build was installed after Prompt 7 (`AppStrings` converted to `@Immutable interface`). Per the stacked-prompts workflow, full combined builds, APK packaging, final `wrangler deploy`, and Android TV ADB installs are deferred until **Prompt 10**.

## Just Achieved (Smart Auto-AI Search Upgrade + Prompt 9 Compile Fix)
1. **Automatic Post-Typing AI Search Fallback (`CouchPlayController.kt`):**
   - Standard fast search still runs first with zero per-keystroke AI calls; exact/strong matches (e.g., `"Interstellar"`, `"Dune"`, `"Breaking Bad"`) never hit AI.
   - If the user pauses typing (750ms idle settle window from last keystroke, >= 3 chars) and standard search returns 0 results, unrelated lookalikes, or the query is natural-language, Andromeda now **automatically triggers AI Search** without requiring the user to press Enter or click the `AI Search` pill.
   - Pressing `Enter` / `Search` triggers immediately (0ms wait) and deduplicates against any in-flight idle AI search (`inFlightAiKey`) so Gemini is never called twice; clicking `AI Search` remains available as a manual override anytime.
   - Avoids "No matches" flicker when transitioning from empty standard search into AI loading.
2. **Tighter Typo & Missing-Letter Heuristics (`HybridSearchHeuristics.kt` + `HybridSearchHeuristicsTest.kt`):**
   - Raised single/compact similarity threshold (`0.80` for >= 6 chars, `0.75` for 3–5 chars) and replaced raw substring checks with word-boundary checks so missing-letter typos like `"Interstlar"`, `"Interselar"`, or `"Incption"` returning unrelated lookalikes (`"Interstate"`, `"Interstella 5555"`, `"Inaction"`) reliably trigger AI, while true top-3 hits (`"Interstellar"`) skip AI.
   - Fixed 2-word typo suppression: multi-word queries now require every significant word to match (exact, prefix, or close fuzzy), so `"Dark Knigt"` returning `"Dark Shadows"` or `"Breaking Bda"` returning `"Breaking In"` triggers AI instead of being suppressed by a 1-word overlap.
   - Verified `:shared:compileKotlinDesktop` and `HybridSearchHeuristicsTest` pass cleanly.
3. **Minor Localization Fixes (`SearchScreen.kt`, `LiveSportsSettingsSection.kt`, `OnboardingScreen.kt`):**
   - Localized `SearchScreen`'s `All / Movies / Shows` filter pills (`strings.discoverAll`, `strings.navMovies`, `strings.discoverTvShows`).
   - Added missing `val strings = LocalAppStrings.current` scopes in `LiveSportsSettingsSection.kt` and `OnboardingScreen.kt` caught by `:shared:compileKotlinDesktop`.

## Previously Completed (Committed Locally)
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
1. Execute **Prompt 10** (`Prompt-10-final-build-fix-deploy.txt`): run full cross-platform builds & unit tests across Android TV, macOS, Windows, shared KMP, and Cloudflare Worker; fix any compile/test issues; run `wrangler deploy` if needed; reinstall `/Applications/Andromeda.app` and install/relaunch on Android TV via ADB if connected.
2. Push to GitHub and release via `./scripts/release.sh` only once explicitly requested.
