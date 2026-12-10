# Andromeda Project Status

**Last updated:** 2026-12-08
**Repo:** `CouchPlay/` (Kotlin Multiplatform: Android TV, macOS, Windows)

## Current State
Android TV + global features implemented and committed locally (unpushed). `:shared:desktopTest`, `:desktopApp:test`, `:desktopApp:compileKotlin`, `:androidApp:assembleDebug` and the macOS Swift player (`build-mac-native.sh`) all build and pass. Not yet pushed or released. No ADB device was connected, so the APK was not installed (debug APK: `androidApp/build/outputs/apk/debug/androidApp-debug.apk`).

## Just Achieved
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
1. Connect the Android TV over ADB and run `adb install -r` on the APK, then verify on device.
2. Manually verify Search keyboard, long-press → Details focus and VFQ auto-select on real hardware.
3. Push and release via `./scripts/release.sh patch` once all remaining changes are complete and verified on TV.
