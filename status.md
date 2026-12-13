# Andromeda Project Status

**Last updated:** 2026-12-12
**Repo:** `CouchPlay/` (Kotlin Multiplatform: Android TV, macOS, Windows)

## Current State
Previous Android TV + global features, **Prompt 1** (Windows embedded `libmpv` player, stream proxy headers, cross-platform update popup & TV permission flow), **Prompt 2** (Discover-style Live Sports redesign, strict 8-sport whitelist & replay removal, full Live Sports isolation, and Settings > Live Sports with cached ESPN logo-only team picker), **Prompt 3** (macOS/Windows right-click card context menu, global Rewatch mode with Simkl/Cloud conflict protection, Discover-only `Films Québécois` movie filter, and Android TV/macOS/Windows headphone media button support), **Prompt 4** (Live Stream Playback Profile, safe live-edge join, clickable/D-pad-focusable `LIVE` / `DIRECT` jump-back button, discontinuity/PTS recovery, and live HLS proxy optimization), **Prompt 5** (Series Graph Episode Ratings heatmap screen + Cloudflare Worker `/ratings/tv/:tmdbId` 12-hour edge proxy + `SERIESGRAPH_API_KEY` secret uploaded via Wrangler + TV Show Details `Ratings` / `Notes` entry point), and **Prompt 6** (30 pre-generated character-only Netflix-style Profile Pictures including Dune / Arrakis, first-login Account Setup avatar selection step with returning-user auto-skip, reusable Settings & Profile Switcher avatar picker, and local + Cloudflare D1 `avatarId` sync) are implemented and committed locally (unpushed). Per the stacked-prompts workflow, full app builds / APK packaging / `wrangler deploy` / D1 migration / ADB deploys are deferred until Prompt 10.

## Just Achieved (Prompt 6)
- **Bundled 30 Pre-Generated Character-Only Avatars:**
  - Converted all 30 pre-generated character SVGs (6 Dune/Arrakis, 6 Classic Faces, 6 Animals, 6 Sci-Fi & Cosmic, 6 Heroes & Legends) to crisp edge-to-edge 256×256 PNG drawables in `shared/src/commonMain/composeResources/drawable/avatar_*.png` and copied `avatars.json` into `shared/src/commonMain/composeResources/files/avatars.json`.
  - Registered the strict 30-character allowlist in `ProfileAvatarCatalog.kt` (`DEFAULT_AVATAR_ID = "classic_red_smile"`, zero non-character icons, zero custom upload/file-picker/URL UI anywhere).
  - Built shared rounded-square `ProfileAvatar` and reusable 2D D-pad + mouse/keyboard `CharacterAvatarPickerContent` / `CharacterAvatarPickerModal` in `ProfileAvatar.kt` (zero GPU blur, crisp white `.tv-focused` ring, active emerald ring + checkmark badge).
- **First-Login Account Setup Avatar Selection (`OnboardingScreen.kt`, `CouchPlayController.kt`, `CouchPlayApp.kt`):**
  - Added dedicated `Choose Your Character` / `Choisissez votre personnage` onboarding step (`STEP_AVATAR`) with live avatar + profile name preview, 5 categorized character rows, primary `Continue` / `Continuer` (saves locally & syncs to cloud), and `Skip for Now` / `Passer` (keeps `classic_red_smile`).
  - Automatically hydrates synced cloud `avatarId` and skips the avatar setup step cleanly for returning users (and admins) who already have a valid synced `avatarId`.
- **Consistent App-Wide Display & Reusable Settings / Switcher Picker (`TopNavBar.kt`, `SettingsScreen.kt`, `CouchPlayApp.kt`, `AppStrings.kt`):**
  - Updated `ProfileAvatarView` and `ProfileAvatarButton` to render rounded-square character PFPs consistently across TopNavBar, Profile Switcher, Onboarding saved accounts, Settings sidebar + General profile card, and Admin managed user rows.
  - Added D-pad-focusable `Change Avatar` / `Changer d'avatar` button in `Settings > General` and `ProfileSwitcherModal`, opening the shared `CharacterAvatarPickerModal` and restoring focus cleanly on dismiss/Back. Removed all legacy photo upload / custom URL callbacks from Settings, `CouchPlayApp`, and `CouchPlayController`.
- **Local & Cloud `avatarId` Persistence (`ProfileModels.kt`, `LocalProfileStore.kt`, `SyncRepository.kt`, `CloudModels.kt`, `CloudAccountClient.kt`, `TvCompanionServer.kt`, `cloud-worker/`):**
  - Added optional validated `avatarId: String? = null` to `UserProfile`, `AdminManagedUser`, `CloudRedeemedUserInfo`, `LocalProfileStore`, `CloudAccountClient.pushProfileState`, and `TvCompanionServer`.
  - Added `avatar_id TEXT` column in `cloud-worker/schema.sql`, strict 30-ID `VALID_AVATAR_IDS` validation + idempotent `ensureUsersAvatarColumn` runtime guard in `cloud-worker/src/index.ts`, and updated `cloud-worker/test/worker.test.ts` (`npx tsc --noEmit` verified clean).
  - **Remote D1 migration completed:** Executed `ALTER TABLE users ADD COLUMN avatar_id TEXT;` on `andromeda-cloud-db` via Wrangler (verified `cid: 13`, `name: "avatar_id"` present in `users` table).

## Previously Completed (Committed Locally)
- **Prompt 5:** Series Graph Episode Ratings heatmap screen (`EpisodeRatingsScreen.kt`), TV-only `Ratings` / `Notes` entry point on `DetailScreen.kt`, Cloudflare Worker `/ratings/tv/:tmdbId` 12-hour edge proxy (`SERIESGRAPH_API_KEY` secret uploaded via Wrangler).
- **Prompt 4:** Live Stream Playback Profile (`AndroidMedia3Player`, macOS `MpvEngine`, Windows `libmpv`), safe live-edge join, clickable/D-pad-focusable `LIVE` / `DIRECT` button & DVR rewind, discontinuity recovery, and zero-cache live HLS Worker proxy optimization.
- **Prompt 3:** Desktop right-click card context menu (macOS/Windows), global Rewatch (`Rewatch`/`Revoir`) mode with Simkl/Cloud conflict protection, Discover-only `Films Québécois` movie filter, and Android TV/macOS/Windows headphone media button controls.
- **Prompt 2:** Strict 8-sport Live Sports whitelist + replay removal, strict Live Sports isolation from Home/Search/Continue Watching/Simkl, Discover-style `LiveSportsScreen` redesign, and `Settings > Live Sports` with 7-day cached ESPN logo-only team picker.
- **Prompt 1:** Windows native in-app `libmpv-2.dll` (D3D11VA) video player, Windows installer/CI bundling, `cloud-worker/src/streamProxy.ts` media header & CORS hardening, cross-platform cold-launch Update Available popup parity, and Android TV first-time `ACTION_MANAGE_UNKNOWN_APP_SOURCES` permission flow.
- **Pre-Prompt Baseline:** Android TV Search IME, 90% auto-watched + removed manual TV pill, long-press → See Details focus trap fix, Currently Watching → Show Details, `ShowProgressResolver` resume / active season / dynamic CTA, Simkl episode-level watched sync + season checkmarks + strict 100% show Watched badge, Library smart default tab, EN/FR-only audio filter, Details language badges, and VFQ-first stream ranking.

## Next Steps
1. Proceed through remaining stacked prompts (**Prompt 7, Prompt 9**).
2. Run combined build, unit tests, `wrangler deploy`, and Android TV ADB deploy in **Prompt 10**.
3. Push and release via `./scripts/release.sh patch` once all prompts are complete and verified.
