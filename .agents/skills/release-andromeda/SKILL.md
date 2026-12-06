---
name: release-andromeda
description: >-
  Ship a new Andromeda release across macOS, Android TV, and the Cloudflare Workers PWA
  using the deterministic `scripts/release.sh` pipeline. Trigger when the user runs
  `/release-andromeda` or asks to release, tag, or ship a new version of Andromeda.
---

# Release Andromeda (`/release-andromeda`)

Follow this exact checklist in order whenever shipping a new Andromeda release. Locate the Andromeda project root (`CouchPlay/` if invoked from the parent workspace, or `.` if already inside `CouchPlay/`).

## Checklist

1. **Check `git status` & Warn on Uncommitted Changes**
   - Run `git status --short` in the Andromeda repo root (`CouchPlay/`).
   - If the repo is not initialized yet, tell the user clearly and offer either `--local` build mode or initializing git using `RELEASING.md`.
   - If there are uncommitted or untracked changes, list them clearly and warn the user before proceeding (ask whether to commit/stash them first or continue deliberately).

2. **Offer a Quick Backup Snapshot of the Previous Stable Build**
   - Ask the user whether they want to save a quick timestamped backup snapshot of the previous stable build (`dist/Andromeda-macOS.zip`, `dist/Andromeda-macOS.dmg`, `dist/andromeda-tv-release.apk`, and `releases/latest.json`) into `../Backups/v_<currentVersion>_<YYYY-MM-DD>/` (or `Backups/`) before cutting the new release.
   - If the user says yes, copy the existing artifacts cleanly and report the backup folder path.

3. **Inspect Commits & Draft Categorized What's New + Version Bump**
   - Find the latest tag (`git describe --tags --abbrev=0 2>/dev/null || true`) and inspect commits since that tag (`git log <last-tag>..HEAD --oneline --no-merges`, or recent commits / `status.md` if no prior tag exists).
   - Read current `andromeda.versionName` and `andromeda.versionCode` from `gradle.properties`.
   - Automatically classify **every user-facing change** into one of Andromeda's 5 modal categories using short, plain everyday language (no internal class names or dev jargon):
     - `[feature]` — brand-new user capabilities
     - `[option]` — new settings, toggles, or preferences
     - `[performance]` — speed, smoothness, memory, or battery gains
     - `[ui]` — visual design, layout, or navigation polish
     - `[fix]` — bug fixes and reliability improvements
   - Propose a matching semver bump (`patch` for fixes/tweaks, `minor` for new features/options, `major` for breaking milestones) and the next integer `versionCode` (`current + 1`).

4. **Show Exact Categorized Preview & Wait for Confirmation**
   - Display the proposed version (`vX.Y.Z`, build `N`) and the **exact** categorized `[feature]` / `[option]` / `[performance]` / `[ui]` / `[fix]` lines to the user.
   - **STOP and wait for explicit user confirmation** (letting the user edit wording, add/remove lines, or change the version bump before shipping).

5. **Run `scripts/release.sh` (Never Improvise Manual Build Steps)**
   - Once confirmed, write the confirmed categorized lines to a temporary notes file (or pass `--notes-file`) and execute `./scripts/release.sh` with the confirmed bump and notes.
   - Include `--deploy-pwa` automatically so the local Wrangler session publishes the updated PWA & versioned Service Worker cache (`andromeda-pwa-vX.Y.Z`) straight to Cloudflare with zero CI token setup required (unless the user explicitly asks to skip PWA deployment).
   - **Never** improvise manual `gradlew`, `ditto`, `hdiutil`, `sed`, or `git tag` commands when `scripts/release.sh` exists—let the script run pre-flight checks, bump all platforms (`gradle.properties`, `cloud-worker/package.json`, `cloud-worker/src/webAppHtml.ts`, `cloud-worker/src/releases.ts`, `releases/latest.json`), commit, tag `vX.Y.Z`, and push (or run with `--local` if the user explicitly requested a local build).
   - If the script aborts on a pre-flight check or signing guard, report the exact failure and stop without bypassing checks.

6. **Confirm Release Kickoff & Print URLs**
   - Confirm the commit and `vX.Y.Z` tag were pushed (or local artifacts + `dist/latest.json` were generated cleanly).
   - Print the GitHub Actions workflow run URL (`https://github.com/<owner>/<repo>/actions/workflows/release.yml`) and the GitHub Release page URL (`https://github.com/<owner>/<repo>/releases/tag/vX.Y.Z`), plus the live PWA/manifest check URL (`https://andromeda-cloud.andromeda-cinema.workers.dev/releases/latest.json`).
