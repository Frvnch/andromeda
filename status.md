# Andromeda Project Status

**Last updated:** 2026-12-12
**Repo:** `CouchPlay/` (Kotlin Multiplatform: Android TV, macOS, Windows)

## Current State
Previous Android TV + global features and **Prompts 1–9** are implemented and committed locally on `main` (unpushed). Remote Cloudflare Worker secrets (`SERIESGRAPH_API_KEY`, `GEMINI_API_KEY`), remote D1 `users.avatar_id` migration, and a live test Worker deploy are in place; a Mac test build was installed after Prompt 7 (`AppStrings` converted to `@Immutable interface`). Per the stacked-prompts workflow, full combined builds, APK packaging, final `wrangler deploy`, and Android TV ADB installs are deferred until **Prompt 10**.

## Just Achieved (Prompt 9 — Complete French UI Localization Audit & Cleanup)
1. **Strict 1:1 EN/FR Localization Layer (`AppStrings.kt`):**
   - Expanded `@Immutable interface AppStrings` to **536 keys** with verified **1:1 EN/FR key parity** across `EnglishStrings` and `FrenchStrings` (0 missing/extra/duplicate keys; 0 invalid references).
   - Updated Series Graph tier `ratingTierGreat` in French from `"Excellent"` → `"Très bon"` to match `Awesome → Exceptionnel`, `Great → Très bon`, `Good → Bon`, `Average → Moyen`, `Bad → Mauvais`, `Garbage → Nul`, `AVG. → MOY.`.
2. **Migrated Hardcoded English UI Strings Across 32 Files:**
   - **Navigation, Home, Browse & Library:** `TopNavBar.kt` (utility labels + Simkl Release Alerts modal + reactive French air dates), `HomeScreen.kt` (hero buttons, Simkl rows/empty card, genre localization, runtime format), `DiscoverScreen.kt`, `BrandCatalogScreen.kt`, `CatalogScreen.kt`, `CategoryGridScreen.kt`, `SimklScreen.kt`, `LiveSportsScreen.kt` (localized start times + empty/modal strings), `TvCards.kt`, `FluidShelfRow.kt`.
   - **Details, Ratings & Overlays:** `DetailScreen.kt` (credits, buttons, server picker modal, `localizedSeasonLabel`/`localizedEpisodeTitle`), `EpisodeRatingsScreen.kt` (localized air dates + labels), `SimklDynamicIslandPill.kt`, `UpdatePromptModal.kt`, `PlaybackLoadingOverlay.kt`, `SimklSetupGuide.kt`, `CouchPlayApp.kt`.
   - **Settings, Onboarding, Search, Sources & Toasts:** `SettingsScreen.kt` (General, Home page `"Paysage 16:9"`, Connections/Simkl, Player, Admin dates), `LiveSportsSettingsSection.kt`, `SearchScreen.kt`, `OnboardingScreen.kt`, `SourcesScreen.kt`, `CouchPlayController.kt` (all user-facing toast notifications).
   - **Video Player UI Overlays Only (Zero Engine Changes):** `AndroidMedia3Player.kt`, `AndroidTrailerPlayer.kt`, `DesktopPlayerScreen.kt`, `WindowsEmbeddedPlayerScreen.kt`, `CinemaPlayerView.swift`, `PlayerViewModel.swift` (tooltips, popovers, audio/subtitle pickers, error cards, auto-play next, and playback toasts).
3. **Live Language Switching & French Metadata/Dates:**
   - Updated `UserPreferences.tmdbLanguageTag()` (`ProfileModels.kt`) so selecting French UI (`uiLanguage = "fr"`) requests French TMDB metadata (`fr-CA`) consistently.
   - Added French locale formatting (`isFrench: Boolean = false`) to `formatEpochDateTime` (`PlatformAdapters.kt`) and `DiscoveryFeedProvider.formatShortDate` / `formatCompactMonthDay` (`DiscoveryFeedProvider.kt`), plus French discovery row titles and fallbacks.
   - Verified `CompositionLocalProvider(LocalAppStrings provides appStrings)` + `CouchPlayController.updateUserPreferences` immediately updates visible UI labels and refreshes catalogs without app restart.

## Previously Completed (Committed Locally)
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
