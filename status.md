# Andromeda Project Status

**Last updated:** 2026-12-12
**Repo:** `CouchPlay/` (Kotlin Multiplatform: Android TV, macOS, Windows)

## Current State
Previous Android TV + global features, **Prompt 1** (Windows embedded `libmpv` player, stream proxy headers, cross-platform update popup & TV permission flow), and **Prompt 2** (Discover-style Live Sports redesign, strict 8-sport whitelist & replay removal, full Live Sports isolation, and Settings > Live Sports with cached ESPN logo-only team picker) are implemented and committed locally (unpushed). Per the stacked-prompts workflow, full builds / APK packaging / ADB deploys are deferred until Prompt 10.

## Just Achieved (Prompt 2)
- **Strict 8-Sport Whitelist, Renaming & Replay Removal:** Updated `LiveSportsProvider.kt` and `cloud-worker/src/webCatalog.ts` to strictly allow only `Hockey`, `Basketball`, `Football`, `Motorsports`, `MMA & Boxing`, `Baseball`, `Tennis`, and `Soccer`, renaming upstream `Football` → `Soccer` and `American Football` → `Football`, and dropping all non-sports streams (news, TV channels, entertainment, misc) and all replays / VODs / highlights / stale ended events.
- **Strict Live Sports Isolation (Global):** Removed Live Sports from Home rows (`HomeScreen.kt`, `UserPreferences.DEFAULT_HOME_ROW_ORDER`, `SettingsScreen.kt` Home Page descriptors, `CouchPlayApp.kt`) and global Search (`CouchPlayController.kt`), blocked all Live Sports writes to Continue Watching / local progress / cloud sync / Simkl history (`MainActivity.kt`, `desktopApp/Main.kt`, `CouchPlayController.kt`, `LocalProfileStore.kt`), and defensively purged stale live-sports entries on load/merge/sync.
- **Discover-Style Live Sports Redesign (`LiveSportsScreen.kt`):** Removed all red live-count dots and counts; rebuilt layout to mirror Discover with enabled sports top bar, team filter row (`All Teams` | `Favorites` | `[Country Name]` | ESPN logo-only team pills) hidden completely for `Motorsports`, `MMA & Boxing`, and `Tennis`, Movie-sized 2:3 event cards matching Discover's grid density (`GridCells.Adaptive(172.dp)`), and a D-pad-focusable Settings notice + `Customize Sports & Teams` shortcut button.
- **Settings > Live Sports & Cached ESPN Directory (`EspnSportsDirectory.kt`, `LiveSportsSettingsSection.kt`, `SettingsScreen.kt`, `ProfileModels.kt`, `AppStrings.kt`):** Added a profile-synced `Live Sports` Settings tab with 8 sport toggles, a 16-country Favorite Country picker, and a compact logo-only ESPN team grid cached locally with a 7-day TTL (`espn_teams_cache.json`) plus a built-in search bar supporting the native Android TV keyboard and Mac/Windows typing in EN/FR.

## Previously Completed (Committed Locally)
- **Prompt 1:** Windows native in-app `libmpv-2.dll` (D3D11VA) video player (`WindowsMpvNativeBridge.kt` + `WindowsEmbeddedPlayerScreen.kt`), Windows installer/CI bundling (`build-windows-app.ps1`, `.github/workflows/release.yml`), `cloud-worker/src/streamProxy.ts` media header & CORS hardening, cross-platform cold-launch Update Available popup parity, and Android TV first-time `ACTION_MANAGE_UNKNOWN_APP_SOURCES` permission flow.
- **Pre-Prompt Baseline:** Android TV Search IME (`PlatformImeController`), 90% auto-watched + removed manual TV pill, long-press → See Details focus trap fix, Currently Watching → Show Details, `ShowProgressResolver` resume / active season / dynamic CTA, Simkl episode-level watched sync + season checkmarks + strict 100% show Watched badge, Library smart default tab, EN/FR-only audio filter (`AudioLanguageFilter`), Details language badges, and VFQ-first stream ranking.

## Next Steps
1. Proceed through remaining stacked prompts (**Prompt 3** next).
2. Run combined build, unit tests, and Android TV ADB deploy in Prompt 10.
3. Push and release via `./scripts/release.sh patch` once all prompts are complete and verified.
