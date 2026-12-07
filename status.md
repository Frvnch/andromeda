# Andromeda (CouchPlay) Status

**Last updated:** 2026-12-06  
**Live Release:** `v1.1.0` (Build `7`)  
**Platforms:** macOS (Compose Desktop), Windows (Compose Desktop + NSIS), Chromecast / Android TV

## Just Achieved
- **Android TV Long-Press Simkl Quick-Actions Menu:** Added deterministic 500ms OK/Select long-press detection (`TvLongPressState`) in `FocusableSurface.kt`, focus-trapped zero-blur `CardQuickActionsModal.kt` + `LocalCardQuickActions` across all card types (`PosterCard`, `ContinueWatchingCard`, `CurrentlyWatchingCard`, `VerticalDiscoverPosterCard`), full Simkl Watchlist/Watched/Unwatched/Favorites mutations (`SimklClient.kt`, `SimklManager.kt`, `CouchPlayController.kt`, `WatchedIndex.without`), and exact Mac/PC Currently Watching rule (shows "Remove from Currently Watching" ONLY for local items, NOT Simkl-synced shows).
- **Library Sync Cleanup (Android TV, macOS, Windows/PC):** Removed unreachable top-right `Sync` button in `SimklScreen.kt` and renamed the working Row 3 `"Sources: Simkl"` button to localized **`Sync`** / **`Synchroniser`** with live syncing label and D-pad Left/Right focus wiring.
- **Discover Empty-State Fix:** Fixed synchronous loading-state race + monotonic `discoverRequestSeq` in `CouchPlayController.kt`, added auto-load safeguard and Retry/Reset controls in `DiscoverScreen.kt`, fixed singular `"genre"` parsing in `StremioAddonProvider.kt`, and added Cinemeta fallback in `TmdbCatalogProvider.fetchFallbackDiscover`.
- **Android TV Offscreen Thumbnail Loading Fix:** Switched Android Coil 3 image loading to native `coil-network-okhttp:3.0.4` with a tuned singleton `OkHttpClient` (`maxRequestsPerHost = 16`, 20s call timeout, connection pool) and `allowHardware(false)` + `allowRgb565(true)` in `AndroidImageLoaderInit.kt`, plus `ResilientCardImage` in `TvPlatformUi.kt` (guards against Coil #3379 lazy-prefetch `Empty` state and retries transient errors once).
- **Verified & Built:** All Kotlin Multiplatform compiles & unit tests (including `TvFixesAndQuickActionsTest`) passed; signed release APK built at `dist/Andromeda-TV.apk` (11.8 MB, SHA-256 `0281ba81ded24179151860d8bf479e609aa3f784df1f4a0e0cdcac85218e1cde`).

## Next Steps
1. Install `dist/Andromeda-TV.apk` on Chromecast / Android TV (via ADB once connected) to verify on-device.
2. Run `/release-andromeda` to cut and publish the next release (`v1.1.1`, Build `8`) across macOS, Windows, and Android TV.
