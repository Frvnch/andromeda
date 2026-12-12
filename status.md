# Andromeda Project Status

**Last updated:** 2026-12-12
**Repo:** `CouchPlay/` (Kotlin Multiplatform: Android TV, macOS, Windows)

## Current State
Previous Android TV + global features AND **Prompt 1** (Windows embedded `libmpv` player, stream proxy header hardening, cross-platform Update Available popup parity, and Android TV first-time `ACTION_MANAGE_UNKNOWN_APP_SOURCES` permission flow) are implemented and committed locally (unpushed). Per the stacked-prompts workflow, full builds / APK packaging / ADB deploys are deferred until Prompt 10.

## Just Achieved (Prompt 1)
- **Windows Native In-App Video Player:** Replaced the broken external browser / `cmd /c start` ("Windows Media Player") fallback in `DesktopPlayerScreen.kt` with a native in-window `libmpv-2.dll` (D3D11VA) player (`WindowsMpvNativeBridge.kt` + `WindowsEmbeddedPlayerScreen.kt`) with custom cinema controls, resume progress, 90% auto-watched + Simkl sync, EN/FR-only audio/subtitle filtering with VFQ priority, server switching, episode drawer, and fullscreen toggle.
- **Windows Packaging & CI:** Updated `scripts/build-windows-app.ps1` and `.github/workflows/release.yml` (`windows-latest`) to automatically download and bundle `libmpv-2.dll` into the NSIS installer with a verification guard.
- **Stream Proxy Header Hardening:** Updated `cloud-worker/src/streamProxy.ts` to infer proper media `Content-Type` (replacing `application/octet-stream`), enforce `Content-Disposition: inline`, preserve `206 Partial Content` / `Accept-Ranges: bytes`, and expose full CORS headers so streams play inline and never trigger a `"proxy"` download.
- **Cross-Platform Startup Update Popup Parity:** Fixed `AppUpdateClient.fetchBestManifest` (no longer short-circuits on a stale primary manifest when GitHub Releases is newer), `ReleaseManifest.effectiveVersionCode` (prevents stale nested `androidTv.versionCode` from masking newer releases), and cold-launch startup check (`bypassThrottle = true` + session dismissal) across macOS, Windows, and Android TV.
- **Android TV First-Time Install Permission Flow:** `CouchPlayController.startUpdateInstall()` now checks `canRequestPackageInstalls()` *before* downloading, shows a crisp D-pad-focused EN/FR authorization prompt (`Authorize / Open Settings` + `Cancel`) in `UpdatePromptModal.kt`, launches `Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES` directly via the foreground Activity, and automatically starts downloading + installing on `MainActivity.onResume()` once granted (with clean D-pad focus restoration on modal dismiss).

## Previously Completed (Committed Locally)
- **Android TV Search keyboard:** new `PlatformImeController` (native `InputMethodManager.showSoftInput`), OK/Select handled on KeyUp, `TextFieldValue` input, manifest `stateHidden`. Submit/Back hides IME and moves focus to results or the search box. Same fix applied to `TvTextField`.
- **Auto-watched at 90%** in the player, with once-per-session guard and a Simkl sync. The Android player's manual Simkl "Mark Watched" pill is removed, and so is the details-page "Mark Watched" pill on TV.
- **Long-press → See Details:** the quick-actions focus trap now tears down first, its return-focus is suppressed, and Details focuses Play/Resume once overlays clear. Back arrow `ArrowDown` routes to Play, then seasons, then episodes.
- **Currently Watching → Show Details** for series on all platforms.
- **Resume & dynamic CTA:** new `ShowProgressResolver` gives `Resume Sx Ex` / `Play Sx Ex` (FR: `Reprendre` / `Lire`) and auto-selects the active season.
- **Simkl episode-level sync:** per-episode watched history is parsed, merged, cached and persisted. Episode checkmarks come from Simkl and local progress. The show-level Watched badge appears only at 100% of aired regular episodes. A season checkmark shows on fully watched seasons.
- **Library smart default tab** skips empty Movies / empty status tabs.
- **Audio:** EN/FR-only filter (`AudioLanguageFilter`) with graceful fallback, VFQ-first auto-select (Android, mpv, AVPlayer, Windows mpv/VLC args).
- **Stream ranking** by preferred language (VFQ → FR → MULTI → EN), plus **EN/FR/EN • FR badges** on Details.

## Next Steps
1. Proceed through remaining stacked prompts (Prompt 2 next).
2. Run combined build, unit tests, and Android TV ADB deploy in Prompt 10.
3. Push and release via `./scripts/release.sh patch` once all prompts are complete and verified.
