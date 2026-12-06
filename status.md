# Andromeda (CouchPlay) Status

**Last updated:** 2026-12-06  
**Current Version:** `v1.0.3` (Build `6`)  
**Platforms:** macOS (Compose Desktop), Windows (Compose Desktop + NSIS), Chromecast / Android TV

## Just Achieved
- Audited & reworked the in-app auto-updater across **macOS**, **Windows**, and **Chromecast / Android TV** (`AppUpdateModels.kt`, `AppUpdateClient.kt`, `CouchPlayController.kt`, `SettingsScreen.kt`, `UpdatePromptModal.kt`, `MacAppUpdater.kt` / `DesktopAppUpdater`, `AndroidAppUpdater.kt`, `ApkInstallResultReceiver.kt`, `MainActivity.kt`, `cloud-worker/src/index.ts`, `cloud-worker/src/releases.ts`).
- Built & wired up the native **Windows Desktop App** (`desktopApp/build.gradle.kts`, `Main.kt` dark titlebar, `DesktopPlayerScreen.kt` Windows playback fallback, `desktopApp/windows/installer.nsi`, `scripts/build-windows-app.ps1`, and parallel `build-windows` CI job in `.github/workflows/release.yml` using the shared free Ed25519 keypair).
- Fixed the release-signed Android TV APK filename to permanent `Andromeda-TV.apk` across `scripts/build-android-tv.sh`, `scripts/release-manifest.mjs`, and `.github/workflows/release.yml`.
- Completely removed the public **Web App / PWA** (`webAppHtml.ts`, `qr.js`, Download Website PWA card, and PWA deploy steps); `andromeda-cloud` `/` redirects to `https://frvnch.github.io/andromeda/`.
- Redesigned `download-site/` into an aligned **3-card native Download Website** (**macOS**, **Windows**, **Chromecast / Android TV**) with permanent Downloader code **`6930254`**, EN/FR toggle, always-open first-time setup boxes, and live categorized changelog.
- Updated `RELEASING.md` and `release-andromeda` skill with zero-cost signing notes, Windows SmartScreen tip, and permanent `go.aftvnews.com` Downloader Code (`6930254`) setup instructions.
- Verified with `scripts/release.sh patch --dry-run` (all Cloud Worker & Kotlin/Desktop/Android tests passing) and desktop/mobile browser QA.

## Next Steps
1. Ship `v1.0.4` (Build `7`) via `/release-andromeda` so GitHub Actions publishes the updated macOS, Windows (`Andromeda-Windows-Setup.exe`), and Android TV (`Andromeda-TV.apk`) binaries.
2. Optionally deploy the updated `cloud-worker` (`npx wrangler deploy`) to retire the public Web App root route on Cloudflare Workers.
