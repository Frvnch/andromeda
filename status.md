# Andromeda Project Status

**Last updated:** 2026-12-13
**Repo:** `CouchPlay/` (Kotlin Multiplatform: Android TV, macOS, Windows)

## Current State
**Andromeda `v1.2.2` (build `13`) is SHIPPED via `scripts/release.sh`!**
- **v1.2.2 Windows Player Polish:**
  - Slimmed top bar (`~62dp → 44dp`) and bottom bar (`~112dp → 65dp` using custom `16dp` scrub & `14dp` volume rails instead of Material3 `Slider`).
  - Tightened HUD + cursor auto-hide to `2.2s` with physical screen-coordinate (`>= 3px`) phantom `WM_MOUSEMOVE` filtering and AWT/Compose hover-exit cleanup.
  - Eliminated Windows whole-screen DWM stuttering by adding `hwdec=d3d11va,auto-safe`, `video-sync=audio`, `d3d11-exclusive-fs=no`, `swapchain-depth=3`, lightweight bilinear scaling, dirty-flagged `track-list` reads, `canvas.ignoreRepaint = true` post-first-frame, and splitting `engine.timeline` from structural `engine.state` (0 root recompositions/sec while watching with HUD hidden).
- **Cloudflare Worker (`andromeda-cloud`):** Deployed live at `https://andromeda-cloud.andromeda-cinema.workers.dev` (Version ID `071d6e17-e67d-46fc-949b-01aba0b12d6a`) with `TMDB_API_KEY`, `SERIESGRAPH_API_KEY`, and `GEMINI_API_KEY` active.
- **GitHub Release Pipeline:** Tag `v1.2.1` triggering parallel CI builds for macOS, Windows, Android TV (`Andromeda-TV.apk`), and the GitHub Pages Download Website.
- **Previous Stable Backup:** Saved to `Backups/v_1.1.3_2026-12-12/`.

## Just Achieved (v1.2.1 — Windows Player/Fullscreen, Android TV Avatar Picker, Live Sports & Updater Polish)
1. **Windows Player HUD Overhaul, True Borderless Fullscreen & Live Sports Freeze Fix:**
   - Added `WindowsFullscreenController.kt` using Win32 `user32.dll` (`GetWindowPlacement` / `SetWindowLongW` / `MonitorFromWindow` / `GetMonitorInfoW` / `SetWindowPos`) for true edge-to-edge borderless fullscreen (hiding titlebar & taskbar without destroying the embedded `libmpv` HWND), cleanly restored on `Esc`/`F`/double-click/exit.
   - Overhauled `WindowsEmbeddedPlayerScreen.kt` to match macOS/Chromecast parity: minimal auto-hiding top bar (Back + Title only), single unified bottom control bar (scrub rail, play/pause, ±10s, `LIVE`/`DIRECT` pill, mute/volume, subtitles, audio, speed, servers, episodes, fullscreen toggle), and 3s HUD + cursor auto-hide in both windowed and fullscreen modes.
   - Fixed Windows Live Sports white-rectangle freeze in `WindowsMpvNativeBridge.kt` & `WindowsEmbeddedPlayerScreen.kt`: moved `libmpv` init, commands, in-place server switching (`loadNewServer`), and teardown (`dispose`) off the AWT EDT; prevented heavyweight `SwingPanel` white flash over `PlaybackLoadingOverlay`; added async per-server watchdog + auto-failover with `"Looking for a working server…"` / `"Recherche d'un serveur fonctionnel…"` status feedback and guaranteed instant non-blocking `Esc`/Back exit.
2. **Android TV Compact Zero-Scroll Avatar Picker & Focus Sync (`ProfileAvatar.kt`, `OnboardingScreen.kt`):**
   - Redesigned the Android TV avatar picker (used in both First-Login Account Setup and Settings/Profile modal) so all 30 character avatars (5 category rows × 6 compact `52.dp` tiles with left-side category labels and a single unified preview/action top bar) fit cleanly inside a single overscan-safe 1080p TV viewport with **zero scrolling and zero clipping**.
   - Fixed focus/selection desync by moving `.focusRequester(...)` and 2D `.focusProperties` directly onto each tile's `FocusableSurface`, anchoring `initialFocusRequester` once on mount, driving live preview image + label from a single `focusedAvatarId` state, and keeping D-pad focus (white ring, `scaleOnFocus = 1.0f`) distinct from the chosen avatar (emerald checkmark badge).
3. **Android TV / Chromecast Live Sports Infinite Loading Fix & Server Search UI (`AndroidMedia3Player.kt`):**
   - Fixed four Chromecast live playback blockers: injected real browser `User-Agent`, derived `Origin` from `Referer`, and enabled `ResilientDohDns` on Media3's `OkHttpClient`; set explicit `MimeTypes.APPLICATION_M3U8` for extensionless/proxied live streams; tuned live `DefaultLoadControl` (`bufferForPlaybackMs = 2_000`, `LIVE_MIN_OFFSET_MS = 4_000L`) to prevent deadlocks on short 3-segment live playlists while preserving the 10s live target cushion; stopped pre-first-frame live errors from retrying a dead server 3× and added a 7.5s per-server failover watchdog with a final error fallback when all servers fail.
   - Added macOS-parity EN/FR **`"Looking for a working server…"` / `"Recherche d'un serveur fonctionnel…"`** status overlay with server attempt counter, plus D-pad-focusable **`Retry`** / **`Choose Server`** / **`Back`** error card.
4. **Android TV `UpdatePromptModal` Layout Fix (`UpdatePromptModal.kt`):**
   - Added `Modifier.weight(1f, fill = false)` on the scrollable "What's New" section so the **One-Time Update Authorization** card and **`Authorize / Open Settings`** / **`Cancel`** buttons never clip off-screen on 1080p/720p TVs (verified end-to-end `1.1.9 -> 1.2.0` in-app update on user's Android TV).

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
1. Watch the GitHub Actions workflow finish building and publishing `v1.2.0` assets (macOS `.dmg`/`.zip`, Windows Setup `.exe`, and `Andromeda-TV.apk`).
2. Once the workflow publishes `v1.2.0`, verify in-app auto-update prompts on macOS, Windows, and Android TV.
